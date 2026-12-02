package com.sjserver.app

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

object OfflineTools {

    private fun pillBtn(context: Context, label: String, primary: Boolean, colorHex: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.parseColor(colorHex))
            textSize = 12.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(22, 22, 22, 22)
            setBackgroundResource(if (primary) R.drawable.bg_btn_primary else R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 12 }
            setOnClickListener { onClick() }
        }
    }

    // -------------------------------------------------------------------------
    // 1. MULTI-PORT WI-FI SERVER DISCOVERY + FULL 1..65535 PORT SCANNER
    // -------------------------------------------------------------------------
    fun showNetworkAndPortScanner(
        context: Context,
        storage: ServerStorage,
        sfx: SpideySoundEngine,
        defaultIp: String,
        onSelectServer: (String, Boolean) -> Unit
    ) {
        sfx.playSpiderSense()
        val cancelFlag = AtomicBoolean(false)
        val scroll = ScrollView(context)
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(34, 24, 34, 20)
            setBackgroundColor(Color.parseColor("#0B1120"))
        }

        val myIp = LanScanner.getLocalWifiIp(context)
        val tvInfo = TextView(context).apply {
            text = "Phone Wi-Fi IP: $myIp\nSame Wi-Fi par sabhi active servers ya kisi PC ke 1 se 65535 tak saare open ports scan karein."
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 12f
            setPadding(0, 0, 0, 10)
        }

        val etTargetIp = EditText(context).apply {
            hint = "Target PC IP for All-Ports Scan (e.g. 192.168.1.76)"
            setText(defaultIp.ifEmpty { "192.168.1.76" })
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
        }

        val etRange = EditText(context).apply {
            hint = "Port Range (Default: 1-65535)"
            setText("1-65535")
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
        }

        val prog = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = android.view.View.GONE
        }
        val tvStatus = TextView(context).apply {
            text = "Ready to scan."
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 12f
            setPadding(4, 10, 4, 8)
        }
        val hitsBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        var dlg: AlertDialog? = null

        fun addHitCard(ep: DiscoveredEndpoint) {
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(18, 16, 18, 16)
                setBackgroundResource(R.drawable.bg_server_card)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 10 }
            }
            val tv = TextView(context).apply {
                text = "${ep.url}\nPort ${ep.port} • Online (${ep.pingMs}ms)"
                setTextColor(Color.WHITE)
                textSize = 12.5f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val btnOpen = TextView(context).apply {
                text = "Connect"
                setTextColor(Color.WHITE)
                textSize = 11.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setBackgroundResource(R.drawable.bg_btn_primary)
                setPadding(18, 12, 18, 12)
                setOnClickListener {
                    sfx.playConnected()
                    cancelFlag.set(true)
                    dlg?.dismiss()
                    onSelectServer(ep.url, true)
                }
            }
            val btnAdd = TextView(context).apply {
                text = "+ Save"
                setTextColor(Color.parseColor("#4ADE80"))
                textSize = 11.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setBackgroundResource(R.drawable.bg_btn_outline)
                setPadding(16, 12, 16, 12)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = 8 }
                setOnClickListener {
                    sfx.playConnected()
                    onSelectServer(ep.url, false)
                    Toast.makeText(context, "Added ${ep.url}", Toast.LENGTH_SHORT).show()
                }
            }
            card.addView(tv); card.addView(btnOpen); card.addView(btnAdd)
            hitsBox.addView(card)
        }

        val btnScanWifi = pillBtn(context, "1. Scan All Active Servers on Same Wi-Fi (Multi-Port)", true, "#FFFFFF") {
            sfx.playWebShoot()
            cancelFlag.set(false)
            hitsBox.removeAllViews()
            prog.visibility = android.view.View.VISIBLE
            prog.progress = 0
            tvStatus.text = "Scanning entire Wi-Fi subnet across common server ports..."
            val ports = (AppConfig.COMMON_SERVER_PORTS.toMutableSet().apply { add(storage.autoScanPort) }).toIntArray()
            LanScanner.discoverActiveServersOnWifi(
                context, ports, cancelFlag,
                onProgress = { d, tot ->
                    Handler(Looper.getMainLooper()).post {
                        prog.progress = ((d * 100) / tot.coerceAtLeast(1))
                        tvStatus.text = "Scanning Wi-Fi... $d / $tot checked"
                    }
                },
                onFound = { ep ->
                    Handler(Looper.getMainLooper()).post {
                        sfx.playConnected()
                        addHitCard(ep)
                    }
                },
                onComplete = { all ->
                    Handler(Looper.getMainLooper()).post {
                        prog.visibility = android.view.View.GONE
                        tvStatus.text = if (all.isEmpty()) "Koi active server nahi mila." else "Scan Complete! ${all.size} active server(s) found."
                    }
                }
            )
        }

        val btnScanAllPorts = pillBtn(context, "2. Full Port Scan (1 - 65535) on Target IP", false, "#38BDF8") {
            sfx.playSpiderSense()
            val host = etTargetIp.text.toString().trim()
            if (host.isEmpty()) {
                Toast.makeText(context, "Target PC IP dalein", Toast.LENGTH_SHORT).show()
                return@pillBtn
            }
            val parts = etRange.text.toString().trim().split("-")
            val sP = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: 1
            val eP = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 65535

            cancelFlag.set(false)
            hitsBox.removeAllViews()
            prog.visibility = android.view.View.VISIBLE
            prog.progress = 0
            tvStatus.text = "Scanning $host ports $sP to $eP..."

            LanScanner.scanAllPortsOnHost(
                host, sP, eP, cancelFlag,
                onProgress = { d, tot ->
                    Handler(Looper.getMainLooper()).post {
                        prog.progress = ((d * 100) / tot.coerceAtLeast(1))
                        tvStatus.text = "Scanning $host: $d / $tot ports checked..."
                    }
                },
                onPortOpen = { ep ->
                    Handler(Looper.getMainLooper()).post {
                        sfx.playConnected()
                        addHitCard(ep)
                    }
                },
                onComplete = { all ->
                    Handler(Looper.getMainLooper()).post {
                        prog.visibility = android.view.View.GONE
                        tvStatus.text = "Port Scan Done on $host! ${all.size} open port(s) found."
                    }
                }
            )
        }

        val btnStop = pillBtn(context, "Stop Scan", false, "#FCA5A5") {
            sfx.playWebZip()
            cancelFlag.set(true)
            prog.visibility = android.view.View.GONE
            tvStatus.text = "Scan Stopped."
        }

        box.addView(tvInfo)
        box.addView(btnScanWifi)
        box.addView(etTargetIp)
        box.addView(etRange)
        box.addView(btnScanAllPorts)
        box.addView(btnStop)
        box.addView(prog)
        box.addView(tvStatus)
        box.addView(hitsBox)
        scroll.addView(box)

        dlg = AlertDialog.Builder(context)
            .setTitle("Wi-Fi & All-Ports Scanner (1-65535)")
            .setView(scroll)
            .setNegativeButton("Close") { _, _ -> cancelFlag.set(true); sfx.playWebZip() }
            .setOnDismissListener { cancelFlag.set(true) }
            .create()
        dlg?.show()
    }

    // -------------------------------------------------------------------------
    // 2. BUILT-IN GEMINI AI SMART ASSISTANT (Works Even When PC Is Offline!)
    // -------------------------------------------------------------------------
    fun showAiAssistant(context: Context, storage: ServerStorage, sfx: SpideySoundEngine) {
        sfx.playSpiderSense()
        val scroll = ScrollView(context)
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 24, 36, 20)
            setBackgroundColor(Color.parseColor("#0B1120"))
        }

        val tvHint = TextView(context).apply {
            text = "Ask anything (GST rules, accounting, bill calculations, Excel formulas, or business help)."
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12f
            setPadding(0, 0, 0, 10)
        }
        val etPrompt = EditText(context).apply {
            hint = "Type your question here..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
        }
        val tvReply = TextView(context).apply {
            text = if (storage.geminiApiKey.isEmpty())
                "Note: Settings me apni Gemini API Key save karein taaki AI Assistant active ho sake."
            else "AI Ready (Gemini 3.5 Flash Lite) — Apna sawal puchhein!"
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 13f
            setPadding(10, 18, 10, 10)
        }

        val btnAsk = pillBtn(context, "Ask SJ AI Assistant", true, "#FFFFFF") {
            val key = storage.geminiApiKey.trim()
            val q = etPrompt.text.toString().trim()
            if (key.isEmpty()) {
                sfx.playError()
                Toast.makeText(context, "Pehle Settings me Gemini API Key dalein!", Toast.LENGTH_LONG).show()
                return@pillBtn
            }
            if (q.isEmpty()) return@pillBtn
            sfx.playWebShoot()
            tvReply.text = "SJ AI soch raha hai..."
            tvReply.setTextColor(Color.parseColor("#FACC15"))

            Thread {
                try {
                    val models = arrayOf("gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-3.5-flash", "gemini-2.5-flash")
                    var answer = ""
                    var lastErr = ""
                    for (m in models) {
                        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent?key=$key")
                        val conn = url.openConnection() as HttpURLConnection
                        conn.requestMethod = "POST"
                        conn.setRequestProperty("Content-Type", "application/json")
                        conn.doOutput = true
                        conn.connectTimeout = 12000
                        conn.readTimeout = 20000
                        val payload = JSONObject().put(
                            "contents",
                            JSONArray().put(
                                JSONObject().put(
                                    "parts",
                                    JSONArray().put(JSONObject().put("text", "Answer clearly and concisely in simple Hinglish/English for an Indian shop owner/accountant:\n$q"))
                                )
                            )
                        )
                        conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                        if (conn.responseCode in 200..299) {
                            val resp = JSONObject(conn.inputStream.bufferedReader().readText())
                            val parts = resp.getJSONArray("candidates").getJSONObject(0)
                                .getJSONObject("content").getJSONArray("parts")
                            val sb = StringBuilder()
                            for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text", ""))
                            answer = sb.toString().trim()
                            break
                        } else {
                            lastErr = "HTTP ${conn.responseCode}"
                            if (conn.responseCode != 404 && conn.responseCode != 503) break
                        }
                    }
                    Handler(Looper.getMainLooper()).post {
                        if (answer.isNotEmpty()) {
                            sfx.playConnected()
                            tvReply.setTextColor(Color.WHITE)
                            tvReply.text = answer
                        } else {
                            sfx.playError()
                            tvReply.setTextColor(Color.parseColor("#FCA5A5"))
                            tvReply.text = "AI Error: $lastErr (Check API key / internet)"
                        }
                    }
                } catch (e: Exception) {
                    Handler(Looper.getMainLooper()).post {
                        sfx.playError()
                        tvReply.setTextColor(Color.parseColor("#FCA5A5"))
                        tvReply.text = "Network error: ${e.message}"
                    }
                }
            }.start()
        }

        box.addView(tvHint)
        box.addView(etPrompt)
        box.addView(btnAsk)
        box.addView(tvReply)
        scroll.addView(box)

        AlertDialog.Builder(context)
            .setTitle("SJ AI Smart Assistant")
            .setView(scroll)
            .setPositiveButton("Close") { _, _ -> sfx.playWebZip() }
            .show()
    }

    // -------------------------------------------------------------------------
    // 3. OFFLINE GST & BILL DISCOUNT CALCULATOR
    // -------------------------------------------------------------------------
    fun showGstCalculator(context: Context, sfx: SpideySoundEngine) {
        sfx.playWebShoot()
        val scroll = ScrollView(context)
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 24, 36, 20)
            setBackgroundColor(Color.parseColor("#0B1120"))
        }
        val etAmt = EditText(context).apply {
            hint = "Base Amount (Rs.)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#94A3B8"))
        }
        val etDisc = EditText(context).apply {
            hint = "Discount % (Optional, e.g. 5)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#94A3B8"))
        }
        val etGst = EditText(context).apply {
            hint = "GST % (e.g. 5, 12, 18)"
            setText("5")
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#94A3B8"))
        }
        val tvResult = TextView(context).apply {
            text = "Amount dalkar +GST ya -GST dabayein"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 14f
            setPadding(10, 20, 10, 12)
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
                tvResult.text =
                    "Base Amount : Rs. ${df.format(base)}\n" +
                    "Discount ($discPct%) : - Rs. ${df.format(discAmt)}\n" +
                    "Taxable Amt : Rs. ${df.format(afterDisc)}\n" +
                    "GST (+$gstPct%) : + Rs. ${df.format(gstAmt)} (CGST ${gstPct/2}% + SGST ${gstPct/2}%)\n" +
                    "NET BILL TOTAL : Rs. ${df.format(afterDisc + gstAmt)}"
            } else {
                val taxable = afterDisc / (1.0 + gstPct / 100.0)
                tvResult.text =
                    "Inclusive Total : Rs. ${df.format(afterDisc)}\n" +
                    "Base (Excl. GST) : Rs. ${df.format(taxable)}\n" +
                    "Included GST ($gstPct%) : Rs. ${df.format(afterDisc - taxable)}"
            }
        }

        val rowBtns = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val btnAdd = pillBtn(context, "+ Add GST", true, "#FFFFFF") { calc(true) }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 8; topMargin = 12 }
        }
        val btnRem = pillBtn(context, "- Remove GST", false, "#38BDF8") { calc(false) }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = 8; topMargin = 12 }
        }
        rowBtns.addView(btnAdd); rowBtns.addView(btnRem)

        box.addView(etAmt); box.addView(etDisc); box.addView(etGst); box.addView(rowBtns); box.addView(tvResult)
        scroll.addView(box)

        AlertDialog.Builder(context)
            .setTitle("GST & Bill Calculator (Offline)")
            .setView(scroll)
            .setPositiveButton("Close") { _, _ -> sfx.playWebZip() }
            .show()
    }


    // -------------------------------------------------------------------------
    // 3B. OFFLINE PROFIT, MARKUP & MARGIN CALCULATOR (Shop Rate Tool)
    // -------------------------------------------------------------------------
    fun showMarginCalculator(context: Context, sfx: SpideySoundEngine) {
        sfx.playWebShoot()
        val scroll = ScrollView(context)
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 24, 36, 20)
            setBackgroundColor(Color.parseColor("#0B1120"))
        }
        val etCost = EditText(context).apply {
            hint = "Purchase / Cost Price (Rs.)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#94A3B8"))
        }
        val etSell = EditText(context).apply {
            hint = "Selling Price (Rs.) — OR leave blank"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#94A3B8"))
        }
        val etMarkup = EditText(context).apply {
            hint = "Target Profit % (e.g. 25)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#94A3B8"))
        }
        val tvOut = TextView(context).apply {
            text = "Cost + Selling Price dalein (ya Cost + Profit % dalein)"
            setTextColor(Color.parseColor("#4ADE80"))
            textSize = 13.5f
            setPadding(8, 18, 8, 10)
        }
        val df = DecimalFormat("#,##,##0.00")

        val btnCalc = pillBtn(context, "Calculate Profit & Rate", true, "#FFFFFF") {
            sfx.playWebShoot()
            val cp = etCost.text.toString().toDoubleOrNull() ?: 0.0
            val spIn = etSell.text.toString().toDoubleOrNull()
            val mkIn = etMarkup.text.toString().toDoubleOrNull()
            if (cp <= 0.0) {
                tvOut.text = "Valid Cost Price dalein."
                return@pillBtn
            }
            if (spIn != null && spIn > 0.0) {
                val profit = spIn - cp
                val markupPct = (profit / cp) * 100.0
                val marginPct = (profit / spIn) * 100.0
                tvOut.text =
                    "Cost Price : Rs. ${df.format(cp)}\n" +
                    "Selling Price : Rs. ${df.format(spIn)}\n" +
                    "Net Profit : Rs. ${df.format(profit)}\n" +
                    "Markup on Cost : ${df.format(markupPct)}%\n" +
                    "Profit Margin : ${df.format(marginPct)}%"
            } else if (mkIn != null) {
                val profit = cp * (mkIn / 100.0)
                val sp = cp + profit
                tvOut.text =
                    "Cost Price : Rs. ${df.format(cp)}\n" +
                    "Target Profit ($mkIn%) : + Rs. ${df.format(profit)}\n" +
                    "RECOMMENDED RATE : Rs. ${df.format(sp)}"
            } else {
                tvOut.text = "Selling Price ya Profit % dono me se ek dalein."
            }
        }

        box.addView(etCost); box.addView(etSell); box.addView(etMarkup); box.addView(btnCalc); box.addView(tvOut)
        scroll.addView(box)

        AlertDialog.Builder(context)
            .setTitle("Profit & Margin Calculator (Offline)")
            .setView(scroll)
            .setPositiveButton("Close") { _, _ -> sfx.playWebZip() }
            .show()
    }

    // -------------------------------------------------------------------------
    // 3C. BACKUP & RESTORE ALL APP DATA (Servers + Collection History + Notes)
    // -------------------------------------------------------------------------
    fun showBackupRestoreDialog(context: Context, sfx: SpideySoundEngine, onRestored: () -> Unit) {
        sfx.playSpiderSense()
        val scroll = ScrollView(context)
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(34, 22, 34, 20)
            setBackgroundColor(Color.parseColor("#0B1120"))
        }
        val tvInfo = TextView(context).apply {
            text = "Apne Saved Servers, Collection History aur Offline Notes ka 1-tap backup copy/share karein, ya purana backup paste karke restore karein."
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 12f
            setPadding(0, 0, 0, 12)
        }
        val etJson = EditText(context).apply {
            hint = "Restore karne ke liye Backup JSON yahan paste karein..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            textSize = 11.5f
            maxLines = 6
        }

        val btnExport = pillBtn(context, "Export & Share Full Backup", true, "#FFFFFF") {
            sfx.playConnected()
            val pSrv = context.getSharedPreferences("sj_server_store_v4", Context.MODE_PRIVATE)
            val pCol = context.getSharedPreferences("sj_collection_v4", Context.MODE_PRIVATE)
            val pNot = context.getSharedPreferences("sj_offline_notes", Context.MODE_PRIVATE)
            val bkp = JSONObject()
            bkp.put("servers_json", pSrv.getString("servers_json", "[]"))
            bkp.put("default_server_id", pSrv.getString("default_server_id", ""))
            bkp.put("collection_history", pCol.getString("history_json", "[]"))
            bkp.put("notes_arr", pNot.getString("notes_arr", "[]"))
            val text = bkp.toString()
            etJson.setText(text)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "SJ Server v4 Backup")
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(intent, "Save / Share Backup"))
        }

        val btnRestore = pillBtn(context, "Restore From Pasted Backup", false, "#4ADE80") {
            val raw = etJson.text.toString().trim()
            if (raw.isEmpty()) {
                Toast.makeText(context, "Pehle backup JSON paste karein", Toast.LENGTH_SHORT).show()
                return@pillBtn
            }
            AlertDialog.Builder(context)
                .setTitle("Confirm Restore?")
                .setMessage("Purane servers, Collection history aur notes restore karein?")
                .setPositiveButton("Restore") { _, _ ->
                    try {
                        val obj = JSONObject(raw)
                        val pSrv = context.getSharedPreferences("sj_server_store_v4", Context.MODE_PRIVATE)
                        val pCol = context.getSharedPreferences("sj_collection_v4", Context.MODE_PRIVATE)
                        val pNot = context.getSharedPreferences("sj_offline_notes", Context.MODE_PRIVATE)
                        if (obj.has("servers_json")) pSrv.edit().putString("servers_json", obj.getString("servers_json")).apply()
                        if (obj.has("default_server_id")) pSrv.edit().putString("default_server_id", obj.getString("default_server_id")).apply()
                        if (obj.has("collection_history")) pCol.edit().putString("history_json", obj.getString("collection_history")).apply()
                        if (obj.has("notes_arr")) pNot.edit().putString("notes_arr", obj.getString("notes_arr")).apply()
                        sfx.playConnected()
                        onRestored()
                        Toast.makeText(context, "Backup Restored Successfully!", Toast.LENGTH_LONG).show()
                    } catch (e: Exception) {
                        sfx.playError()
                        Toast.makeText(context, "Invalid Backup JSON!", Toast.LENGTH_LONG).show()
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        box.addView(tvInfo); box.addView(btnExport); box.addView(etJson); box.addView(btnRestore)
        scroll.addView(box)

        AlertDialog.Builder(context)
            .setTitle("Backup & Restore Data")
            .setView(scroll)
            .setPositiveButton("Close") { _, _ -> sfx.playWebZip() }
            .show()
    }

    // -------------------------------------------------------------------------
    // 4. OFFLINE QUICK NOTES & CHECKLIST
    // -------------------------------------------------------------------------
    fun showOfflineNotes(context: Context, sfx: SpideySoundEngine) {
        sfx.playWebShoot()
        val prefs = context.getSharedPreferences("sj_offline_notes", Context.MODE_PRIVATE)
        fun loadNotes(): MutableList<String> {
            val arr = JSONArray(prefs.getString("notes_arr", "[]") ?: "[]")
            return MutableList(arr.length()) { arr.getString(it) }
        }
        fun saveNotes(list: List<String>) {
            val arr = JSONArray(); list.forEach { arr.put(it) }
            prefs.edit().putString("notes_arr", arr.toString()).apply()
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(34, 22, 34, 16)
            setBackgroundColor(Color.parseColor("#0B1120"))
        }
        val etNew = EditText(context).apply {
            hint = "Write note / bill reminder / party task..."
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#94A3B8"))
        }
        val listBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val sc = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 540)
            addView(listBox)
        }

        fun render() {
            listBox.removeAllViews()
            val notes = loadNotes()
            if (notes.isEmpty()) {
                listBox.addView(TextView(context).apply {
                    text = "Abhi koi offline note nahi hai."
                    setTextColor(Color.parseColor("#94A3B8")); setPadding(8, 20, 8, 20)
                })
                return
            }
            notes.forEachIndexed { idx, txt ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(16, 14, 16, 14)
                    setBackgroundResource(R.drawable.bg_server_card)
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 10 }
                }
                val tv = TextView(context).apply {
                    text = txt; setTextColor(Color.WHITE); textSize = 13f
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val del = TextView(context).apply {
                    text = "DEL"; setTextColor(Color.parseColor("#FCA5A5")); textSize = 11.5f; setPadding(14, 4, 6, 4)
                    setOnClickListener {
                        sfx.playWebZip()
                        val cur = loadNotes()
                        if (idx in cur.indices) { cur.removeAt(idx); saveNotes(cur); render() }
                    }
                }
                row.addView(tv); row.addView(del); listBox.addView(row)
            }
        }

        val btnSave = pillBtn(context, "+ Save Offline Note", true, "#FFFFFF") {
            val t = etNew.text.toString().trim()
            if (t.isNotEmpty()) {
                sfx.playConnected()
                val stamp = SimpleDateFormat("dd-MM hh:mm a", Locale.US).format(Date())
                val cur = loadNotes(); cur.add(0, "[$stamp] $t"); saveNotes(cur)
                etNew.setText(""); render()
            }
        }

        root.addView(etNew); root.addView(btnSave); root.addView(sc)
        render()

        AlertDialog.Builder(context)
            .setTitle("Offline Notes & Checklist")
            .setView(root)
            .setPositiveButton("Close") { _, _ -> sfx.playWebZip() }
            .show()
    }

    // -------------------------------------------------------------------------
    // 5. OFFLINE SAVED DOWNLOADS / LEDGER PDFs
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
                    if (!cacheShared.exists()) cacheShared.mkdirs()
                    val shareFile = if (f.parentFile == cacheShared) f else {
                        val dst = File(cacheShared, f.name); f.copyTo(dst, overwrite = true); dst
                    }
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shareFile)
                    val mime = when {
                        f.name.endsWith(".pdf", true) -> "application/pdf"
                        f.name.endsWith(".jpg", true) || f.name.endsWith(".png", true) -> "image/*"
                        else -> "*/*"
                    }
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
    // 6. ABOUT SJ'S SERVER v4.0 PRO & COMPLETE FEATURE LIST
    // -------------------------------------------------------------------------
    fun showAboutDialog(context: Context, sfx: SpideySoundEngine) {
        sfx.playSpiderSense()
        val scroll = ScrollView(context)
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(40, 28, 40, 24)
            setBackgroundColor(Color.parseColor("#0B1120"))
        }

        val logo = ImageView(context).apply {
            setImageResource(R.drawable.ic_sj_brand_logo)
            layoutParams = LinearLayout.LayoutParams(210, 210)
        }
        val title = TextView(context).apply {
            text = "${AppConfig.APP_NAME}  (${AppConfig.APP_VERSION})"
            setTextColor(Color.WHITE); textSize = 20f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 14, 0, 4)
        }
        val credits = TextView(context).apply {
            text = "${AppConfig.CREATED_BY}  •  ${AppConfig.POWERED_BY}"
            setTextColor(Color.parseColor("#38BDF8")); textSize = 13f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, 16)
        }
        val featuresText = TextView(context).apply {
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 12.6f
            setLineSpacing(5f, 1.0f)
            text =
                "ALL PREMIUM FEATURES IN v4.0 PRO:\n\n" +
                "1. Multi-Port Wi-Fi Discovery & All-Ports Scanner (1-65535)\n" +
                "   Same Wi-Fi par sabhi active servers aur kisi bhi PC ke 1 se 65535 tak saare open ports scan karke 1-tap connect karein.\n\n" +
                "2. Remote PC Script Launcher (.bat / .ps1 / .py)\n" +
                "   Same Wi-Fi ya Remote IP se PC par server scripts ki list dekhein aur phone se hi start karein.\n\n" +
                "3. Offline Collection (Daily Sale & Cash Tally)\n" +
                "   Computer Sale, BB Sale (+Add rows), Kharcha/GPay (-Add rows), Fixed Notes Cash Counter, Matched/Kam/Badhe live result, Date-Time History (View/Edit/Delete/Share with confirmation).\n\n" +
                "4. Spider-Man Theme Studio & Custom Colors\n" +
                "   5 Spider-Man Suit Presets + Custom Hex Colors directly Settings se change karein.\n\n" +
                "5. Spider-Man Animations, Web FX & Startup Voice\n" +
                "   Web-Swing & Eyes-Opening Intro Popup, 'SJ App Powered By Juned' voice, har tap par Spider-Web animation & Web-Shoot sound (Offline + Online).\n\n" +
                "6. Smart Session Resume & Double-Tap Exit\n" +
                "   Wi-Fi/Internet cut hokar wapas aane par jahan kaam kar rahe the wahi se resume hoga.\n\n" +
                "7. Built-in Gemini AI Assistant + Offline Toolkit\n" +
                "   GST Calculator, Offline Notes, Saved PDFs Viewer & WhatsApp Share."
        }

        box.addView(logo); box.addView(title); box.addView(credits); box.addView(featuresText)
        scroll.addView(box)

        AlertDialog.Builder(context)
            .setView(scroll)
            .setPositiveButton("Awesome!") { _, _ -> sfx.playWebZip() }
            .show()
    }
}
