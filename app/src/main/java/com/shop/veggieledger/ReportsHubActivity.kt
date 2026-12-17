package com.shop.veggieledger

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.Gravity
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TreeMap
import kotlin.math.abs

class ReportsHubActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var tvReportTitle: TextView
    private lateinit var tvReportSubTitle: TextView
    private lateinit var dateRow: LinearLayout
    private lateinit var tvFromDateLabel: TextView
    private lateinit var etFromDate: EditText
    private lateinit var rightDateCol: LinearLayout
    private lateinit var etToDate: EditText
    private lateinit var llMonthYearSection: LinearLayout
    private lateinit var spMonthFilter: Spinner
    private lateinit var spYearFilter: Spinner
    private lateinit var tvPartyLabel: TextView
    private lateinit var spParty: Spinner
    private lateinit var llItemFilterSection: LinearLayout
    private lateinit var spItemFilter: Spinner
    private lateinit var btnSubmitReport: Button
    private lateinit var btnExportPdf: Button
    private lateinit var printWebView: WebView

    // Summary Views
    private lateinit var tvSummaryOpening: TextView
    private lateinit var tvSummaryOpeningLabel: TextView
    private lateinit var tvSummarySalesOrPur: TextView
    private lateinit var tvSummarySalesOrPurLabel: TextView
    private lateinit var tvSummaryReceivedOrPaid: TextView
    private lateinit var tvSummaryReceivedOrPaidLabel: TextView
    private lateinit var tvSummaryClosing: TextView
    private lateinit var tvSummaryClosingLabel: TextView

    // GridView Table Container
    private lateinit var llGridHeaderContainer: LinearLayout
    private lateinit var llGridRowsContainer: LinearLayout

    // Modes: DAY_SALES | PURCHASE_DATEWISE | SUPPLIER_SUMMARY | CUSTOMER_STATEMENT | CUSTOMER_OUTSTANDING | MONTHLY_REPORT
    private var activeReportType: String = "CUSTOMER_STATEMENT"
    private val partyNames = ArrayList<String>()
    private val partyOpeningBal = HashMap<String, Double>()
    private val partyNameToId = HashMap<String, String>()
    private val filterItemNames = ArrayList<String>()

    private val monthNames = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )
    private val yearOptions = listOf("2024", "2025", "2026", "2027", "2028", "2029", "2030")

    private var lastGeneratedPdfHtml: String = ""

    private var fromDateMs: Long = 0L
    private var toDateMs: Long = Long.MAX_VALUE
    private val dateSdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())

    data class DaySalesGridRow(
        val dateStr: String,
        val dateMs: Long,
        val billNoStr: String,
        val billNoInt: Int,
        val customerName: String,
        val itemName: String,
        val qty: Double,
        val rate: Double,
        val amount: Double,
        val cash: Double,
        val gpay: Double,
        val credit: Double
    )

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

    data class SupplierSummaryRow(
        val supplierName: String,
        val opBal: Double,
        val billCount: Int,
        val totalNetKgs: Double,
        val avgRate: Double,
        val purchaseAmt: Double,
        val paidAmt: Double,
        val closingBal: Double
    )

    data class CustomerOutRow(
        val customerName: String,
        val phone: String,
        val opBal: Double,
        val todaySales: Double,
        val todayIncome: Double,
        val todayDiscount: Double,
        val closingBal: Double
    )

    private val navyDark = Color.parseColor("#0F172A")
    private val headerBlue = Color.parseColor("#1E40AF")
    private val pageBg = Color.parseColor("#F1F5F9")
    private val cardWhite = Color.WHITE
    private val borderGray = Color.parseColor("#CBD5E1")
    private val rowAltBg = Color.parseColor("#F8FAFC")
    private val totalRowBg = Color.parseColor("#DBEAFE")
    private val textDark = Color.parseColor("#0F172A")
    private val textMuted = Color.parseColor("#475569")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        handleReportIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleReportIntent(intent)
    }

    private fun handleReportIntent(currentIntent: Intent?) {
        val rawType = (currentIntent?.getStringExtra("REPORT_TYPE") ?: "").trim().uppercase(Locale.getDefault())
        val rawTitle = (currentIntent?.getStringExtra("REPORT_TITLE") ?: "").trim().uppercase(Locale.getDefault())

        activeReportType = when {
            rawType == "MONTHLY_REPORT" || rawType.contains("MONTHLY") ||
                rawTitle.contains("MONTHLY") -> "MONTHLY_REPORT"

            rawType == "DAY_SALES" || rawType.contains("DAYSALES") ||
                rawTitle.contains("DAYSALES") || rawTitle.contains("DAY SALES") ||
                rawTitle.contains("DAILY SALES") -> "DAY_SALES"

            rawType.contains("SUPPLIERWISE") || rawType.contains("SUPPLIER_STATEMENT") ||
                rawTitle.contains("SUPPLIERWISE") || rawTitle.contains("SUPPLIER STATEMENT") ||
                rawTitle.contains("SUPPLIER LEDGER") -> "SUPPLIER_SUMMARY"

            rawType.contains("PURCHASE") || rawTitle.contains("PURCHASE") -> "PURCHASE_DATEWISE"

            rawType.contains("OUTSTANDING") || rawTitle.contains("OUTSTANDING") -> "CUSTOMER_OUTSTANDING"

            else -> "CUSTOMER_STATEMENT"
        }

        val displayHeading = when (activeReportType) {
            "MONTHLY_REPORT" -> "MONTHLY REPORT (PURCHASE, SALES & P/L)"
            "DAY_SALES" -> "DAILY SALES REPORT (BILL-WISE)"
            "SUPPLIER_SUMMARY" -> "SUPPLIER LEDGER SUMMARY"
            "PURCHASE_DATEWISE" -> "PURCHASE REPORT (DATE-WISE)"
            "CUSTOMER_OUTSTANDING" -> "CUSTOMER OUTSTANDING REPORT"
            else -> "CUSTOMER LEDGER STATEMENT"
        }

        lastGeneratedPdfHtml = ""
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

    private fun normName(raw: String): String {
        return raw.trim().replace("\\s+".toRegex(), " ").lowercase(Locale.getDefault())
    }

    private fun baseAliasKey(raw: String): String {
        val stripped = raw.substringBefore("(").trim().replace("\\s+".toRegex(), " ")
        return stripped.lowercase(Locale.getDefault())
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

    private fun extractDateMonthYear(doc: DocumentSnapshot): Triple<String, Int, Int>? {
        val rawDate = doc.get("date") ?: doc.get("salesDate") ?: doc.get("purchaseDate") ?: doc.get("billDate")
        if (rawDate is Number) {
            val c = Calendar.getInstance()
            val num = rawDate.toLong()
            if (num in 30000..70000) {
                c.clear()
                c.set(1899, Calendar.DECEMBER, 30, 12, 0, 0)
                c.add(Calendar.DAY_OF_YEAR, num.toInt())
            } else {
                val ms = if (num > 100000000000L) num else if (num > 1000000000L) num * 1000L else return null
                c.timeInMillis = ms
            }
            return Triple(
                dateSdf.format(c.time),
                c.get(Calendar.MONTH) + 1,
                c.get(Calendar.YEAR)
            )
        }
        val (dtStr, dtMs) = parseFlexibleDate(doc)
        if (dtMs <= 0L) return null
        val c = Calendar.getInstance().apply { timeInMillis = dtMs }
        return Triple(dtStr, c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR))
    }

    private fun extractExpenseItemLabel(doc: DocumentSnapshot, category: String): String {
        val keys = listOf("expense", "expenseName", "account", "head", "title", "name", "description", "remarks", "particulars", "note")
        val parts = ArrayList<String>()
        for (k in keys) {
            val v = safeString(doc, k)
            if (v.isEmpty() || v == "-" || v.equals(category, true) || v.equals("Cash", true) || v.equals("Bank", true) || v.equals("GPay", true)) continue
            if (parts.none { it.equals(v, true) }) parts.add(v)
        }
        return if (parts.isNotEmpty()) parts.joinToString(" ") else category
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

        when (activeReportType) {
            "CUSTOMER_OUTSTANDING" -> {
                fromDateMs = normalizeStartOfDay(calTo.timeInMillis)
                etFromDate.setText(dateSdf.format(calTo.time))
                tvFromDateLabel.text = "As On Date"
                rightDateCol.visibility = View.GONE
            }
            "DAY_SALES" -> {
                fromDateMs = normalizeStartOfDay(calTo.timeInMillis)
                etFromDate.setText(dateSdf.format(calTo.time))
            }
            "MONTHLY_REPORT" -> {
                spMonthFilter.setSelection(calTo.get(Calendar.MONTH))
                val yIdx = yearOptions.indexOf(calTo.get(Calendar.YEAR).toString())
                if (yIdx >= 0) spYearFilter.setSelection(yIdx)
            }
            else -> {
                val calFrom = Calendar.getInstance().apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                fromDateMs = normalizeStartOfDay(calFrom.timeInMillis)
                etFromDate.setText(dateSdf.format(calFrom.time))
            }
        }
    }

    private fun isSupplierMode(): Boolean {
        return activeReportType == "PURCHASE_DATEWISE" || activeReportType == "SUPPLIER_SUMMARY"
    }

    private fun hasItemDropdown(): Boolean {
        return activeReportType == "PURCHASE_DATEWISE" || activeReportType == "DAY_SALES" || activeReportType == "MONTHLY_REPORT"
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
                intArrayOf(
                    navyDark,
                    when (activeReportType) {
                        "DAY_SALES" -> Color.parseColor("#0F766E")
                        "MONTHLY_REPORT" -> Color.parseColor("#6D28D9")
                        else -> headerBlue
                    }
                )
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
            text = when (activeReportType) {
                "MONTHLY_REPORT" -> "THIRUVENI COCONUTS • Month, Year & Item-wise Purchase List, Sales, Expenses & P/L"
                "DAY_SALES" -> "THIRUVENI COCONUTS • Bill-wise Daily Sales (Cash, GPay & Credit Breakdown)"
                "SUPPLIER_SUMMARY" -> "THIRUVENI COCONUTS • Supplier-wise Loads, Net Kgs, Avg Rate, Paid & Payable Balance"
                "PURCHASE_DATEWISE" -> "THIRUVENI COCONUTS • Date-wise Purchase Bills with Supplier & Item Filter"
                "CUSTOMER_OUTSTANDING" -> "THIRUVENI COCONUTS • Customer Opening, Sales, Income, Discount & Closing Balance"
                else -> "THIRUVENI COCONUTS • Customer Ledger History (Opening + Bills + Receipts + Closing)"
            }
            textSize = 11f
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, dp(2), 0, 0)
        }
        headerBanner.addView(tvReportSubTitle)
        root.addView(headerBanner)

        // 2. FILTER CARD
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

        // Month & Year Row (Visible only for MONTHLY_REPORT)
        llMonthYearSection = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = if (activeReportType == "MONTHLY_REPORT") View.VISIBLE else View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

        val monthCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f).apply {
                marginEnd = dp(5)
            }
            addView(TextView(this@ReportsHubActivity).apply {
                text = "Month"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(textMuted)
                setPadding(2, 0, 0, dp(3))
            })
        }
        spMonthFilter = Spinner(this).apply {
            adapter = ArrayAdapter(this@ReportsHubActivity, android.R.layout.simple_spinner_dropdown_item, monthNames)
            background = roundBg(rowAltBg, 9, borderGray, 1)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44))
        }
        monthCol.addView(spMonthFilter)

        val yearCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f).apply {
                marginStart = dp(5)
            }
            addView(TextView(this@ReportsHubActivity).apply {
                text = "Year"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(textMuted)
                setPadding(2, 0, 0, dp(3))
            })
        }
        spYearFilter = Spinner(this).apply {
            adapter = ArrayAdapter(this@ReportsHubActivity, android.R.layout.simple_spinner_dropdown_item, yearOptions)
            background = roundBg(rowAltBg, 9, borderGray, 1)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44))
        }
        yearCol.addView(spYearFilter)

        llMonthYearSection.addView(monthCol)
        llMonthYearSection.addView(yearCol)
        filterCard.addView(llMonthYearSection)

        // Date Range Row (Hidden for MONTHLY_REPORT)
        dateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = if (activeReportType == "MONTHLY_REPORT") View.GONE else View.VISIBLE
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
                    if (activeReportType == "CUSTOMER_OUTSTANDING") {
                        toDateMs = normalizeEndOfDay(c.timeInMillis)
                    }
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
            tvFromDateLabel = TextView(this@ReportsHubActivity).apply {
                text = "From Date"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(textMuted)
                setPadding(2, 0, 0, dp(3))
            }
            addView(tvFromDateLabel)
            addView(etFromDate)
        }

        rightDateCol = LinearLayout(this).apply {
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
            text = if (isSupplierMode()) "Supplier Name" else "Customer Name"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textMuted)
            setPadding(2, 0, 0, dp(3))
            visibility = if (activeReportType == "MONTHLY_REPORT") View.GONE else View.VISIBLE
        }
        filterCard.addView(tvPartyLabel)

        spParty = Spinner(this).apply {
            background = roundBg(rowAltBg, 9, borderGray, 1)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            visibility = if (activeReportType == "MONTHLY_REPORT") View.GONE else View.VISIBLE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(44)
            ).apply {
                bottomMargin = dp(10)
            }
        }
        filterCard.addView(spParty)

        llItemFilterSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (hasItemDropdown()) View.VISIBLE else View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }
        llItemFilterSection.addView(TextView(this).apply {
            text = "Item Name"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textMuted)
            setPadding(2, 0, 0, dp(3))
        })
        spItemFilter = Spinner(this).apply {
            background = roundBg(rowAltBg, 9, borderGray, 1)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(44)
            )
        }
        llItemFilterSection.addView(spItemFilter)
        filterCard.addView(llItemFilterSection)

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
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { triggerRefreshSelectedParty() }
        }
        actionButtonsRow.addView(btnSubmitReport)

        btnExportPdf = Button(this).apply {
            text = "PDF EXPORT"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBg(Color.parseColor("#C2410C"), 9)
            minHeight = dp(44)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f).apply {
                marginStart = dp(6)
            }
            setOnClickListener { exportReportToA4Pdf() }
        }
        actionButtonsRow.addView(btnExportPdf)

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

        val isSup = isSupplierMode()
        val isDaySal = (activeReportType == "DAY_SALES")
        val isMonthly = (activeReportType == "MONTHLY_REPORT")

        val box1 = makeSummaryBox(
            summaryStrip,
            when {
                isMonthly -> "Purchase"
                isDaySal -> "Total Sales"
                else -> "Opening"
            },
            "0.00",
            if (isDaySal || isMonthly) headerBlue else textDark
        )
        tvSummaryOpeningLabel = box1.first
        tvSummaryOpening = box1.second

        val box2 = makeSummaryBox(
            summaryStrip,
            when {
                isMonthly -> "Sales"
                isDaySal -> "Cash Sales"
                isSup -> "Purchase"
                else -> "Sales Amt"
            },
            "0.00",
            if (isDaySal || isMonthly) Color.parseColor("#15803D") else headerBlue
        )
        tvSummarySalesOrPurLabel = box2.first
        tvSummarySalesOrPur = box2.second

        val box3 = makeSummaryBox(
            summaryStrip,
            when {
                isMonthly -> "Expenses"
                isDaySal -> "GPay Sales"
                isSup -> "Paid Amt"
                activeReportType == "CUSTOMER_OUTSTANDING" -> "Income+Disc"
                else -> "Cash+GPay"
            },
            "0.00",
            if (isMonthly) Color.parseColor("#B45309") else if (isDaySal) Color.parseColor("#0369A1") else Color.parseColor("#15803D")
        )
        tvSummaryReceivedOrPaidLabel = box3.first
        tvSummaryReceivedOrPaid = box3.second

        val box4 = makeSummaryBox(
            summaryStrip,
            when {
                isMonthly -> "Profit/Loss"
                isDaySal -> "Credit Sales"
                isSup -> "Payable Bal"
                else -> "Closing Bal"
            },
            "0.00",
            Color.parseColor("#B91C1C")
        )
        tvSummaryClosingLabel = box4.first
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

    private fun buildDaySalesHeaderRow(): LinearLayout {
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(navyDark)
        }
        val hdrColor = Color.WHITE
        val divCol = Color.parseColor("#334155")
        headerRow.addView(makeGridCell("Date", 86, Gravity.START, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Bill No", 72, Gravity.CENTER, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Customer Name", 135, Gravity.START, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Item", 88, Gravity.START, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Qty (Kgs)", 76, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Rate", 70, Gravity.END, true, hdrColor))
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

    private fun buildDaySalesDataRow(item: DaySalesGridRow, rowIndex: Int): LinearLayout {
        val rowBg = if (rowIndex % 2 == 1) rowAltBg else cardWhite
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(rowBg)
        }
        row.addView(makeGridCell(item.dateStr, 86, Gravity.START, false, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(item.billNoStr.ifEmpty { "-" }, 72, Gravity.CENTER, true, headerBlue))
        addVerticalDivider(row)
        row.addView(makeGridCell(item.customerName, 135, Gravity.START, true, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(item.itemName, 88, Gravity.START, false, textMuted))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtQty(item.qty), 76, Gravity.END, false, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtMoney(item.rate), 70, Gravity.END, false, textDark))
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

    private fun buildDaySalesTotalRow(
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
        row.addView(makeGridCell("TOTAL", 86, Gravity.START, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell("-", 72, Gravity.CENTER, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell("Grand Total", 135, Gravity.START, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell("-", 88, Gravity.START, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtQty(totalQty), 76, Gravity.END, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell("-", 70, Gravity.END, true, navyDark))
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

    private fun buildSupplierSummaryHeaderRow(): LinearLayout {
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(navyDark)
        }
        val hdrColor = Color.WHITE
        val divCol = Color.parseColor("#334155")
        headerRow.addView(makeGridCell("Supplier Name", 140, Gravity.START, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Op. Bal", 84, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Loads", 58, Gravity.CENTER, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Net Kgs", 82, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Avg Rate", 74, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Purchase Amt", 94, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Paid Amt", 88, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Closing Bal", 94, Gravity.END, true, hdrColor))
        return headerRow
    }

    private fun buildSupplierSummaryDataRow(item: SupplierSummaryRow, rowIndex: Int): LinearLayout {
        val rowBg = if (rowIndex % 2 == 1) rowAltBg else cardWhite
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(rowBg)
        }
        row.addView(makeGridCell(item.supplierName, 140, Gravity.START, true, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtMoney(item.opBal), 84, Gravity.END, false, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(item.billCount.toString(), 58, Gravity.CENTER, true, headerBlue))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtQty(item.totalNetKgs), 82, Gravity.END, false, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtMoney(item.avgRate), 74, Gravity.END, false, textMuted))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtMoney(item.purchaseAmt), 94, Gravity.END, true, headerBlue))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtMoney(item.paidAmt), 88, Gravity.END, true, Color.parseColor("#15803D")))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtMoney(item.closingBal), 94, Gravity.END, true, Color.parseColor("#B91C1C")))
        return row
    }

    private fun buildSupplierSummaryTotalRow(
        totOp: Double,
        totLoads: Int,
        totKgs: Double,
        totPur: Double,
        totPaid: Double,
        totCl: Double
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(totalRowBg)
        }
        val avgR = if (totKgs > 0.005) totPur / totKgs else 0.0
        row.addView(makeGridCell("GRAND TOTAL", 140, Gravity.START, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtMoney(totOp), 84, Gravity.END, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(totLoads.toString(), 58, Gravity.CENTER, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtQty(totKgs), 82, Gravity.END, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtMoney(avgR), 74, Gravity.END, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtMoney(totPur), 94, Gravity.END, true, headerBlue))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtMoney(totPaid), 88, Gravity.END, true, Color.parseColor("#15803D")))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtMoney(totCl), 94, Gravity.END, true, Color.parseColor("#B91C1C")))
        return row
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

    private fun buildCustomerOutHeaderRow(): LinearLayout {
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(navyDark)
        }
        val hdrColor = Color.WHITE
        val divCol = Color.parseColor("#334155")
        headerRow.addView(makeGridCell("Customer Name", 145, Gravity.START, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Op. Bal", 84, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Sales", 84, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Income", 84, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Discount", 76, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Cl. Bal", 92, Gravity.END, true, hdrColor))
        addVerticalDivider(headerRow, divCol)
        headerRow.addView(makeGridCell("Phone No", 105, Gravity.CENTER, true, hdrColor))
        return headerRow
    }

    private fun buildCustomerOutDataRow(item: CustomerOutRow, rowIndex: Int): LinearLayout {
        val rowBg = if (rowIndex % 2 == 1) rowAltBg else cardWhite
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(rowBg)
        }
        row.addView(makeGridCell(item.customerName, 145, Gravity.START, true, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtMoney(item.opBal), 84, Gravity.END, false, textDark))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtMoney(item.todaySales), 84, Gravity.END, false, headerBlue))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtMoney(item.todayIncome), 84, Gravity.END, false, Color.parseColor("#15803D")))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtMoney(item.todayDiscount), 76, Gravity.END, false, textMuted))
        addVerticalDivider(row)
        row.addView(makeGridCell(fmtMoney(item.closingBal), 92, Gravity.END, true, Color.parseColor("#B91C1C")))
        addVerticalDivider(row)
        row.addView(makeGridCell(item.phone.ifEmpty { "-" }, 105, Gravity.CENTER, false, textDark))
        return row
    }

    private fun buildCustomerOutTotalRow(
        totOp: Double,
        totSal: Double,
        totInc: Double,
        totDisc: Double,
        totCl: Double
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(totalRowBg)
        }
        row.addView(makeGridCell("GRAND TOTAL", 145, Gravity.START, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtMoney(totOp), 84, Gravity.END, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtMoney(totSal), 84, Gravity.END, true, headerBlue))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtMoney(totInc), 84, Gravity.END, true, Color.parseColor("#15803D")))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtMoney(totDisc), 76, Gravity.END, true, navyDark))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell(fmtMoney(totCl), 92, Gravity.END, true, Color.parseColor("#B91C1C")))
        addVerticalDivider(row, headerBlue)
        row.addView(makeGridCell("-", 105, Gravity.CENTER, true, navyDark))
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
        if (activeReportType == "MONTHLY_REPORT") {
            val mIdx = spMonthFilter.selectedItemPosition
            val yearInt = yearOptions[spYearFilter.selectedItemPosition].toInt()
            val selectedItem = spItemFilter.selectedItem?.toString() ?: "All Items"
            renderMonthlyReport(mIdx + 1, monthNames[mIdx], yearInt, selectedItem)
            return
        }

        val pos = spParty.selectedItemPosition
        val defaultAll = if (isSupplierMode()) "All Suppliers" else "All Customers"
        val selected = partyNames.getOrNull(pos) ?: defaultAll

        when (activeReportType) {
            "DAY_SALES" -> {
                val selectedItem = spItemFilter.selectedItem?.toString() ?: "All Items"
                renderDailySalesReport(selected, selectedItem)
            }
            "SUPPLIER_SUMMARY" -> renderSupplierLedgerSummary(selected)
            "PURCHASE_DATEWISE" -> {
                val selectedItem = spItemFilter.selectedItem?.toString() ?: "All Items"
                renderPurchaseReport(selected, selectedItem)
            }
            "CUSTOMER_OUTSTANDING" -> renderCustomerOutstandingReport(selected)
            else -> renderCustomerLedgerStatement(selected)
        }
    }

    private fun loadPartyDropdownOnly() {
        partyNames.clear()
        partyOpeningBal.clear()
        partyNameToId.clear()

        llGridHeaderContainer.removeAllViews()
        when (activeReportType) {
            "MONTHLY_REPORT", "PURCHASE_DATEWISE" -> llGridHeaderContainer.addView(buildPurchaseHeaderRow())
            "DAY_SALES" -> llGridHeaderContainer.addView(buildDaySalesHeaderRow())
            "SUPPLIER_SUMMARY" -> llGridHeaderContainer.addView(buildSupplierSummaryHeaderRow())
            "CUSTOMER_OUTSTANDING" -> llGridHeaderContainer.addView(buildCustomerOutHeaderRow())
            else -> llGridHeaderContainer.addView(buildCustomerHeaderRow())
        }

        llGridRowsContainer.removeAllViews()
        llGridRowsContainer.addView(TextView(this).apply {
            text = "Select filters above and tap SUBMIT to load report."
            textSize = 13f
            setTextColor(textMuted)
            setPadding(dp(12), dp(16), dp(12), dp(16))
        })

        if (activeReportType == "MONTHLY_REPORT") {
            loadFilterItemsDropdown()
            return
        }

        val allLabel = if (isSupplierMode()) "All Suppliers" else "All Customers"
        partyNames.add(allLabel)
        if (!isSupplierMode()) {
            partyNames.add("Cash")
            partyOpeningBal["cash"] = 0.0
        }

        val collectionName = if (isSupplierMode()) "suppliers" else "customers"

        db.collection(collectionName).get().addOnSuccessListener { snap ->
            val fetchedNames = ArrayList<String>()
            var allOpeningSum = 0.0

            for (doc in snap.documents) {
                val nm = safeString(doc, "name", "customerName", "supplierName", "partyName")
                if (nm.isNotEmpty()) {
                    if (nm.equals("Cash", ignoreCase = true) && !isSupplierMode()) continue
                    if (!fetchedNames.any { it.equals(nm, ignoreCase = true) }) {
                        fetchedNames.add(nm)
                    }
                    val opBal = safeDouble(doc, "openingBalance", "opbal", "opBal")
                    partyOpeningBal[nm.lowercase(Locale.getDefault())] = opBal
                    partyNameToId[nm.lowercase(Locale.getDefault())] = doc.id
                    allOpeningSum += opBal
                }
            }

            val txnCol = if (isSupplierMode()) "purchases" else "sales"
            db.collection(txnCol).get().addOnSuccessListener { txnSnap ->
                for (d in txnSnap.documents) {
                    val nm = if (isSupplierMode()) {
                        safeString(d, "supplierName", "name", "partyName")
                    } else {
                        safeString(d, "customerName", "name", "partyName")
                    }
                    if (nm.isEmpty()) continue
                    if (nm.equals("Cash", ignoreCase = true) && !isSupplierMode()) continue
                    if (!fetchedNames.any { it.equals(nm, ignoreCase = true) }) {
                        fetchedNames.add(nm)
                    }
                    val cId = safeString(d, if (isSupplierMode()) "supplierId" else "customerId")
                    if (cId.isNotEmpty() && !partyNameToId.containsKey(nm.lowercase(Locale.getDefault()))) {
                        partyNameToId[nm.lowercase(Locale.getDefault())] = cId
                    }
                }

                fetchedNames.sortBy { it.lowercase(Locale.getDefault()) }
                partyNames.clear()
                partyNames.add(allLabel)
                if (!isSupplierMode()) {
                    partyNames.add("Cash")
                }
                partyNames.addAll(fetchedNames)
                partyOpeningBal[allLabel.lowercase(Locale.getDefault())] = allOpeningSum

                spParty.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, partyNames)
            }
        }

        if (hasItemDropdown()) {
            loadFilterItemsDropdown()
        }
    }

    private fun loadFilterItemsDropdown() {
        val uniqueItems = LinkedHashSet<String>()
        uniqueItems.add("All Items")
        uniqueItems.add("COCONUT")
        uniqueItems.add("Onion")
        uniqueItems.add("Tomato")
        uniqueItems.add("Potato")

        filterItemNames.clear()
        filterItemNames.addAll(uniqueItems)
        spItemFilter.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, filterItemNames)

        db.collection("items").get().addOnSuccessListener { itemSnap ->
            for (d in itemSnap.documents) {
                val nm = safeString(d, "itemName", "name")
                if (nm.isNotEmpty() && !uniqueItems.any { it.equals(nm, ignoreCase = true) }) {
                    uniqueItems.add(nm)
                }
            }
            val sourceCol = if (activeReportType == "DAY_SALES") "sales" else "purchases"
            db.collection(sourceCol).get().addOnSuccessListener { txnSnap ->
                for (d in txnSnap.documents) {
                    val itemsList = d.get("items") as? List<*>
                    if (!itemsList.isNullOrEmpty()) {
                        for (entry in itemsList) {
                            val map = entry as? Map<*, *> ?: continue
                            val nm = map["itemName"]?.toString()?.trim().orEmpty()
                            if (nm.isNotEmpty() && !uniqueItems.any { it.equals(nm, ignoreCase = true) }) {
                                uniqueItems.add(nm)
                            }
                        }
                    } else {
                        val nm = safeString(d, "itemName")
                        if (nm.isNotEmpty() && !uniqueItems.any { it.equals(nm, ignoreCase = true) }) {
                            uniqueItems.add(nm)
                        }
                    }
                }
                val sortedOthers = uniqueItems.filter { !it.equals("All Items", true) }
                    .sortedBy { it.lowercase(Locale.getDefault()) }
                filterItemNames.clear()
                filterItemNames.add("All Items")
                filterItemNames.addAll(sortedOthers)
                spItemFilter.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, filterItemNames)
            }
        }
    }

    // =========================================================================
    // RENDER MONTHLY REPORT (PURCHASE LIST -> SALES -> PROFIT -> CATEGORY EXPENSES -> FINAL P/L)
    // =========================================================================
    private fun renderMonthlyReport(targetMonth: Int, monthName: String, targetYear: Int, selectedItem: String) {
        btnSubmitReport.isEnabled = false
        llGridHeaderContainer.removeAllViews()
        llGridHeaderContainer.addView(buildPurchaseHeaderRow())
        llGridRowsContainer.removeAllViews()
        llGridRowsContainer.addView(TextView(this).apply {
            text = "Loading Monthly Report for $monthName $targetYear ($selectedItem)..."
            textSize = 13f
            setTextColor(textMuted)
            setPadding(dp(12), dp(14), dp(12), dp(14))
        })

        val isAllItems = selectedItem.equals("All Items", ignoreCase = true)

        db.collection("purchases").get().addOnSuccessListener { purSnap ->
            val rows = ArrayList<PurchaseGridRow>()
            var sumGross = 0.0
            var sumKudumi = 0.0
            var sumKeethu = 0.0
            var sumNetKgs = 0.0
            var totalPurchaseAmt = 0.0

            for (d in purSnap.documents) {
                val mInfo = extractDateMonthYear(d) ?: continue
                val (dtStr, m, y) = mInfo
                if (m != targetMonth || y != targetYear) continue
                val (_, dtMs) = parseFlexibleDate(d)

                val sup = safeString(d, "supplierName", "name", "partyName").ifEmpty { "Supplier" }
                val billNo = safeString(d, "billNo", "slipNo", "purchaseNo")
                val billInt = extractNumberInt(billNo)

                val itemsList = d.get("items") as? List<*>
                if (!itemsList.isNullOrEmpty()) {
                    for (entry in itemsList) {
                        val map = entry as? Map<*, *> ?: continue
                        val itmName = map["itemName"]?.toString()?.trim().orEmpty().ifEmpty { "COCONUT" }
                        if (!isAllItems && !itmName.equals(selectedItem, ignoreCase = true)) continue

                        val amt = (map["amount"] as? Number)?.toDouble() ?: safeDouble(d, "grandTotal", "amount")
                        val netKgs = (map["kgs"] as? Number)?.toDouble()
                            ?: (map["netKgs"] as? Number)?.toDouble()
                            ?: safeDouble(d, "totalKgs", "kgs")
                        val grossKgs = ((map["grossKgs"] as? Number)?.toDouble()
                            ?: safeDouble(d, "grossKgs")).let { if (it > 0.0) it else netKgs }
                        val kudumi = (map["kudumiKgs"] as? Number)?.toDouble() ?: safeDouble(d, "kudumiKgs")
                        val keethu = (map["keethuKgs"] as? Number)?.toDouble() ?: safeDouble(d, "keethuKgs")
                        val rate = (map["ratePerKg"] as? Number)?.toDouble() ?: safeDouble(d, "rate")
                        val cocoNos = (map["coconutNos"] as? Number)?.toInt() ?: (map["nos"] as? Number)?.toInt() ?: 0
                        val bags = (map["bags"] as? Number)?.toInt() ?: 0
                        val nosOrBagsLabel = if (itmName.equals("COCONUT", true) && cocoNos > 0) "$cocoNos Nos" else if (bags > 0) "$bags Bags" else "-"

                        sumGross += grossKgs
                        sumKudumi += kudumi
                        sumKeethu += keethu
                        sumNetKgs += netKgs
                        totalPurchaseAmt += amt

                        rows.add(
                            PurchaseGridRow(
                                dateStr = dtStr, dateMs = dtMs, billNoInt = billInt,
                                supplierName = sup, itemName = itmName, nosOrBagsStr = nosOrBagsLabel,
                                grossQty = grossKgs, kudumi = kudumi, keethu = keethu,
                                netKgs = netKgs, rate = rate, amount = amt
                            )
                        )
                    }
                } else {
                    val itmName = safeString(d, "itemName").ifEmpty { "COCONUT" }
                    if (!isAllItems && !itmName.equals(selectedItem, ignoreCase = true)) continue

                    val amt = safeDouble(d, "grandTotal", "amount")
                    val netKgs = safeDouble(d, "totalKgs", "kgs", "netKgs", "qty")
                    val grossKgs = safeDouble(d, "grossKgs").let { if (it > 0.0) it else netKgs }
                    val kudumi = safeDouble(d, "kudumiKgs")
                    val keethu = safeDouble(d, "keethuKgs")
                    val rate = safeDouble(d, "rate", "ratePerKg")
                    val cocoNos = safeDouble(d, "coconutNos", "totalCoconutNos", "nos").toInt()
                    val bags = safeDouble(d, "totalBags", "bags").toInt()
                    val nosOrBagsLabel = if (itmName.equals("COCONUT", true) && cocoNos > 0) "$cocoNos Nos" else if (bags > 0) "$bags Bags" else "-"

                    sumGross += grossKgs
                    sumKudumi += kudumi
                    sumKeethu += keethu
                    sumNetKgs += netKgs
                    totalPurchaseAmt += amt

                    rows.add(
                        PurchaseGridRow(
                            dateStr = dtStr, dateMs = dtMs, billNoInt = billInt,
                            supplierName = sup, itemName = itmName, nosOrBagsStr = nosOrBagsLabel,
                            grossQty = grossKgs, kudumi = kudumi, keethu = keethu,
                            netKgs = netKgs, rate = rate, amount = amt
                        )
                    )
                }
            }

            rows.sortWith(compareBy<PurchaseGridRow> { it.dateMs }.thenBy { it.billNoInt })

            db.collection("sales").get().addOnSuccessListener { salSnap ->
                var totalSalesAmt = 0.0
                var totalSalesKgs = 0.0

                for (d in salSnap.documents) {
                    val mInfo = extractDateMonthYear(d) ?: continue
                    val (_, m, y) = mInfo
                    if (m != targetMonth || y != targetYear) continue
                    val itmName = safeString(d, "itemName").ifEmpty { "COCONUT" }
                    if (!isAllItems && !itmName.equals(selectedItem, ignoreCase = true)) continue

                    totalSalesAmt += safeDouble(d, "grandTotal", "amount", "totalAmount")
                    totalSalesKgs += safeDouble(d, "qtyKgs", "kgs", "netKgs", "qty")
                }

                fun finishMonthlyWithExpenses(expDocs: List<DocumentSnapshot>) {
                    btnSubmitReport.isEnabled = true
                    val catMap = TreeMap<String, MutableMap<String, Double>>()
                    var totalExpenses = 0.0

                    for (doc in expDocs) {
                        val mInfo = extractDateMonthYear(doc) ?: continue
                        val (_, m, y) = mInfo
                        if (m != targetMonth || y != targetYear) continue

                        val type = safeString(doc, "type", "entryType").ifEmpty { "Expense" }
                        if (type.equals("Income", ignoreCase = true)) continue

                        val amt = safeDouble(doc, "amount", "expenseAmount")
                        if (amt <= 0.0) continue

                        val cat = safeString(doc, "category").ifEmpty { "Other Expenses" }
                        val itemLbl = extractExpenseItemLabel(doc, cat)
                        val inner = catMap.getOrPut(cat) { TreeMap() }
                        inner[itemLbl] = (inner[itemLbl] ?: 0.0) + amt
                        totalExpenses += amt
                    }

                    val grossProfit = totalPurchaseAmt - totalSalesAmt
                    val finalProfitLoss = grossProfit - totalExpenses

                    llGridRowsContainer.removeAllViews()

                    if (rows.isEmpty()) {
                        llGridRowsContainer.addView(TextView(this).apply {
                            text = "No purchase records found for $monthName $targetYear ($selectedItem)."
                            textSize = 13f
                            setTextColor(textMuted)
                            setPadding(dp(12), dp(12), dp(12), dp(12))
                        })
                    } else {
                        rows.forEachIndexed { idx, rowItem ->
                            llGridRowsContainer.addView(buildPurchaseDataRow(rowItem, idx))
                            llGridRowsContainer.addView(View(this).apply {
                                setBackgroundColor(borderGray)
                                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
                            })
                        }
                        llGridRowsContainer.addView(buildPurchaseTotalRow(sumGross, sumKudumi, sumKeethu, sumNetKgs, totalPurchaseAmt))
                    }

                    // Helper to append clean summary lines below purchase table
                    fun addMonthlySummaryLine(label: String, value: String, bold: Boolean = false, bg: Int = cardWhite, colorHex: Int = textDark) {
                        val r = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL
                            setBackgroundColor(bg)
                            setPadding(dp(10), dp(8), dp(10), dp(8))
                        }
                        r.addView(TextView(this).apply {
                            text = label
                            textSize = 13f
                            setTextColor(colorHex)
                            if (bold) setTypeface(null, Typeface.BOLD)
                            layoutParams = LinearLayout.LayoutParams(dp(420), LinearLayout.LayoutParams.WRAP_CONTENT)
                        })
                        r.addView(TextView(this).apply {
                            text = value
                            textSize = 13f
                            gravity = Gravity.END
                            setTextColor(colorHex)
                            setTypeface(null, if (bold) Typeface.BOLD else Typeface.NORMAL)
                            layoutParams = LinearLayout.LayoutParams(dp(180), LinearLayout.LayoutParams.WRAP_CONTENT)
                        })
                        llGridRowsContainer.addView(r)
                        llGridRowsContainer.addView(View(this).apply {
                            setBackgroundColor(borderGray)
                            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
                        })
                    }

                    addMonthlySummaryLine("MONTHLY SALES SUMMARY ($monthName $targetYear)", "", true, navyDark, Color.WHITE)
                    addMonthlySummaryLine("Total Purchase Amount", "Rs. ${fmtMoney(totalPurchaseAmt)}", true)
                    addMonthlySummaryLine("Total Sales Amount (${fmtQty(totalSalesKgs)} Kgs)", "Rs. ${fmtMoney(totalSalesAmt)}", true, rowAltBg, Color.parseColor("#15803D"))
                    addMonthlySummaryLine("Purchase − Sales (Gross Profit / Loss)", "Rs. ${fmtMoney(grossProfit)}", true, totalRowBg, headerBlue)

                    addMonthlySummaryLine("EXPENSES (CATEGORY-WISE)", "", true, navyDark, Color.WHITE)
                    val expRowsForPdf = ArrayList<List<String>>()
                    for ((catName, innerMap) in catMap) {
                        var catSub = 0.0
                        addMonthlySummaryLine("▸ $catName", "", true, rowAltBg, navyDark)
                        expRowsForPdf.add(listOf("▸ $catName", ""))
                        for ((itemLbl, amt) in innerMap) {
                            catSub += amt
                            addMonthlySummaryLine("    $itemLbl", "Rs. ${fmtMoney(amt)}", false, cardWhite, textDark)
                            expRowsForPdf.add(listOf("    $itemLbl", fmtMoney(amt)))
                        }
                        addMonthlySummaryLine("  Subtotal ($catName)", "Rs. ${fmtMoney(catSub)}", true, rowAltBg, Color.parseColor("#B45309"))
                        expRowsForPdf.add(listOf("  Subtotal ($catName)", fmtMoney(catSub)))
                    }
                    if (catMap.isEmpty()) {
                        addMonthlySummaryLine("No expenses recorded", "Rs. 0.00")
                        expRowsForPdf.add(listOf("No expenses recorded", "0.00"))
                    }
                    addMonthlySummaryLine("TOTAL EXPENSES", "Rs. ${fmtMoney(totalExpenses)}", true, totalRowBg, Color.parseColor("#B45309"))
                    expRowsForPdf.add(listOf("TOTAL EXPENSES", fmtMoney(totalExpenses)))

                    val plColor = if (finalProfitLoss >= 0.0) Color.parseColor("#14532D") else Color.parseColor("#B91C1C")
                    val plBg = if (finalProfitLoss >= 0.0) Color.parseColor("#DCFCE7") else Color.parseColor("#FEE2E2")
                    addMonthlySummaryLine("FINAL PROFIT / LOSS (Gross − Total Expenses)", "Rs. ${fmtMoney(finalProfitLoss)}", true, plBg, plColor)

                    tvSummaryOpening.text = fmtMoney(totalPurchaseAmt)
                    tvSummarySalesOrPur.text = fmtMoney(totalSalesAmt)
                    tvSummaryReceivedOrPaid.text = fmtMoney(totalExpenses)
                    tvSummaryClosing.text = fmtMoney(finalProfitLoss)

                    buildMonthlyReportPdfHtml(
                        monthName = monthName,
                        yearInt = targetYear,
                        selectedItem = selectedItem,
                        purchaseRows = rows,
                        sumGross = sumGross,
                        sumKudumi = sumKudumi,
                        sumKeethu = sumKeethu,
                        sumNetKgs = sumNetKgs,
                        totalPurchase = totalPurchaseAmt,
                        totalSales = totalSalesAmt,
                        totalSalesKgs = totalSalesKgs,
                        grossProfit = grossProfit,
                        expRows = expRowsForPdf,
                        totalExpenses = totalExpenses,
                        finalPl = finalProfitLoss
                    )
                }

                db.collection("expenses_income").get().addOnSuccessListener { eiSnap ->
                    if (!eiSnap.isEmpty) {
                        finishMonthlyWithExpenses(eiSnap.documents)
                    } else {
                        db.collection("expenses").get().addOnSuccessListener { eSnap ->
                            finishMonthlyWithExpenses(eSnap.documents)
                        }
                    }
                }.addOnFailureListener {
                    db.collection("expenses").get().addOnSuccessListener { eSnap ->
                        finishMonthlyWithExpenses(eSnap.documents)
                    }
                }
            }
        }
    }

    // =========================================================================
    // RENDER 0: DAILY SALES REPORT
    // =========================================================================
    private fun renderDailySalesReport(selectedCustomer: String, selectedItem: String) {
        btnSubmitReport.isEnabled = false
        llGridRowsContainer.removeAllViews()
        llGridRowsContainer.addView(TextView(this).apply {
            text = "Loading daily sales report..."
            textSize = 13f
            setTextColor(textMuted)
            setPadding(dp(12), dp(14), dp(12), dp(14))
        })

        val isAllCust = selectedCustomer.equals("All Customers", ignoreCase = true)
        val isAllItems = selectedItem.equals("All Items", ignoreCase = true)
        val selectedBaseAlias = baseAliasKey(selectedCustomer)

        db.collection("sales").get().addOnSuccessListener { salSnap ->
            btnSubmitReport.isEnabled = true
            val rows = ArrayList<DaySalesGridRow>()

            for (d in salSnap.documents) {
                val rawCust = safeString(d, "customerName", "name", "partyName").ifEmpty { "Cash" }
                val rowIsCash = rawCust.equals("Cash", ignoreCase = true)

                if (!isAllCust) {
                    val exactMatch = rawCust.equals(selectedCustomer, ignoreCase = true)
                    val aliasMatch = !rowIsCash && selectedBaseAlias.isNotEmpty() &&
                        baseAliasKey(rawCust) == selectedBaseAlias
                    if (!exactMatch && !aliasMatch) continue
                }

                val (dtStr, dtMs) = parseFlexibleDate(d)
                if (dtMs > 0L && (dtMs < fromDateMs || dtMs > toDateMs)) continue

                val itmName = safeString(d, "itemName").ifEmpty { "COCONUT" }
                if (!isAllItems && !itmName.equals(selectedItem, ignoreCase = true)) continue

                val billNo = safeString(d, "billNo", "salesNo", "invoiceNo")
                val billInt = extractNumberInt(billNo)
                val qty = safeDouble(d, "qtyKgs", "kgs", "netKgs", "qty", "quantity")
                val rate = safeDouble(d, "rate", "price")
                val amt = safeDouble(d, "grandTotal", "amount", "totalAmount")

                var cash = safeDouble(d, "cash", "cashAmt", "cashAmount")
                var gpay = safeDouble(d, "gpay", "gpayAmt", "upi", "upiAmount")
                var credit = safeDouble(d, "credit", "creditAmt", "creditAmount", "balance")

                if (rowIsCash) {
                    credit = 0.0
                    if (cash <= 0.0 && gpay <= 0.0 && amt > 0.0) {
                        val mode = safeString(d, "paymentMode", "payMode", "paymentTag").uppercase(Locale.getDefault())
                        if (mode.contains("GPAY") || mode.contains("UPI")) gpay = amt else cash = amt
                    }
                } else if (cash == 0.0 && gpay == 0.0 && credit == 0.0 && amt > 0.0) {
                    val mode = safeString(d, "paymentMode", "payMode", "paymentTag").uppercase(Locale.getDefault())
                    when {
                        mode.contains("GPAY") || mode.contains("UPI") -> gpay = amt
                        mode.contains("CREDIT") -> credit = amt
                        else -> cash = amt
                    }
                }

                val cashPerson = safeString(d, "cashPersonName", "personName")
                val displayCust = if (rowIsCash && cashPerson.isNotEmpty()) "Cash ($cashPerson)" else rawCust
                val qual = safeString(d, "qualityCategory", "coconutType")
                val displayItem = if (itmName.equals("COCONUT", true) && qual.isNotEmpty() && !qual.equals("Standard", true)) {
                    "$itmName ($qual)"
                } else itmName

                rows.add(DaySalesGridRow(dtStr, dtMs, billNo, billInt, displayCust, displayItem, qty, rate, amt, cash, gpay, credit))
            }

            rows.sortWith(compareBy<DaySalesGridRow> { it.dateMs }.thenBy { it.billNoInt }.thenBy { it.billNoStr })

            llGridRowsContainer.removeAllViews()
            if (rows.isEmpty()) {
                llGridRowsContainer.addView(TextView(this).apply {
                    text = "No sales bills found for selected date, customer & item."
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
                llGridRowsContainer.addView(buildDaySalesDataRow(rowItem, idx))
                llGridRowsContainer.addView(View(this).apply {
                    setBackgroundColor(borderGray)
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
                })
            }

            if (rows.isNotEmpty()) {
                llGridRowsContainer.addView(buildDaySalesTotalRow(sumQty, sumAmt, sumCash, sumGpay, sumCredit))
            }

            tvSummaryOpening.text = fmtMoney(sumAmt)
            tvSummarySalesOrPur.text = fmtMoney(sumCash)
            tvSummaryReceivedOrPaid.text = fmtMoney(sumGpay)
            tvSummaryClosing.text = fmtMoney(sumCredit)

            buildDaySalesPdfHtml(selectedCustomer, selectedItem, rows, sumQty, sumAmt, sumCash, sumGpay, sumCredit)
        }
    }

    // =========================================================================
    // RENDER A: SUPPLIER LEDGER SUMMARY
    // =========================================================================
    private fun renderSupplierLedgerSummary(selectedSupplier: String) {
        btnSubmitReport.isEnabled = false
        llGridRowsContainer.removeAllViews()
        llGridRowsContainer.addView(TextView(this).apply {
            text = "Calculating supplier ledger summary..."
            textSize = 13f
            setTextColor(textMuted)
            setPadding(dp(12), dp(14), dp(12), dp(14))
        })

        val isAll = selectedSupplier.equals("All Suppliers", ignoreCase = true)

        db.collection("suppliers").get().addOnSuccessListener { supSnap ->
            db.collection("purchases").get().addOnSuccessListener { purSnap ->
                db.collection("payments").get().addOnSuccessListener { paySnap ->
                    btnSubmitReport.isEnabled = true

                    val displayMap = LinkedHashMap<String, String>()
                    val masterOpMap = HashMap<String, Double>()

                    for (d in supSnap.documents) {
                        val nm = safeString(d, "name", "supplierName", "partyName")
                        if (nm.isEmpty()) continue
                        val key = normName(nm)
                        displayMap[key] = nm
                        masterOpMap[key] = safeDouble(d, "openingBalance", "opbal", "opBal")
                    }

                    val priorPurMap = HashMap<String, Double>()
                    val periodPurMap = HashMap<String, Double>()
                    val periodKgsMap = HashMap<String, Double>()
                    val periodLoadsMap = HashMap<String, Int>()
                    val periodCashPurPaidMap = HashMap<String, Double>()
                    val priorCashPurPaidMap = HashMap<String, Double>()

                    for (d in purSnap.documents) {
                        val nm = safeString(d, "supplierName", "name", "partyName")
                        if (nm.isEmpty()) continue
                        val key = normName(nm)
                        if (!displayMap.containsKey(key)) {
                            displayMap[key] = nm
                            masterOpMap[key] = 0.0
                        }

                        val (_, dtMs) = parseFlexibleDate(d)
                        val amt = safeDouble(d, "grandTotal", "amount")
                        val pMode = safeString(d, "payMode", "paymentMode")
                        val isCashPur = pMode.equals("Cash", ignoreCase = true)

                        var netKgs = 0.0
                        val itemsList = d.get("items") as? List<*>
                        if (!itemsList.isNullOrEmpty()) {
                            for (entry in itemsList) {
                                val m = entry as? Map<*, *> ?: continue
                                netKgs += (m["kgs"] as? Number)?.toDouble() ?: (m["netKgs"] as? Number)?.toDouble() ?: 0.0
                            }
                        } else {
                            netKgs = safeDouble(d, "totalKgs", "netKgs", "kgs", "qty")
                        }

                        if (fromDateMs > 0L && dtMs > 0L && dtMs < fromDateMs) {
                            priorPurMap[key] = (priorPurMap[key] ?: 0.0) + amt
                            if (isCashPur) priorCashPurPaidMap[key] = (priorCashPurPaidMap[key] ?: 0.0) + amt
                            continue
                        }
                        if (dtMs > 0L && dtMs > toDateMs) continue

                        periodPurMap[key] = (periodPurMap[key] ?: 0.0) + amt
                        periodKgsMap[key] = (periodKgsMap[key] ?: 0.0) + netKgs
                        periodLoadsMap[key] = (periodLoadsMap[key] ?: 0) + 1
                        if (isCashPur) periodCashPurPaidMap[key] = (periodCashPurPaidMap[key] ?: 0.0) + amt
                    }

                    val priorPayMap = HashMap<String, Double>()
                    val periodPayMap = HashMap<String, Double>()

                    for (d in paySnap.documents) {
                        val nm = safeString(d, "supplierName", "name", "partyName")
                        if (nm.isEmpty()) continue
                        val key = normName(nm)
                        if (!displayMap.containsKey(key)) {
                            displayMap[key] = nm
                            masterOpMap[key] = 0.0
                        }

                        val (_, dtMs) = parseFlexibleDate(d)
                        val settled = safeDouble(d, "totalSettled").let {
                            if (it > 0.0) it else (safeDouble(d, "amount") + safeDouble(d, "discount"))
                        }

                        if (fromDateMs > 0L && dtMs > 0L && dtMs < fromDateMs) {
                            priorPayMap[key] = (priorPayMap[key] ?: 0.0) + settled
                            continue
                        }
                        if (dtMs > 0L && dtMs > toDateMs) continue

                        periodPayMap[key] = (periodPayMap[key] ?: 0.0) + settled
                    }

                    val summaryRows = ArrayList<SupplierSummaryRow>()
                    val sortedKeys = displayMap.keys.sortedBy { displayMap[it]?.lowercase(Locale.getDefault()) ?: "" }

                    var grandOp = 0.0
                    var grandLoads = 0
                    var grandKgs = 0.0
                    var grandPur = 0.0
                    var grandPaid = 0.0
                    var grandCl = 0.0

                    for (key in sortedKeys) {
                        val dispName = displayMap[key] ?: continue
                        if (!isAll && !dispName.equals(selectedSupplier, ignoreCase = true)) continue

                        val mOp = masterOpMap[key] ?: 0.0
                        val pPur = priorPurMap[key] ?: 0.0
                        val pPaid = (priorPayMap[key] ?: 0.0) + (priorCashPurPaidMap[key] ?: 0.0)

                        val effOp = (mOp + pPur - pPaid).coerceAtLeast(0.0)
                        val loads = periodLoadsMap[key] ?: 0
                        val kgs = periodKgsMap[key] ?: 0.0
                        val pur = periodPurMap[key] ?: 0.0
                        val paid = (periodPayMap[key] ?: 0.0) + (periodCashPurPaidMap[key] ?: 0.0)
                        val cl = (effOp + pur - paid).coerceAtLeast(0.0)

                        if (isAll && effOp == 0.0 && loads == 0 && pur == 0.0 && paid == 0.0 && cl == 0.0) continue

                        val avgR = if (kgs > 0.005) pur / kgs else 0.0
                        summaryRows.add(SupplierSummaryRow(dispName, effOp, loads, kgs, avgR, pur, paid, cl))

                        grandOp += effOp
                        grandLoads += loads
                        grandKgs += kgs
                        grandPur += pur
                        grandPaid += paid
                        grandCl += cl
                    }

                    llGridRowsContainer.removeAllViews()
                    if (summaryRows.isEmpty()) {
                        llGridRowsContainer.addView(TextView(this).apply {
                            text = "No supplier ledger records found for selected filter."
                            textSize = 13f
                            setTextColor(textMuted)
                            setPadding(dp(12), dp(16), dp(12), dp(16))
                        })
                    } else {
                        summaryRows.forEachIndexed { idx, r ->
                            llGridRowsContainer.addView(buildSupplierSummaryDataRow(r, idx))
                            llGridRowsContainer.addView(View(this).apply {
                                setBackgroundColor(borderGray)
                                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
                            })
                        }
                        llGridRowsContainer.addView(buildSupplierSummaryTotalRow(grandOp, grandLoads, grandKgs, grandPur, grandPaid, grandCl))
                    }

                    tvSummaryOpening.text = fmtMoney(grandOp)
                    tvSummarySalesOrPur.text = fmtMoney(grandPur)
                    tvSummaryReceivedOrPaid.text = fmtMoney(grandPaid)
                    tvSummaryClosing.text = fmtMoney(grandCl)

                    buildSupplierSummaryPdfHtml(selectedSupplier, summaryRows, grandOp, grandLoads, grandKgs, grandPur, grandPaid, grandCl)
                }
            }
        }
    }

    // =========================================================================
    // RENDER B: CUSTOMER OUTSTANDING REPORT
    // =========================================================================
    private fun renderCustomerOutstandingReport(selectedCustomer: String) {
        btnSubmitReport.isEnabled = false
        llGridRowsContainer.removeAllViews()
        llGridRowsContainer.addView(TextView(this).apply {
            text = "Calculating customer outstanding..."
            textSize = 13f
            setTextColor(textMuted)
            setPadding(dp(12), dp(14), dp(12), dp(14))
        })

        val isAll = selectedCustomer.equals("All Customers", ignoreCase = true)
        val targetDayStart = fromDateMs
        val targetDayEnd = normalizeEndOfDay(fromDateMs)

        db.collection("customers").get().addOnSuccessListener { custSnap ->
            db.collection("sales").get().addOnSuccessListener { salSnap ->
                db.collection("receipts").get().addOnSuccessListener { recSnap ->
                    btnSubmitReport.isEnabled = true

                    val idToCanonical = HashMap<String, String>()
                    val aliasToCanonical = HashMap<String, String>()
                    val displayMap = LinkedHashMap<String, String>()
                    val phoneMap = HashMap<String, String>()
                    val masterOpMap = HashMap<String, Double>()

                    displayMap["cash"] = "Cash"
                    phoneMap["cash"] = ""
                    masterOpMap["cash"] = 0.0

                    for (d in custSnap.documents) {
                        val nm = safeString(d, "name", "customerName")
                        if (nm.isEmpty()) continue
                        val key = normName(nm)
                        if (key == "cash") continue
                        val cKey = "CUST_${d.id}"
                        idToCanonical[d.id] = cKey
                        aliasToCanonical[key] = cKey
                        aliasToCanonical[baseAliasKey(nm)] = cKey

                        displayMap[cKey] = nm
                        val ph = safeString(d, "contact", "phone", "mobile", "contactNo")
                        phoneMap[cKey] = if (ph == "0" || ph == "-") "" else ph
                        masterOpMap[cKey] = safeDouble(d, "opbal", "openingBalance", "opBal")
                    }

                    fun resolveCustKey(docId: String, rawNm: String): String {
                        val eff = rawNm.trim().ifEmpty { "Cash" }
                        val nNm = normName(eff)
                        if (nNm == "cash") return "cash"
                        if (docId.isNotEmpty() && idToCanonical.containsKey(docId)) return idToCanonical[docId]!!
                        if (aliasToCanonical.containsKey(nNm)) {
                            val existing = aliasToCanonical[nNm]!!
                            if (docId.isNotEmpty()) idToCanonical[docId] = existing
                            return existing
                        }
                        val baseKey = baseAliasKey(eff)
                        if (baseKey.isNotEmpty() && aliasToCanonical.containsKey(baseKey)) {
                            val existing = aliasToCanonical[baseKey]!!
                            aliasToCanonical[nNm] = existing
                            if (docId.isNotEmpty()) idToCanonical[docId] = existing
                            return existing
                        }
                        val newKey = "NAME_$nNm"
                        aliasToCanonical[nNm] = newKey
                        if (baseKey.isNotEmpty()) aliasToCanonical[baseKey] = newKey
                        if (docId.isNotEmpty()) idToCanonical[docId] = newKey
                        displayMap[newKey] = eff
                        phoneMap[newKey] = ""
                        masterOpMap[newKey] = 0.0
                        return newKey
                    }

                    val prevSales = HashMap<String, Double>()
                    val prevInc = HashMap<String, Double>()
                    val prevDisc = HashMap<String, Double>()
                    val daySales = HashMap<String, Double>()
                    val dayInc = HashMap<String, Double>()
                    val dayDisc = HashMap<String, Double>()
                    val receiptLinkedRefs = HashSet<String>()

                    for (d in recSnap.documents) {
                        if (isAutoSaleReceipt(d)) continue
                        val (_, dtMs) = parseFlexibleDate(d)
                        if (dtMs > 0L && dtMs > targetDayEnd) continue

                        val linkedBill = safeString(d, "billNo", "saleId").lowercase(Locale.getDefault())
                        if (linkedBill.isNotEmpty()) receiptLinkedRefs.add(linkedBill)

                        val rawAllocs = d.get("billAllocations") as? List<*>
                        if (rawAllocs != null) {
                            for (a in rawAllocs) {
                                val m = a as? Map<*, *> ?: continue
                                val bId = m["billDocId"]?.toString()?.trim()?.lowercase(Locale.getDefault()) ?: ""
                                val bNo = m["billNo"]?.toString()?.trim()?.lowercase(Locale.getDefault()) ?: ""
                                if (bId.isNotEmpty()) receiptLinkedRefs.add(bId)
                                if (bNo.isNotEmpty()) receiptLinkedRefs.add(bNo)
                            }
                        }

                        val key = resolveCustKey(safeString(d, "customerId"), safeString(d, "customerName", "name", "partyName"))
                        val amt = safeDouble(d, "amount", "paidAmount")
                        val disc = safeDouble(d, "discount")

                        if (dtMs > 0L && dtMs < targetDayStart) {
                            prevInc[key] = (prevInc[key] ?: 0.0) + amt
                            prevDisc[key] = (prevDisc[key] ?: 0.0) + disc
                        } else {
                            dayInc[key] = (dayInc[key] ?: 0.0) + amt
                            dayDisc[key] = (dayDisc[key] ?: 0.0) + disc
                        }
                    }

                    for (d in salSnap.documents) {
                        val (_, dtMs) = parseFlexibleDate(d)
                        if (dtMs > 0L && dtMs > targetDayEnd) continue
                        val key = resolveCustKey(safeString(d, "customerId"), safeString(d, "customerName", "name", "partyName"))
                        val tot = safeDouble(d, "grandTotal", "amount", "totalAmount")
                        val billNo = safeString(d, "billNo").lowercase(Locale.getDefault())
                        val alreadyInRec = (billNo.isNotEmpty() && receiptLinkedRefs.contains(billNo)) || receiptLinkedRefs.contains(d.id.lowercase(Locale.getDefault()))

                        val explicitCash = safeDouble(d, "cash", "cashAmt", "cashAmount")
                        val explicitGpay = safeDouble(d, "gpay", "gpayAmt", "upi", "upiAmount")
                        val explicitCredit = safeDouble(d, "credit", "creditAmt", "creditAmount", "balanceAmount")
                        val pMode = safeString(d, "paymentMode", "payMode", "paymentTag")

                        val paidOnBill = when {
                            key == "cash" -> tot
                            alreadyInRec -> 0.0
                            explicitCash > 0.0 || explicitGpay > 0.0 -> (explicitCash + explicitGpay).coerceAtMost(tot)
                            explicitCredit > 0.0 -> (tot - explicitCredit).coerceAtLeast(0.0)
                            pMode.equals("Credit", ignoreCase = true) -> 0.0
                            else -> tot
                        }

                        if (dtMs > 0L && dtMs < targetDayStart) {
                            prevSales[key] = (prevSales[key] ?: 0.0) + tot
                            if (paidOnBill > 0.0) prevInc[key] = (prevInc[key] ?: 0.0) + paidOnBill
                        } else {
                            daySales[key] = (daySales[key] ?: 0.0) + tot
                            if (paidOnBill > 0.0) dayInc[key] = (dayInc[key] ?: 0.0) + paidOnBill
                        }
                    }

                    val selectedCanonical = if (isAll) "" else resolveCustKey(partyNameToId[selectedCustomer.lowercase(Locale.getDefault())] ?: "", selectedCustomer)

                    val outRows = ArrayList<CustomerOutRow>()
                    val sortedKeys = displayMap.keys.sortedWith { k1, k2 ->
                        when {
                            k1 == "cash" -> -1
                            k2 == "cash" -> 1
                            else -> (displayMap[k1] ?: "").compareTo(displayMap[k2] ?: "", ignoreCase = true)
                        }
                    }

                    var grandOp = 0.0
                    var grandSal = 0.0
                    var grandInc = 0.0
                    var grandDisc = 0.0
                    var grandCl = 0.0

                    for (key in sortedKeys) {
                        val dispName = displayMap[key] ?: continue
                        if (!isAll && key != selectedCanonical) continue

                        val op = if (key == "cash") 0.0 else ((masterOpMap[key] ?: 0.0) + (prevSales[key] ?: 0.0) - (prevInc[key] ?: 0.0) - (prevDisc[key] ?: 0.0)).coerceAtLeast(0.0)
                        val sal = daySales[key] ?: 0.0
                        val inc = dayInc[key] ?: 0.0
                        val disc = dayDisc[key] ?: 0.0
                        val cl = if (key == "cash") 0.0 else (op + sal - inc - disc).coerceAtLeast(0.0)

                        if (isAll && op == 0.0 && sal == 0.0 && inc == 0.0 && disc == 0.0 && cl == 0.0) continue

                        outRows.add(CustomerOutRow(dispName, phoneMap[key] ?: "", op, sal, inc, disc, cl))
                        grandOp += op
                        grandSal += sal
                        grandInc += inc
                        grandDisc += disc
                        grandCl += cl
                    }

                    llGridRowsContainer.removeAllViews()
                    if (outRows.isEmpty()) {
                        llGridRowsContainer.addView(TextView(this).apply {
                            text = "No customer outstanding records found."
                            textSize = 13f
                            setTextColor(textMuted)
                            setPadding(dp(12), dp(16), dp(12), dp(16))
                        })
                    } else {
                        outRows.forEachIndexed { idx, r ->
                            llGridRowsContainer.addView(buildCustomerOutDataRow(r, idx))
                            llGridRowsContainer.addView(View(this).apply {
                                setBackgroundColor(borderGray)
                                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
                            })
                        }
                        llGridRowsContainer.addView(buildCustomerOutTotalRow(grandOp, grandSal, grandInc, grandDisc, grandCl))
                    }

                    tvSummaryOpening.text = fmtMoney(grandOp)
                    tvSummarySalesOrPur.text = fmtMoney(grandSal)
                    tvSummaryReceivedOrPaid.text = fmtMoney(grandInc + grandDisc)
                    tvSummaryClosing.text = fmtMoney(grandCl)

                    buildCustomerOutPdfHtml(selectedCustomer, outRows, grandOp, grandSal, grandInc, grandDisc, grandCl)
                }
            }
        }
    }

    // =========================================================================
    // RENDER C: DATE-WISE PURCHASE REPORT
    // =========================================================================
    private fun renderPurchaseReport(selectedSupplier: String, selectedItem: String) {
        btnSubmitReport.isEnabled = false
        llGridRowsContainer.removeAllViews()
        llGridRowsContainer.addView(TextView(this).apply {
            text = "Loading purchase report..."
            textSize = 13f
            setTextColor(textMuted)
            setPadding(dp(12), dp(14), dp(12), dp(14))
        })

        val isAllSup = selectedSupplier.equals("All Suppliers", ignoreCase = true)
        val isAllItems = selectedItem.equals("All Items", ignoreCase = true)
        val masterOpBal = partyOpeningBal[selectedSupplier.lowercase(Locale.getDefault())] ?: 0.0

        db.collection("purchases").get().addOnSuccessListener { purSnap ->
            val rows = ArrayList<PurchaseGridRow>()
            var priorPurchases = 0.0

            for (d in purSnap.documents) {
                val sup = safeString(d, "supplierName", "name", "partyName")
                if (sup.isEmpty()) continue
                if (!isAllSup && !sup.equals(selectedSupplier, ignoreCase = true)) continue

                val (dtStr, dtMs) = parseFlexibleDate(d)
                val billNo = safeString(d, "billNo", "slipNo", "purchaseNo")
                val billInt = extractNumberInt(billNo)

                val itemsList = d.get("items") as? List<*>
                if (!itemsList.isNullOrEmpty()) {
                    for (entry in itemsList) {
                        val map = entry as? Map<*, *> ?: continue
                        val itmName = map["itemName"]?.toString()?.trim().orEmpty().ifEmpty { "COCONUT" }
                        if (!isAllItems && !itmName.equals(selectedItem, ignoreCase = true)) continue

                        val amt = (map["amount"] as? Number)?.toDouble() ?: safeDouble(d, "grandTotal", "amount")
                        if (fromDateMs > 0L && dtMs > 0L && dtMs < fromDateMs) {
                            priorPurchases += amt
                            continue
                        }
                        if (dtMs > 0L && dtMs > toDateMs) continue

                        val netKgs = (map["kgs"] as? Number)?.toDouble() ?: (map["netKgs"] as? Number)?.toDouble() ?: safeDouble(d, "totalKgs", "kgs")
                        val grossKgs = ((map["grossKgs"] as? Number)?.toDouble() ?: safeDouble(d, "grossKgs")).let { if (it > 0.0) it else netKgs }
                        val kudumi = (map["kudumiKgs"] as? Number)?.toDouble() ?: safeDouble(d, "kudumiKgs")
                        val keethu = (map["keethuKgs"] as? Number)?.toDouble() ?: safeDouble(d, "keethuKgs")
                        val rate = (map["ratePerKg"] as? Number)?.toDouble() ?: safeDouble(d, "rate")
                        val cocoNos = (map["coconutNos"] as? Number)?.toInt() ?: (map["nos"] as? Number)?.toInt() ?: 0
                        val bags = (map["bags"] as? Number)?.toInt() ?: 0
                        val nosOrBagsLabel = if (itmName.equals("COCONUT", true) && cocoNos > 0) "$cocoNos Nos" else if (bags > 0) "$bags Bags" else "-"

                        rows.add(PurchaseGridRow(dtStr, dtMs, billInt, sup, itmName, nosOrBagsLabel, grossKgs, kudumi, keethu, netKgs, rate, amt))
                    }
                } else {
                    val itmName = safeString(d, "itemName").ifEmpty { "COCONUT" }
                    if (!isAllItems && !itmName.equals(selectedItem, ignoreCase = true)) continue

                    val amt = safeDouble(d, "grandTotal", "amount")
                    if (fromDateMs > 0L && dtMs > 0L && dtMs < fromDateMs) {
                        priorPurchases += amt
                        continue
                    }
                    if (dtMs > 0L && dtMs > toDateMs) continue

                    val netKgs = safeDouble(d, "totalKgs", "kgs", "netKgs", "qty")
                    val grossKgs = safeDouble(d, "grossKgs").let { if (it > 0.0) it else netKgs }
                    val kudumi = safeDouble(d, "kudumiKgs")
                    val keethu = safeDouble(d, "keethuKgs")
                    val rate = safeDouble(d, "rate", "ratePerKg")
                    val cocoNos = safeDouble(d, "coconutNos", "totalCoconutNos", "nos").toInt()
                    val bags = safeDouble(d, "totalBags", "bags").toInt()
                    val nosOrBagsLabel = if (itmName.equals("COCONUT", true) && cocoNos > 0) "$cocoNos Nos" else if (bags > 0) "$bags Bags" else "-"

                    rows.add(PurchaseGridRow(dtStr, dtMs, billInt, sup, itmName, nosOrBagsLabel, grossKgs, kudumi, keethu, netKgs, rate, amt))
                }
            }

            rows.sortWith(compareBy<PurchaseGridRow> { it.dateMs }.thenBy { it.billNoInt })

            db.collection("payments").get().addOnSuccessListener { paySnap ->
                btnSubmitReport.isEnabled = true
                var totalPaid = 0.0
                var priorPaid = 0.0

                for (pDoc in paySnap.documents) {
                    val sup = safeString(pDoc, "supplierName", "name", "partyName")
                    if (sup.isEmpty()) continue
                    if (!isAllSup && !sup.equals(selectedSupplier, ignoreCase = true)) continue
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
                        text = "No purchase records found for selected date, supplier & item."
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
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
                    })
                }

                if (rows.isNotEmpty()) {
                    llGridRowsContainer.addView(buildPurchaseTotalRow(sumGross, sumKudumi, sumKeethu, sumNetKgs, sumAmt))
                }

                val effectiveOpening = if (!isAllItems) 0.0 else (masterOpBal + priorPurchases - priorPaid).coerceAtLeast(0.0)
                val closingPayable = if (!isAllItems) sumAmt else (effectiveOpening + sumAmt - totalPaid).coerceAtLeast(0.0)
                tvSummaryOpening.text = fmtMoney(effectiveOpening)
                tvSummarySalesOrPur.text = fmtMoney(sumAmt)
                tvSummaryReceivedOrPaid.text = fmtMoney(if (!isAllItems) 0.0 else totalPaid)
                tvSummaryClosing.text = fmtMoney(closingPayable)

                buildPurchasePdfHtml(selectedSupplier, selectedItem, rows, effectiveOpening, sumAmt, if (!isAllItems) 0.0 else totalPaid, closingPayable, sumGross, sumKudumi, sumKeethu, sumNetKgs)
            }
        }
    }

    // =========================================================================
    // RENDER D: CUSTOMER LEDGER STATEMENT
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
        val isCashParty = selectedParty.equals("Cash", ignoreCase = true)
        val selectedLower = selectedParty.lowercase(Locale.getDefault())
        val selectedBaseAlias = baseAliasKey(selectedParty)

        db.collection("customers").get().addOnSuccessListener { custSnap ->
            val idToCanonical = HashMap<String, String>()
            val aliasToCanonical = HashMap<String, String>()
            val canonicalMasterOp = HashMap<String, Double>()

            for (d in custSnap.documents) {
                val nm = safeString(d, "name", "customerName")
                if (nm.isEmpty()) continue
                val nNm = normName(nm)
                if (nNm == "cash") continue
                val cKey = "CUST_${d.id}"
                idToCanonical[d.id] = cKey
                aliasToCanonical[nNm] = cKey
                val bKey = baseAliasKey(nm)
                if (bKey.isNotEmpty()) aliasToCanonical[bKey] = cKey
                canonicalMasterOp[cKey] = safeDouble(d, "openingBalance", "opbal", "opBal")
            }

            fun resolvePartyCanonical(docCustId: String, rawCustName: String): String {
                val eff = rawCustName.trim().ifEmpty { "Cash" }
                val nNm = normName(eff)
                if (nNm == "cash") return "cash"
                if (docCustId.isNotEmpty() && idToCanonical.containsKey(docCustId)) return idToCanonical[docCustId]!!
                if (aliasToCanonical.containsKey(nNm)) {
                    val existing = aliasToCanonical[nNm]!!
                    if (docCustId.isNotEmpty()) idToCanonical[docCustId] = existing
                    return existing
                }
                val bKey = baseAliasKey(eff)
                if (bKey.isNotEmpty() && aliasToCanonical.containsKey(bKey)) {
                    val existing = aliasToCanonical[bKey]!!
                    aliasToCanonical[nNm] = existing
                    if (docCustId.isNotEmpty()) idToCanonical[docCustId] = existing
                    return existing
                }
                val newKey = "NAME_$nNm"
                aliasToCanonical[nNm] = newKey
                if (bKey.isNotEmpty()) aliasToCanonical[bKey] = newKey
                if (docCustId.isNotEmpty()) idToCanonical[docCustId] = newKey
                canonicalMasterOp[newKey] = 0.0
                return newKey
            }

            val selectedIdFromMap = partyNameToId[selectedLower] ?: ""
            val targetCanonical = when {
                isAll -> ""
                isCashParty -> "cash"
                else -> resolvePartyCanonical(selectedIdFromMap, selectedParty)
            }

            fun matchesSelectedCustomer(docCustId: String, rawCustName: String): Boolean {
                if (isAll) return true
                if (isCashParty) return rawCustName.trim().equals("Cash", ignoreCase = true)
                val rowCanonical = resolvePartyCanonical(docCustId, rawCustName)
                if (rowCanonical == targetCanonical) return true
                if (selectedIdFromMap.isNotEmpty() && docCustId == selectedIdFromMap) return true
                val rowBase = baseAliasKey(rawCustName)
                return selectedBaseAlias.isNotEmpty() && rowBase == selectedBaseAlias
            }

            val masterOpBal = when {
                isCashParty -> 0.0
                isAll -> canonicalMasterOp.values.sum()
                else -> canonicalMasterOp[targetCanonical] ?: partyOpeningBal[selectedLower] ?: 0.0
            }

            db.collection("sales").get().addOnSuccessListener { salSnap ->
                val rows = ArrayList<CustomerGridRow>()
                var priorSales = 0.0
                var priorBillPaid = 0.0

                for (d in salSnap.documents) {
                    val rawCust = safeString(d, "customerName", "name", "partyName").ifEmpty { "Cash" }
                    val docCustId = safeString(d, "customerId")
                    val rowIsCash = rawCust.equals("Cash", ignoreCase = true)
                    if (!matchesSelectedCustomer(docCustId, rawCust)) continue

                    val (dtStr, dtMs) = parseFlexibleDate(d)
                    val billNo = safeString(d, "billNo", "salesNo", "invoiceNo")
                    val billInt = extractNumberInt(billNo)
                    val qty = safeDouble(d, "kgs", "qty", "quantity", "netKgs", "qtyKgs")
                    val rate = safeDouble(d, "rate", "price")
                    val amt = safeDouble(d, "amount", "grandTotal", "totalAmount")

                    var cash = safeDouble(d, "cash", "cashAmt", "cashAmount")
                    var gpay = safeDouble(d, "gpay", "gpayAmt", "upi", "upiAmount")
                    var credit = safeDouble(d, "credit", "creditAmt", "creditAmount", "balance")

                    if (rowIsCash) {
                        credit = 0.0
                        if (cash <= 0.0 && gpay <= 0.0 && amt > 0.0) {
                            val mode = safeString(d, "paymentMode", "payMode", "paymentTag").uppercase(Locale.getDefault())
                            if (mode.contains("GPAY") || mode.contains("UPI")) gpay = amt else cash = amt
                        }
                    } else if (cash == 0.0 && gpay == 0.0 && credit == 0.0 && amt > 0.0) {
                        val mode = safeString(d, "paymentMode", "payMode", "paymentTag").uppercase(Locale.getDefault())
                        when {
                            mode.contains("GPAY") || mode.contains("UPI") -> gpay = amt
                            mode.contains("CREDIT") -> credit = amt
                            else -> cash = amt
                        }
                    }

                    if (fromDateMs > 0L && dtMs > 0L && dtMs < fromDateMs) {
                        if (!rowIsCash) {
                            priorSales += amt
                            priorBillPaid += (cash + gpay)
                        }
                        continue
                    }
                    if (dtMs > 0L && dtMs > toDateMs) continue

                    val cashPerson = safeString(d, "cashPersonName", "personName")
                    val displayCust = if (rowIsCash && cashPerson.isNotEmpty()) "Cash ($cashPerson)" else rawCust
                    rows.add(CustomerGridRow(dtStr, dtMs, billNo, billInt, displayCust, qty, rate, amt, cash, gpay, credit, false))
                }

                db.collection("receipts").get().addOnSuccessListener { recSnap ->
                    btnSubmitReport.isEnabled = true
                    var priorSeparateReceipts = 0.0
                    var periodDiscount = 0.0

                    for (d in recSnap.documents) {
                        if (isAutoSaleReceipt(d)) continue
                        val cust = safeString(d, "customerName", "partyName", "name")
                        val docCustId = safeString(d, "customerId")
                        if (cust.isEmpty() && docCustId.isEmpty()) continue
                        if (!matchesSelectedCustomer(docCustId, cust)) continue

                        val (dtStr, dtMs) = parseFlexibleDate(d)
                        val amt = safeDouble(d, "amount", "paidAmount")
                        val disc = safeDouble(d, "discount")

                        if (fromDateMs > 0L && dtMs > 0L && dtMs < fromDateMs) {
                            if (!cust.equals("Cash", ignoreCase = true)) priorSeparateReceipts += (amt + disc)
                            continue
                        }
                        if (dtMs > 0L && dtMs > toDateMs) continue

                        periodDiscount += disc
                        val recNo = safeString(d, "receiptNo", "billNo").ifEmpty { "RCPT" }
                        val mode = safeString(d, "paymentMode", "payMode", "mode").uppercase(Locale.getDefault())
                        val cash = if (mode.contains("GPAY") || mode.contains("UPI")) 0.0 else amt
                        val gpay = if (mode.contains("GPAY") || mode.contains("UPI")) amt else 0.0
                        val dispCust = cust.ifEmpty { selectedParty }

                        rows.add(CustomerGridRow(dtStr, dtMs, recNo, Int.MAX_VALUE - 1, "$dispCust (Receipt)", 0.0, 0.0, 0.0, cash, gpay, -(amt + disc), true))
                    }

                    rows.sortWith(compareBy<CustomerGridRow> { it.dateMs }.thenBy { it.salesNoInt }.thenBy { it.salesNoStr })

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
                            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
                        })
                    }

                    if (rows.isNotEmpty()) {
                        llGridRowsContainer.addView(buildCustomerTotalRow(sumQty, sumAmt, sumCash, sumGpay, sumCredit))
                    }

                    val effectiveOpening = if (isCashParty) 0.0 else (masterOpBal + priorSales - priorBillPaid - priorSeparateReceipts).coerceAtLeast(0.0)
                    val totalPaid = sumCash + sumGpay
                    val closingBal = if (isCashParty) 0.0 else (effectiveOpening + sumAmt - totalPaid - periodDiscount).coerceAtLeast(0.0)

                    tvSummaryOpening.text = fmtMoney(effectiveOpening)
                    tvSummarySalesOrPur.text = fmtMoney(sumAmt)
                    tvSummaryReceivedOrPaid.text = fmtMoney(totalPaid)
                    tvSummaryClosing.text = fmtMoney(closingBal)

                    buildCustomerPdfHtml(selectedParty, rows, effectiveOpening, sumAmt, totalPaid, closingBal, sumQty, sumCash, sumGpay, sumCredit)
                }
            }
        }
    }

    // =========================================================================
    // A4 PDF HTML BUILDERS
    // =========================================================================
    private fun buildMonthlyReportPdfHtml(
        monthName: String,
        yearInt: Int,
        selectedItem: String,
        purchaseRows: List<PurchaseGridRow>,
        sumGross: Double,
        sumKudumi: Double,
        sumKeethu: Double,
        sumNetKgs: Double,
        totalPurchase: Double,
        totalSales: Double,
        totalSalesKgs: Double,
        grossProfit: Double,
        expRows: List<List<String>>,
        totalExpenses: Double,
        finalPl: Double
    ) {
        val purSb = StringBuilder()
        if (purchaseRows.isEmpty()) {
            purSb.append("<tr><td colspan='9' class='c'>No purchase records found</td></tr>")
        } else {
            for (r in purchaseRows) {
                purSb.append(
                    "<tr>" +
                        "<td class='l'>${r.dateStr}</td>" +
                        "<td class='l'>${r.supplierName}</td>" +
                        "<td class='l'>${r.itemName}</td>" +
                        "<td>${fmtQty(r.grossQty)}</td>" +
                        "<td>${fmtQty(r.kudumi)}</td>" +
                        "<td>${fmtQty(r.keethu)}</td>" +
                        "<td>${fmtQty(r.netKgs)}</td>" +
                        "<td>${fmtMoney(r.rate)}</td>" +
                        "<td style='font-weight:bold;'>${fmtMoney(r.amount)}</td>" +
                        "</tr>"
                )
            }
            purSb.append(
                "<tr class='tot'>" +
                    "<td colspan='3' class='l'>GRAND TOTAL</td>" +
                    "<td>${fmtQty(sumGross)}</td>" +
                    "<td>${fmtQty(sumKudumi)}</td>" +
                    "<td>${fmtQty(sumKeethu)}</td>" +
                    "<td>${fmtQty(sumNetKgs)}</td>" +
                    "<td>-</td>" +
                    "<td>${fmtMoney(totalPurchase)}</td>" +
                    "</tr>"
            )
        }

        val expSb = StringBuilder()
        for (er in expRows) {
            val isTot = er[0] == "TOTAL EXPENSES"
            val cls = if (isTot) " class='tot'" else ""
            expSb.append("<tr$cls><td class='l'>${er[0]}</td><td>${er[1]}</td></tr>")
        }

        lastGeneratedPdfHtml = """
            <html>
            <head>
            <style>
                * { box-sizing: border-box; }
                @page { size: A4 portrait; margin: 5mm; }
                body { font-family: Arial, sans-serif; color: #000; margin: 0; padding: 0; font-size: 10.5px; }
                .center { text-align: center; }
                h1 { font-size: 18px; margin: 0; }
                h2 { font-size: 11.5px; margin: 2px 0; }
                h3 { font-size: 13.5px; margin: 4px 0 6px 0; text-decoration: underline; }
                table.grid { width: 100%; border-collapse: collapse; margin-bottom: 8px; }
                table.grid th, table.grid td { border: 1px solid #000; padding: 3.5px 4px; text-align: right; }
                table.grid th { background: #E0E0E0; text-align: center; font-weight: bold; }
                td.l { text-align: left !important; }
                td.c { text-align: center !important; }
                tr.tot td { background: #DBEAFE; font-weight: bold; border-top: 2px solid #000; border-bottom: 2px solid #000; }
                .final-box { border: 2px solid #000; padding: 8px; text-align: center; font-size: 14px; font-weight: bold; background: #DCFCE7; }
            </style>
            </head>
            <body>
                <div class="center">
                    <h1>THIRUVENI COCONUTS</h1>
                    <h2>SHOP NO B98, PERIYAR VEGETABLE MARKET, KOYAMBEDU</h2>
                    <h3>MONTHLY REPORT: $monthName $yearInt &nbsp;|&nbsp; ITEM: $selectedItem</h3>
                </div>
                <table class="grid">
                    <thead>
                        <tr><th colspan="9">1. TOTAL PURCHASE LIST</th></tr>
                        <tr>
                            <th>Date</th><th>Supplier Name</th><th>Item</th>
                            <th>Qty</th><th>Kudumi</th><th>Keethu</th>
                            <th>Net Kgs</th><th>Rate</th><th>Amount</th>
                        </tr>
                    </thead>
                    <tbody>$purSb</tbody>
                </table>
                <table class="grid">
                    <thead><tr><th colspan="2">2. MONTHLY SALES &amp; GROSS PROFIT</th></tr></thead>
                    <tbody>
                        <tr><td class="l">Total Purchase Amount</td><td>Rs. ${fmtMoney(totalPurchase)}</td></tr>
                        <tr><td class="l">Total Sales Amount (${fmtQty(totalSalesKgs)} Kgs)</td><td>Rs. ${fmtMoney(totalSales)}</td></tr>
                        <tr class="tot"><td class="l">Purchase &minus; Sales (Gross Profit / Loss)</td><td>Rs. ${fmtMoney(grossProfit)}</td></tr>
                    </tbody>
                </table>
                <table class="grid">
                    <thead><tr><th colspan="2">3. EXPENSES (CATEGORY-WISE)</th></tr></thead>
                    <tbody>$expSb</tbody>
                </table>
                <div class="final-box">
                    FINAL PROFIT / LOSS : Rs. ${fmtMoney(finalPl)}
                </div>
            </body>
            </html>
        """.trimIndent()
    }

    private fun buildDaySalesPdfHtml(selectedCustomer: String, selectedItem: String, rows: List<DaySalesGridRow>, sumQty: Double, sumAmt: Double, sumCash: Double, sumGpay: Double, sumCredit: Double) {
        val fromStr = etFromDate.text.toString()
        val toStr = etToDate.text.toString()
        val bodyHtml = StringBuilder()
        if (rows.isEmpty()) {
            bodyHtml.append("<tr><td colspan='10' style='text-align:center;'>No sales bills found</td></tr>")
        } else {
            for (r in rows) {
                bodyHtml.append("<tr><td class='l'>${r.dateStr}</td><td class='c'>${r.billNoStr.ifEmpty { "-" }}</td><td class='l'>${r.customerName}</td><td class='l'>${r.itemName}</td><td>${fmtQty(r.qty)}</td><td>${fmtMoney(r.rate)}</td><td style='font-weight:bold;'>${fmtMoney(r.amount)}</td><td>${fmtMoney(r.cash)}</td><td>${fmtMoney(r.gpay)}</td><td style='font-weight:bold;'>${fmtMoney(r.credit)}</td></tr>")
            }
            bodyHtml.append("<tr class='tot'><td colspan='4' class='l'>GRAND TOTAL</td><td>${fmtQty(sumQty)}</td><td>-</td><td>${fmtMoney(sumAmt)}</td><td>${fmtMoney(sumCash)}</td><td>${fmtMoney(sumGpay)}</td><td>${fmtMoney(sumCredit)}</td></tr>")
        }
        lastGeneratedPdfHtml = "<html><head><style>*{box-sizing:border-box}@page{size:A4 portrait;margin:5mm}body{font-family:Arial,sans-serif;font-size:10.5px;margin:0}.center{text-align:center}table.grid{width:100%;border-collapse:collapse}table.grid th,table.grid td{border:1px solid #000;padding:4px 3px;text-align:right}table.grid th{background:#E0E0E0;text-align:center}td.l{text-align:left!important}td.c{text-align:center!important}tr.tot td{background:#DBEAFE;font-weight:bold}</style></head><body><div class='center'><h1>THIRUVENI COCONUTS</h1><h3>DAILY SALES REPORT</h3></div><p>CUSTOMER: $selectedCustomer | ITEM: $selectedItem | PERIOD: $fromStr to $toStr</p><table class='grid'><thead><tr><th>Date</th><th>Bill No</th><th>Customer Name</th><th>Item</th><th>Qty</th><th>Rate</th><th>Amount</th><th>Cash</th><th>GPay</th><th>Credit</th></tr></thead><tbody>$bodyHtml</tbody></table></body></html>"
    }

    private fun buildSupplierSummaryPdfHtml(selectedSupplier: String, rows: List<SupplierSummaryRow>, grandOp: Double, grandLoads: Int, grandKgs: Double, grandPur: Double, grandPaid: Double, grandCl: Double) {
        val fromStr = etFromDate.text.toString()
        val toStr = etToDate.text.toString()
        val bodyHtml = StringBuilder()
        if (rows.isEmpty()) {
            bodyHtml.append("<tr><td colspan='8' style='text-align:center;'>No supplier records found</td></tr>")
        } else {
            for (r in rows) {
                bodyHtml.append("<tr><td class='l'>${r.supplierName}</td><td>${fmtMoney(r.opBal)}</td><td class='c'>${r.billCount}</td><td>${fmtQty(r.totalNetKgs)}</td><td>${fmtMoney(r.avgRate)}</td><td>${fmtMoney(r.purchaseAmt)}</td><td>${fmtMoney(r.paidAmt)}</td><td style='font-weight:bold;'>${fmtMoney(r.closingBal)}</td></tr>")
            }
            val totAvg = if (grandKgs > 0.005) grandPur / grandKgs else 0.0
            bodyHtml.append("<tr class='tot'><td class='l'>GRAND TOTAL</td><td>${fmtMoney(grandOp)}</td><td class='c'>$grandLoads</td><td>${fmtQty(grandKgs)}</td><td>${fmtMoney(totAvg)}</td><td>${fmtMoney(grandPur)}</td><td>${fmtMoney(grandPaid)}</td><td>${fmtMoney(grandCl)}</td></tr>")
        }
        lastGeneratedPdfHtml = "<html><head><style>*{box-sizing:border-box}@page{size:A4 portrait;margin:5mm}body{font-family:Arial,sans-serif;font-size:11px;margin:0}.center{text-align:center}table.grid{width:100%;border-collapse:collapse}table.grid th,table.grid td{border:1px solid #000;padding:5px 4px;text-align:right}table.grid th{background:#E0E0E0;text-align:center}td.l{text-align:left!important;font-weight:bold}td.c{text-align:center!important}tr.tot td{background:#DBEAFE;font-weight:bold}</style></head><body><div class='center'><h1>THIRUVENI COCONUTS</h1><h3>SUPPLIER LEDGER SUMMARY</h3></div><p>SUPPLIER: $selectedSupplier | PERIOD: $fromStr to $toStr</p><table class='grid'><thead><tr><th>Supplier Name</th><th>Op. Bal</th><th>Loads</th><th>Net Kgs</th><th>Avg Rate</th><th>Purchase Amt</th><th>Paid Amt</th><th>Closing Bal</th></tr></thead><tbody>$bodyHtml</tbody></table></body></html>"
    }

    private fun buildCustomerOutPdfHtml(selectedCustomer: String, rows: List<CustomerOutRow>, grandOp: Double, grandSal: Double, grandInc: Double, grandDisc: Double, grandCl: Double) {
        val asOnStr = etFromDate.text.toString()
        val bodyHtml = StringBuilder()
        if (rows.isEmpty()) {
            bodyHtml.append("<tr><td colspan='7' style='text-align:center;'>No customer records found</td></tr>")
        } else {
            for (r in rows) {
                bodyHtml.append("<tr><td class='l'>${r.customerName}</td><td>${fmtMoney(r.opBal)}</td><td>${fmtMoney(r.todaySales)}</td><td>${fmtMoney(r.todayIncome)}</td><td>${fmtMoney(r.todayDiscount)}</td><td style='font-weight:bold;'>${fmtMoney(r.closingBal)}</td><td class='c'>${r.phone.ifEmpty { "-" }}</td></tr>")
            }
            bodyHtml.append("<tr class='tot'><td class='l'>GRAND TOTAL</td><td>${fmtMoney(grandOp)}</td><td>${fmtMoney(grandSal)}</td><td>${fmtMoney(grandInc)}</td><td>${fmtMoney(grandDisc)}</td><td>${fmtMoney(grandCl)}</td><td class='c'>-</td></tr>")
        }
        lastGeneratedPdfHtml = "<html><head><style>*{box-sizing:border-box}@page{size:A4 portrait;margin:5mm}body{font-family:Arial,sans-serif;font-size:11px;margin:0}.center{text-align:center}table.grid{width:100%;border-collapse:collapse}table.grid th,table.grid td{border:1px solid #000;padding:5px 4px;text-align:right}table.grid th{background:#E0E0E0;text-align:center}td.l{text-align:left!important;font-weight:bold}td.c{text-align:center!important}tr.tot td{background:#DBEAFE;font-weight:bold}</style></head><body><div class='center'><h1>THIRUVENI COCONUTS</h1><h3>CUSTOMER OUTSTANDING REPORT</h3></div><p>CUSTOMER: $selectedCustomer | AS ON DATE: $asOnStr</p><table class='grid'><thead><tr><th>Customer Name</th><th>Op. Bal</th><th>Sales</th><th>Income</th><th>Discount</th><th>Cl. Bal</th><th>Phone No</th></tr></thead><tbody>$bodyHtml</tbody></table></body></html>"
    }

    private fun buildCustomerPdfHtml(selectedParty: String, rows: List<CustomerGridRow>, opBal: Double, salesTot: Double, paidTot: Double, clBal: Double, sumQty: Double, sumCash: Double, sumGpay: Double, sumCredit: Double) {
        val fromStr = etFromDate.text.toString()
        val toStr = etToDate.text.toString()
        val bodyHtml = StringBuilder()
        if (rows.isEmpty()) {
            bodyHtml.append("<tr><td colspan='9' style='text-align:center;'>No records found</td></tr>")
        } else {
            for (r in rows) {
                val qtyTxt = if (r.isReceiptOnly) "-" else fmtQty(r.qty)
                val rateTxt = if (r.isReceiptOnly) "-" else fmtMoney(r.rate)
                bodyHtml.append("<tr><td class='l'>${r.dateStr}</td><td class='c'>${r.salesNoStr.ifEmpty { "-" }}</td><td class='l'>${r.customerName}</td><td>$qtyTxt</td><td>$rateTxt</td><td>${fmtMoney(r.amount)}</td><td>${fmtMoney(r.cash)}</td><td>${fmtMoney(r.gpay)}</td><td style='font-weight:bold;'>${fmtMoney(r.credit)}</td></tr>")
            }
            bodyHtml.append("<tr class='tot'><td colspan='3' class='l'>GRAND TOTAL</td><td>${fmtQty(sumQty)}</td><td>-</td><td>${fmtMoney(salesTot)}</td><td>${fmtMoney(sumCash)}</td><td>${fmtMoney(sumGpay)}</td><td>${fmtMoney(sumCredit)}</td></tr>")
        }
        lastGeneratedPdfHtml = "<html><head><style>*{box-sizing:border-box}@page{size:A4 portrait;margin:5mm}body{font-family:Arial,sans-serif;font-size:11px;margin:0}.center{text-align:center}table.grid{width:100%;border-collapse:collapse}table.grid th,table.grid td{border:1px solid #000;padding:4.5px 4px;text-align:right}table.grid th{background:#E0E0E0;text-align:center}td.l{text-align:left!important}td.c{text-align:center!important}tr.tot td{background:#DBEAFE;font-weight:bold}</style></head><body><div class='center'><h1>THIRUVENI COCONUTS</h1><h3>CUSTOMER LEDGER STATEMENT</h3></div><p>CUSTOMER: $selectedParty | PERIOD: $fromStr to $toStr | Op: ${fmtMoney(opBal)} | Paid: ${fmtMoney(paidTot)} | Cl: ${fmtMoney(clBal)}</p><table class='grid'><thead><tr><th>Date</th><th>Sales No</th><th>Name</th><th>Qty</th><th>Rate</th><th>Amount</th><th>Cash</th><th>GPay</th><th>Credit</th></tr></thead><tbody>$bodyHtml</tbody></table></body></html>"
    }

    private fun buildPurchasePdfHtml(selectedSupplier: String, selectedItem: String, rows: List<PurchaseGridRow>, opBal: Double, purTot: Double, paidTot: Double, clBal: Double, sumGross: Double, sumKudumi: Double, sumKeethu: Double, sumNetKgs: Double) {
        val fromStr = etFromDate.text.toString()
        val toStr = etToDate.text.toString()
        val bodyHtml = StringBuilder()
        if (rows.isEmpty()) {
            bodyHtml.append("<tr><td colspan='10' style='text-align:center;'>No purchase records found</td></tr>")
        } else {
            for (r in rows) {
                bodyHtml.append("<tr><td class='l'>${r.dateStr}</td><td class='l'>${r.supplierName}</td><td class='l'>${r.itemName}</td><td class='c'>${r.nosOrBagsStr}</td><td>${fmtQty(r.grossQty)}</td><td>${fmtQty(r.kudumi)}</td><td>${fmtQty(r.keethu)}</td><td>${fmtQty(r.netKgs)}</td><td>${fmtMoney(r.rate)}</td><td style='font-weight:bold;'>${fmtMoney(r.amount)}</td></tr>")
            }
            bodyHtml.append("<tr class='tot'><td colspan='4' class='l'>GRAND TOTAL</td><td>${fmtQty(sumGross)}</td><td>${fmtQty(sumKudumi)}</td><td>${fmtQty(sumKeethu)}</td><td>${fmtQty(sumNetKgs)}</td><td>-</td><td>${fmtMoney(purTot)}</td></tr>")
        }
        lastGeneratedPdfHtml = "<html><head><style>*{box-sizing:border-box}@page{size:A4 portrait;margin:5mm}body{font-family:Arial,sans-serif;font-size:10.5px;margin:0}.center{text-align:center}table.grid{width:100%;border-collapse:collapse}table.grid th,table.grid td{border:1px solid #000;padding:4px 3px;text-align:right}table.grid th{background:#E0E0E0;text-align:center}td.l{text-align:left!important}td.c{text-align:center!important}tr.tot td{background:#DBEAFE;font-weight:bold}</style></head><body><div class='center'><h1>THIRUVENI COCONUTS</h1><h3>PURCHASE REPORT (DATE-WISE)</h3></div><p>SUPPLIER: $selectedSupplier | ITEM: $selectedItem | PERIOD: $fromStr to $toStr | Op: ${fmtMoney(opBal)} | Paid: ${fmtMoney(paidTot)} | Cl: ${fmtMoney(clBal)}</p><table class='grid'><thead><tr><th>Date</th><th>Supplier</th><th>Item</th><th>Nos/Bags</th><th>Qty</th><th>Kudumi</th><th>Keethu</th><th>Net Kgs</th><th>Rate</th><th>Amount</th></tr></thead><tbody>$bodyHtml</tbody></table></body></html>"
    }

    private fun exportReportToA4Pdf() {
        if (lastGeneratedPdfHtml.isEmpty()) {
            Toast.makeText(this, "Please tap SUBMIT first to generate report", Toast.LENGTH_SHORT).show()
            return
        }
        val docName = "${activeReportType}_${System.currentTimeMillis()}"

        printWebView = WebView(this)
        printWebView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = getSystemService(Context.PRINT_SERVICE) as PrintManager
                val printAdapter = printWebView.createPrintDocumentAdapter(docName)
                val builder = PrintAttributes.Builder()
                builder.setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                builder.setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                printManager.print(docName, printAdapter, builder.build())
            }
        }
        printWebView.loadDataWithBaseURL(null, lastGeneratedPdfHtml, "text/HTML", "UTF-8", null)
        Toast.makeText(this, "Preparing A4 PDF Export...", Toast.LENGTH_SHORT).show()
    }
}
