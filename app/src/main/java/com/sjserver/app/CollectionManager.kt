package com.sjserver.app

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.AppCompatButton
import org.json.JSONArray
import org.json.JSONObject
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object CollectionManager {

    private data class LineEntry(var label: String, var amount: Long)
    private data class NoteEntry(var denom: Long, var count: Long)

    private data class SavedCollection(
        val id: String,
        var dateTime: String,
        var sales: MutableList<LineEntry>,
        var deductions: MutableList<LineEntry>,
        var notes: MutableList<NoteEntry>,
        var salesTotal: Long,
        var netTotal: Long,
        var cashTotal: Long,
        var resultText: String
    )

    private val defaultDenoms = longArrayOf(500L, 200L, 100L, 50L, 20L, 10L)
    private val df = DecimalFormat("#,##,##0")

    fun showCollectionDialog(
        context: Context,
        sfx: SpideySoundEngine,
        theme: ThemeManager,
        editingRecordId: String? = null
    ) {
        sfx.playWebShoot()
        val prefs = context.getSharedPreferences("sj_collection_v3", Context.MODE_PRIVATE)
        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        var currentEditId: String? = editingRecordId
        val salesRows = mutableListOf<LineEntry>()
        val dedRows = mutableListOf<LineEntry>()
        val noteRows = mutableListOf<NoteEntry>()
        var notesEditable = false

        fun loadDefaults() {
            currentEditId = null
            salesRows.clear()
            salesRows.add(LineEntry("Computer Sale", 0L))
            salesRows.add(LineEntry("BB Sale", 0L))
            salesRows.add(LineEntry("BB Sale 2", 0L))

            dedRows.clear()
            dedRows.add(LineEntry("Kharcha", 0L))
            dedRows.add(LineEntry("GPay", 0L))

            noteRows.clear()
            for (d in defaultDenoms) noteRows.add(NoteEntry(d, 0L))
        }

        fun loadRecordIntoEditor(rec: SavedCollection) {
            currentEditId = rec.id
            salesRows.clear(); rec.sales.forEach { salesRows.add(LineEntry(it.label, it.amount)) }
            dedRows.clear(); rec.deductions.forEach { dedRows.add(LineEntry(it.label, it.amount)) }
            noteRows.clear(); rec.notes.forEach { noteRows.add(NoteEntry(it.denom, it.count)) }
        }

        val allSaved = loadHistory(prefs)
        val existingRec = if (editingRecordId != null) allSaved.firstOrNull { it.id == editingRecordId } else null
        if (existingRec != null) loadRecordIntoEditor(existingRec) else loadDefaults()

        val rootScroll = ScrollView(context).apply {
            setBackgroundColor(theme.bgColor())
        }
        val mainBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(18))
        }

        val dateNow = SimpleDateFormat("dd-MM-yyyy  hh:mm a", Locale.US).format(Date())
        val tvHeader = TextView(context).apply {
            text = if (existingRec != null) "Editing Collection (${existingRec.dateTime})" else "Collection  •  $dateNow"
            setTextColor(theme.accentColor())
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(10))
        }
        mainBox.addView(tvHeader)

        // Containers & Total Views
        val salesContainer = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val tvSalesTotal = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.END
            setPadding(dp(8), dp(8), dp(8), dp(10))
        }

        val dedContainer = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val tvNetTotal = TextView(context).apply {
            setTextColor(Color.parseColor("#FACC15"))
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.END
            setPadding(dp(8), dp(8), dp(8), dp(12))
        }

        val notesContainer = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val tvCashTotal = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.END
            setPadding(dp(8), dp(8), dp(8), dp(10))
        }

        val tvResultBanner = TextView(context).apply {
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6); bottomMargin = dp(12) }
        }

        fun makeBannerBg(bgColor: Int): GradientDrawable {
            return GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#66FFFFFF"))
            }
        }

        var lastSalesTot = 0L
        var lastNetTot = 0L
        var lastCashTot = 0L
        var lastResultStr = "Matched"

        fun recalculate() {
            val sTot = salesRows.sumOf { it.amount }
            val dTot = dedRows.sumOf { it.amount }
            val net = sTot - dTot
            val cTot = noteRows.sumOf { it.denom * it.count }

            lastSalesTot = sTot
            lastNetTot = net
            lastCashTot = cTot

            tvSalesTotal.text = "Total :  Rs. ${df.format(sTot)}/-"
            tvNetTotal.text = "Net Collection :  Rs. ${df.format(net)}/-"
            tvCashTotal.text = "Cash In Hand :  Rs. ${df.format(cTot)}/-"

            val diff = cTot - net
            when {
                diff == 0L -> {
                    lastResultStr = "Matched"
                    tvResultBanner.text = "Result - Matched"
                    tvResultBanner.setTextColor(Color.WHITE)
                    tvResultBanner.background = makeBannerBg(Color.parseColor("#16A34A"))
                }
                diff < 0L -> {
                    val shortage = -diff
                    lastResultStr = "Rs. ${df.format(shortage)}/- Kam"
                    tvResultBanner.text = "Result - Rs. ${df.format(shortage)}/- Kam"
                    tvResultBanner.setTextColor(Color.WHITE)
                    tvResultBanner.background = makeBannerBg(Color.parseColor("#DC2626"))
                }
                else -> {
                    lastResultStr = "Rs. ${df.format(diff)}/- Badhe"
                    tvResultBanner.text = "Result - Rs. ${df.format(diff)}/- Badhe"
                    tvResultBanner.setTextColor(Color.WHITE)
                    tvResultBanner.background = makeBannerBg(Color.parseColor("#D97706"))
                }
            }
        }

        fun makeSectionHeader(title: String, btnText: String, onAdd: () -> Unit): LinearLayout {
            return LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, dp(6))
                addView(TextView(context).apply {
                    text = title
                    setTextColor(theme.accentColor())
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                addView(AppCompatButton(context).apply {
                    text = btnText
                    setTextColor(Color.WHITE)
                    textSize = 11.5f
                    isAllCaps = false
                    minHeight = dp(32)
                    minWidth = 0
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    background = theme.makePrimaryButtonDrawable(10f, density)
                    setOnClickListener { sfx.playWebShoot(); onAdd() }
                })
            }
        }

        fun renderLineRows(container: LinearLayout, rows: MutableList<LineEntry>) {
            container.removeAllViews()
            rows.forEachIndexed { idx, entry ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundResource(R.drawable.bg_server_card)
                    setPadding(dp(8), dp(4), dp(8), dp(4))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(6) }
                }

                val etLabel = EditText(context).apply {
                    setText(entry.label)
                    hint = "Name"
                    setTextColor(Color.WHITE)
                    setHintTextColor(Color.parseColor("#94A3B8"))
                    textSize = 13f
                    background = null
                    setPadding(dp(4), dp(6), dp(4), dp(6))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.25f)
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                        override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                        override fun afterTextChanged(s: Editable?) { entry.label = s?.toString() ?: "" }
                    })
                }

                val etAmt = EditText(context).apply {
                    if (entry.amount != 0L) setText(entry.amount.toString())
                    hint = "0"
                    inputType = InputType.TYPE_CLASS_NUMBER
                    setTextColor(Color.parseColor("#4ADE80"))
                    setHintTextColor(Color.parseColor("#64748B"))
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    gravity = Gravity.END
                    background = null
                    setPadding(dp(6), dp(6), dp(6), dp(6))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                        override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                        override fun afterTextChanged(s: Editable?) {
                            entry.amount = s?.toString()?.trim()?.toLongOrNull() ?: 0L
                            recalculate()
                        }
                    })
                }

                val btnDel = TextView(context).apply {
                    text = "✕"
                    setTextColor(Color.parseColor("#FCA5A5"))
                    textSize = 14f
                    setPadding(dp(8), dp(4), dp(4), dp(4))
                    setOnClickListener {
                        sfx.playWebZip()
                        if (rows.size > 1) {
                            rows.removeAt(idx)
                            renderLineRows(container, rows)
                            recalculate()
                        }
                    }
                }

                row.addView(etLabel)
                row.addView(etAmt)
                row.addView(btnDel)
                container.addView(row)
            }
        }

        fun renderNoteRows() {
            notesContainer.removeAllViews()
            noteRows.forEachIndexed { idx, ne ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundResource(R.drawable.bg_server_card)
                    setPadding(dp(8), dp(4), dp(8), dp(4))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(5) }
                }

                val tvSub = TextView(context).apply {
                    text = "= ${df.format(ne.denom * ne.count)}/-"
                    setTextColor(Color.parseColor("#38BDF8"))
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    gravity = Gravity.END
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f)
                }

                if (notesEditable) {
                    val etDen = EditText(context).apply {
                        setText(ne.denom.toString())
                        inputType = InputType.TYPE_CLASS_NUMBER
                        setTextColor(Color.parseColor("#FACC15"))
                        textSize = 13.5f
                        setTypeface(null, Typeface.BOLD)
                        background = null
                        layoutParams = LinearLayout.LayoutParams(dp(58), LinearLayout.LayoutParams.WRAP_CONTENT)
                        addTextChangedListener(object : TextWatcher {
                            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                            override fun afterTextChanged(s: Editable?) {
                                ne.denom = s?.toString()?.trim()?.toLongOrNull() ?: 0L
                                tvSub.text = "= ${df.format(ne.denom * ne.count)}/-"
                                recalculate()
                            }
                        })
                    }
                    row.addView(etDen)
                } else {
                    row.addView(TextView(context).apply {
                        text = "${ne.denom}"
                        setTextColor(Color.parseColor("#FACC15"))
                        textSize = 14f
                        setTypeface(null, Typeface.BOLD)
                        layoutParams = LinearLayout.LayoutParams(dp(52), LinearLayout.LayoutParams.WRAP_CONTENT)
                    })
                }

                row.addView(TextView(context).apply {
                    text = "×"
                    setTextColor(Color.parseColor("#94A3B8"))
                    textSize = 14f
                    setPadding(dp(4), 0, dp(6), 0)
                })

                val etQty = EditText(context).apply {
                    if (ne.count != 0L) setText(ne.count.toString())
                    hint = "0"
                    inputType = InputType.TYPE_CLASS_NUMBER
                    setTextColor(Color.WHITE)
                    setHintTextColor(Color.parseColor("#64748B"))
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setBackgroundResource(R.drawable.bg_btn_outline)
                    setPadding(dp(6), dp(5), dp(6), dp(5))
                    layoutParams = LinearLayout.LayoutParams(dp(66), LinearLayout.LayoutParams.WRAP_CONTENT)
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                        override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                        override fun afterTextChanged(s: Editable?) {
                            ne.count = s?.toString()?.trim()?.toLongOrNull() ?: 0L
                            tvSub.text = "= ${df.format(ne.denom * ne.count)}/-"
                            recalculate()
                        }
                    })
                }

                row.addView(etQty)
                row.addView(tvSub)

                if (notesEditable) {
                    row.addView(TextView(context).apply {
                        text = "✕"
                        setTextColor(Color.parseColor("#FCA5A5"))
                        setPadding(dp(8), dp(4), dp(2), dp(4))
                        setOnClickListener {
                            sfx.playWebZip()
                            if (noteRows.size > 1) { noteRows.removeAt(idx); renderNoteRows(); recalculate() }
                        }
                    })
                }
                notesContainer.addView(row)
            }
        }

        // Section 1: Sales
        mainBox.addView(makeSectionHeader("SALES / ADDITIONS", "+ Add Row") {
            salesRows.add(LineEntry("Extra Sale ${salesRows.size + 1}", 0L))
            renderLineRows(salesContainer, salesRows)
            recalculate()
        })
        mainBox.addView(salesContainer)
        mainBox.addView(tvSalesTotal)

        // Section 2: Deductions
        mainBox.addView(makeSectionHeader("MINUS (KHARCHA / GPAY)", "+ Add Row") {
            dedRows.add(LineEntry("Other Minus", 0L))
            renderLineRows(dedContainer, dedRows)
            recalculate()
        })
        mainBox.addView(dedContainer)
        mainBox.addView(tvNetTotal)

        // Section 3: Cash In Hand
        val cashHdr = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }
        cashHdr.addView(TextView(context).apply {
            text = "CASH IN HAND (NOTES)"
            setTextColor(theme.accentColor())
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val btnToggleEditNotes = AppCompatButton(context).apply {
            text = "Edit Notes"
            setTextColor(Color.parseColor("#FACC15"))
            textSize = 11f
            isAllCaps = false
            minHeight = dp(30)
            minWidth = 0
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setBackgroundResource(R.drawable.bg_btn_outline)
            setOnClickListener {
                sfx.playWebShoot()
                notesEditable = !notesEditable
                text = if (notesEditable) "Lock Notes" else "Edit Notes"
                renderNoteRows()
            }
        }
        val btnAddNote = AppCompatButton(context).apply {
            text = "+ Note"
            setTextColor(Color.WHITE)
            textSize = 11f
            isAllCaps = false
            minHeight = dp(30)
            minWidth = 0
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = theme.makePrimaryButtonDrawable(10f, density)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(6) }
            setOnClickListener {
                sfx.playWebShoot()
                notesEditable = true
                btnToggleEditNotes.text = "Lock Notes"
                noteRows.add(NoteEntry(5L, 0L))
                renderNoteRows()
                recalculate()
            }
        }
        cashHdr.addView(btnToggleEditNotes)
        cashHdr.addView(btnAddNote)

        mainBox.addView(cashHdr)
        mainBox.addView(notesContainer)
        mainBox.addView(tvCashTotal)
        mainBox.addView(tvResultBanner)

        // Action Buttons Row 1: Save & Share
        fun buildFormattedText(dtLabel: String): String {
            val sb = StringBuilder()
            sb.append("Collection.   Date: $dtLabel\n\n")
            salesRows.forEach { if (it.label.isNotBlank() || it.amount > 0) sb.append("${it.label} - ${df.format(it.amount)}/-\n") }
            sb.append("---------------------\n")
            sb.append("Total - ${df.format(lastSalesTot)}/-\n\n")
            dedRows.forEach { if (it.label.isNotBlank() || it.amount > 0) sb.append("${it.label} - ${df.format(it.amount)}/-\n") }
            sb.append("---------------------\n")
            sb.append("Net Total - ${df.format(lastNetTot)}/-\n\n")
            sb.append("Cash In Hand\n")
            noteRows.forEach { sb.append("${it.denom} x ${it.count} = ${df.format(it.denom * it.count)}/-\n") }
            sb.append("---------------------\n")
            sb.append("Cash Total - ${df.format(lastCashTot)}/-\n\n")
            sb.append("Result - $lastResultStr")
            return sb.toString()
        }

        val actionRow1 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val btnSave = AppCompatButton(context).apply {
            text = if (currentEditId != null) "Update Saved" else "Save Today"
            setTextColor(Color.WHITE)
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            minHeight = dp(42)
            background = theme.makePrimaryButtonDrawable(12f, density)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) }
            setOnClickListener {
                sfx.playConnected()
                val stamp = SimpleDateFormat("dd-MM-yyyy hh:mm a", Locale.US).format(Date())
                val rec = SavedCollection(
                    id = currentEditId ?: UUID.randomUUID().toString(),
                    dateTime = stamp,
                    sales = salesRows.map { LineEntry(it.label, it.amount) }.toMutableList(),
                    deductions = dedRows.map { LineEntry(it.label, it.amount) }.toMutableList(),
                    notes = noteRows.map { NoteEntry(it.denom, it.count) }.toMutableList(),
                    salesTotal = lastSalesTot,
                    netTotal = lastNetTot,
                    cashTotal = lastCashTot,
                    resultText = lastResultStr
                )
                saveToHistory(prefs, rec)
                currentEditId = rec.id
                text = "Update Saved"
                tvHeader.text = "Saved • $stamp"
                Toast.makeText(context, "Collection Saved ($stamp)!", Toast.LENGTH_SHORT).show()
            }
        }
        val btnShare = AppCompatButton(context).apply {
            text = "Share WhatsApp"
            setTextColor(Color.parseColor("#4ADE80"))
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            minHeight = dp(42)
            setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(5) }
            setOnClickListener {
                sfx.playWebShoot()
                val txt = buildFormattedText(SimpleDateFormat("dd-MM-yyyy hh:mm a", Locale.US).format(Date()))
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, txt)
                }
                context.startActivity(Intent.createChooser(intent, "Share Collection"))
            }
        }
        actionRow1.addView(btnSave)
        actionRow1.addView(btnShare)
        mainBox.addView(actionRow1)

        // Action Buttons Row 2: History & Reset
        lateinit var dialog: AlertDialog
        val actionRow2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        val btnHistory = AppCompatButton(context).apply {
            text = "History (${loadHistory(prefs).size})"
            setTextColor(theme.accentColor())
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            minHeight = dp(40)
            setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) }
            setOnClickListener {
                sfx.playSpiderSense()
                dialog.dismiss()
                showHistoryDialog(context, sfx, theme)
            }
        }
        val btnReset = AppCompatButton(context).apply {
            text = "Reset Data"
            setTextColor(Color.parseColor("#FCA5A5"))
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            minHeight = dp(40)
            setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(5) }
            setOnClickListener {
                sfx.playWebZip()
                loadDefaults()
                btnSave.text = "Save Today"
                tvHeader.text = "Collection  •  ${SimpleDateFormat("dd-MM-yyyy hh:mm a", Locale.US).format(Date())}"
                renderLineRows(salesContainer, salesRows)
                renderLineRows(dedContainer, dedRows)
                renderNoteRows()
                recalculate()
                Toast.makeText(context, "Collection Data Reset!", Toast.LENGTH_SHORT).show()
            }
        }
        actionRow2.addView(btnHistory)
        actionRow2.addView(btnReset)
        mainBox.addView(actionRow2)

        renderLineRows(salesContainer, salesRows)
        renderLineRows(dedContainer, dedRows)
        renderNoteRows()
        recalculate()

        rootScroll.addView(mainBox)
        dialog = AlertDialog.Builder(context)
            .setTitle("Collection (Offline Hisaab)")
            .setView(rootScroll)
            .setNegativeButton("Close") { _, _ -> sfx.playWebZip() }
            .create()
        dialog.show()
    }

    fun showHistoryDialog(context: Context, sfx: SpideySoundEngine, theme: ThemeManager) {
        val prefs = context.getSharedPreferences("sj_collection_v3", Context.MODE_PRIVATE)
        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val scroll = ScrollView(context).apply { setBackgroundColor(theme.bgColor()) }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        scroll.addView(box)

        lateinit var histDialog: AlertDialog

        fun renderHistory() {
            box.removeAllViews()
            val list = loadHistory(prefs)
            if (list.isEmpty()) {
                box.addView(TextView(context).apply {
                    text = "Abhi koi Collection history saved nahi hai."
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(dp(8), dp(24), dp(8), dp(24))
                    gravity = Gravity.CENTER
                })
                return
            }
            for (rec in list) {
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundResource(R.drawable.bg_server_card)
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(10) }
                }
                card.addView(TextView(context).apply {
                    text = rec.dateTime
                    setTextColor(theme.accentColor())
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                })
                card.addView(TextView(context).apply {
                    text = "Net: Rs. ${df.format(rec.netTotal)}/-  |  Cash: Rs. ${df.format(rec.cashTotal)}/-"
                    setTextColor(Color.WHITE)
                    textSize = 13.5f
                    setTypeface(null, Typeface.BOLD)
                    setPadding(0, dp(3), 0, dp(2))
                })
                val resColor = when {
                    rec.resultText.contains("Matched") -> "#4ADE80"
                    rec.resultText.contains("Kam") -> "#F87171"
                    else -> "#FACC15"
                }
                card.addView(TextView(context).apply {
                    text = "Result: ${rec.resultText}"
                    setTextColor(Color.parseColor(resColor))
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                })

                val btnRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(8) }
                }

                val bView = AppCompatButton(context).apply {
                    text = "View"
                    setTextColor(Color.WHITE)
                    textSize = 11.5f
                    isAllCaps = false
                    minHeight = dp(34)
                    background = theme.makePrimaryButtonDrawable(10f, density)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) }
                    setOnClickListener {
                        sfx.playWebShoot()
                        showRecordDetailsPopup(context, rec, sfx)
                    }
                }
                val bEdit = AppCompatButton(context).apply {
                    text = "Edit"
                    setTextColor(Color.parseColor("#FACC15"))
                    textSize = 11.5f
                    isAllCaps = false
                    minHeight = dp(34)
                    setBackgroundResource(R.drawable.bg_btn_outline)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) }
                    setOnClickListener {
                        sfx.playWebShoot()
                        histDialog.dismiss()
                        showCollectionDialog(context, sfx, theme, rec.id)
                    }
                }
                val bDel = AppCompatButton(context).apply {
                    text = "Delete"
                    setTextColor(Color.parseColor("#FCA5A5"))
                    textSize = 11.5f
                    isAllCaps = false
                    minHeight = dp(34)
                    setBackgroundResource(R.drawable.bg_btn_outline)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        sfx.playWebZip()
                        deleteFromHistory(prefs, rec.id)
                        renderHistory()
                        Toast.makeText(context, "Deleted record", Toast.LENGTH_SHORT).show()
                    }
                }
                btnRow.addView(bView); btnRow.addView(bEdit); btnRow.addView(bDel)
                card.addView(btnRow)
                box.addView(card)
            }
        }

        renderHistory()
        histDialog = AlertDialog.Builder(context)
            .setTitle("Collection History")
            .setView(scroll)
            .setPositiveButton("New Collection") { _, _ ->
                showCollectionDialog(context, sfx, theme, null)
            }
            .setNegativeButton("Close", null)
            .create()
        histDialog.show()
    }

    private fun showRecordDetailsPopup(context: Context, rec: SavedCollection, sfx: SpideySoundEngine) {
        val sb = StringBuilder()
        sb.append("Date: ${rec.dateTime}\n\n")
        sb.append("--- SALES ---\n")
        rec.sales.forEach { sb.append("${it.label}: Rs. ${df.format(it.amount)}/-\n") }
        sb.append("Sales Total: Rs. ${df.format(rec.salesTotal)}/-\n\n")
        sb.append("--- MINUS ---\n")
        rec.deductions.forEach { sb.append("${it.label}: Rs. ${df.format(it.amount)}/-\n") }
        sb.append("Net Collection: Rs. ${df.format(rec.netTotal)}/-\n\n")
        sb.append("--- CASH IN HAND ---\n")
        rec.notes.forEach { sb.append("${it.denom} x ${it.count} = ${df.format(it.denom * it.count)}/-\n") }
        sb.append("Cash Total: Rs. ${df.format(rec.cashTotal)}/-\n\n")
        sb.append("Result: ${rec.resultText}")

        val txt = sb.toString()
        AlertDialog.Builder(context)
            .setTitle("Collection Details")
            .setMessage(txt)
            .setPositiveButton("Share") { _, _ ->
                sfx.playWebShoot()
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, txt)
                }
                context.startActivity(Intent.createChooser(intent, "Share Collection"))
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun loadHistory(prefs: android.content.SharedPreferences): MutableList<SavedCollection> {
        val list = mutableListOf<SavedCollection>()
        try {
            val arr = JSONArray(prefs.getString("hist_json", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val sales = mutableListOf<LineEntry>()
                val sa = o.optJSONArray("sales") ?: JSONArray()
                for (j in 0 until sa.length()) {
                    val x = sa.getJSONObject(j)
                    sales.add(LineEntry(x.optString("l"), x.optLong("a")))
                }
                val deds = mutableListOf<LineEntry>()
                val da = o.optJSONArray("deds") ?: JSONArray()
                for (j in 0 until da.length()) {
                    val x = da.getJSONObject(j)
                    deds.add(LineEntry(x.optString("l"), x.optLong("a")))
                }
                val notes = mutableListOf<NoteEntry>()
                val na = o.optJSONArray("notes") ?: JSONArray()
                for (j in 0 until na.length()) {
                    val x = na.getJSONObject(j)
                    notes.add(NoteEntry(x.optLong("d"), x.optLong("c")))
                }
                list.add(
                    SavedCollection(
                        id = o.optString("id"),
                        dateTime = o.optString("dt"),
                        sales = sales,
                        deductions = deds,
                        notes = notes,
                        salesTotal = o.optLong("st"),
                        netTotal = o.optLong("nt"),
                        cashTotal = o.optLong("ct"),
                        resultText = o.optString("res")
                    )
                )
            }
        } catch (_: Exception) { }
        return list
    }

    private fun saveToHistory(prefs: android.content.SharedPreferences, rec: SavedCollection) {
        val list = loadHistory(prefs)
        val idx = list.indexOfFirst { it.id == rec.id }
        if (idx >= 0) list[idx] = rec else list.add(0, rec)
        writeHistory(prefs, list)
    }

    private fun deleteFromHistory(prefs: android.content.SharedPreferences, id: String) {
        val list = loadHistory(prefs)
        list.removeAll { it.id == id }
        writeHistory(prefs, list)
    }

    private fun writeHistory(prefs: android.content.SharedPreferences, list: List<SavedCollection>) {
        val arr = JSONArray()
        for (r in list) {
            val o = JSONObject()
            o.put("id", r.id)
            o.put("dt", r.dateTime)
            o.put("st", r.salesTotal)
            o.put("nt", r.netTotal)
            o.put("ct", r.cashTotal)
            o.put("res", r.resultText)
            val sa = JSONArray(); r.sales.forEach { sa.put(JSONObject().put("l", it.label).put("a", it.amount)) }
            val da = JSONArray(); r.deductions.forEach { da.put(JSONObject().put("l", it.label).put("a", it.amount)) }
            val na = JSONArray(); r.notes.forEach { na.put(JSONObject().put("d", it.denom).put("c", it.count)) }
            o.put("sales", sa); o.put("deds", da); o.put("notes", na)
            arr.put(o)
        }
        prefs.edit().putString("hist_json", arr.toString()).apply()
    }
}
