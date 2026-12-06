package com.shop.veggieledger

import android.app.DatePickerDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class ReportsHubActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var tvReportTitle: TextView
    private lateinit var tvReportSubTitle: TextView
    private lateinit var etFromDate: EditText
    private lateinit var etToDate: EditText
    private lateinit var tvPartyLabel: TextView
    private lateinit var spParty: Spinner
    private lateinit var btnSubmitReport: Button

    // Summary Views
    private lateinit var tvSummaryOpening: TextView
    private lateinit var tvSummarySalesOrPur: TextView
    private lateinit var tvSummarySalesOrPurLabel: TextView
    private lateinit var tvSummaryReceivedOrPaid: TextView
    private lateinit var tvSummaryReceivedOrPaidLabel: TextView
    private lateinit var tvSummaryClosing: TextView

    // GridView Table Container
    private lateinit var llGridHeaderContainer: LinearLayout
    private lateinit var llGridRowsContainer: LinearLayout

    private var activeReportType: String = "CUSTOMER_STATEMENT"
    private val partyNames = ArrayList<String>()
    private val partyOpeningBal = HashMap<String, Double>()

    private var fromDateMs: Long = 0L
    private var toDateMs: Long = Long.MAX_VALUE
    private val dateSdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())

    data class CustomerGridRow(
        val dateStr: String,
        val dateMs: Long,
        val salesNoStr: String,
        val salesNoInt: Int,
        val customerName: String,
        val qty: Double,
        val rate: Double,
        val amount: Double,
        val cash: Double,
        val gpay: Double,
        val credit: Double,
        val isReceiptOnly: Boolean = false
    )

    data class PurchaseGridRow(
        val dateStr: String,
        val dateMs: Long,
        val billNoInt: Int,
        val supplierName: String,
        val itemName: String,
        val nosOrBagsStr: String,
        val grossQty: Double,
        val kudumi: Double,
        val keethu: Double,
        val netKgs: Double,
        val rate: Double,
        val amount: Double
    )

    private val navyDark = Color.parseColor("#0F172A")
    private val headerBlue = Color.parseColor("#1E40AF")
    private val pageBg = Color.parseColor("#F1F5F9")
    private val cardWhite = Color.parseColor("#FFFFFF")
    private val borderGray = Color.parseColor("#CBD5E1")
    private val rowAltBg = Color.parseColor("#F8FAFC")
    private val totalRowBg = Color.parseColor("#DBEAFE")
    private val textDark = Color.parseColor("#0F172A")
    private val textMuted = Color.parseColor("#475569")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()

        val rawType = (intent.getStringExtra("REPORT_TYPE") ?: "").trim().uppercase(Locale.getDefault())
        val rawTitle = (intent.getStringExtra("REPORT_TITLE") ?: "").trim().uppercase(Locale.getDefault())

        activeReportType = when {
            rawType.contains("PURCHASE") || rawType.contains("SUPPLIER") ||
                rawTitle.contains("PURCHASE") || rawTitle.contains("SUPPLIER") -> "PURCHASE_REPORT"
            else -> "CUSTOMER_STATEMENT"
        }

        val displayHeading = if (activeReportType == "PURCHASE_REPORT") {
            "PURCHASE REPORT (DATE-WISE)"
        } else {
            "CUSTOMER LEDGER STATEMENT"
        }

        buildUi(displayHeading)
        initDefaultDates()
        loadPartyDropdownOnly()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun fmtMoney(v: Double): String {
        return if (abs(v) < 0.005) "0.00" else String.format(Locale.US, "%.2f", v)
    }

    private fun fmtQty(v: Double): String {
        return if (abs(v) < 0.005) "0" else {
            if (abs(v - v.toLong()) < 0.001) v.toLong().toString()
            else String.format(Locale.US, "%.2f", v)
        }
    }

    private fun roundBg(
        fillColor: Int,
        radiusDp: Int = 12,
        strokeColor: Int = Color.TRANSPARENT,
        strokeDp: Int = 1
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeColor != Color.TRANSPARENT) {
                setStroke(dp(strokeDp), strokeColor)
            }
        }
    }

    private fun safeDouble(doc: DocumentSnapshot, vararg fields: String): Double {
        for (f in fields) {
            val raw = doc.get(f) ?: continue
            when (raw) {
                is Number -> return raw.toDouble()
                is String -> {
                    val d = raw.trim().replace("₹", "").replace(",", "").toDoubleOrNull()
                    if (d != null) return d
                }
            }
        }
        return 0.0
    }

    private fun safeString(doc: DocumentSnapshot, vararg fields: String): String {
        for (f in fields) {
            val s = doc.get(f)?.toString()?.trim()
            if (!s.isNullOrEmpty() && !s.equals("null", ignoreCase = true)) return s
        }
        return ""
    }

    private fun isAutoSaleReceipt(doc: DocumentSnapshot): Boolean {
        if (doc.getBoolean("isAutoCashSaleReceipt") == true) return true
        val recNo = safeString(doc, "receiptNo").uppercase(Locale.getDefault())
        return recNo.startsWith("AUTO-")
    }

    private fun parseFlexibleDate(doc: DocumentSnapshot): Pair<String, Long> {
        val rawDate = doc.get("date") ?: doc.get("purchaseDate") ?: doc.get("salesDate") ?: doc.get("billDate")
        if (rawDate is Number) {
            val num = rawDate.toLong()
            if (num in 30000..70000) {
                val baseCal = Calendar.getInstance().apply {
                    clear()
                    set(1899, Calendar.DECEMBER, 30, 12, 0, 0)
                    add(Calendar.DAY_OF_YEAR, num.toInt())
                }
                val ms = baseCal.timeInMillis
                return Pair(dateSdf.format(Date(ms)), normalizeStartOfDay(ms))
            } else if (num > 1000000000L) {
                val ms = if (num < 100000000000L) num * 1000L else num
                return Pair(dateSdf.format(Date(ms)), normalizeStartOfDay(ms))
            }
        }

        val str = safeString(doc, "date", "purchaseDate", "salesDate", "billDate")
        if (str.isNotEmpty()) {
            val numVal = str.toLongOrNull()
            if (numVal != null && numVal in 30000..70000) {
                val baseCal = Calendar.getInstance().apply {
                    clear()
                    set(1899, Calendar.DECEMBER, 30, 12, 0, 0)
                    add(Calendar.DAY_OF_YEAR, numVal.toInt())
                }
                val ms = baseCal.timeInMillis
                return Pair(dateSdf.format(Date(ms)), normalizeStartOfDay(ms))
            }
            val patterns = listOf("dd-MM-yyyy", "dd-MM-yy", "dd/MM/yyyy", "dd/MM/yy", "yyyy-MM-dd")
            for (p in patterns) {
                try {
                    val parsed = SimpleDateFormat(p, Locale.getDefault()).parse(str)
                    if (parsed != null) {
                        return Pair(dateSdf.format(parsed), normalizeStartOfDay(parsed.time))
                    }
                } catch (_: Exception) {
                }
            }
            return Pair(str, 0L)
        }
        return Pair("-", 0L)
    }

    private fun normalizeStartOfDay(ms: Long): Long {
        val c = Calendar.getInstance().apply {
            timeInMillis = ms
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return c.timeInMillis
    }

    private fun normalizeEndOfDay(ms: Long): Long {
        val c = Calendar.getInstance().apply {
            timeInMillis = ms
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return c.timeInMillis
    }

    private fun extractNumberInt(billNo: String): Int {
        val digits = billNo.filter { it.isDigit() }
        return digits.toIntOrNull() ?: Int.MAX_VALUE
    }

    private fun initDefaultDates() {
        val calTo = Calendar.getInstance()
        toDateMs = normalizeEndOfDay(calTo.timeInMillis)
        etToDate.setText(dateSdf.format(calTo.time))

        val calFrom = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
        }
        fromDateMs = normalizeStartOfDay(calFrom.timeInMillis)
        etFromDate.setText(dateSdf.format(calFrom.time))
    }

    private fun buildUi(displayHeading: String) {
        val mainScroll = ScrollView(this).apply {
            setBackgroundColor(pageBg)
            clipToPadding = false
            setPadding(dp(10), dp(10), dp(10), dp(24))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        mainScroll.addView(root)

        // 1. TOP HEADER BANNER
        val headerBanner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(navyDark, headerBlue)
            ).apply {
                cornerRadius = dp(14).toFloat()
            }
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }
        tvReportTitle = TextView(this).apply {
            text = displayHeading
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        headerBanner.addView(tvReportTitle)

        tvReportSubTitle = TextView(this).apply {
            text = if (activeReportType == "PURCHASE_REPORT") {
                "THIRUVENI COCONUTS • Select Date & Supplier, then tap SUBMIT"
            } else {
                "THIRUVENI COCONUTS • Select Date & Customer, then tap SUBMIT"
            }
            textSize = 11f
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, dp(2), 0, 0)
        }
        headerBanner.addView(tvReportSubTitle)
        root.addView(headerBanner)

        // 2. FILTER CARD (FROM DATE | TO DATE | PARTY DROPDOWN | SUBMIT + ALL DATES)
        val filterCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 14, borderGray, 1)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

        val dateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

        etFromDate = EditText(this).apply {
            isFocusable = false
            isClickable = true
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textDark)
            background = roundBg(rowAltBg, 9, borderGray, 1)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            setOnClickListener {
                val c = Calendar.getInstance().apply {
                    timeInMillis = if (fromDateMs > 0L) fromDateMs else System.currentTimeMillis()
                }
                DatePickerDialog(this@ReportsHubActivity, { _, y, m, d ->
                    c.set(y, m, d)
                    fromDateMs = normalizeStartOfDay(c.timeInMillis)
                    setText(dateSdf.format(c.time))
                }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
            }
        }

        etToDate = EditText(this).apply {
            isFocusable = false
            isClickable = true
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textDark)
            background = roundBg(rowAltBg, 9, borderGray, 1)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            setOnClickListener {
                val c = Calendar.getInstance().apply {
                    timeInMillis = if (toDateMs < Long.MAX_VALUE) toDateMs else System.currentTimeMillis()
                }
                DatePickerDialog(this@ReportsHubActivity, { _, y, m, d ->
                    c.set(y, m, d)
                    toDateMs = normalizeEndOfDay(c.timeInMillis)
                    setText(dateSdf.format(c.time))
                }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
            }
        }

        val leftDateCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(5)
            }
            addView(TextView(this@ReportsHubActivity).apply {
                text = "From Date"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(textMuted)
                setPadding(2, 0, 0, dp(3))
            })
            addView(etFromDate)
        }

        val rightDateCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(5)
            }
            addView(TextView(this@ReportsHubActivity).apply {
                text = "To Date"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(textMuted)
                setPadding(2, 0, 0, dp(3))
            })
            addView(etToDate)
        }

        dateRow.addView(leftDateCol)
        dateRow.addView(rightDateCol)
        filterCard.addView(dateRow)

        tvPartyLabel = TextView(this).apply {
            text = if (activeReportType == "PURCHASE_REPORT") "Supplier Name" else "Customer Name"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textMuted)
            setPadding(2, 0, 0, dp(3))
        }
        filterCard.addView(tvPartyLabel)

        spParty = Spinner(this).apply {
            background = roundBg(rowAltBg, 9, borderGray, 1)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(44)
            ).apply {
                bottomMargin = dp(10)
            }
        }
        filterCard.addView(spParty)

        val actionButtonsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        btnSubmitReport = Button(this).apply {
            text = "SUBMIT"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBg(headerBlue, 9)
            minHeight = dp(44)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { triggerRefreshSelectedParty() }
        }
        actionButtonsRow.addView(btnSubmitReport)

        val btnShowAllDates = Button(this).apply {
            text = "ALL DATES"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBg(Color.parseColor("#0F766E"), 9)
            minHeight = dp(44)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f).apply {
                marginStart = dp(6)
            }
            setOnClickListener {
                fromDateMs = 0L
                toDateMs = Long.MAX_VALUE
                etFromDate.setText("01-01-2020")
                etToDate.setText(dateSdf.format(Date()))
            }
        }
        actionButtonsRow.addView(btnShowAllDates)

        filterCard.addView(actionButtonsRow)
        root.addView(filterCard)

        // 3. SUMMARY STRIP
        val summaryStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundBg(cardWhite, 12, borderGray, 1)
            setPadding(dp(8), dp(10), dp(8), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

        val isPur = (activeReportType == "PURCHASE_REPORT")
        val box1 = makeSummaryBox(summaryStrip, "Opening", "0.00", textDark)
        tvSummaryOpening = box1.second

        val box2 = makeSummaryBox(summaryStrip, if (isPur) "Purchase" else "Sales Amt", "0.00", headerBlue)
        tvSummarySalesOrPurLabel = box2.first
        tvSummarySalesOrPur = box2.second

        val box3 = makeSummaryBox(summaryStrip, if (isPur) "Paid Amt" else "Cash+GPay", "0.00", Color.parseColor("#15803D"))
        tvSummaryReceivedOrPaidLabel = box3.first
        tvSummaryReceivedOrPaid = box3.second

        val box4 = makeSummaryBox(summaryStrip, if (isPur) "Payable Bal" else "Closing Bal", "0.00", Color.parseColor("#B91C1C"))
        tvSummaryClosing = box4.second

        root.addView(summaryStrip)

        // 4. GRIDVIEW TABLE CARD
        val gridCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 14, borderGray, 1)
            setPadding(dp(8), dp(8), dp(8), dp(10))
        }

        val hScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = true
        }

        val tableWrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        llGridHeaderContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        tableWrapper.addView(llGridHeaderContainer)

        llGridRowsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        tableWrapper.addView(llGridRowsContainer)

        hScroll.addView(tableWrapper)
        gridCard.addView(hScroll)
        root.addView(gridCard)

        setContentView(mainScroll)
    }

    private fun makeSummaryBox(
        parent: LinearLayout,
        label: String,
        initVal: String,
        valueColor: Int
    ): Pair<TextView, TextView> {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvLbl = TextView(this).apply {
            text = label
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textMuted)
        }
        val tvVal = TextView(this).apply {
            text = initVal
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(valueColor)
            setPadding(0, dp(2), 0, 0)
        }
        box.addView(tvLbl)
        box.addView(tvVal)
        parent.addView(box)
        return Pair(tvLbl, tvVal)
    }

    private fun makeGridCell(
        txt: String,
        widthDp: Int,
        align: Int,
        bold: Boolean = false,
        txtColor: Int = textDark,
        bgColor: Int = Color.TRANSPARENT
    ): TextView {
        return TextView(this).apply {
            text = txt
            textSize = 12f
            gravity = align or Gravity.CENTER_VERTICAL
            setTypeface(null, if (bold) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(txtColor)
            if (bgColor != Color.TRANSPARENT) {
                setBackgroundColor(bgColor)
            }
            setPadding(dp(6), dp(8), dp(6), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(widthDp), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun addVerticalDivider(row: LinearLayout, colorInt: Int = borderGray) {
        row.addView(View(this).apply {
            setBackgroundColor(colorInt)
            layoutParams = LinearLayout.LayoutParams(dp(1), LinearLayout.LayoutParams.MATCH_PARENT)
        })
    }

    private fun buildPurchaseHeaderRow(): LinearLayout {
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(navyDark)
        }
        val hdrColor = Color.WHITE
        val divCol = Color.parseColor("#334155")

        headerRow.addView(makeGridCell("Date", 88, Gravity.START, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Supplier Name", 130, Gravity.START, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Item", 88, Gravity.START, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Nos / Bags", 82, Gravity.CENTER, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Qty", 74, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Kudumi", 68, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Keethu", 68, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Net Kgs", 76, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Rate", 70, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Amount", 90, Gravity.END, true, hdrColor))
        return headerRow
    }

    private fun buildPurchaseDataRow(item: PurchaseGridRow, rowIndex: Int): LinearLayout {
        val rowBg = if (rowIndex % 2 == 1) rowAltBg else cardWhite
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(rowBg)
        }

        row.addView(makeGridCell(item.dateStr, 88, Gravity.START, false, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(item.supplierName, 130, Gravity.START, true, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(item.itemName, 88, Gravity.START, true, headerBlue))
        addVerticalDivider(row)
        row.addView(makeGridCell(item.nosOrBagsStr, 82, Gravity.CENTER, false, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtQty(item.grossQty), 74, Gravity.END, false, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtQty(item.kudumi), 68, Gravity.END, false, Color.parseColor("#B45309")))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtQty(item.keethu), 68, Gravity.END, false, Color.parseColor("#B45309")))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtQty(item.netKgs), 76, Gravity.END, true, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtMoney(item.rate), 70, Gravity.END, false, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtMoney(item.amount), 90, Gravity.END, true, Color.parseColor("#15803D")))
        return row
    }

    private fun buildPurchaseTotalRow(
        totalGrossQty: Double,
        totalKudumi: Double,
        totalKeethu: Double,
        totalNetKgs: Double,
        totalAmt: Double
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(totalRowBg)
        }
        row.addView(makeGridCell("TOTAL", 88, Gravity.START, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell("Grand Total", 130, Gravity.START, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell("-", 88, Gravity.START, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell("-", 82, Gravity.CENTER, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtQty(totalGrossQty), 74, Gravity.END, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtQty(totalKudumi), 68, Gravity.END, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtQty(totalKeethu), 68, Gravity.END, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtQty(totalNetKgs), 76, Gravity.END, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell("-", 70, Gravity.END, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtMoney(totalAmt), 90, Gravity.END, true, Color.parseColor("#14532D")))
        return row
    }

    private fun buildCustomerHeaderRow(): LinearLayout {
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(navyDark)
        }
        val hdrColor = Color.WHITE
        val divCol = Color.parseColor("#334155")

        headerRow.addView(makeGridCell("Date", 88, Gravity.START, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Sales No", 72, Gravity.CENTER, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Name", 135, Gravity.START, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Qty", 68, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Rate", 72, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Amount", 88, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Cash", 82, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("GPay", 82, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Credit", 88, Gravity.END, true, hdrColor))
        return headerRow
    }

    private fun buildCustomerDataRow(item: CustomerGridRow, rowIndex: Int): LinearLayout {
        val rowBg = when {
            item.isReceiptOnly -> Color.parseColor("#ECFDF5")
            rowIndex % 2 == 1 -> rowAltBg
            else -> cardWhite
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(rowBg)
        }

        row.addView(makeGridCell(item.dateStr, 88, Gravity.START, false, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(item.salesNoStr.ifEmpty { "-" }, 72, Gravity.CENTER, true, headerBlue))
        addVerticalDivider(row)
        row.addView(makeGridCell(item.customerName, 135, Gravity.START, true, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(if (item.isReceiptOnly) "-" else fmtQty(item.qty), 68, Gravity.END, false, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(if (item.isReceiptOnly) "-" else fmtMoney(item.rate), 72, Gravity.END, false, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtMoney(item.amount), 88, Gravity.END, true, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtMoney(item.cash), 82, Gravity.END, false, Color.parseColor("#15803D")))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtMoney(item.gpay), 82, Gravity.END, false, Color.parseColor("#0369A1")))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtMoney(item.credit), 88, Gravity.END, true, Color.parseColor("#B91C1C")))
        return row
    }

    private fun buildCustomerTotalRow(
        totalQty: Double,
        totalAmt: Double,
        totalCash: Double,
        totalGpay: Double,
        totalCredit: Double
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(totalRowBg)
        }
        row.addView(makeGridCell("TOTAL", 88, Gravity.START, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell("-", 72, Gravity.CENTER, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell("Grand Total", 135, Gravity.START, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtQty(totalQty), 68, Gravity.END, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell("-", 72, Gravity.END, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtMoney(totalAmt), 88, Gravity.END, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtMoney(totalCash), 82, Gravity.END, true, Color.parseColor("#15803D")))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtMoney(totalGpay), 82, Gravity.END, true, Color.parseColor("#0369A1")))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtMoney(totalCredit), 88, Gravity.END, true, Color.parseColor("#B91C1C")))
        return row
    }

    private fun triggerRefreshSelectedParty() {
        val pos = spParty.selectedItemPosition
        val defaultAll = if (activeReportType == "PURCHASE_REPORT") "All Suppliers" else "All Customers"
        val selected = partyNames.getOrNull(pos) ?: defaultAll
        if (activeReportType == "PURCHASE_REPORT") {
            renderPurchaseReport(selected)
        } else {
            renderCustomerLedgerStatement(selected)
        }
    }

    private fun loadPartyDropdownOnly() {
        partyNames.clear()
        partyOpeningBal.clear()

        llGridHeaderContainer.removeAllViews()
        if (activeReportType == "PURCHASE_REPORT") {
            llGridHeaderContainer.addView(buildPurchaseHeaderRow())
        } else {
            llGridHeaderContainer.addView(buildCustomerHeaderRow())
        }

        llGridRowsContainer.removeAllViews()
        llGridRowsContainer.addView(TextView(this).apply {
            text = "Select Date & Party, then tap SUBMIT to view statement."
            textSize = 13f
            setTextColor(textMuted)
            setPadding(dp(12), dp(16), dp(12), dp(16))
        })

        val allLabel = if (activeReportType == "PURCHASE_REPORT") "All Suppliers" else "All Customers"
        partyNames.add(allLabel)

        val collectionName = if (activeReportType == "PURCHASE_REPORT") "suppliers" else "customers"

        db.collection(collectionName).get().addOnSuccessListener { snap ->
            val fetchedNames = ArrayList<String>()
            var allOpeningSum = 0.0

            for (doc in snap.documents) {
                val nm = safeString(doc, "name", "customerName", "supplierName", "partyName")
                if (nm.isNotEmpty()) {
                    if (!fetchedNames.any { it.equals(nm, ignoreCase = true) }) {
                        fetchedNames.add(nm)
                    }
                    val opBal = safeDouble(doc, "openingBalance", "opbal", "opBal")
                    partyOpeningBal[nm.lowercase(Locale.getDefault())] = opBal
                    allOpeningSum += opBal
                }
            }

            fetchedNames.sortBy { it.lowercase(Locale.getDefault()) }
            partyNames.addAll(fetchedNames)
            partyOpeningBal[allLabel.lowercase(Locale.getDefault())] = allOpeningSum

            spParty.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, partyNames)
        }
    }

    // =========================================================================
    // RENDER 1: DATE-WISE PURCHASE REPORT
    // =========================================================================
    private fun renderPurchaseReport(selectedSupplier: String) {
        btnSubmitReport.isEnabled = false
        llGridRowsContainer.removeAllViews()
        llGridRowsContainer.addView(TextView(this).apply {
            text = "Loading purchase report..."
            textSize = 13f
            setTextColor(textMuted)
            setPadding(dp(12), dp(14), dp(12), dp(14))
        })

        val isAll = selectedSupplier.equals("All Suppliers", ignoreCase = true)
        val masterOpBal = partyOpeningBal[selectedSupplier.lowercase(Locale.getDefault())] ?: 0.0

        db.collection("purchases").get().addOnSuccessListener { purSnap ->
            val rows = ArrayList<PurchaseGridRow>()
            var priorPurchases = 0.0

            for (d in purSnap.documents) {
                val sup = safeString(d, "supplierName", "name", "partyName")
                if (sup.isEmpty()) continue
                if (!isAll && !sup.equals(selectedSupplier, ignoreCase = true)) continue

                val (dtStr, dtMs) = parseFlexibleDate(d)
                val fullAmt = safeDouble(d, "grandTotal", "amount")
                if (fromDateMs > 0L && dtMs > 0L && dtMs < fromDateMs) {
                    priorPurchases += fullAmt
                    continue
                }
                if (dtMs > 0L && dtMs > toDateMs) continue

                val billNo = safeString(d, "billNo", "slipNo", "purchaseNo")
                val billInt = extractNumberInt(billNo)

                val itemsList = d.get("items") as? List<*>
                if (!itemsList.isNullOrEmpty()) {
                    for (entry in itemsList) {
                        val map = entry as? Map<*, *> ?: continue
                        val itmName = map["itemName"]?.toString()?.trim().orEmpty().ifEmpty { "COCONUT" }
                        val netKgs = (map["kgs"] as? Number)?.toDouble()
                            ?: (map["netKgs"] as? Number)?.toDouble()
                            ?: safeDouble(d, "totalKgs", "kgs")
                        val grossKgs = ((map["grossKgs"] as? Number)?.toDouble()
                            ?: safeDouble(d, "grossKgs")).let { if (it > 0.0) it else netKgs }
                        val kudumi = (map["kudumiKgs"] as? Number)?.toDouble()
                            ?: safeDouble(d, "kudumiKgs")
                        val keethu = (map["keethuKgs"] as? Number)?.toDouble()
                            ?: safeDouble(d, "keethuKgs")
                        val rate = (map["ratePerKg"] as? Number)?.toDouble()
                            ?: safeDouble(d, "rate")
                        val amt = (map["amount"] as? Number)?.toDouble()
                            ?: safeDouble(d, "grandTotal", "amount")
                        val cocoNos = (map["coconutNos"] as? Number)?.toInt()
                            ?: (map["nos"] as? Number)?.toInt() ?: 0
                        val bags = (map["bags"] as? Number)?.toInt() ?: 0

                        val nosOrBagsLabel = when {
                            itmName.equals("COCONUT", true) && cocoNos > 0 -> "$cocoNos Nos"
                            bags > 0 -> "$bags Bags"
                            else -> "-"
                        }

                        rows.add(
                            PurchaseGridRow(
                                dateStr = dtStr,
                                dateMs = dtMs,
                                billNoInt = billInt,
                                supplierName = sup,
                                itemName = itmName,
                                nosOrBagsStr = nosOrBagsLabel,
                                grossQty = grossKgs,
                                kudumi = kudumi,
                                keethu = keethu,
                                netKgs = netKgs,
                                rate = rate,
                                amount = amt
                            )
                        )
                    }
                } else {
                    val itmName = safeString(d, "itemName").ifEmpty { "COCONUT" }
                    val netKgs = safeDouble(d, "totalKgs", "kgs", "netKgs", "qty")
                    val grossKgs = safeDouble(d, "grossKgs").let { if (it > 0.0) it else netKgs }
                    val kudumi = safeDouble(d, "kudumiKgs")
                    val keethu = safeDouble(d, "keethuKgs")
                    val rate = safeDouble(d, "rate", "ratePerKg")
                    val amt = safeDouble(d, "grandTotal", "amount")
                    val cocoNos = safeDouble(d, "coconutNos", "totalCoconutNos", "nos").toInt()
                    val bags = safeDouble(d, "totalBags", "bags").toInt()

                    val nosOrBagsLabel = when {
                        itmName.equals("COCONUT", true) && cocoNos > 0 -> "$cocoNos Nos"
                        bags > 0 -> "$bags Bags"
                        else -> "-"
                    }

                    rows.add(
                        PurchaseGridRow(
                            dateStr = dtStr,
                            dateMs = dtMs,
                            billNoInt = billInt,
                            supplierName = sup,
                            itemName = itmName,
                            nosOrBagsStr = nosOrBagsLabel,
                            grossQty = grossKgs,
                            kudumi = kudumi,
                            keethu = keethu,
                            netKgs = netKgs,
                            rate = rate,
                            amount = amt
                        )
                    )
                }
            }

            rows.sortWith(
                compareBy<PurchaseGridRow> { it.dateMs }
                    .thenBy { it.billNoInt }
            )

            db.collection("payments").get().addOnSuccessListener { paySnap ->
                btnSubmitReport.isEnabled = true
                var totalPaid = 0.0
                var priorPaid = 0.0

                for (pDoc in paySnap.documents) {
                    val sup = safeString(pDoc, "supplierName", "name", "partyName")
                    if (sup.isEmpty()) continue
                    if (!isAll && !sup.equals(selectedSupplier, ignoreCase = true)) continue

                    val (_, dtMs) = parseFlexibleDate(pDoc)
                    val pAmt = safeDouble(pDoc, "totalSettled", "amount")
                    if (fromDateMs > 0L && dtMs > 0L && dtMs < fromDateMs) {
                        priorPaid += pAmt
                        continue
                    }
                    if (dtMs > 0L && dtMs > toDateMs) continue

                    totalPaid += pAmt
                }

                llGridRowsContainer.removeAllViews()

                if (rows.isEmpty()) {
                    llGridRowsContainer.addView(TextView(this).apply {
                        text = "No purchase records found for selected date & supplier."
                        textSize = 13f
                        setTextColor(textMuted)
                        setPadding(dp(12), dp(16), dp(12), dp(16))
                    })
                }

                var sumGross = 0.0
                var sumKudumi = 0.0
                var sumKeethu = 0.0
                var sumNetKgs = 0.0
                var sumAmt = 0.0

                rows.forEachIndexed { idx, rowItem ->
                    sumGross += rowItem.grossQty
                    sumKudumi += rowItem.kudumi
                    sumKeethu += rowItem.keethu
                    sumNetKgs += rowItem.netKgs
                    sumAmt += rowItem.amount

                    llGridRowsContainer.addView(buildPurchaseDataRow(rowItem, idx))
                    llGridRowsContainer.addView(View(this).apply {
                        setBackgroundColor(borderGray)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            dp(1)
                        )
                    })
                }

                if (rows.isNotEmpty()) {
                    llGridRowsContainer.addView(
                        buildPurchaseTotalRow(sumGross, sumKudumi, sumKeethu, sumNetKgs, sumAmt)
                    )
                }

                val effectiveOpening = (masterOpBal + priorPurchases - priorPaid).coerceAtLeast(0.0)
                val closingPayable = (effectiveOpening + sumAmt - totalPaid).coerceAtLeast(0.0)
                tvSummaryOpening.text = fmtMoney(effectiveOpening)
                tvSummarySalesOrPur.text = fmtMoney(sumAmt)
                tvSummaryReceivedOrPaid.text = fmtMoney(totalPaid)
                tvSummaryClosing.text = fmtMoney(closingPayable)
            }
        }
    }

    // =========================================================================
    // RENDER 2: CUSTOMER LEDGER STATEMENT (EXACT OPENING & CLOSING BALANCE)
    // =========================================================================
    private fun renderCustomerLedgerStatement(selectedParty: String) {
        btnSubmitReport.isEnabled = false
        llGridRowsContainer.removeAllViews()
        llGridRowsContainer.addView(TextView(this).apply {
            text = "Loading statement records..."
            textSize = 13f
            setTextColor(textMuted)
            setPadding(dp(12), dp(14), dp(12), dp(14))
        })

        val isAll = selectedParty.equals("All Customers", ignoreCase = true)
        val masterOpBal = partyOpeningBal[selectedParty.lowercase(Locale.getDefault())] ?: 0.0

        db.collection("sales").get().addOnSuccessListener { salSnap ->
            val rows = ArrayList<CustomerGridRow>()
            var priorSales = 0.0
            var priorBillPaid = 0.0

            for (d in salSnap.documents) {
                val cust = safeString(d, "customerName", "name", "partyName")
                if (cust.isEmpty()) continue
                if (!isAll && !cust.equals(selectedParty, ignoreCase = true)) continue

                val (dtStr, dtMs) = parseFlexibleDate(d)
                val billNo = safeString(d, "billNo", "salesNo", "invoiceNo")
                val billInt = extractNumberInt(billNo)
                val qty = safeDouble(d, "kgs", "qty", "quantity", "netKgs", "qtyKgs")
                val rate = safeDouble(d, "rate", "price")
                val amt = safeDouble(d, "amount", "grandTotal", "totalAmount")

                var cash = safeDouble(d, "cash", "cashAmt", "cashAmount")
                var gpay = safeDouble(d, "gpay", "gpayAmt", "upi", "upiAmount")
                var credit = safeDouble(d, "credit", "creditAmt", "creditAmount", "balance")

                if (cash == 0.0 && gpay == 0.0 && credit == 0.0 && amt > 0.0) {
                    val mode = safeString(d, "paymentMode", "payMode", "paymentTag").uppercase(Locale.getDefault())
                    when {
                        mode.contains("GPAY") || mode.contains("UPI") -> gpay = amt
                        mode.contains("CREDIT") -> credit = amt
                        else -> cash = amt
                    }
                }

                if (fromDateMs > 0L && dtMs > 0L && dtMs < fromDateMs) {
                    priorSales += amt
                    priorBillPaid += (cash + gpay)
                    continue
                }
                if (dtMs > 0L && dtMs > toDateMs) continue

                rows.add(
                    CustomerGridRow(
                        dateStr = dtStr,
                        dateMs = dtMs,
                        salesNoStr = billNo,
                        salesNoInt = billInt,
                        customerName = cust,
                        qty = qty,
                        rate = rate,
                        amount = amt,
                        cash = cash,
                        gpay = gpay,
                        credit = credit,
                        isReceiptOnly = false
                    )
                )
            }

            db.collection("receipts").get().addOnSuccessListener { recSnap ->
                btnSubmitReport.isEnabled = true
                var priorSeparateReceipts = 0.0
                var periodDiscount = 0.0

                for (d in recSnap.documents) {
                    // Skip auto-generated cash/gpay bill receipts so bill-level cash/gpay isn't deducted twice
                    if (isAutoSaleReceipt(d)) continue

                    val cust = safeString(d, "customerName", "partyName", "name")
                    if (cust.isEmpty()) continue
                    if (!isAll && !cust.equals(selectedParty, ignoreCase = true)) continue

                    val (dtStr, dtMs) = parseFlexibleDate(d)
                    val amt = safeDouble(d, "amount", "paidAmount")
                    val disc = safeDouble(d, "discount")

                    if (fromDateMs > 0L && dtMs > 0L && dtMs < fromDateMs) {
                        priorSeparateReceipts += (amt + disc)
                        continue
                    }
                    if (dtMs > 0L && dtMs > toDateMs) continue

                    periodDiscount += disc
                    val recNo = safeString(d, "receiptNo", "billNo").ifEmpty { "RCPT" }
                    val mode = safeString(d, "paymentMode", "payMode", "mode").uppercase(Locale.getDefault())
                    val cash = if (mode.contains("GPAY") || mode.contains("UPI")) 0.0 else amt
                    val gpay = if (mode.contains("GPAY") || mode.contains("UPI")) amt else 0.0

                    rows.add(
                        CustomerGridRow(
                            dateStr = dtStr,
                            dateMs = dtMs,
                            salesNoStr = recNo,
                            salesNoInt = Int.MAX_VALUE - 1,
                            customerName = "$cust (Receipt)",
                            qty = 0.0,
                            rate = 0.0,
                            amount = 0.0,
                            cash = cash,
                            gpay = gpay,
                            credit = -(amt + disc),
                            isReceiptOnly = true
                        )
                    )
                }

                rows.sortWith(
                    compareBy<CustomerGridRow> { it.dateMs }
                        .thenBy { it.salesNoInt }
                        .thenBy { it.salesNoStr }
                )

                llGridRowsContainer.removeAllViews()

                if (rows.isEmpty()) {
                    llGridRowsContainer.addView(TextView(this).apply {
                        text = "No records found for selected filter."
                        textSize = 13f
                        setTextColor(textMuted)
                        setPadding(dp(12), dp(16), dp(12), dp(16))
                    })
                }

                var sumQty = 0.0
                var sumAmt = 0.0
                var sumCash = 0.0
                var sumGpay = 0.0
                var sumCredit = 0.0

                rows.forEachIndexed { idx, rowItem ->
                    sumQty += rowItem.qty
                    sumAmt += rowItem.amount
                    sumCash += rowItem.cash
                    sumGpay += rowItem.gpay
                    sumCredit += rowItem.credit

                    llGridRowsContainer.addView(buildCustomerDataRow(rowItem, idx))
                    llGridRowsContainer.addView(View(this).apply {
                        setBackgroundColor(borderGray)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            dp(1)
                        )
                    })
                }

                if (rows.isNotEmpty()) {
                    llGridRowsContainer.addView(
                        buildCustomerTotalRow(sumQty, sumAmt, sumCash, sumGpay, sumCredit)
                    )
                }

                val effectiveOpening = (masterOpBal + priorSales - priorBillPaid - priorSeparateReceipts).coerceAtLeast(0.0)
                val totalPaid = sumCash + sumGpay
                val closingBal = (effectiveOpening + sumAmt - totalPaid - periodDiscount).coerceAtLeast(0.0)

                tvSummaryOpening.text = fmtMoney(effectiveOpening)
                tvSummarySalesOrPur.text = fmtMoney(sumAmt)
                tvSummaryReceivedOrPaid.text = fmtMoney(totalPaid)
                tvSummaryClosing.text = fmtMoney(closingBal)
            }
        }
    }
}
