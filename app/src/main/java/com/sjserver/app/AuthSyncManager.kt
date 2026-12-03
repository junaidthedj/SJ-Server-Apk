package com.sjserver.app

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class SubUser(
    val username: String,
    var password: String,
    var canEditServers: Boolean = true,
    var canEditCollection: Boolean = true,
    var canUseAi: Boolean = true,
    var canUseNetwork: Boolean = true
)

class AuthSyncManager(private val context: Context) {
    private val prefs = context.getSharedPreferences("sj_auth_sync_v6", Context.MODE_PRIVATE)

    var currentUser: String
        get() = prefs.getString("current_user", "") ?: ""
        set(v) = prefs.edit().putString("current_user", v.trim()).apply()

    var currentRole: String
        get() = prefs.getString("current_role", "GUEST") ?: "GUEST" // ADMIN | USER | GUEST
        set(v) = prefs.edit().putString("current_role", v).apply()

    var cloudSyncUrl: String
        get() = prefs.getString("cloud_sync_url", AppConfig.DEFAULT_CLOUD_SYNC_URL) ?: ""
        set(v) = prefs.edit().putString("cloud_sync_url", v.trim().trimEnd('/')).apply()

    var lastSyncTime: String
        get() = prefs.getString("last_sync_time", "Not synced yet") ?: "Not synced yet"
        set(v) = prefs.edit().putString("last_sync_time", v).apply()

    fun isLoggedIn(): Boolean = currentUser.isNotEmpty() && currentRole != "GUEST"
    fun isAdmin(): Boolean = currentRole == "ADMIN"

    fun hasPermission(perm: String): Boolean {
        if (isAdmin() || currentRole == "GUEST") return true
        val u = getSubUsers().firstOrNull { it.username.equals(currentUser, ignoreCase = true) } ?: return true
        return when (perm) {
            "servers"    -> u.canEditServers
            "collection" -> u.canEditCollection
            "ai"         -> u.canUseAi
            "network"    -> u.canUseNetwork
            else         -> true
        }
    }

    fun getSubUsers(): MutableList<SubUser> {
        val raw = prefs.getString("sub_users_json", "[]") ?: "[]"
        val list = mutableListOf<SubUser>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    SubUser(
                        username = o.optString("u", ""),
                        password = o.optString("p", ""),
                        canEditServers = o.optBoolean("s", true),
                        canEditCollection = o.optBoolean("c", true),
                        canUseAi = o.optBoolean("a", true),
                        canUseNetwork = o.optBoolean("n", true)
                    )
                )
            }
        } catch (_: Exception) { }
        return list
    }

    fun saveSubUsers(list: List<SubUser>) {
        val arr = JSONArray()
        for (u in list) {
            val o = JSONObject()
            o.put("u", u.username)
            o.put("p", u.password)
            o.put("s", u.canEditServers)
            o.put("c", u.canEditCollection)
            o.put("a", u.canUseAi)
            o.put("n", u.canUseNetwork)
            arr.put(o)
        }
        prefs.edit().putString("sub_users_json", arr.toString()).apply()
        pushAdminUsersToCloud()
    }

    fun logout() {
        currentUser = ""
        currentRole = "GUEST"
    }

    private fun safeKey(raw: String): String = raw.lowercase().replace(Regex("[^a-z0-9_]"), "_")

    // -------------------------------------------------------------------------
    // CLOUD SYNC ENGINE (Firebase Realtime DB REST API — Works Across 4-5 Phones!)
    // -------------------------------------------------------------------------
    private fun pushAdminUsersToCloud() {
        val base = cloudSyncUrl.trim()
        if (base.isEmpty()) return
        val raw = prefs.getString("sub_users_json", "[]") ?: "[]"
        Thread {
            try {
                val conn = URL("$base/sj_v6_meta/users.json").openConnection() as HttpURLConnection
                conn.requestMethod = "PUT"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.doOutput = true
                conn.connectTimeout = 7000; conn.readTimeout = 7000
                conn.outputStream.use { it.write(raw.toByteArray(Charsets.UTF_8)) }
                conn.responseCode
            } catch (_: Exception) { }
        }.start()
    }

    fun pullAdminUsersFromCloud(onDone: () -> Unit) {
        val base = cloudSyncUrl.trim()
        if (base.isEmpty()) { onDone(); return }
        Thread {
            try {
                val conn = URL("$base/sj_v6_meta/users.json").openConnection() as HttpURLConnection
                conn.connectTimeout = 6000; conn.readTimeout = 6000
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().readText().trim()
                    if (body.startsWith("[")) {
                        prefs.edit().putString("sub_users_json", body).apply()
                    }
                }
            } catch (_: Exception) { }
            Handler(Looper.getMainLooper()).post { onDone() }
        }.start()
    }

    fun pushCurrentUserDataToCloud(silent: Boolean = true, onDone: ((Boolean, String) -> Unit)? = null) {
        val base = cloudSyncUrl.trim()
        if (!isLoggedIn() || base.isEmpty()) {
            onDone?.invoke(false, "Login + Cloud Sync URL required")
            return
        }
        val uKey = safeKey(currentUser)
        val pSrv = context.getSharedPreferences("sj_server_store_v4", Context.MODE_PRIVATE)
        val pCol = context.getSharedPreferences("sj_collection_v4", Context.MODE_PRIVATE)
        val pNot = context.getSharedPreferences("sj_offline_notes", Context.MODE_PRIVATE)

        val payload = JSONObject()
        payload.put("updatedAt", System.currentTimeMillis())
        payload.put("servers_json", pSrv.getString("servers_json", "[]"))
        payload.put("default_server_id", pSrv.getString("default_server_id", ""))
        payload.put("collection_history", pCol.getString("history_json", "[]"))
        payload.put("notes_arr", pNot.getString("notes_arr", "[]"))

        Thread {
            var ok = false
            var msg = ""
            try {
                val conn = URL("$base/sj_v6_data/$uKey.json").openConnection() as HttpURLConnection
                conn.requestMethod = "PUT"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.doOutput = true
                conn.connectTimeout = 8000; conn.readTimeout = 8000
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                ok = code in 200..299
                msg = if (ok) "Synced to Cloud!" else "HTTP $code"
            } catch (e: Exception) {
                msg = e.message ?: "Sync failed"
            }
            Handler(Looper.getMainLooper()).post {
                if (ok) {
                    lastSyncTime = java.text.SimpleDateFormat("dd-MM hh:mm a", java.util.Locale.US).format(java.util.Date())
                }
                if (!silent) Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                onDone?.invoke(ok, msg)
            }
        }.start()
    }

    fun pullCurrentUserDataFromCloud(silent: Boolean = true, onDone: ((Boolean, String) -> Unit)? = null) {
        val base = cloudSyncUrl.trim()
        if (!isLoggedIn() || base.isEmpty()) {
            onDone?.invoke(false, "Cloud Sync URL not configured")
            return
        }
        val uKey = safeKey(currentUser)
        Thread {
            var ok = false
            var msg = ""
            try {
                val conn = URL("$base/sj_v6_data/$uKey.json").openConnection() as HttpURLConnection
                conn.connectTimeout = 8000; conn.readTimeout = 8000
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().readText().trim()
                    if (body.startsWith("{") && body != "null") {
                        val obj = JSONObject(body)
                        val pSrv = context.getSharedPreferences("sj_server_store_v4", Context.MODE_PRIVATE)
                        val pCol = context.getSharedPreferences("sj_collection_v4", Context.MODE_PRIVATE)
                        val pNot = context.getSharedPreferences("sj_offline_notes", Context.MODE_PRIVATE)
                        if (obj.has("servers_json")) pSrv.edit().putString("servers_json", obj.getString("servers_json")).apply()
                        if (obj.has("default_server_id")) pSrv.edit().putString("default_server_id", obj.getString("default_server_id")).apply()
                        if (obj.has("collection_history")) pCol.edit().putString("history_json", obj.getString("collection_history")).apply()
                        if (obj.has("notes_arr")) pNot.edit().putString("notes_arr", obj.getString("notes_arr")).apply()
                        ok = true
                        msg = "Cloud Data Synced!"
                    } else {
                        msg = "No cloud data yet — will push on save."
                    }
                } else {
                    msg = "HTTP ${conn.responseCode}"
                }
            } catch (e: Exception) {
                msg = e.message ?: "Sync error"
            }
            Handler(Looper.getMainLooper()).post {
                if (ok) {
                    lastSyncTime = java.text.SimpleDateFormat("dd-MM hh:mm a", java.util.Locale.US).format(java.util.Date())
                }
                if (!silent) Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                onDone?.invoke(ok, msg)
            }
        }.start()
    }

    // -------------------------------------------------------------------------
    // UI: LOGIN / LOGOUT / GUEST DIALOG
    // -------------------------------------------------------------------------
    fun showLoginDialog(sfx: SpideySoundEngine, onAuthChanged: () -> Unit) {
        sfx.playSpiderSense()
        val scroll = ScrollView(context).apply { setBackgroundResource(R.drawable.bg_glass_card) }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 28, 36, 26)
        }

        val tvTitle = TextView(context).apply {
            text = if (isLoggedIn()) "Account: $currentUser ($currentRole)" else "SJ Cloud Login & Sync"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 18.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        val tvSub = TextView(context).apply {
            text = if (isLoggedIn())
                "Logged in! Same ID wale sabhi mobiles me data automatically sync hoga.\nLast Sync: $lastSyncTime"
            else
                "Login karke 4-5 mobiles me data sync karein, ya bina login ke Guest mode me use karein."
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 12.5f
            setPadding(0, 6, 0, 14)
        }

        fun pill(label: String, primary: Boolean, hex: String, onClick: () -> Unit): TextView {
            return TextView(context).apply {
                text = label
                setTextColor(Color.parseColor(hex))
                textSize = 14f; setTypeface(null, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(18, 22, 18, 22)
                setBackgroundResource(if (primary) R.drawable.bg_btn_primary else R.drawable.bg_btn_outline)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 12 }
                setOnClickListener { onClick() }
            }
        }

        var dlg: AlertDialog? = null
        box.addView(tvTitle); box.addView(tvSub)

        if (isLoggedIn()) {
            box.addView(pill("Sync Now (Pull & Push Cloud)", true, "#FFFFFF") {
                sfx.playWebShoot()
                if (cloudSyncUrl.isEmpty()) {
                    Toast.makeText(context, "Admin Panel me Cloud Sync URL set karein!", Toast.LENGTH_LONG).show()
                } else {
                    pullCurrentUserDataFromCloud(silent = false) { ok, _ ->
                        pushCurrentUserDataToCloud(silent = true)
                        if (ok) onAuthChanged()
                    }
                }
            })
            if (isAdmin()) {
                box.addView(pill("Open Admin Panel (Manage Sub-Users)", false, "#FACC15") {
                    dlg?.dismiss()
                    showAdminPanel(sfx, onAuthChanged)
                })
            }
            box.addView(pill("Logout (Switch to Guest Mode)", false, "#FCA5A5") {
                sfx.playWebZip()
                logout()
                Toast.makeText(context, "Logged Out!", Toast.LENGTH_SHORT).show()
                onAuthChanged()
                dlg?.dismiss()
            })
        } else {
            val etUser = EditText(context).apply {
                hint = "Username (e.g. admin or sub-user)"
                setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#94A3B8"))
                setBackgroundResource(R.drawable.bg_glass_input); setPadding(20, 18, 20, 18)
            }
            val etPass = EditText(context).apply {
                hint = "Password"
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#94A3B8"))
                setBackgroundResource(R.drawable.bg_glass_input); setPadding(20, 18, 20, 18)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 10 }
            }
            val etSyncUrl = EditText(context).apply {
                hint = "Optional Cloud Sync URL (Firebase RTDB)"
                setText(cloudSyncUrl)
                setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#64748B"))
                textSize = 12.5f
                setBackgroundResource(R.drawable.bg_glass_input); setPadding(20, 16, 20, 16)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 10 }
            }
            box.addView(etUser); box.addView(etPass); box.addView(etSyncUrl)

            box.addView(pill("Login & Sync", true, "#FFFFFF") {
                val u = etUser.text.toString().trim()
                val p = etPass.text.toString().trim()
                val su = etSyncUrl.text.toString().trim()
                if (su.isNotEmpty()) cloudSyncUrl = su

                fun completeAuth() {
                    if (u.equals(AppConfig.ADMIN_USERNAME, ignoreCase = true) && p == AppConfig.ADMIN_PASSWORD) {
                        currentUser = AppConfig.ADMIN_USERNAME
                        currentRole = "ADMIN"
                        sfx.playConnected()
                        Toast.makeText(context, "Welcome Admin! Full access unlocked.", Toast.LENGTH_SHORT).show()
                        pullCurrentUserDataFromCloud(silent = true) { _, _ -> onAuthChanged() }
                        onAuthChanged()
                        dlg?.dismiss()
                    } else {
                        val match = getSubUsers().firstOrNull { it.username.equals(u, ignoreCase = true) && it.password == p }
                        if (match != null) {
                            currentUser = match.username
                            currentRole = "USER"
                            sfx.playConnected()
                            Toast.makeText(context, "Logged in as ${match.username}!", Toast.LENGTH_SHORT).show()
                            pullCurrentUserDataFromCloud(silent = true) { _, _ -> onAuthChanged() }
                            onAuthChanged()
                            dlg?.dismiss()
                        } else {
                            sfx.playError()
                            Toast.makeText(context, "Invalid Username or Password!", Toast.LENGTH_LONG).show()
                        }
                    }
                }

                // Pull latest sub-users from cloud first if Sync URL is set
                if (cloudSyncUrl.isNotEmpty()) {
                    pullAdminUsersFromCloud { completeAuth() }
                } else {
                    completeAuth()
                }
            })

            box.addView(pill("Continue Without Login (Guest)", false, "#4ADE80") {
                sfx.playWebShoot()
                currentUser = ""; currentRole = "GUEST"
                onAuthChanged()
                dlg?.dismiss()
            })
        }

        box.addView(pill("Close", false, "#E2E8F0") { sfx.playWebZip(); dlg?.dismiss() })
        scroll.addView(box)

        dlg = AlertDialog.Builder(context).setView(scroll).create()
        dlg?.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dlg?.show()
    }

    // -------------------------------------------------------------------------
    // UI: ADMIN PANEL (ONLY ADMIN CAN ADD / EDIT / DELETE SUB-USERS & PERMISSIONS)
    // -------------------------------------------------------------------------
    fun showAdminPanel(sfx: SpideySoundEngine, onAuthChanged: () -> Unit) {
        if (!isAdmin()) {
            sfx.playError()
            Toast.makeText(context, "Sirf Admin (admin) is panel ko khol sakta hai!", Toast.LENGTH_LONG).show()
            return
        }
        sfx.playSpiderSense()
        val scroll = ScrollView(context).apply { setBackgroundResource(R.drawable.bg_glass_card) }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(34, 26, 34, 24)
        }

        box.addView(TextView(context).apply {
            text = "Admin Console — User & Sync Control"
            setTextColor(Color.parseColor("#FACC15"))
            textSize = 18f; setTypeface(null, android.graphics.Typeface.BOLD)
        })
        box.addView(TextView(context).apply {
            text = "Yahan se aap unlimited Sub-Users bana sakte ho, unki permissions set kar sakte ho, aur internet Cloud Sync URL configure kar sakte ho."
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 12f; setPadding(0, 6, 0, 12)
        })

        val etSync = EditText(context).apply {
            hint = "Firebase RTDB URL (e.g. https://my-app-default-rtdb.firebaseio.com)"
            setText(cloudSyncUrl)
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#64748B"))
            textSize = 12.5f
            setBackgroundResource(R.drawable.bg_glass_input); setPadding(18, 16, 18, 16)
        }
        val listBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        fun pill(label: String, primary: Boolean, hex: String, onClick: () -> Unit): TextView {
            return TextView(context).apply {
                text = label
                setTextColor(Color.parseColor(hex))
                textSize = 13.5f; setTypeface(null, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER; setPadding(18, 20, 18, 20)
                setBackgroundResource(if (primary) R.drawable.bg_btn_primary else R.drawable.bg_btn_outline)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 10 }
                setOnClickListener { onClick() }
            }
        }

        lateinit var renderUsers: () -> Unit

        fun showAddEditSubUser(existing: SubUser?) {
            val uBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; setPadding(40, 22, 40, 14)
                setBackgroundColor(Color.parseColor("#0B1120"))
            }
            val etU = EditText(context).apply {
                hint = "Sub-User Username (e.g. staff1)"
                setText(existing?.username ?: ""); isEnabled = (existing == null)
                setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#94A3B8"))
            }
            val etP = EditText(context).apply {
                hint = "Password"
                setText(existing?.password ?: "")
                setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#94A3B8"))
            }
            val swS = Switch(context).apply { text = "Allow Edit Servers"; isChecked = existing?.canEditServers ?: true; setTextColor(Color.WHITE) }
            val swC = Switch(context).apply { text = "Allow Collection Tally"; isChecked = existing?.canEditCollection ?: true; setTextColor(Color.WHITE) }
            val swA = Switch(context).apply { text = "Allow AI Tools & Scanner"; isChecked = existing?.canUseAi ?: true; setTextColor(Color.WHITE) }
            val swN = Switch(context).apply { text = "Allow Network Pro Tools"; isChecked = existing?.canUseNetwork ?: true; setTextColor(Color.WHITE) }

            uBox.addView(etU); uBox.addView(etP); uBox.addView(swS); uBox.addView(swC); uBox.addView(swA); uBox.addView(swN)
            AlertDialog.Builder(context)
                .setTitle(if (existing == null) "Create Sub-User" else "Edit ${existing.username}")
                .setView(uBox)
                .setPositiveButton("Save User") { _, _ ->
                    val un = etU.text.toString().trim()
                    val pw = etP.text.toString().trim()
                    if (un.isEmpty() || pw.isEmpty() || un.equals(AppConfig.ADMIN_USERNAME, true)) {
                        Toast.makeText(context, "Valid unique username & password dalein", Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                    val cur = getSubUsers()
                    cur.removeAll { it.username.equals(un, true) }
                    cur.add(SubUser(un, pw, swS.isChecked, swC.isChecked, swA.isChecked, swN.isChecked))
                    saveSubUsers(cur)
                    sfx.playConnected()
                    renderUsers()
                    Toast.makeText(context, "Saved Sub-User: $un", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        renderUsers = {
            listBox.removeAllViews()
            val users = getSubUsers()
            if (users.isEmpty()) {
                listBox.addView(TextView(context).apply {
                    text = "Abhi koi Sub-User nahi banaya gaya hai."
                    setTextColor(Color.parseColor("#94A3B8")); setPadding(6, 16, 6, 12)
                })
            } else {
                for (u in users) {
                    val card = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        setBackgroundResource(R.drawable.bg_server_card)
                        setPadding(18, 16, 18, 16)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = 10 }
                    }
                    val perms = listOfNotNull(
                        if (u.canEditServers) "Servers" else null,
                        if (u.canEditCollection) "Collection" else null,
                        if (u.canUseAi) "AI" else null,
                        if (u.canUseNetwork) "Network" else null
                    ).joinToString(", ")

                    card.addView(TextView(context).apply {
                        text = "${u.username}   (Pass: ${u.password})"
                        setTextColor(Color.WHITE); textSize = 14.5f; setTypeface(null, android.graphics.Typeface.BOLD)
                    })
                    card.addView(TextView(context).apply {
                        text = "Permissions: ${perms.ifEmpty { "View Only" }}"
                        setTextColor(Color.parseColor("#38BDF8")); textSize = 12f; setPadding(0, 4, 0, 8)
                    })
                    val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                    val bEd = TextView(context).apply {
                        text = "Edit / Perms"; setTextColor(Color.WHITE); textSize = 12f; setTypeface(null, android.graphics.Typeface.BOLD)
                        gravity = Gravity.CENTER; setPadding(14, 12, 14, 12); setBackgroundResource(R.drawable.bg_btn_outline)
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 6 }
                        setOnClickListener { sfx.playWebShoot(); showAddEditSubUser(u) }
                    }
                    val bDel = TextView(context).apply {
                        text = "Delete"; setTextColor(Color.parseColor("#FCA5A5")); textSize = 12f; setTypeface(null, android.graphics.Typeface.BOLD)
                        gravity = Gravity.CENTER; setPadding(14, 12, 14, 12); setBackgroundResource(R.drawable.bg_btn_outline)
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f).apply { marginStart = 6 }
                        setOnClickListener {
                            AlertDialog.Builder(context)
                                .setTitle("Delete ${u.username}?")
                                .setPositiveButton("Delete") { _, _ ->
                                    val cur = getSubUsers(); cur.removeAll { it.username == u.username }; saveSubUsers(cur)
                                    sfx.playWebZip(); renderUsers()
                                }
                                .setNegativeButton("Cancel", null).show()
                        }
                    }
                    row.addView(bEd); row.addView(bDel); card.addView(row)
                    listBox.addView(card)
                }
            }
        }

        var dlg: AlertDialog? = null
        box.addView(etSync)
        box.addView(pill("Save Cloud Sync URL & Sync Users", true, "#FFFFFF") {
            cloudSyncUrl = etSync.text.toString().trim()
            pushAdminUsersToCloud()
            pushCurrentUserDataToCloud(silent = false)
        })
        box.addView(pill("+ Add New Sub-User (ID & Password)", false, "#4ADE80") {
            sfx.playWebShoot(); showAddEditSubUser(null)
        })
        box.addView(listBox)
        box.addView(pill("Close", false, "#E2E8F0") { sfx.playWebZip(); dlg?.dismiss() })

        renderUsers()
        scroll.addView(box)
        dlg = AlertDialog.Builder(context).setView(scroll).create()
        dlg?.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dlg?.show()
    }
}
