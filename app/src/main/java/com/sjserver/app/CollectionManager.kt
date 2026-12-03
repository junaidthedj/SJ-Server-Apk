package com.sjserver.app

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

object CollectionManager {

    private const val PREF_NAME = "sj_collection_v4"
    private val DEFAULT_NOTES = intArrayOf(500, 200, 100, 50, 20, 10)

    private data class NamedRow(var name: String, var amount: Long)
    private data class CashRow(var denom: Int, var count: Long)

    fun showCollectionDialog(
        context: Context,
        sfx: SpideySoundEngine,
        editRecordId: String? = null,
        onDataChanged: (() -> Unit)? = null
    ) {
        sfx.playSpiderSense()
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

        val sales = mutableListOf<NamedRow>()
        val deductions = mutableListOf<NamedRow>()
        val cashRows = mutableListOf<CashRow>()

        var editingId: String? = editRecordId
        var headerDate = SimpleDateFormat("dd-MM-yy", Locale.US).format(Date())
        var lastSpokenResult = "Matched" 

        fun loadDefaults() {
            sales.clear()
            sales.add(NamedRow("Computer Sale", 0L))
            sales.add(NamedRow("BB Sale", 0L))
            sales.add(NamedRow("BB Sale 2", 0L))
            sales.add(NamedRow("Jama", 0L))

            deductions.clear()
            deductions.add(NamedRow("Kharcha", 0L))
            deductions.add(NamedRow("GPay", 0L))

            cashRows.clear()
            for (d in DEFAULT_NOTES) cashRows.add(CashRow(d, 0L))
        }

        fun loadFromJson(obj: JSONObject) {
            sales.clear()
            val sa = obj.optJSONArray("sales") ?: JSONArray()
            for (i in 0 until sa.length()) {
                val o = sa.getJSONObject(i)
                sales.add(NamedRow(o.optString("n", "Sale"), o.optLong("a", 0L)))
            }
            deductions.clear()
            val da = obj.optJSONArray("deductions") ?: JSONArray()
            for (i in 0 until da.length()) {
                val o = da.getJSONObject(i)
                deductions.add(NamedRow(o.optString("n", "Kharcha"), o.optLong("a", 0L)))
            }
            cashRows.clear()
            val ca = obj.optJSONArray("cash") ?: JSONArray()
            for (i in 0 until ca.length()) {
                val o = ca.getJSONObject(i)
                cashRows.add(CashRow(o.optInt("d", 100), o.optLong("c", 0L)))
            }
            headerDate = obj.optString("dateOnly", headerDate)
        }

        if (editingId != null) {
            val hist = loadHistory(prefs)
            var found: JSONObject? = null
            for (i in 0 until hist.length()) {
                val o = hist.getJSONObject(i)
                if (o.optString("id") == editingId) { found = o; break }
            }
            if (found != null) loadFromJson(found) else loadDefaults()
        } else {
            loadDefaults()
        }

        val scroll = ScrollView(context).apply {
            setBackgroundResource(R.drawable.bg_glass_card)
        }
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(30, 26, 30, 26)
        }

        val tvHeader = TextView(context).apply {
            text = "Collection   •   Date: $headerDate" + (if (editingId != null) " (Edit)" else "")
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 19f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(4, 4, 4, 16)
        }

        val salesBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val tvSaleTotal = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 18.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.END
            setPadding(10, 14, 10, 12)
        }

        val deductBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val tvNetTotal = TextView(context).apply {
            setTextColor(Color.parseColor("#FACC15"))
            textSize = 19.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.END
            setPadding(10, 14, 10, 14)
        }

        val cashBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val tvCashTotal = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 19f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.END
            setPadding(10, 14, 10, 12)
        }

        val tvResultBanner = TextView(context).apply {
            textSize = 21f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(18, 22, 18, 22)
            setBackgroundResource(R.drawable.bg_server_card)
        }

        fun recalcTotals() {
            var sTot = 0L; sales.forEach { sTot += it.amount }
            var dTot = 0L; deductions.forEach { dTot += it.amount }
            val netCol = sTot - dTot
            var cTot = 0L; cashRows.forEach { cTot += (it.denom.toLong() * it.count) }

            tvSaleTotal.text = "Total Sale :  ₹ $sTot/-"
            tvNetTotal.text = "Net Collection :  ₹ $netCol/-"
            tvCashTotal.text = "Cash In Hand :  ₹ $cTot/-"

            val diff = cTot - netCol
            when {
                diff == 0L -> {
                    tvResultBanner.text = "Result - Matched ✓  (Tap to Speak)"
                    tvResultBanner.setTextColor(Color.parseColor("#4ADE80"))
                    lastSpokenResult = "Collection matched"
                }
                diff < 0L -> {
                    tvResultBanner.text = "Result - ₹ ${abs(diff)}/- Kam  (Tap to Speak)"
                    tvResultBanner.setTextColor(Color.parseColor("#F87171"))
                    lastSpokenResult = "${abs(diff)} rupaye kam hai"
                }
                else -> {
                    tvResultBanner.text = "Result - ₹ $diff/- Badhe  (Tap to Speak)"
                    tvResultBanner.setTextColor(Color.parseColor("#38BDF8"))
                    lastSpokenResult = "$diff rupaye jyada hai"
                }
            }
        }

        fun buildShareText(): String {
            var sTot = 0L; sales.forEach { sTot += it.amount }
            var dTot = 0L; deductions.forEach { dTot += it.amount }
            val netCol = sTot - dTot
            var cTot = 0L; cashRows.forEach { cTot += it.denom.toLong() * it.count }
            val diff = cTot - netCol
            val resTxt = when {
                diff == 0L -> "Matched"
                diff < 0L -> "${abs(diff)}/- Kam"
                else -> "$diff/- Badhe"
            }

            val sb = StringBuilder()
            sb.append("Collection.   Date-$headerDate\n\n")
            sales.forEach { sb.append("${it.name} - ${it.amount}\n") }
            sb.append("----------------\nTotal - $sTot/-\n")
            deductions.forEach { if (it.amount > 0L || it.name.isNotEmpty()) sb.append("${it.name} - ${it.amount}/-\n") }
            sb.append("----------------\nTotal - $netCol/-\n\nCash In Hand\n")
            cashRows.forEach { sb.append("${it.denom} x ${it.count} = ${it.denom.toLong() * it.count}/-\n") }
            sb.append("----------------\n$cTot/-\n\nResult - $resTxt")
            return sb.toString()
        }

        fun makeActionPill(label: String, textColorHex: String, primary: Boolean, onClick: () -> Unit): TextView {
            return TextView(context).apply {
                text = label
                setTextColor(Color.parseColor(textColorHex))
                textSize = 14.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(16, 22, 16, 22)
                setBackgroundResource(if (primary) R.drawable.bg_btn_primary else R.drawable.bg_btn_outline)
                setOnClickListener { sfx.playWebShoot(); onClick() }
            }
        }

        fun renderNamedList(container: LinearLayout, list: MutableList<NamedRow>, fixedCount: Int) {
            container.removeAllViews()
            list.forEachIndexed { idx, rowItem ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, 8, 0, 8)
                }
                val etName = EditText(context).apply {
                    setText(rowItem.name)
                    hint = "Title"
                    setTextColor(Color.WHITE)
                    setHintTextColor(Color.parseColor("#94A3B8"))
                    textSize = 16.5f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setBackgroundResource(R.drawable.bg_glass_input)
                    setPadding(18, 16, 14, 16)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply { marginEnd = 10 }
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                        override fun afterTextChanged(s: Editable?) { rowItem.name = s?.toString() ?: "" }
                    })
                }
                val etAmt = EditText(context).apply {
                    if (rowItem.amount != 0L) setText(rowItem.amount.toString())
                    hint = "0"
                    inputType = InputType.TYPE_CLASS_NUMBER
                    setTextColor(Color.parseColor("#38BDF8"))
                    setHintTextColor(Color.parseColor("#64748B"))
                    textSize = 17.5f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    gravity = Gravity.END
                    setBackgroundResource(R.drawable.bg_glass_input)
                    setPadding(14, 16, 18, 16)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                        override fun afterTextChanged(s: Editable?) {
                            rowItem.amount = s?.toString()?.trim()?.toLongOrNull() ?: 0L
                            recalcTotals()
                        }
                    })
                }
                row.addView(etName)
                row.addView(etAmt)

                if (idx >= fixedCount) {
                    val tvDel = TextView(context).apply {
                        text = "✕"
                        setTextColor(Color.parseColor("#FCA5A5"))
                        textSize = 17f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setPadding(16, 10, 6, 10)
                        setOnClickListener {
                            sfx.playWebZip()
                            list.removeAt(idx)
                            renderNamedList(container, list, fixedCount)
                            recalcTotals()
                        }
                    }
                    row.addView(tvDel)
                }
                container.addView(row)
            }
        }

        fun renderCashList() {
            cashBox.removeAllViews()
            cashRows.forEach { cr ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, 7, 0, 7)
                }
                val tvDenom = TextView(context).apply {
                    text = "${cr.denom} ×"
                    setTextColor(Color.parseColor("#FACC15"))
                    textSize = 17.5f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.95f)
                    setOnClickListener {
                        sfx.playWebShoot()
                        val etD = EditText(context).apply {
                            inputType = InputType.TYPE_CLASS_NUMBER
                            setText(cr.denom.toString())
                        }
                        AlertDialog.Builder(context)
                            .setTitle("Edit Note Value")
                            .setView(etD)
                            .setPositiveButton("Update") { _, _ ->
                                val nv = etD.text.toString().toIntOrNull()
                                if (nv != null && nv > 0) {
                                    cr.denom = nv; renderCashList(); recalcTotals()
                                }
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                    }
                }
                val tvRowTot = TextView(context).apply {
                    text = "= ${cr.denom.toLong() * cr.count}/-"
                    setTextColor(Color.WHITE)
                    textSize = 17f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    gravity = Gravity.END
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.25f)
                }
                val etCnt = EditText(context).apply {
                    if (cr.count != 0L) setText(cr.count.toString())
                    hint = "0"
                    inputType = InputType.TYPE_CLASS_NUMBER
                    setTextColor(Color.parseColor("#4ADE80"))
                    setHintTextColor(Color.parseColor("#64748B"))
                    textSize = 17.5f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setBackgroundResource(R.drawable.bg_glass_input)
                    setPadding(12, 14, 12, 14)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f)
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                        override fun afterTextChanged(s: Editable?) {
                            cr.count = s?.toString()?.trim()?.toLongOrNull() ?: 0L
                            tvRowTot.text = "= ${cr.denom.toLong() * cr.count}/-"
                            recalcTotals()
                        }
                    })
                }
                row.addView(tvDenom); row.addView(etCnt); row.addView(tvRowTot)
                cashBox.addView(row)
            }
        }

        fun sectionHeader(title: String, btnText: String, onAdd: () -> Unit): LinearLayout {
            return LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 16, 0, 8)
                addView(TextView(context).apply {
                    text = title
                    setTextColor(Color.parseColor("#38BDF8"))
                    textSize = 14.5f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                if (btnText.isNotEmpty()) {
                    addView(TextView(context).apply {
                        text = btnText
                        setTextColor(Color.parseColor("#4ADE80"))
                        textSize = 13.5f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setBackgroundResource(R.drawable.bg_btn_outline)
                        setPadding(22, 12, 22, 12)
                        setOnClickListener { sfx.playWebShoot(); onAdd() }
                    })
                }
            }
        }

        var mainDialog: AlertDialog? = null

        root.addView(tvHeader)
        root.addView(sectionHeader("SALES & JAMA (ADDITION)", "+ Add Row") {
            sales.add(NamedRow("Sale ${sales.size + 1}", 0L))
            renderNamedList(salesBox, sales, 1)
            recalcTotals()
        })
        root.addView(salesBox)
        root.addView(tvSaleTotal)

        root.addView(sectionHeader("KHARCHA / GPAY (MINUS)", "+ Add Minus") {
            deductions.add(NamedRow("Other ${deductions.size + 1}", 0L))
            renderNamedList(deductBox, deductions, 1)
            recalcTotals()
        })
        root.addView(deductBox)
        root.addView(tvNetTotal)

        root.addView(sectionHeader("CASH IN HAND (Tap Note to Edit)", "") {})
        root.addView(cashBox)
        tvResultBanner.setOnClickListener { sfx.speakClear(lastSpokenResult) }
        root.addView(tvCashTotal)
        root.addView(tvResultBanner)
        root.addView(makeActionPill("🔊 Speak Result (Bolkar Batayein)", "#4ADE80", false) {
            sfx.speakClear(lastSpokenResult)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 10 }
        })

        val row1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 18 }
        }
        val btnSave = makeActionPill(if (editingId != null) "Update Entry" else "Save Today", "#FFFFFF", true) {
            AlertDialog.Builder(context)
                .setTitle(if (editingId != null) "Confirm Update?" else "Confirm Save?")
                .setMessage("Is Collection hisaab ko Date & Time ke saath history me save karein?")
                .setPositiveButton("Yes, Save") { _, _ ->
                    saveRecord(prefs, editingId, headerDate, sales, deductions, cashRows)
                    sfx.playConnected()
                    if (sfx.collectionVoiceEnabled) sfx.speakClear(lastSpokenResult)
                    onDataChanged?.invoke()
                    Toast.makeText(context, "Collection Saved & Synced!", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 8 } }

        val btnHist = makeActionPill("History", "#FACC15", false) {
            mainDialog?.dismiss()
            showHistoryDialog(context, sfx)
        }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = 8 } }
        row1.addView(btnSave); row1.addView(btnHist)

        val row2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 10 }
        }
        val btnShare = makeActionPill("Share Slip", "#38BDF8", false) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, buildShareText())
            }
            context.startActivity(Intent.createChooser(intent, "Share Collection Slip"))
        }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 8 } }

        val btnReset = makeActionPill("Reset All", "#FCA5A5", false) {
            AlertDialog.Builder(context)
                .setTitle("Reset Collection?")
                .setMessage("Sabhi numbers 0 par reset karein?")
                .setPositiveButton("Reset") { _, _ ->
                    sfx.playWebZip()
                    editingId = null
                    headerDate = SimpleDateFormat("dd-MM-yy", Locale.US).format(Date())
                    tvHeader.text = "Collection   •   Date: $headerDate"
                    loadDefaults()
                    renderNamedList(salesBox, sales, 1)
                    renderNamedList(deductBox, deductions, 1)
                    renderCashList()
                    recalcTotals()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = 8 } }
        row2.addView(btnShare); row2.addView(btnReset)

        val btnClose = makeActionPill("Close", "#E2E8F0", false) {
            sfx.playWebZip(); mainDialog?.dismiss()
        }.apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 12 } }

        root.addView(row1); root.addView(row2); root.addView(btnClose)
        scroll.addView(root)

        renderNamedList(salesBox, sales, 1)
        renderNamedList(deductBox, deductions, 1)
        renderCashList()
        recalcTotals()

        mainDialog = AlertDialog.Builder(context).setView(scroll).create()
        mainDialog?.window?.setBackgroundDrawableResource(android.R.color.transparent)
        mainDialog?.show()
    }

    private fun loadHistory(prefs: android.content.SharedPreferences): JSONArray {
        return try { JSONArray(prefs.getString("history_json", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
    }

    private fun saveRecord(
        prefs: android.content.SharedPreferences,
        existingId: String?,
        dateOnly: String,
        sales: List<NamedRow>,
        deductions: List<NamedRow>,
        cashRows: List<CashRow>
    ) {
        val id = existingId ?: UUID.randomUUID().toString()
        val fullStamp = SimpleDateFormat("dd-MM-yyyy hh:mm a", Locale.US).format(Date())
        var sTot = 0L; sales.forEach { sTot += it.amount }
        var dTot = 0L; deductions.forEach { dTot += it.amount }
        val netCol = sTot - dTot
        var cTot = 0L; cashRows.forEach { cTot += it.denom.toLong() * it.count }
        val diff = cTot - netCol
        val resTxt = when {
            diff == 0L -> "Matched"
            diff < 0L -> "₹${abs(diff)} Kam"
            else -> "₹$diff Badhe"
        }

        val obj = JSONObject()
        obj.put("id", id); obj.put("dateOnly", dateOnly); obj.put("savedAt", fullStamp)
        obj.put("netCol", netCol); obj.put("cashTot", cTot); obj.put("result", resTxt)

        val sa = JSONArray(); sales.forEach { sa.put(JSONObject().put("n", it.name).put("a", it.amount)) }
        val da = JSONArray(); deductions.forEach { da.put(JSONObject().put("n", it.name).put("a", it.amount)) }
        val ca = JSONArray(); cashRows.forEach { ca.put(JSONObject().put("d", it.denom).put("c", it.count)) }
        obj.put("sales", sa); obj.put("deductions", da); obj.put("cash", ca)

        val hist = loadHistory(prefs)
        val out = JSONArray()
        out.put(obj)
        for (i in 0 until hist.length()) {
            val item = hist.getJSONObject(i)
            if (item.optString("id") != id) out.put(item)
        }
        prefs.edit().putString("history_json", out.toString()).apply()
    }

    fun showHistoryDialog(context: Context, sfx: SpideySoundEngine) {
        sfx.playWebShoot()
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val hist = loadHistory(prefs)
        if (hist.length() == 0) {
            Toast.makeText(context, "Abhi koi saved Collection history nahi hai.", Toast.LENGTH_LONG).show()
            showCollectionDialog(context, sfx)
            return
        }

        val labels = Array(hist.length()) { i ->
            val o = hist.getJSONObject(i)
            "${o.optString("savedAt")}\nNet: ₹${o.optLong("netCol")}  |  Cash: ₹${o.optLong("cashTot")}  |  ${o.optString("result")}"
        }

        AlertDialog.Builder(context)
            .setTitle("Collection History (${hist.length()})")
            .setItems(labels) { _, which ->
                val item = hist.getJSONObject(which)
                val id = item.optString("id")
                val actions = arrayOf("View Full Slip", "Edit Entry", "Share on WhatsApp", "Delete Entry")
                AlertDialog.Builder(context)
                    .setTitle(item.optString("savedAt"))
                    .setItems(actions) { _, act ->
                        when (act) {
                            0 -> {
                                sfx.playWebShoot()
                                AlertDialog.Builder(context)
                                    .setTitle("Collection Slip")
                                    .setMessage(formatRecordText(item))
                                    .setPositiveButton("Close", null)
                                    .show()
                            }
                            1 -> {
                                AlertDialog.Builder(context)
                                    .setTitle("Confirm Edit?")
                                    .setMessage("Is saved entry ko edit karne ke liye open karein?")
                                    .setPositiveButton("Edit") { _, _ -> showCollectionDialog(context, sfx, id) }
                                    .setNegativeButton("Cancel", null)
                                    .show()
                            }
                            2 -> {
                                sfx.playWebShoot()
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, formatRecordText(item))
                                }
                                context.startActivity(Intent.createChooser(intent, "Share Slip"))
                            }
                            3 -> {
                                AlertDialog.Builder(context)
                                    .setTitle("Confirm Delete?")
                                    .setMessage("Ye saved entry permanently delete ho jayegi. Delete karein?")
                                    .setPositiveButton("Delete") { _, _ ->
                                        sfx.playWebZip()
                                        val next = JSONArray()
                                        for (k in 0 until hist.length()) {
                                            if (hist.getJSONObject(k).optString("id") != id) next.put(hist.getJSONObject(k))
                                        }
                                        prefs.edit().putString("history_json", next.toString()).apply()
                                        Toast.makeText(context, "Entry Deleted!", Toast.LENGTH_SHORT).show()
                                        showHistoryDialog(context, sfx)
                                    }
                                    .setNegativeButton("Cancel", null)
                                    .show()
                            }
                        }
                    }
                    .show()
            }
            .setPositiveButton("Analytics & CSV") { _, _ -> showCollectionAnalytics(context, prefs, sfx) }
            .setNeutralButton("New Entry") { _, _ -> showCollectionDialog(context, sfx) }
            .setNegativeButton("Close", null)
            .show()
    }


    private fun showCollectionAnalytics(context: Context, prefs: android.content.SharedPreferences, sfx: SpideySoundEngine) {
        val hist = loadHistory(prefs)
        var totalNet = 0L; var totalCash = 0L; var matchedCnt = 0
        val csv = StringBuilder("Date,SavedAt,NetCollection,CashInHand,Result\n")
        for (i in 0 until hist.length()) {
            val o = hist.getJSONObject(i)
            val nc = o.optLong("netCol"); val ct = o.optLong("cashTot"); val res = o.optString("result")
            totalNet += nc; totalCash += ct
            if (res.equals("Matched", true)) matchedCnt++
            csv.append("\"${o.optString("dateOnly")}\",\"${o.optString("savedAt")}\",$nc,$ct,\"$res\"\n")
        }
        val avg = if (hist.length() > 0) totalNet / hist.length() else 0L
        val msg =
            "Total Saved Days : ${hist.length()}\n" +
            "Matched Days : $matchedCnt / ${hist.length()}\n" +
            "Total Net Collection : ₹ $totalNet/-\n" +
            "Total Cash Counted : ₹ $totalCash/-\n" +
            "Average Daily Collection : ₹ $avg/-"
        sfx.speakClear("Total ${hist.length()} din ka average collection $avg rupaye hai")
        AlertDialog.Builder(context)
            .setTitle("Collection Analytics Summary")
            .setMessage(msg)
            .setPositiveButton("Share CSV (Excel)") { _, _ ->
                val i = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "SJ_Collection_History.csv")
                    putExtra(Intent.EXTRA_TEXT, csv.toString())
                }
                context.startActivity(Intent.createChooser(i, "Export Collection CSV"))
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun formatRecordText(o: JSONObject): String {
        val sb = StringBuilder()
        sb.append("Collection.   Date-${o.optString("dateOnly")}\n")
        sb.append("Saved: ${o.optString("savedAt")}\n\n")
        val sa = o.optJSONArray("sales") ?: JSONArray()
        var sTot = 0L
        for (i in 0 until sa.length()) {
            val r = sa.getJSONObject(i)
            sTot += r.optLong("a")
            sb.append("${r.optString("n")} - ${r.optLong("a")}\n")
        }
        sb.append("----------------\nTotal - $sTot/-\n")
        val da = o.optJSONArray("deductions") ?: JSONArray()
        for (i in 0 until da.length()) {
            val r = da.getJSONObject(i)
            sb.append("${r.optString("n")} - ${r.optLong("a")}/-\n")
        }
        sb.append("----------------\nNet Total - ${o.optLong("netCol")}/-\n\nCash In Hand\n")
        val ca = o.optJSONArray("cash") ?: JSONArray()
        for (i in 0 until ca.length()) {
            val r = ca.getJSONObject(i)
            val d = r.optInt("d"); val c = r.optLong("c")
            sb.append("$d x $c = ${d.toLong() * c}/-\n")
        }
        sb.append("----------------\n${o.optLong("cashTot")}/-\n\nResult - ${o.optString("result")}")
        return sb.toString()
    }
}
