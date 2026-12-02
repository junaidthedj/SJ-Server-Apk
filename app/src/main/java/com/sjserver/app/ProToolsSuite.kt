package com.sjserver.app

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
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
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

object ProToolsSuite {

    private fun glassDialog(context: Context, title: String): Triple<ScrollView, LinearLayout, TextView> {
        val scroll = ScrollView(context).apply { setBackgroundResource(R.drawable.bg_glass_card) }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(34, 26, 34, 24)
        }
        val tvTitle = TextView(context).apply {
            text = title
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 18.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, 14)
        }
        box.addView(tvTitle)
        scroll.addView(box)
        return Triple(scroll, box, tvTitle)
    }

    private fun showGlassAlert(context: Context, scroll: ScrollView, box: LinearLayout, sfx: SpideySoundEngine) {
        var dlg: AlertDialog? = null
        box.addView(glassBtn(context, "Close", false, "#E2E8F0") { sfx.playWebZip(); dlg?.dismiss() })
        dlg = AlertDialog.Builder(context).setView(scroll).create()
        dlg?.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dlg?.show()
    }

    private fun glassInput(context: Context, hintTxt: String, numType: Int = InputType.TYPE_CLASS_TEXT, prefill: String = ""): EditText {
        return EditText(context).apply {
            hint = hintTxt
            if (prefill.isNotEmpty()) setText(prefill)
            inputType = numType
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            textSize = 15.5f
            setBackgroundResource(R.drawable.bg_glass_input)
            setPadding(20, 18, 20, 18)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 10 }
        }
    }

    private fun glassBtn(context: Context, label: String, primary: Boolean, colorHex: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.parseColor(colorHex))
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(20, 22, 20, 22)
            setBackgroundResource(if (primary) R.drawable.bg_btn_primary else R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 12 }
            setOnClickListener { onClick() }
        }
    }

    private fun glassResultBox(context: Context, initTxt: String): TextView {
        return TextView(context).apply {
            text = initTxt
            setTextColor(Color.WHITE)
            textSize = 15f
            setLineSpacing(6f, 1.0f)
            setBackgroundResource(R.drawable.bg_server_card)
            setPadding(20, 20, 20, 20)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 14 }
        }
    }

    // -------------------------------------------------------------------------
    // 1. CHEQUE NUMBER TO WORDS CONVERTER (Indian Lakhs / Crores Format!)
    // -------------------------------------------------------------------------
    fun showNumberToWords(context: Context, sfx: SpideySoundEngine) {
        sfx.playWebShoot()
        val (scroll, box, _) = glassDialog(context, "Cheque Amount to Words")
        val etNum = glassInput(context, "Enter Amount (e.g. 61660)", InputType.TYPE_CLASS_NUMBER)
        val tvOut = glassResultBox(context, "Amount dalkar Convert dabao — Cheque likhne ke liye exact English words milenge.")
        var lastWords = ""

        box.addView(etNum)
        box.addView(glassBtn(context, "Convert to Cheque Words", true, "#FFFFFF") {
            sfx.playConnected()
            val v = etNum.text.toString().trim().toLongOrNull() ?: 0L
            lastWords = "${indianWords(v)} Rupees Only"
            tvOut.setTextColor(Color.parseColor("#4ADE80"))
            tvOut.text = "₹ $v/-\n\n$lastWords"
        })
        box.addView(tvOut)
        box.addView(glassBtn(context, "Copy Words", false, "#38BDF8") {
            if (lastWords.isNotEmpty()) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Cheque Words", lastWords))
                Toast.makeText(context, "Copied!", Toast.LENGTH_SHORT).show()
            }
        })
        showGlassAlert(context, scroll, box, sfx)
    }

    private fun indianWords(n: Long): String {
        if (n == 0L) return "Zero"
        val ones = arrayOf("", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
            "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen")
        val tens = arrayOf("", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety")
        fun two(x: Int): String = if (x < 20) ones[x] else (tens[x / 10] + if (x % 10 > 0) " ${ones[x % 10]}" else "")
        fun three(x: Int): String = (if (x >= 100) "${ones[x / 100]} Hundred " else "") + two(x % 100)

        var rem = abs(n)
        val sb = StringBuilder()
        val crore = (rem / 10000000L).toInt(); rem %= 10000000L
        val lakh = (rem / 100000L).toInt(); rem %= 100000L
        val thousand = (rem / 1000L).toInt(); rem %= 1000L
        val rest = rem.toInt()
        if (crore > 0) sb.append("${three(crore)} Crore ")
        if (lakh > 0) sb.append("${two(lakh)} Lakh ")
        if (thousand > 0) sb.append("${two(thousand)} Thousand ")
        if (rest > 0) sb.append(three(rest))
        return sb.toString().trim().replace(Regex("\\s+"), " ")
    }

    // -------------------------------------------------------------------------
    // 2. EMI & DESI BYAJ (INTEREST) CALCULATOR
    // -------------------------------------------------------------------------
    fun showEmiAndByajCalculator(context: Context, sfx: SpideySoundEngine) {
        sfx.playWebShoot()
        val (scroll, box, _) = glassDialog(context, "EMI & Desi Byaj Calculator")
        val etP = glassInput(context, "Principal Amount (Rs.)", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        val etR = glassInput(context, "Rate % (Annual for EMI / Monthly ₹ for Byaj)", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, "12")
        val etM = glassInput(context, "Tenure (Months, e.g. 12)", InputType.TYPE_CLASS_NUMBER, "12")
        val tvOut = glassResultBox(context, "Bank EMI ya Desi Monthly Byaj (e.g. 2% per month) calculate karein.")
        val df = DecimalFormat("#,##,##0.00")

        box.addView(etP); box.addView(etR); box.addView(etM)
        box.addView(glassBtn(context, "Calculate Bank EMI (Annual %)", true, "#FFFFFF") {
            sfx.playWebShoot()
            val p = etP.text.toString().toDoubleOrNull() ?: 0.0
            val annual = etR.text.toString().toDoubleOrNull() ?: 0.0
            val m = (etM.text.toString().toIntOrNull() ?: 1).coerceAtLeast(1)
            val r = annual / 12.0 / 100.0
            val emi = if (r == 0.0) p / m else p * r * (1 + r).pow(m) / ((1 + r).pow(m) - 1)
            val tot = emi * m
            tvOut.text = "Monthly EMI : ₹ ${df.format(emi)}\nTotal Interest : ₹ ${df.format(tot - p)}\nTotal Payable : ₹ ${df.format(tot)}"
        })
        box.addView(glassBtn(context, "Calculate Desi Byaj (Monthly %)", false, "#FACC15") {
            sfx.playWebShoot()
            val p = etP.text.toString().toDoubleOrNull() ?: 0.0
            val monthlyPct = etR.text.toString().toDoubleOrNull() ?: 0.0
            val m = (etM.text.toString().toIntOrNull() ?: 1).coerceAtLeast(1)
            val perMonth = p * (monthlyPct / 100.0)
            val totInt = perMonth * m
            tvOut.text = "1 Month Byaj ($monthlyPct%) : ₹ ${df.format(perMonth)}\nTotal Byaj ($m Months) : ₹ ${df.format(totInt)}\nGrand Total : ₹ ${df.format(p + totInt)}"
        })
        box.addView(tvOut)
        showGlassAlert(context, scroll, box, sfx)
    }

    // -------------------------------------------------------------------------
    // 3. BILL DUE DAYS & DATE DIFFERENCE CALCULATOR
    // -------------------------------------------------------------------------
    fun showDaysCalculator(context: Context, sfx: SpideySoundEngine) {
        sfx.playWebShoot()
        val (scroll, box, _) = glassDialog(context, "Bill Due Days Calculator")
        val today = SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Date())
        val etFrom = glassInput(context, "From / Bill Date (dd-MM-yyyy)", InputType.TYPE_CLASS_TEXT, today)
        val etTo = glassInput(context, "To / Payment Date (dd-MM-yyyy)", InputType.TYPE_CLASS_TEXT, today)
        val tvOut = glassResultBox(context, "Bill Date aur Aaj ki date ke beech exact kitne din hue, turant check karein.")

        box.addView(etFrom); box.addView(etTo)
        box.addView(glassBtn(context, "Calculate Exact Days", true, "#FFFFFF") {
            sfx.playConnected()
            try {
                val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.US)
                val d1 = sdf.parse(etFrom.text.toString().trim())
                val d2 = sdf.parse(etTo.text.toString().trim())
                if (d1 != null && d2 != null) {
                    val diffDays = abs((d2.time - d1.time) / (1000L * 60 * 60 * 24))
                    val months = diffDays / 30
                    val remDays = diffDays % 30
                    tvOut.setTextColor(Color.parseColor("#4ADE80"))
                    tvOut.text = "Total Days : $diffDays Days\nApprox : $months Months, $remDays Days"
                }
            } catch (_: Exception) {
                sfx.playError()
                tvOut.setTextColor(Color.parseColor("#FCA5A5"))
                tvOut.text = "Format galat hai! Aise likhein: 03-12-2026"
            }
        })
        box.addView(tvOut)
        showGlassAlert(context, scroll, box, sfx)
    }

    // -------------------------------------------------------------------------
    // 4. TEXTILE & SHOP UNIT CONVERTER (Meter / Yard / Feet / Inch / Kg)
    // -------------------------------------------------------------------------
    fun showUnitConverter(context: Context, sfx: SpideySoundEngine) {
        sfx.playWebShoot()
        val (scroll, box, _) = glassDialog(context, "Textile & Shop Unit Converter")
        val etVal = glassInput(context, "Enter Value (e.g. 5.5)", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        val tvOut = glassResultBox(context, "Number dalkar niche koi bhi conversion tap karein.")
        val df = DecimalFormat("#,##0.###")

        box.addView(etVal)
        box.addView(glassBtn(context, "Meters  <->  Yards / Feet / Inches", true, "#FFFFFF") {
            val v = etVal.text.toString().toDoubleOrNull() ?: 0.0
            sfx.playWebShoot()
            tvOut.text = "$v Meters =\n• ${df.format(v * 1.09361)} Yards (Gaj)\n• ${df.format(v * 3.28084)} Feet\n• ${df.format(v * 39.3701)} Inches\n• ${df.format(v * 100.0)} cm"
        })
        box.addView(glassBtn(context, "Yards (Gaj)  ->  Meters & Feet", false, "#38BDF8") {
            val v = etVal.text.toString().toDoubleOrNull() ?: 0.0
            sfx.playWebShoot()
            tvOut.text = "$v Yards (Gaj) =\n• ${df.format(v * 0.9144)} Meters\n• ${df.format(v * 3.0)} Feet\n• ${df.format(v * 36.0)} Inches"
        })
        box.addView(glassBtn(context, "Kg  <->  Grams / Pounds", false, "#FACC15") {
            val v = etVal.text.toString().toDoubleOrNull() ?: 0.0
            sfx.playWebShoot()
            tvOut.text = "$v Kg =\n• ${df.format(v * 1000.0)} Grams\n• ${df.format(v * 2.20462)} Pounds (lbs)"
        })
        box.addView(tvOut)
        showGlassAlert(context, scroll, box, sfx)
    }

    // -------------------------------------------------------------------------
    // 5. PERCENTAGE & QUICK DISCOUNT TOOL
    // -------------------------------------------------------------------------
    fun showPercentageTool(context: Context, sfx: SpideySoundEngine) {
        sfx.playWebShoot()
        val (scroll, box, _) = glassDialog(context, "Percentage & Discount Tool")
        val etA = glassInput(context, "Total Amount (e.g. 5000)", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        val etB = glassInput(context, "Percentage % (e.g. 15)", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        val tvOut = glassResultBox(context, "Amount aur % dalkar turant discount aur final price dekhein.")
        val df = DecimalFormat("#,##,##0.00")

        box.addView(etA); box.addView(etB)
        box.addView(glassBtn(context, "Calculate Percentage", true, "#FFFFFF") {
            sfx.playWebShoot()
            val a = etA.text.toString().toDoubleOrNull() ?: 0.0
            val p = etB.text.toString().toDoubleOrNull() ?: 0.0
            val part = a * (p / 100.0)
            tvOut.text = "$p% of ₹${df.format(a)}  =  ₹ ${df.format(part)}\n\nAfter Discount (-$p%) : ₹ ${df.format(a - part)}\nAfter Markup (+$p%) : ₹ ${df.format(a + part)}"
        })
        box.addView(tvOut)
        showGlassAlert(context, scroll, box, sfx)
    }

    // -------------------------------------------------------------------------
    // 6. QUICK WHATSAPP DIRECT CHAT (NO CONTACT SAVE NEEDED!)
    // -------------------------------------------------------------------------
    fun showDirectWhatsApp(context: Context, sfx: SpideySoundEngine) {
        sfx.playWebShoot()
        val (scroll, box, _) = glassDialog(context, "Direct WhatsApp (No Save)")
        val etPhone = glassInput(context, "10-Digit Mobile Number", InputType.TYPE_CLASS_PHONE)
        val etMsg = glassInput(context, "Optional Message (e.g. Namaste, bill bhej raha hu)")

        box.addView(etPhone); box.addView(etMsg)
        box.addView(glassBtn(context, "Open in WhatsApp Now", true, "#FFFFFF") {
            val raw = etPhone.text.toString().replace(Regex("[^0-9]"), "")
            if (raw.length < 10) {
                sfx.playError()
                Toast.makeText(context, "Valid 10-digit mobile number dalein", Toast.LENGTH_SHORT).show()
                return@glassBtn
            }
            val num = if (raw.length == 10) "91$raw" else raw
            val msg = etMsg.text.toString().trim()
            val url = "https://wa.me/$num" + if (msg.isNotEmpty()) "?text=${URLEncoder.encode(msg, "UTF-8")}" else ""
            sfx.playConnected()
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        })
        showGlassAlert(context, scroll, box, sfx)
    }

    // -------------------------------------------------------------------------
    // 7. AI WHATSAPP PAYMENT REMINDER & MESSAGE WRITER
    // -------------------------------------------------------------------------
    fun showAiMessageWriter(context: Context, storage: ServerStorage, sfx: SpideySoundEngine) {
        sfx.playSpiderSense()
        val (scroll, box, _) = glassDialog(context, "AI Payment Reminder Writer")
        val etParty = glassInput(context, "Party / Customer Name")
        val etAmt = glassInput(context, "Pending Amount (Rs.)", InputType.TYPE_CLASS_NUMBER)
        val etTopic = glassInput(context, "Type (e.g. Polite Reminder / Urgent / Diwali Wish)", InputType.TYPE_CLASS_TEXT, "Polite Payment Reminder")
        val tvOut = glassResultBox(context, "Details bharo — AI professional Hinglish WhatsApp message likh kar dega.")
        var lastMsg = ""

        box.addView(etParty); box.addView(etAmt); box.addView(etTopic)
        box.addView(glassBtn(context, "Generate with SJ AI", true, "#FFFFFF") {
            val prompt = "Write a short, polite, ready-to-send Indian business WhatsApp message in clean Hinglish for Party '${etParty.text}', Amount Rs.${etAmt.text}, Purpose: '${etTopic.text}'. Keep it crisp (3-4 lines), no placeholders."
            runGeminiText(context, storage, sfx, prompt, tvOut) { lastMsg = it }
        })
        box.addView(tvOut)
        box.addView(glassBtn(context, "Share on WhatsApp", false, "#4ADE80") {
            if (lastMsg.isNotEmpty()) {
                val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, lastMsg) }
                context.startActivity(Intent.createChooser(i, "Share Message"))
            }
        })
        showGlassAlert(context, scroll, box, sfx)
    }

    // -------------------------------------------------------------------------
    // 8. AI INSTANT TRANSLATOR (HINDI / MARATHI / ENGLISH)
    // -------------------------------------------------------------------------
    fun showAiTranslator(context: Context, storage: ServerStorage, sfx: SpideySoundEngine) {
        sfx.playSpiderSense()
        val (scroll, box, _) = glassDialog(context, "AI Instant Translator")
        val etText = glassInput(context, "Enter text in Hindi, Marathi, Hinglish or English...")
        val tvOut = glassResultBox(context, "Text likh kar niche target language select karein.")

        box.addView(etText)
        box.addView(glassBtn(context, "Translate to Clean English", true, "#FFFFFF") {
            runGeminiText(context, storage, sfx, "Translate this naturally to clear Indian English (return translation only):\n${etText.text}", tvOut) {}
        })
        box.addView(glassBtn(context, "Translate to Hindi (Devanagari)", false, "#38BDF8") {
            runGeminiText(context, storage, sfx, "Translate this naturally to modern spoken Hindi in Devanagari script (return translation only):\n${etText.text}", tvOut) {}
        })
        box.addView(glassBtn(context, "Translate to Marathi", false, "#FACC15") {
            runGeminiText(context, storage, sfx, "Translate this naturally to modern Marathi (return translation only):\n${etText.text}", tvOut) {}
        })
        box.addView(tvOut)
        showGlassAlert(context, scroll, box, sfx)
    }

    private fun runGeminiText(
        context: Context,
        storage: ServerStorage,
        sfx: SpideySoundEngine,
        prompt: String,
        tvOut: TextView,
        onText: (String) -> Unit
    ) {
        val key = storage.geminiApiKey.trim()
        if (key.isEmpty()) {
            sfx.playError()
            Toast.makeText(context, "Pehle Settings me Gemini API Key dalein!", Toast.LENGTH_LONG).show()
            return
        }
        sfx.playWebShoot()
        tvOut.setTextColor(Color.parseColor("#FACC15"))
        tvOut.text = "SJ AI generating..."
        Thread {
            try {
                val models = arrayOf("gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-3.5-flash", "gemini-2.5-flash")
                var answer = ""
                var lastErr = ""
                for (m in models) {
                    val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent?key=$key").openConnection() as HttpURLConnection
                    conn.requestMethod = "POST"
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.doOutput = true
                    conn.connectTimeout = 12000; conn.readTimeout = 20000
                    val payload = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
                    conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                    if (conn.responseCode in 200..299) {
                        val resp = JSONObject(conn.inputStream.bufferedReader().readText())
                        val parts = resp.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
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
                        tvOut.setTextColor(Color.WHITE)
                        tvOut.text = answer
                        onText(answer)
                    } else {
                        sfx.playError()
                        tvOut.setTextColor(Color.parseColor("#FCA5A5"))
                        tvOut.text = "AI Error: $lastErr"
                    }
                }
            } catch (e: Exception) {
                Handler(Looper.getMainLooper()).post {
                    sfx.playError()
                    tvOut.setTextColor(Color.parseColor("#FCA5A5"))
                    tvOut.text = "Network Error: ${e.message}"
                }
            }
        }.start()
    }
}
