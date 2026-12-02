package com.sjserver.app

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Environment
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONArray
import java.io.File
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object OfflineTools {

    // -------------------------------------------------------------------------
    // 1. OFFLINE GST & BILL DISCOUNT CALCULATOR (Works 100% Offline)
    // -------------------------------------------------------------------------
    fun showGstCalculator(context: Context, sfx: SpideySoundEngine) {
        sfx.playWebShoot()
        val scroll = ScrollView(context)
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 28, 40, 24)
            setBackgroundColor(Color.parseColor("#0D1528"))
        }

        val etAmt = EditText(context).apply {
            hint = "Base Amount (Rs.)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
        }
        val etDisc = EditText(context).apply {
            hint = "Discount % (Optional, e.g. 5)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
        }
        val etGst = EditText(context).apply {
            hint = "GST % (e.g. 5, 12, 18)"
            setText("5")
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
        }

        val tvResult = TextView(context).apply {
            text = "Amount dalkar +GST ya -GST dabayein"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 14f
            setPadding(12, 22, 12, 16)
        }

        val df = DecimalFormat("#,##,##0.00")

        fun calc(addGst: Boolean) {
            sfx.playWebShoot()
            val base = etAmt.text.toString().toDoubleOrNull() ?: 0.0
            val discPct = etDisc.text.toString().toDoubleOrNull() ?: 0.0
            val gstPct = etGst.text.toString().toDoubleOrNull() ?: 0.0
            val discAmt = base * (discPct / 100.0)
            val afterDisc = base - discAmt
            if (addGst) {
                val gstAmt = afterDisc * (gstPct / 100.0)
                val total = afterDisc + gstAmt
                tvResult.text =
                    "Base Amount : Rs. ${df.format(base)}
" +
                    "Discount ($discPct%) : - Rs. ${df.format(discAmt)}
" +
                    "Taxable Amt : Rs. ${df.format(afterDisc)}
" +
                    "GST (+$gstPct%) : + Rs. ${df.format(gstAmt)}  (CGST ${gstPct/2}% + SGST ${gstPct/2}%)
" +
                    "NET BILL TOTAL : Rs. ${df.format(total)}"
            } else {
                val taxable = afterDisc / (1.0 + gstPct / 100.0)
                val gstAmt = afterDisc - taxable
                tvResult.text =
                    "Inclusive Total : Rs. ${df.format(afterDisc)}
" +
                    "Base (Excl. GST) : Rs. ${df.format(taxable)}
" +
                    "Included GST ($gstPct%) : Rs. ${df.format(gstAmt)}"
            }
        }

        val rowBtns = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val btnAdd = Button(context).apply {
            text = "+ Add GST"
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_btn_primary)
            layoutParams = LinearLayout.LayoutParams(0, 115, 1f).apply { marginEnd = 10 }
            setOnClickListener { calc(true) }
        }
        val btnRem = Button(context).apply {
            text = "- Remove GST"
            setTextColor(Color.parseColor("#38BDF8"))
            setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(0, 115, 1f).apply { marginStart = 10 }
            setOnClickListener { calc(false) }
        }
        rowBtns.addView(btnAdd)
        rowBtns.addView(btnRem)

        box.addView(etAmt)
        box.addView(etDisc)
        box.addView(etGst)
        box.addView(rowBtns)
        box.addView(tvResult)
        scroll.addView(box)

        AlertDialog.Builder(context)
            .setTitle("GST & Bill Calculator (Offline)")
            .setView(scroll)
            .setPositiveButton("Close") { _, _ -> sfx.playWebZip() }
            .show()
    }

    // -------------------------------------------------------------------------
    // 2. OFFLINE QUICK NOTES & PARTY CHECKLIST (Saved Locally on Phone)
    // -------------------------------------------------------------------------
    fun showOfflineNotes(context: Context, sfx: SpideySoundEngine) {
        sfx.playWebShoot()
        val prefs = context.getSharedPreferences("sj_offline_notes", Context.MODE_PRIVATE)
        fun loadNotes(): MutableList<String> {
            val arr = JSONArray(prefs.getString("notes_arr", "[]") ?: "[]")
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) list.add(arr.getString(i))
            return list
        }
        fun saveNotes(list: List<String>) {
            val arr = JSONArray()
            list.forEach { arr.put(it) }
            prefs.edit().putString("notes_arr", arr.toString()).apply()
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(34, 24, 34, 16)
            setBackgroundColor(Color.parseColor("#0D1528"))
        }
        val etNew = EditText(context).apply {
            hint = "Write note / bill reminder / party task..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
        }
        val btnSave = Button(context).apply {
            text = "+ Save Offline Note"
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_btn_primary)
        }
        val listBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val sc = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 580)
            addView(listBox)
        }

        fun render() {
            listBox.removeAllViews()
            val notes = loadNotes()
            if (notes.isEmpty()) {
                listBox.addView(TextView(context).apply {
                    text = "Abhi koi offline note nahi hai."
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(8, 24, 8, 24)
                })
                return
            }
            notes.forEachIndexed { idx, txt ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(16, 14, 16, 14)
                    setBackgroundResource(R.drawable.bg_server_card)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 10 }
                }
                val tv = TextView(context).apply {
                    text = txt
                    setTextColor(Color.WHITE)
                    textSize = 13f
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val del = TextView(context).apply {
                    text = "DEL"
                    setTextColor(Color.parseColor("#FCA5A5"))
                    textSize = 11.5f
                    setPadding(14, 4, 6, 4)
                    setOnClickListener {
                        sfx.playWebZip()
                        val cur = loadNotes()
                        if (idx in cur.indices) { cur.removeAt(idx); saveNotes(cur); render() }
                    }
                }
                row.addView(tv)
                row.addView(del)
                listBox.addView(row)
            }
        }

        btnSave.setOnClickListener {
            val t = etNew.text.toString().trim()
            if (t.isNotEmpty()) {
                sfx.playConnected()
                val stamp = SimpleDateFormat("dd-MM hh:mm a", Locale.US).format(Date())
                val cur = loadNotes()
                cur.add(0, "[$stamp] $t")
                saveNotes(cur)
                etNew.setText("")
                render()
            }
        }

        root.addView(etNew)
        root.addView(btnSave)
        root.addView(sc)
        render()

        AlertDialog.Builder(context)
            .setTitle("Offline Notes & Checklist")
            .setView(root)
            .setPositiveButton("Close") { _, _ -> sfx.playWebZip() }
            .show()
    }

    // -------------------------------------------------------------------------
    // 3. OFFLINE SAVED DOWNLOADS / LEDGER PDFs VIEWER & SHARE
    // -------------------------------------------------------------------------
    fun showOfflineDownloads(context: Context, sfx: SpideySoundEngine) {
        sfx.playWebShoot()
        val files = mutableListOf<File>()
        val cacheShared = File(context.cacheDir, "shared_docs")
        if (cacheShared.exists()) cacheShared.listFiles()?.forEach { if (it.isFile) files.add(it) }
        try {
            val dlDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "SJ_Server")
            if (dlDir.exists()) dlDir.listFiles()?.forEach { f ->
                if (f.isFile && files.none { it.name == f.name }) files.add(f)
            }
        } catch (_: Exception) { }
        files.sortByDescending { it.lastModified() }

        if (files.isEmpty()) {
            Toast.makeText(context, "Koi offline saved PDF/file nahi mili (Downloads/SJ_Server)", Toast.LENGTH_LONG).show()
            return
        }

        val names = files.map { "${it.name}  (${(it.length() / 1024).coerceAtLeast(1)} KB)" }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle("Offline Saved Files (${files.size})")
            .setItems(names) { _, which ->
                val f = files[which]
                sfx.playWebShoot()
                try {
                    // Copy to cacheDir/shared_docs so FileProvider always works cleanly
                    if (!cacheShared.exists()) cacheShared.mkdirs()
                    val shareFile = if (f.parentFile == cacheShared) f else {
                        val dst = File(cacheShared, f.name)
                        f.copyTo(dst, overwrite = true)
                        dst
                    }
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shareFile)
                    val mime = if (f.name.endsWith(".pdf", true)) "application/pdf"
                    else if (f.name.endsWith(".jpg", true) || f.name.endsWith(".png", true)) "image/*"
                    else "*/*"
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = mime
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Open / Share ${f.name}"))
                } catch (e: Exception) {
                    Toast.makeText(context, "Open error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    // -------------------------------------------------------------------------
    // 4. WI-FI NETWORK & PORT DIAGNOSTICS (Works Offline)
    // -------------------------------------------------------------------------
    fun showNetworkDiagnostics(context: Context, storage: ServerStorage, sfx: SpideySoundEngine, onFoundAdd: (String) -> Unit) {
        sfx.playSpiderSense()
        val myIp = LanScanner.getLocalWifiIp(context)
        val port = storage.autoScanPort
        val tv = TextView(context).apply {
            text = "Phone Wi-Fi IP : $myIp
Target Scan Port : $port
Auto-IP Recovery : ${if (storage.autoFindIpOnFail) "ON" else "OFF"}

Tap 'Scan Subnet Now' to search all PCs on this Wi-Fi."
            setTextColor(Color.WHITE)
            setPadding(44, 28, 44, 20)
            textSize = 13.5f
        }
        AlertDialog.Builder(context)
            .setTitle("Wi-Fi & LAN Diagnostics")
            .setView(tv)
            .setPositiveButton("Scan Subnet Now") { _, _ ->
                sfx.playWebShoot()
                Toast.makeText(context, "Scanning Wi-Fi for port $port...", Toast.LENGTH_SHORT).show()
                LanScanner.scanSubnetForPort(context, port) { found ->
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        if (found.isEmpty()) {
                            sfx.playError()
                            Toast.makeText(context, "Port $port par koi active PC nahi mila.", Toast.LENGTH_LONG).show()
                        } else {
                            sfx.playConnected()
                            onFoundAdd(found.first())
                        }
                    }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    // -------------------------------------------------------------------------
    // 5. ABOUT SJ'S SERVER & COMPLETE FEATURES GUIDE
    // -------------------------------------------------------------------------
    fun showAboutDialog(context: Context, sfx: SpideySoundEngine) {
        sfx.playSpiderSense()
        val scroll = ScrollView(context)
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(42, 30, 42, 26)
            setBackgroundColor(Color.parseColor("#0B1120"))
        }

        val logo = ImageView(context).apply {
            setImageResource(R.drawable.ic_sj_brand_logo)
            layoutParams = LinearLayout.LayoutParams(210, 210)
        }
        val title = TextView(context).apply {
            text = "${AppConfig.APP_NAME}  (${AppConfig.APP_VERSION})"
            setTextColor(Color.WHITE)
            textSize = 20f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 16, 0, 4)
        }
        val credits = TextView(context).apply {
            text = "${AppConfig.CREATED_BY}  •  ${AppConfig.POWERED_BY}"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 13f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, 18)
        }

        val featuresText = TextView(context).apply {
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 12.8f
            setLineSpacing(6f, 1.0f)
            text =
                "APP FEATURES OVERVIEW:

" +
                "1. Multi-Server Side Menu Bar
" +
                "   Add, Edit, Delete, Switch, aur kisi bhi server ko Default set karne ka full control.

" +
                "2. Smart Auto-IP Wi-Fi Scanner
" +
                "   Agar Wi-Fi par PC ka IP change ho jaye, toh app automatically same Wi-Fi par port scan karke naye IP se connect ho jata hai.

" +
                "3. Live Server Ping Monitor
" +
                "   Har server ka real-time Online/Offline status aur response speed (ms) check karein.

" +
                "4. Spider-Man Theme Animations & SFX
" +
                "   Custom Spider-Man Splash Screen, Web-Shoot, Spider-Sense, Web-Zip aur Connected sound effects (ON/OFF toggle ke saath).

" +
                "5. Native Camera & Direct PDF Share
" +
                "   Bina page reload hue native camera upload aur Ledger PDFs ka 1-tap WhatsApp share.

" +
                "6. Offline Toolkit (Bina Server Ke Bhi Chale)
" +
                "   • GST & Bill Discount Calculator (+GST / -GST)
" +
                "   • Offline Quick Notes & Party Checklist
" +
                "   • Offline Saved PDFs & Downloads Manager
" +
                "   • Wi-Fi IP & Port Diagnostics

" +
                "7. Security & Code-Level Customization
" +
                "   Optional Settings PIN Lock, Biometric Lock, Keep Screen On, aur AppConfig.kt se full code customization."
        }

        box.addView(logo)
        box.addView(title)
        box.addView(credits)
        box.addView(featuresText)
        scroll.addView(box)

        AlertDialog.Builder(context)
            .setView(scroll)
            .setPositiveButton("Awesome!") { _, _ -> sfx.playWebZip() }
            .show()
    }
}
