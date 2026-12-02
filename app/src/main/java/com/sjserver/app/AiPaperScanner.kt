package com.sjserver.app

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

object AiPaperScanner {

    private var activePreviewImg: ImageView? = null
    private var activeResultTv: TextView? = null
    private var activeCopyShareText: String = ""
    private var activeMode: String = "AUTO"

    fun showScannerPage(
        context: Context,
        storage: ServerStorage,
        sfx: SpideySoundEngine,
        onLaunchCamera: () -> Unit,
        onLaunchGallery: () -> Unit
    ) {
        sfx.playSpiderSense()
        activeCopyShareText = ""
        activeMode = "AUTO"

        val scroll = ScrollView(context).apply {
            setBackgroundResource(R.drawable.bg_glass_card)
        }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 26, 32, 26)
        }

        val tvTitle = TextView(context).apply {
            text = "AI Paper Math & Question Solver"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 18.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        val tvSub = TextView(context).apply {
            text = "Paper par likhe numbers ka Total (Add/Subtract) ya kisi bhi Question ka Answer turant yahi isi page par payein!"
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 12.5f
            setPadding(0, 6, 0, 14)
        }

        // Mode Selector Row: Auto / Only Total / Solve Question
        val tvModeLbl = TextView(context).apply {
            text = "Mode: AUTO (Smart Detect Math / Total / Question)"
            setTextColor(Color.parseColor("#FACC15"))
            textSize = 12.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, 10)
        }
        val modeRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        fun modePill(lbl: String, modeVal: String, desc: String): TextView {
            return TextView(context).apply {
                text = lbl
                setTextColor(Color.WHITE)
                textSize = 12f
                setTypeface(null, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(12, 14, 12, 14)
                setBackgroundResource(R.drawable.bg_btn_outline)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 6 }
                setOnClickListener {
                    sfx.playWebShoot()
                    activeMode = modeVal
                    tvModeLbl.text = "Mode: $desc"
                }
            }
        }
        modeRow.addView(modePill("Auto Smart", "AUTO", "AUTO (Smart Detect Math / Total / Question)"))
        modeRow.addView(modePill("Bill Total", "MATH", "BILL / PAPER TOTAL (Add & Subtract Only)"))
        modeRow.addView(modePill("Q & A", "QA", "QUESTION SOLVER (Explain & Answer)"))

        // Camera & Gallery Buttons
        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 14 }
        }
        val btnCam = TextView(context).apply {
            text = "Click Paper Photo"
            setTextColor(Color.WHITE)
            textSize = 13.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(16, 22, 16, 22)
            setBackgroundResource(R.drawable.bg_btn_primary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 8 }
            setOnClickListener {
                sfx.playWebShoot()
                if (storage.geminiApiKey.trim().isEmpty()) {
                    Toast.makeText(context, "Pehle Settings me apni Gemini API Key dalein!", Toast.LENGTH_LONG).show()
                } else {
                    onLaunchCamera()
                }
            }
        }
        val btnGal = TextView(context).apply {
            text = "Pick From Gallery"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 13.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(16, 22, 16, 22)
            setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = 8 }
            setOnClickListener {
                sfx.playWebShoot()
                if (storage.geminiApiKey.trim().isEmpty()) {
                    Toast.makeText(context, "Pehle Settings me apni Gemini API Key dalein!", Toast.LENGTH_LONG).show()
                } else {
                    onLaunchGallery()
                }
            }
        }
        btnRow.addView(btnCam); btnRow.addView(btnGal)

        // Photo Preview right on the same page!
        val previewImg = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            setBackgroundResource(R.drawable.bg_server_card)
            setPadding(8, 8, 8, 8)
            visibility = android.view.View.GONE
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 460).apply { topMargin = 14 }
        }

        // AI Result Box right on the same page!
        val resultTv = TextView(context).apply {
            text = if (storage.geminiApiKey.trim().isEmpty())
                "Setup Required: Side Menu -> App Settings me apni Gemini API Key save karein, phir paper ka photo click karte hi yahan Total aur Answer aa jayega."
            else
                "Ready! Upar 'Click Paper Photo' dabakar handwritten hisaab, bill ya kisi bhi question ka photo lo — result seedha yahan aayega."
            setTextColor(Color.WHITE)
            textSize = 15f
            setLineSpacing(6f, 1.0f)
            setBackgroundResource(R.drawable.bg_server_card)
            setPadding(22, 22, 22, 22)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 14 }
        }

        activePreviewImg = previewImg
        activeResultTv = resultTv

        // Copy + Share + Close Row
        val actRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 14 }
        }
        val btnCopy = TextView(context).apply {
            text = "Copy Result"
            setTextColor(Color.parseColor("#4ADE80"))
            textSize = 13f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(14, 18, 14, 18)
            setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 8 }
            setOnClickListener {
                if (activeCopyShareText.isNotEmpty()) {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("SJ AI Scan", activeCopyShareText))
                    sfx.playConnected()
                    Toast.makeText(context, "Result Copied!", Toast.LENGTH_SHORT).show()
                }
            }
        }
        val btnShare = TextView(context).apply {
            text = "Share"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 13f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(14, 18, 14, 18)
            setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = 8 }
            setOnClickListener {
                if (activeCopyShareText.isNotEmpty()) {
                    sfx.playWebShoot()
                    val i = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, activeCopyShareText)
                    }
                    context.startActivity(Intent.createChooser(i, "Share AI Result"))
                }
            }
        }
        actRow.addView(btnCopy); actRow.addView(btnShare)

        var dlg: AlertDialog? = null
        val btnClose = TextView(context).apply {
            text = "Close"
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 13.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(16, 18, 16, 18)
            setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 10 }
            setOnClickListener { sfx.playWebZip(); dlg?.dismiss() }
        }

        box.addView(tvTitle); box.addView(tvSub); box.addView(tvModeLbl); box.addView(modeRow)
        box.addView(btnRow); box.addView(previewImg); box.addView(resultTv); box.addView(actRow); box.addView(btnClose)
        scroll.addView(box)

        dlg = AlertDialog.Builder(context)
            .setView(scroll)
            .setOnDismissListener { activePreviewImg = null; activeResultTv = null }
            .create()
        dlg?.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dlg?.show()
    }

    fun processCapturedUri(context: Context, storage: ServerStorage, sfx: SpideySoundEngine, uri: Uri) {
        val imgView = activePreviewImg
        val resTv = activeResultTv
        if (resTv == null) return

        val key = storage.geminiApiKey.trim()
        if (key.isEmpty()) {
            resTv.text = "Error: Settings me Gemini API Key nahi mili."
            return
        }

        try {
            val stream = context.contentResolver.openInputStream(uri)
            val orig = BitmapFactory.decodeStream(stream)
            stream?.close()
            if (orig == null) {
                resTv.text = "Photo read nahi ho payi. Dobara try karein."
                return
            }

            // Resize cleanly to max 1280px for fast, accurate Gemini Vision OCR
            val maxDim = 1280
            val scale = minOf(1.0f, maxDim.toFloat() / maxOf(orig.width, orig.height))
            val bmp = if (scale < 1.0f) {
                Bitmap.createScaledBitmap(orig, (orig.width * scale).toInt().coerceAtLeast(1), (orig.height * scale).toInt().coerceAtLeast(1), true)
            } else orig

            imgView?.setImageBitmap(bmp)
            imgView?.visibility = android.view.View.VISIBLE

            resTv.setTextColor(Color.parseColor("#FACC15"))
            resTv.text = "AI Paper scan kar raha hai (Handwriting, Numbers & Questions)..."

            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 86, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

            val prompt = when (activeMode) {
                "MATH" -> "Carefully read all handwritten or printed numbers, bills, additions (+), subtractions (-), multiplications, or lists on this paper. List every item/number clearly, double-check the exact arithmetic step-by-step, and give the FINAL TOTAL clearly in bold/plain text (Hinglish/English)."
                "QA"   -> "Read the question(s) written or printed on this paper and provide a clear, accurate, easy-to-understand answer (in simple Hinglish/English)."
                else   -> "Analyze this paper image carefully. If it has numbers, a bill, or a list of amounts (addition/subtraction/multiplication), list each number clearly and calculate the exact FINAL TOTAL step-by-step. If it has a question or problem, solve and answer it clearly. Reply cleanly in simple Hinglish/English."
            }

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
                        conn.connectTimeout = 15000
                        conn.readTimeout = 28000

                        val partsArr = JSONArray()
                            .put(JSONObject().put("text", prompt))
                            .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", b64)))
                        val payload = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", partsArr)))

                        conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                        if (conn.responseCode in 200..299) {
                            val resp = JSONObject(conn.inputStream.bufferedReader().readText())
                            val pOut = resp.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
                            val sb = StringBuilder()
                            for (i in 0 until pOut.length()) sb.append(pOut.getJSONObject(i).optString("text", ""))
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
                            activeCopyShareText = answer
                            resTv.setTextColor(Color.WHITE)
                            resTv.text = answer
                        } else {
                            sfx.playError()
                            resTv.setTextColor(Color.parseColor("#FCA5A5"))
                            resTv.text = "AI Scan Error: $lastErr\nCheck Gemini API key ya internet connection."
                        }
                    }
                } catch (e: Exception) {
                    Handler(Looper.getMainLooper()).post {
                        sfx.playError()
                        resTv.setTextColor(Color.parseColor("#FCA5A5"))
                        resTv.text = "Network Error: ${e.message}"
                    }
                }
            }.start()
        } catch (e: Exception) {
            sfx.playError()
            resTv.text = "Image Error: ${e.message}"
        }
    }
}
