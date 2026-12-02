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
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object RemoteLauncher {

    fun showDialog(
        context: Context,
        storage: ServerStorage,
        sfx: SpideySoundEngine,
        defaultHostIp: String,
        onActionFeedback: (String) -> Unit
    ) {
        sfx.playSpiderSense()
        val scroll = ScrollView(context)
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 26, 36, 22)
            setBackgroundColor(Color.parseColor("#0B1120"))
        }

        val info = TextView(context).apply {
            text = "PC ke .bat / .ps1 / .py / .cmd server scripts list karein aur 1-tap me start karein (Same Wi-Fi ya Remote IP dono par chalega)."
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 12f
            setPadding(0, 0, 0, 12)
        }

        val etHost = EditText(context).apply {
            hint = "PC IP / Remote IP (e.g. 192.168.1.76)"
            setText(defaultHostIp.ifEmpty { "192.168.1.76" })
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
        }
        val etPort = EditText(context).apply {
            hint = "Remote Agent Port (Default: 7621)"
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(storage.remoteAgentPort.toString())
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
        }
        val etPin = EditText(context).apply {
            hint = "Agent PIN (Default: 7620)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setText(storage.remoteAgentPin)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
        }

        val tvStatus = TextView(context).apply {
            text = "Tap 'Fetch PC Scripts' to list all .bat, .ps1, .py files."
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 12f
            setPadding(4, 10, 4, 8)
        }

        val listBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val etManual = EditText(context).apply {
            hint = "Ya custom file naam likhein (e.g. SJ Server.bat)"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
        }

        fun makeBtn(label: String, primary: Boolean, onClick: () -> Unit): TextView {
            return TextView(context).apply {
                text = label
                setTextColor(if (primary) Color.WHITE else Color.parseColor("#38BDF8"))
                textSize = 12.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(24, 24, 24, 24)
                setBackgroundResource(if (primary) R.drawable.bg_btn_primary else R.drawable.bg_btn_outline)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 14 }
                setOnClickListener { sfx.playWebShoot(); onClick() }
            }
        }

        fun launchScript(scriptName: String) {
            val host = etHost.text.toString().trim()
            val port = etPort.text.toString().toIntOrNull() ?: 7621
            val pin = etPin.text.toString().trim()
            storage.remoteAgentPort = port
            storage.remoteAgentPin = pin

            tvStatus.text = "Starting '$scriptName' on $host:$port..."
            tvStatus.setTextColor(Color.parseColor("#FACC15"))

            Thread {
                try {
                    val u = "http://$host:$port/api/run?pin=${URLEncoder.encode(pin, "UTF-8")}&file=${URLEncoder.encode(scriptName, "UTF-8")}"
                    val conn = URL(u).openConnection() as HttpURLConnection
                    conn.requestMethod = "POST"
                    conn.connectTimeout = 4000
                    conn.readTimeout = 6000
                    val code = conn.responseCode
                    val resp = try { conn.inputStream.bufferedReader().readText() } catch (_: Exception) { "" }
                    Handler(Looper.getMainLooper()).post {
                        if (code in 200..299) {
                            sfx.playConnected()
                            tvStatus.text = "Started! $resp"
                            tvStatus.setTextColor(Color.parseColor("#4ADE80"))
                            onActionFeedback("Started $scriptName on PC!")
                        } else {
                            sfx.playError()
                            tvStatus.text = "Failed (HTTP $code). Check PIN or Agent."
                            tvStatus.setTextColor(Color.parseColor("#FCA5A5"))
                        }
                    }
                } catch (e: Exception) {
                    Handler(Looper.getMainLooper()).post {
                        sfx.playError()
                        tvStatus.text = "PC Remote Agent offline ($host:$port).\nPC par 'PC_Remote_Agent/Start_Remote_Agent.bat' ek baar chalu karein."
                        tvStatus.setTextColor(Color.parseColor("#FCA5A5"))
                    }
                }
            }.start()
        }

        fun fetchScripts() {
            val host = etHost.text.toString().trim()
            val port = etPort.text.toString().toIntOrNull() ?: 7621
            val pin = etPin.text.toString().trim()
            storage.remoteAgentPort = port
            storage.remoteAgentPin = pin

            tvStatus.text = "Fetching scripts from $host:$port..."
            tvStatus.setTextColor(Color.parseColor("#FACC15"))
            listBox.removeAllViews()

            Thread {
                try {
                    val u = "http://$host:$port/api/scripts?pin=${URLEncoder.encode(pin, "UTF-8")}"
                    val conn = URL(u).openConnection() as HttpURLConnection
                    conn.connectTimeout = 3500
                    conn.readTimeout = 5000
                    val code = conn.responseCode
                    val body = conn.inputStream.bufferedReader().readText()
                    Handler(Looper.getMainLooper()).post {
                        if (code == 200) {
                            val obj = JSONObject(body)
                            val arr = obj.optJSONArray("scripts") ?: JSONArray()
                            tvStatus.text = "Found ${arr.length()} script(s) on PC (Tap to Start):"
                            tvStatus.setTextColor(Color.parseColor("#4ADE80"))
                            sfx.playConnected()
                            for (i in 0 until arr.length()) {
                                val fn = arr.getString(i)
                                listBox.addView(makeBtn("▶ Start: $fn", false) {
                                    AlertDialog.Builder(context)
                                        .setTitle("Start PC Script?")
                                        .setMessage("PC par '$fn' ko start karein?")
                                        .setPositiveButton("Start") { _, _ -> launchScript(fn) }
                                        .setNegativeButton("Cancel", null)
                                        .show()
                                })
                            }
                            if (arr.length() == 0) {
                                tvStatus.text = "Folder me koi .bat / .ps1 / .py file nahi mili."
                            }
                        } else {
                            sfx.playError()
                            tvStatus.text = "Access Denied (HTTP $code). Check PIN."
                            tvStatus.setTextColor(Color.parseColor("#FCA5A5"))
                        }
                    }
                } catch (_: Exception) {
                    Handler(Looper.getMainLooper()).post {
                        sfx.playError()
                        tvStatus.text = "PC Remote Agent connect nahi hua ($host:$port).\nZIP ke 'PC_Remote_Agent' folder se Start_Remote_Agent.bat PC par chalu karein."
                        tvStatus.setTextColor(Color.parseColor("#FCA5A5"))
                    }
                }
            }.start()
        }

        val btnFetch = makeBtn("Fetch PC Server Scripts List", true) { fetchScripts() }
        val btnRunManual = makeBtn("Run Custom File Name on PC", false) {
            val nm = etManual.text.toString().trim()
            if (nm.isEmpty()) Toast.makeText(context, "Pehle file ka naam likhein", Toast.LENGTH_SHORT).show()
            else launchScript(nm)
        }

        box.addView(info)
        box.addView(etHost)
        box.addView(etPort)
        box.addView(etPin)
        box.addView(btnFetch)
        box.addView(tvStatus)
        box.addView(listBox)
        box.addView(etManual)
        box.addView(btnRunManual)
        scroll.addView(box)

        AlertDialog.Builder(context)
            .setTitle("Remote PC Script Launcher")
            .setView(scroll)
            .setPositiveButton("Close") { _, _ -> sfx.playWebZip() }
            .show()
    }
}
