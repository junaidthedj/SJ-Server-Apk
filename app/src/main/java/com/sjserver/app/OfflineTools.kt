package com.sjserver.app

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Environment
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.FileProvider
import org.json.JSONArray
import java.io.File
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object OfflineTools {

    fun showGstCalculator(context: Context, sfx: SpideySoundEngine, theme: ThemeManager) {
        sfx.playWebShoot()
        val d = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val scroll = ScrollView(context).apply { setBackgroundColor(theme.bgColor()) }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(16))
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
            setTextColor(theme.accentColor())
            textSize = 14f
            setPadding(dp(4), dp(14), dp(4), dp(8))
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
                    "Base Amount : Rs. ${df.format(base)}\n" +
                    "Discount ($discPct%) : - Rs. ${df.format(discAmt)}\n" +
                    "Taxable Amt : Rs. ${df.format(afterDisc)}\n" +
                    "GST (+$gstPct%) : + Rs. ${df.format(gstAmt)}  (CGST ${gstPct/2}% + SGST ${gstPct/2}%)\n" +
                    "NET BILL TOTAL : Rs. ${df.format(total)}"
            } else {
                val taxable = afterDisc / (1.0 + gstPct / 100.0)
                val gstAmt = afterDisc - taxable
                tvResult.text =
                    "Inclusive Total : Rs. ${df.format(afterDisc)}\n" +
                    "Base (Excl. GST) : Rs. ${df.format(taxable)}\n" +
                    "Included GST ($gstPct%) : Rs. ${df.format(gstAmt)}"
            }
        }

        val rowBtns = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val btnAdd = AppCompatButton(context).apply {
            text = "+ Add GST"
            setTextColor(Color.WHITE)
            isAllCaps = false
            minHeight = dp(42)
            background = theme.makePrimaryButtonDrawable(12f, d)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) }
            setOnClickListener { calc(true) }
        }
        val btnRem = AppCompatButton(context).apply {
            text = "- Remove GST"
            setTextColor(theme.accentColor())
            isAllCaps = false
            minHeight = dp(42)
            setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(5) }
            setOnClickListener { calc(false) }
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

    fun showOfflineNotes(context: Context, sfx: SpideySoundEngine, theme: ThemeManager) {
        sfx.playWebShoot()
        val d = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val prefs = context.getSharedPreferences("sj_offline_notes", Context.MODE_PRIVATE)
        fun loadNotes(): MutableList<String> {
            val arr = JSONArray(prefs.getString("notes_arr", "[]") ?: "[]")
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) list.add(arr.getString(i))
            return list
        }
        fun saveNotes(list: List<String>) {
            val arr = JSONArray(); list.forEach { arr.put(it) }
            prefs.edit().putString("notes_arr", arr.toString()).apply()
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(theme.bgColor())
        }
        val etNew = EditText(context).apply {
            hint = "Write note / bill reminder / party task..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
        }
        val btnSave = AppCompatButton(context).apply {
            text = "+ Save Offline Note"
            setTextColor(Color.WHITE)
            isAllCaps = false
            minHeight = dp(42)
            background = theme.makePrimaryButtonDrawable(12f, d)
        }
        val listBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val sc = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(260))
            addView(listBox)
        }

        fun render() {
            listBox.removeAllViews()
            val notes = loadNotes()
            if (notes.isEmpty()) {
                listBox.addView(TextView(context).apply {
                    text = "Abhi koi offline note nahi hai."
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(dp(6), dp(16), dp(6), dp(16))
                })
                return
            }
            notes.forEachIndexed { idx, txt ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    setBackgroundResource(R.drawable.bg_server_card)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(6) }
                }
                row.addView(TextView(context).apply {
                    text = txt
                    setTextColor(Color.WHITE)
                    textSize = 13f
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                row.addView(TextView(context).apply {
                    text = "DEL"
                    setTextColor(Color.parseColor("#FCA5A5"))
                    textSize = 11.5f
                    setPadding(dp(10), dp(4), dp(4), dp(4))
                    setOnClickListener {
                        sfx.playWebZip()
                        val cur = loadNotes()
                        if (idx in cur.indices) { cur.removeAt(idx); saveNotes(cur); render() }
                    }
                })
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

        root.addView(etNew); root.addView(btnSave); root.addView(sc)
        render()

        AlertDialog.Builder(context)
            .setTitle("Offline Notes & Checklist")
            .setView(root)
            .setPositiveButton("Close") { _, _ -> sfx.playWebZip() }
            .show()
    }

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

    fun showAboutDialog(context: Context, sfx: SpideySoundEngine, theme: ThemeManager) {
        sfx.playSpiderSense()
        val d = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val scroll = ScrollView(context).apply { setBackgroundColor(theme.bgColor()) }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }

        box.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_sj_brand_logo)
            layoutParams = LinearLayout.LayoutParams(dp(96), dp(96))
        })
        box.addView(TextView(context).apply {
            text = "${AppConfig.APP_NAME}  (${AppConfig.APP_VERSION})"
            setTextColor(Color.WHITE)
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(10), 0, dp(2))
        })
        box.addView(TextView(context).apply {
            text = "${AppConfig.CREATED_BY}  •  ${AppConfig.POWERED_BY}"
            setTextColor(theme.accentColor())
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(14))
        })
        box.addView(TextView(context).apply {
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 12.8f
            setLineSpacing(5f, 1.0f)
            text =
                "ALL APP FEATURES:\n\n" +
                "1. Multi-Port Wi-Fi & Full Port Scanner (1–65535)\n" +
                "   Same Wi-Fi par sabhi active servers aur kisi bhi PC ke saare open ports (1 se 65535) scan karke 1-tap connect ya add karein.\n\n" +
                "2. Remote PC Script Launcher (.bat / .ps1 / .py)\n" +
                "   PC par server band ho toh mobile app se hi (same Wi-Fi ya remote IP se) sabhi scripts ki list dekhein aur click karke start karein.\n\n" +
                "3. Offline Collection (Daily Sales & Cash Tally)\n" +
                "   Computer Sale, BB Sale (+ custom rows), Kharcha/GPay minus, fixed 500/200/100/50/20/10 notes tally, Matched/Kam/Badhe color result, Reset, Date-Time History (View/Edit/Delete) aur WhatsApp share.\n\n" +
                "4. Spider-Man Theme Customizer, Animations & Voice\n" +
                "   5 Spider-Man theme presets + custom hex colors, offline animated spider-web, button click web pulse & SFX, aur launch voice greeting ('SJ App Powered By Junaid').\n\n" +
                "5. Smart Resume on Reconnect & Native Tools\n" +
                "   Wi-Fi cut hokar wapas aane par exact wahi page resume hota hai. Saath me GST Calculator, Offline Notes, Offline PDFs, Native Camera aur Double-Tap Back Exit."
        })
        scroll.addView(box)

        AlertDialog.Builder(context)
            .setView(scroll)
            .setPositiveButton("Awesome!") { _, _ -> sfx.playWebZip() }
            .show()
    }
}
