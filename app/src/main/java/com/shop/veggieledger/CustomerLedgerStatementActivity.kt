package com.shop.veggieledger

import android.app.DatePickerDialog
import android.content.Context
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
import kotlin.math.abs

class CustomerLedgerStatementActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var etFromDate: EditText
    private lateinit var etToDate: EditText
    private lateinit var spCustomer: Spinner
    private lateinit var btnSubmit: Button
    private lateinit var btnPdfExport: Button
    private lateinit var printWebView: WebView

    private lateinit var tvOpeningVal: TextView
    private lateinit var tvSalesVal: TextView
    private lateinit var tvReceivedVal: TextView
    private lateinit var tvClosingVal: TextView

    private lateinit var llHeaderContainer: LinearLayout
    private lateinit var llRowsContainer: LinearLayout

    private val customerList = ArrayList<String>()
    private val customerOpeningMap = HashMap<String, Double>()
    private val customerNameToId = HashMap<String, String>()

    private var fromDateMs: Long = 0L
    private var toDateMs: Long = Long.MAX_VALUE
    private val dateSdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
    private var generatedPdfHtml: String = ""

    data class RawLedgerTxn(
        val dateStr: String,
        val dateMs: Long,
        val sortOrder: Int,
        val refNo: String,
        val canonicalKey: String,
        val customerName: String,
        val qty: Double,
        val rate: Double,
        val amount: Double,     // Includes round-off (grandTotal)
        val income: Double,     // Cash + GPay received
        val discount: Double,   // Discount given
        val isReceipt: Boolean,
        val isCashCustomer: Boolean
    )

    data class DisplayLedgerRow(
        val dateStr: String,
        val customerName: String,
        val opBal: Double,
        val qty: Double,
        val rate: Double,
        val amount: Double,
        val income: Double,
        val discount: Double,
        val closingBal: Double,
        val isReceipt: Boolean
    )

    private val navyDark = Color.parseColor("#0F172A")
    private val royalBlue = Color.parseColor("#1D4ED8")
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

        buildScreenUi()
        initDefaultDates()
        loadCustomerDropdown()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun fmtMoney(v: Double): String {
        return if (abs(v) < 0.005) "0.00" else String.format(Locale.US, "%.2f", v)
    }

    private fun fmtQty(v: Double): String {
        return if (abs(v) < 0.005) "0" else {
            if (abs(v - v.toLong()) < 0.001) v.toLong().toString()
            else String.format(Locale.US, "%.2f", v)
        }
    }

    private fun roundBox(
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
        return raw.substringBefore("(").trim().replace("\\s+".toRegex(), " ").lowercase(Locale.getDefault())
    }

    private fun isAutoSaleReceipt(doc: DocumentSnapshot): Boolean {
        if (doc.getBoolean("isAutoCashSaleReceipt") == true) return true
        val src = safeString(doc, "source")
        if (src.equals("AUTO_SALES", ignoreCase = true)) return true
        val recNo = safeString(doc, "receiptNo").uppercase(Locale.getDefault())
        return recNo.startsWith("AUTO-") || recNo.startsWith("REC-SAL-")
    }

    private fun parseFlexibleDate(doc: DocumentSnapshot): Pair<String, Long> {
        val rawDate = doc.get("date") ?: doc.get("salesDate") ?: doc.get("billDate")
        if (rawDate is Number) {
            val num = rawDate.toLong()
            if (num in 30000..70000) {
                val baseCal = Calendar.getInstance().apply {
                    clear()
                    set(1899, Calendar.DECEMBER, 30, 12, 0, 0)
                    add(Calendar.DAY_OF_YEAR, num.toInt())
                }
                val ms = baseCal.timeInMillis
                return Pair(dateSdf.format(Date(ms)), startOfDayMs(ms))
            } else if (num > 1000000000L) {
                val ms = if (num < 100000000000L) num * 1000L else num
                return Pair(dateSdf.format(Date(ms)), startOfDayMs(ms))
            }
        }

        val str = safeString(doc, "date", "salesDate", "billDate")
        if (str.isNotEmpty()) {
            val numVal = str.toLongOrNull()
            if (numVal != null && numVal in 30000..70000) {
                val baseCal = Calendar.getInstance().apply {
                    clear()
                    set(1899, Calendar.DECEMBER, 30, 12, 0, 0)
                    add(Calendar.DAY_OF_YEAR, numVal.toInt())
                }
                val ms = baseCal.timeInMillis
                return Pair(dateSdf.format(Date(ms)), startOfDayMs(ms))
            }
            val patterns = listOf("dd-MM-yyyy", "dd-MM-yy", "dd/MM/yyyy", "dd/MM/yy", "yyyy-MM-dd")
            for (p in patterns) {
                try {
                    val parsed = SimpleDateFormat(p, Locale.getDefault()).parse(str)
                    if (parsed != null) {
                        return Pair(dateSdf.format(parsed), startOfDayMs(parsed.time))
                    }
                } catch (_: Exception) {
                }
            }
            return Pair(str, 0L)
        }
        return Pair("-", 0L)
    }

    private fun startOfDayMs(ms: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = ms
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun endOfDayMs(ms: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = ms
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    private fun extractNumberInt(billNo: String): Int {
        val digits = billNo.filter { it.isDigit() }
        return digits.toIntOrNull() ?: Int.MAX_VALUE
    }

    private fun initDefaultDates() {
        val calTo = Calendar.getInstance()
        toDateMs = endOfDayMs(calTo.timeInMillis)
        etToDate.setText(dateSdf.format(calTo.time))

        val calFrom = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
        }
        fromDateMs = startOfDayMs(calFrom.timeInMillis)
        etFromDate.setText(dateSdf.format(calFrom.time))
    }

    private fun buildScreenUi() {
        val mainScroll = ScrollView(this).apply {
            setBackgroundColor(pageBg)
            clipToPadding = false
            setPadding(dp(10), dp(10), dp(10), dp(24))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        mainScroll.addView(root)

        // 1. HEADER BANNER
        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(navyDark, royalBlue)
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
        banner.addView(TextView(this).apply {
            text = "CUSTOMER LEDGER STATEMENT"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        banner.addView(TextView(this).apply {
            text = "THIRUVENI COCONUTS • Date • Op.Bal • Qty • Rate • Amount • Income • Discount • Closing Bal"
            textSize = 11f
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, dp(2), 0, 0)
        })
        root.addView(banner)

        // 2. FILTER CARD
        val filterCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBox(cardWhite, 14, borderGray, 1)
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
            background = roundBox(rowAltBg, 9, borderGray, 1)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            setOnClickListener {
                val c = Calendar.getInstance().apply {
                    timeInMillis = if (fromDateMs > 0L) fromDateMs else System.currentTimeMillis()
                }
                DatePickerDialog(this@CustomerLedgerStatementActivity, { _, y, m, d ->
                    c.set(y, m, d)
                    fromDateMs = startOfDayMs(c.timeInMillis)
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
            background = roundBox(rowAltBg, 9, borderGray, 1)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            setOnClickListener {
                val c = Calendar.getInstance().apply {
                    timeInMillis = if (toDateMs < Long.MAX_VALUE) toDateMs else System.currentTimeMillis()
                }
                DatePickerDialog(this@CustomerLedgerStatementActivity, { _, y, m, d ->
                    c.set(y, m, d)
                    toDateMs = endOfDayMs(c.timeInMillis)
                    setText(dateSdf.format(c.time))
                }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
            }
        }

        val leftDateCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(5)
            }
            addView(TextView(this@CustomerLedgerStatementActivity).apply {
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
            addView(TextView(this@CustomerLedgerStatementActivity).apply {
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

        filterCard.addView(TextView(this).apply {
            text = "Customer Name"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textMuted)
            setPadding(2, 0, 0, dp(3))
        })

        spCustomer = Spinner(this).apply {
            background = roundBox(rowAltBg, 9, borderGray, 1)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(44)
            ).apply {
                bottomMargin = dp(10)
            }
        }
        filterCard.addView(spCustomer)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        btnSubmit = Button(this).apply {
            text = "SUBMIT"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBox(royalBlue, 9)
            minHeight = dp(44)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { generateLedgerStatement() }
        }
        btnRow.addView(btnSubmit)

        btnPdfExport = Button(this).apply {
            text = "PDF EXPORT"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBox(Color.parseColor("#C2410C"), 9)
            minHeight = dp(44)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f).apply {
                marginStart = dp(6)
            }
            setOnClickListener { exportA4Pdf() }
        }
        btnRow.addView(btnPdfExport)

        filterCard.addView(btnRow)
        root.addView(filterCard)

        // 3. SUMMARY STRIP
        val summaryCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundBox(cardWhite, 12, borderGray, 1)
            setPadding(dp(8), dp(10), dp(8), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

        tvOpeningVal = addSummaryBox(summaryCard, "Opening", textDark)
        tvSalesVal = addSummaryBox(summaryCard, "Amount", royalBlue)
        tvReceivedVal = addSummaryBox(summaryCard, "Income+Disc", Color.parseColor("#15803D"))
        tvClosingVal = addSummaryBox(summaryCard, "Closing Bal", Color.parseColor("#B91C1C"))
        root.addView(summaryCard)

        // 4. DATA GRID TABLE
        val tableCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBox(cardWhite, 14, borderGray, 1)
            setPadding(dp(8), dp(8), dp(8), dp(10))
        }

        val hScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = true
        }
        val tableWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        llHeaderContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        llHeaderContainer.addView(buildTableHeader(includeNameCol = false))
        tableWrap.addView(llHeaderContainer)

        llRowsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        llRowsContainer.addView(TextView(this).apply {
            text = "Select Date & Customer, then tap SUBMIT to view statement."
            textSize = 13f
            setTextColor(textMuted)
            setPadding(dp(12), dp(16), dp(12), dp(16))
        })
        tableWrap.addView(llRowsContainer)

        hScroll.addView(tableWrap)
        tableCard.addView(hScroll)
        root.addView(tableCard)

        setContentView(mainScroll)
    }

    private fun addSummaryBox(parent: LinearLayout, label: String, colorInt: Int): TextView {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(this).apply {
            text = label
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textMuted)
        })
        val tvVal = TextView(this).apply {
            text = "0.00"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(colorInt)
            setPadding(0, dp(2), 0, 0)
        }
        col.addView(tvVal)
        parent.addView(col)
        return tvVal
    }

    private fun cell(
        txt: String,
        widthDp: Int,
        align: Int,
        bold: Boolean = false,
        txtColor: Int = textDark
    ): TextView {
        return TextView(this).apply {
            text = txt
            textSize = 12f
            gravity = align or Gravity.CENTER_VERTICAL
            setTypeface(null, if (bold) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(txtColor)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(widthDp), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun vDiv(row: LinearLayout, col: Int = borderGray) {
        row.addView(View(this).apply {
            setBackgroundColor(col)
            layoutParams = LinearLayout.LayoutParams(dp(1), LinearLayout.LayoutParams.MATCH_PARENT)
        })
    }

    // Particular Customer: Date | Op.Bal | Qty | Rate | Amount | Income | Discount | Closing Balance
    // All Customers:       Date | Name | Op.Bal | Qty | Rate | Amount | Income | Discount | Closing Balance
    private fun buildTableHeader(includeNameCol: Boolean): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(navyDark)
        }
        val dCol = Color.parseColor("#334155")
        row.addView(cell("Date", 88, Gravity.START, true, Color.WHITE)); vDiv(row, dCol)
        if (includeNameCol) {
            row.addView(cell("Name", 135, Gravity.START, true, Color.WHITE)); vDiv(row, dCol)
        }
        row.addView(cell("Op.Bal", 84, Gravity.END, true, Color.WHITE)); vDiv(row, dCol)
        row.addView(cell("Qty", 68, Gravity.END, true, Color.WHITE)); vDiv(row, dCol)
        row.addView(cell("Rate", 72, Gravity.END, true, Color.WHITE)); vDiv(row, dCol)
        row.addView(cell("Amount", 88, Gravity.END, true, Color.WHITE)); vDiv(row, dCol)
        row.addView(cell("Income", 84, Gravity.END, true, Color.WHITE)); vDiv(row, dCol)
        row.addView(cell("Discount", 76, Gravity.END, true, Color.WHITE)); vDiv(row, dCol)
        row.addView(cell("Closing Balance", 96, Gravity.END, true, Color.WHITE))
        return row
    }

    private fun buildDataRow(item: DisplayLedgerRow, idx: Int, includeNameCol: Boolean): LinearLayout {
        val bg = when {
            item.isReceipt -> Color.parseColor("#ECFDF5")
            idx % 2 == 1 -> rowAltBg
            else -> cardWhite
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(bg)
        }
        row.addView(cell(item.dateStr, 88, Gravity.START, false, textDark)); vDiv(row)
        if (includeNameCol) {
            row.addView(cell(item.customerName, 135, Gravity.START, true, textDark)); vDiv(row)
        }
        row.addView(cell(fmtMoney(item.opBal), 84, Gravity.END, false, textDark)); vDiv(row)
        row.addView(cell(if (item.isReceipt) "-" else fmtQty(item.qty), 68, Gravity.END, false, textDark)); vDiv(row)
        row.addView(cell(if (item.isReceipt) "-" else fmtMoney(item.rate), 72, Gravity.END, false, textDark)); vDiv(row)
        row.addView(cell(fmtMoney(item.amount), 88, Gravity.END, true, royalBlue)); vDiv(row)
        row.addView(cell(fmtMoney(item.income), 84, Gravity.END, false, Color.parseColor("#15803D"))); vDiv(row)
        row.addView(cell(fmtMoney(item.discount), 76, Gravity.END, false, textMuted)); vDiv(row)
        row.addView(cell(fmtMoney(item.closingBal), 96, Gravity.END, true, Color.parseColor("#B91C1C")))
        return row
    }

    private fun buildTotalRow(
        includeNameCol: Boolean,
        firstOpBal: Double,
        totQty: Double,
        totAmt: Double,
        totIncome: Double,
        totDiscount: Double,
        finalClosingBal: Double
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(totalRowBg)
        }
        row.addView(cell("TOTAL", 88, Gravity.START, true, navyDark)); vDiv(row, royalBlue)
        if (includeNameCol) {
            row.addView(cell("Grand Total", 135, Gravity.START, true, navyDark)); vDiv(row, royalBlue)
        }
        row.addView(cell(fmtMoney(firstOpBal), 84, Gravity.END, true, navyDark)); vDiv(row, royalBlue)
        row.addView(cell(fmtQty(totQty), 68, Gravity.END, true, navyDark)); vDiv(row, royalBlue)
        row.addView(cell("-", 72, Gravity.END, true, navyDark)); vDiv(row, royalBlue)
        row.addView(cell(fmtMoney(totAmt), 88, Gravity.END, true, royalBlue)); vDiv(row, royalBlue)
        row.addView(cell(fmtMoney(totIncome), 84, Gravity.END, true, Color.parseColor("#15803D"))); vDiv(row, royalBlue)
        row.addView(cell(fmtMoney(totDiscount), 76, Gravity.END, true, navyDark)); vDiv(row, royalBlue)
        row.addView(cell(fmtMoney(finalClosingBal), 96, Gravity.END, true, Color.parseColor("#B91C1C")))
        return row
    }

    private fun loadCustomerDropdown() {
        customerList.clear()
        customerOpeningMap.clear()
        customerNameToId.clear()

        db.collection("customers").get().addOnSuccessListener { custSnap ->
            val fetched = ArrayList<String>()
            var allOp = 0.0

            for (d in custSnap.documents) {
                val nm = safeString(d, "name", "customerName")
                if (nm.isEmpty()) continue
                if (nm.equals("Cash", ignoreCase = true)) continue
                if (!fetched.any { it.equals(nm, ignoreCase = true) }) {
                    fetched.add(nm)
                }
                val op = safeDouble(d, "openingBalance", "opbal", "opBal")
                customerOpeningMap[normName(nm)] = op
                customerNameToId[normName(nm)] = d.id
                allOp += op
            }

            db.collection("sales").get().addOnSuccessListener { salSnap ->
                for (d in salSnap.documents) {
                    val nm = safeString(d, "customerName", "name", "partyName")
                    if (nm.isEmpty() || nm.equals("Cash", ignoreCase = true)) continue
                    if (!fetched.any { it.equals(nm, ignoreCase = true) }) {
                        fetched.add(nm)
                    }
                    val cid = safeString(d, "customerId")
                    if (cid.isNotEmpty() && !customerNameToId.containsKey(normName(nm))) {
                        customerNameToId[normName(nm)] = cid
                    }
                }

                fetched.sortBy { it.lowercase(Locale.getDefault()) }
                customerList.clear()
                customerList.add("All Customers")
                customerList.add("Cash")
                customerList.addAll(fetched)
                customerOpeningMap["all customers"] = allOp
                customerOpeningMap["cash"] = 0.0

                spCustomer.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, customerList)
            }
        }
    }

    private fun generateLedgerStatement() {
        val selected = spCustomer.selectedItem?.toString() ?: "All Customers"
        val isAll = selected.equals("All Customers", ignoreCase = true)
        val isCash = selected.equals("Cash", ignoreCase = true)
        val selNorm = normName(selected)
        val selAlias = baseAliasKey(selected)

        llHeaderContainer.removeAllViews()
        llHeaderContainer.addView(buildTableHeader(includeNameCol = isAll))

        btnSubmit.isEnabled = false
        llRowsContainer.removeAllViews()
        llRowsContainer.addView(TextView(this).apply {
            text = "Loading ledger statement for $selected..."
            textSize = 13f
            setTextColor(textMuted)
            setPadding(dp(12), dp(14), dp(12), dp(14))
        })

        db.collection("customers").get().addOnSuccessListener { custSnap ->
            val idToCanonical = HashMap<String, String>()
            val aliasToCanonical = HashMap<String, String>()
            val masterOpByCanonical = HashMap<String, Double>()

            masterOpByCanonical["cash"] = 0.0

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
                masterOpByCanonical[cKey] = safeDouble(d, "openingBalance", "opbal", "opBal")
            }

            fun resolveCanonical(docId: String, rawName: String): String {
                val eff = rawName.trim().ifEmpty { "Cash" }
                val nNm = normName(eff)
                if (nNm == "cash") return "cash"
                if (docId.isNotEmpty() && idToCanonical.containsKey(docId)) {
                    return idToCanonical[docId]!!
                }
                if (aliasToCanonical.containsKey(nNm)) {
                    val ex = aliasToCanonical[nNm]!!
                    if (docId.isNotEmpty()) idToCanonical[docId] = ex
                    return ex
                }
                val bKey = baseAliasKey(eff)
                if (bKey.isNotEmpty() && aliasToCanonical.containsKey(bKey)) {
                    val ex = aliasToCanonical[bKey]!!
                    aliasToCanonical[nNm] = ex
                    if (docId.isNotEmpty()) idToCanonical[docId] = ex
                    return ex
                }
                val newKey = "NAME_$nNm"
                aliasToCanonical[nNm] = newKey
                if (bKey.isNotEmpty()) aliasToCanonical[bKey] = newKey
                if (docId.isNotEmpty()) idToCanonical[docId] = newKey
                masterOpByCanonical[newKey] = 0.0
                return newKey
            }

            val selectedId = customerNameToId[selNorm] ?: ""
            val targetCanonical = when {
                isAll -> ""
                isCash -> "cash"
                else -> resolveCanonical(selectedId, selected)
            }

            fun matchesParty(docId: String, rawName: String): Boolean {
                if (isAll) return true
                if (isCash) return rawName.trim().equals("Cash", ignoreCase = true)
                val rowCan = resolveCanonical(docId, rawName)
                if (rowCan == targetCanonical) return true
                if (selectedId.isNotEmpty() && docId == selectedId) return true
                val rAlias = baseAliasKey(rawName)
                return selAlias.isNotEmpty() && rAlias == selAlias
            }

            db.collection("sales").get().addOnSuccessListener { salSnap ->
                db.collection("receipts").get().addOnSuccessListener { recSnap ->
                    btnSubmit.isEnabled = true

                    val priorSalesByParty = HashMap<String, Double>()
                    val priorPaidByParty = HashMap<String, Double>()
                    val periodTxns = ArrayList<RawLedgerTxn>()

                    // 1. Collect Sales (Amount includes round-off via grandTotal / amount)
                    for (d in salSnap.documents) {
                        val rawCust = safeString(d, "customerName", "name", "partyName").ifEmpty { "Cash" }
                        val docCustId = safeString(d, "customerId")
                        val rowIsCash = rawCust.equals("Cash", ignoreCase = true)

                        if (!matchesParty(docCustId, rawCust)) continue

                        val cKey = resolveCanonical(docCustId, rawCust)
                        val (dtStr, dtMs) = parseFlexibleDate(d)
                        val billNo = safeString(d, "billNo", "salesNo", "invoiceNo")
                        val billInt = extractNumberInt(billNo)
                        val qty = safeDouble(d, "qtyKgs", "kgs", "netKgs", "qty", "quantity")
                        val rate = safeDouble(d, "rate", "price")

                        // Amount including round-off
                        val baseAmt = safeDouble(d, "amount", "lineTotal")
                        val roundOff = safeDouble(d, "roundOff")
                        val grandTot = safeDouble(d, "grandTotal", "totalAmount")
                        val finalAmt = when {
                            grandTot > 0.0 -> grandTot
                            baseAmt > 0.0 -> baseAmt + roundOff
                            else -> (qty * rate) + roundOff
                        }

                        var cash = safeDouble(d, "cash", "cashAmt", "cashAmount")
                        var gpay = safeDouble(d, "gpay", "gpayAmt", "upi", "upiAmount")
                        val disc = safeDouble(d, "discount")

                        if (rowIsCash) {
                            if (cash <= 0.0 && gpay <= 0.0 && finalAmt > 0.0) {
                                val mode = safeString(d, "paymentMode", "payMode", "paymentTag").uppercase(Locale.getDefault())
                                if (mode.contains("GPAY") || mode.contains("UPI")) gpay = finalAmt else cash = finalAmt
                            }
                        } else if (cash == 0.0 && gpay == 0.0 && finalAmt > 0.0) {
                            val explicitCredit = safeDouble(d, "credit", "creditAmt", "creditAmount", "balance")
                            val mode = safeString(d, "paymentMode", "payMode", "paymentTag").uppercase(Locale.getDefault())
                            if (explicitCredit <= 0.0 && !mode.contains("CREDIT")) {
                                if (mode.contains("GPAY") || mode.contains("UPI")) gpay = finalAmt else cash = finalAmt
                            }
                        }

                        val billIncome = cash + gpay

                        if (fromDateMs > 0L && dtMs > 0L && dtMs < fromDateMs) {
                            if (!rowIsCash) {
                                priorSalesByParty[cKey] = (priorSalesByParty[cKey] ?: 0.0) + finalAmt
                                priorPaidByParty[cKey] = (priorPaidByParty[cKey] ?: 0.0) + billIncome + disc
                            }
                            continue
                        }
                        if (dtMs > 0L && dtMs > toDateMs) continue

                        val cashPerson = safeString(d, "cashPersonName", "personName")
                        val dispName = if (rowIsCash && cashPerson.isNotEmpty()) "Cash ($cashPerson)" else rawCust

                        periodTxns.add(
                            RawLedgerTxn(
                                dateStr = dtStr,
                                dateMs = dtMs,
                                sortOrder = billInt,
                                refNo = billNo,
                                canonicalKey = cKey,
                                customerName = dispName,
                                qty = qty,
                                rate = rate,
                                amount = finalAmt,
                                income = billIncome,
                                discount = disc,
                                isReceipt = false,
                                isCashCustomer = rowIsCash
                            )
                        )
                    }

                    // 2. Collect Receipts (Excluding auto-generated bill receipts)
                    for (d in recSnap.documents) {
                        if (isAutoSaleReceipt(d)) continue

                        val cust = safeString(d, "customerName", "partyName", "name")
                        val docCustId = safeString(d, "customerId")
                        if (cust.isEmpty() && docCustId.isEmpty()) continue
                        if (!matchesParty(docCustId, cust)) continue

                        val cKey = resolveCanonical(docCustId, cust)
                        val (dtStr, dtMs) = parseFlexibleDate(d)
                        val amt = safeDouble(d, "amount", "paidAmount")
                        val disc = safeDouble(d, "discount")
                        val rowIsCash = cust.equals("Cash", ignoreCase = true)

                        if (fromDateMs > 0L && dtMs > 0L && dtMs < fromDateMs) {
                            if (!rowIsCash) {
                                priorPaidByParty[cKey] = (priorPaidByParty[cKey] ?: 0.0) + amt + disc
                            }
                            continue
                        }
                        if (dtMs > 0L && dtMs > toDateMs) continue

                        val recNo = safeString(d, "receiptNo", "billNo").ifEmpty { "RCPT" }
                        val dispName = if (cust.isNotEmpty()) "$cust (Receipt)" else "$selected (Receipt)"

                        periodTxns.add(
                            RawLedgerTxn(
                                dateStr = dtStr,
                                dateMs = dtMs,
                                sortOrder = Int.MAX_VALUE - 1,
                                refNo = recNo,
                                canonicalKey = cKey,
                                customerName = dispName,
                                qty = 0.0,
                                rate = 0.0,
                                amount = 0.0,
                                income = amt,
                                discount = disc,
                                isReceipt = true,
                                isCashCustomer = rowIsCash
                            )
                        )
                    }

                    // Sort chronologically
                    periodTxns.sortWith(
                        compareBy<RawLedgerTxn> { it.dateMs }
                            .thenBy { it.sortOrder }
                            .thenBy { it.refNo }
                    )

                    // Compute running Op.Bal -> Closing Balance per customer
                    val runningBalMap = HashMap<String, Double>()
                    for ((k, mOp) in masterOpByCanonical) {
                        if (k == "cash") {
                            runningBalMap[k] = 0.0
                        } else {
                            val pSal = priorSalesByParty[k] ?: 0.0
                            val pPaid = priorPaidByParty[k] ?: 0.0
                            runningBalMap[k] = (mOp + pSal - pPaid).coerceAtLeast(0.0)
                        }
                    }

                    val initialOpeningTotal = when {
                        isCash -> 0.0
                        isAll -> runningBalMap.values.sum()
                        else -> runningBalMap[targetCanonical] ?: 0.0
                    }

                    val displayRows = ArrayList<DisplayLedgerRow>()
                    var sumQty = 0.0
                    var sumAmt = 0.0
                    var sumIncome = 0.0
                    var sumDiscount = 0.0

                    for (txn in periodTxns) {
                        val rowOp = if (txn.isCashCustomer) 0.0 else (runningBalMap[txn.canonicalKey] ?: 0.0)
                        val rowCl = if (txn.isCashCustomer) {
                            0.0
                        } else {
                            (rowOp + txn.amount - txn.income - txn.discount).coerceAtLeast(0.0)
                        }
                        runningBalMap[txn.canonicalKey] = rowCl

                        sumQty += txn.qty
                        sumAmt += txn.amount
                        sumIncome += txn.income
                        sumDiscount += txn.discount

                        displayRows.add(
                            DisplayLedgerRow(
                                dateStr = txn.dateStr,
                                customerName = txn.customerName,
                                opBal = rowOp,
                                qty = txn.qty,
                                rate = txn.rate,
                                amount = txn.amount,
                                income = txn.income,
                                discount = txn.discount,
                                closingBal = rowCl,
                                isReceipt = txn.isReceipt
                            )
                        )
                    }

                    llRowsContainer.removeAllViews()
                    if (displayRows.isEmpty()) {
                        llRowsContainer.addView(TextView(this).apply {
                            text = "No records found for selected filter."
                            textSize = 13f
                            setTextColor(textMuted)
                            setPadding(dp(12), dp(16), dp(12), dp(16))
                        })
                    }

                    displayRows.forEachIndexed { idx, r ->
                        llRowsContainer.addView(buildDataRow(r, idx, includeNameCol = isAll))
                        llRowsContainer.addView(View(this).apply {
                            setBackgroundColor(borderGray)
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                dp(1)
                            )
                        })
                    }

                    val finalClosingTotal = when {
                        isCash -> 0.0
                        isAll -> (initialOpeningTotal + sumAmt - sumIncome - sumDiscount).coerceAtLeast(0.0)
                        else -> runningBalMap[targetCanonical] ?: (initialOpeningTotal + sumAmt - sumIncome - sumDiscount).coerceAtLeast(0.0)
                    }

                    if (displayRows.isNotEmpty()) {
                        llRowsContainer.addView(
                            buildTotalRow(
                                includeNameCol = isAll,
                                firstOpBal = initialOpeningTotal,
                                totQty = sumQty,
                                totAmt = sumAmt,
                                totIncome = sumIncome,
                                totDiscount = sumDiscount,
                                finalClosingBal = finalClosingTotal
                            )
                        )
                    }

                    tvOpeningVal.text = fmtMoney(initialOpeningTotal)
                    tvSalesVal.text = fmtMoney(sumAmt)
                    tvReceivedVal.text = fmtMoney(sumIncome + sumDiscount)
                    tvClosingVal.text = fmtMoney(finalClosingTotal)

                    buildPdfHtml(
                        selectedCustomer = selected,
                        includeNameCol = isAll,
                        rows = displayRows,
                        firstOpBal = initialOpeningTotal,
                        totQty = sumQty,
                        totAmt = sumAmt,
                        totIncome = sumIncome,
                        totDiscount = sumDiscount,
                        finalClosingBal = finalClosingTotal
                    )
                }
            }
        }
    }

    private fun buildPdfHtml(
        selectedCustomer: String,
        includeNameCol: Boolean,
        rows: List<DisplayLedgerRow>,
        firstOpBal: Double,
        totQty: Double,
        totAmt: Double,
        totIncome: Double,
        totDiscount: Double,
        finalClosingBal: Double
    ) {
        val fromStr = etFromDate.text.toString()
        val toStr = etToDate.text.toString()
        val colSpanEmpty = if (includeNameCol) 9 else 8
        val colSpanTot = if (includeNameCol) 2 else 1
        val body = StringBuilder()

        if (rows.isEmpty()) {
            body.append("<tr><td colspan='$colSpanEmpty' style='text-align:center;'>No records found</td></tr>")
        } else {
            for (r in rows) {
                val qtyTxt = if (r.isReceipt) "-" else fmtQty(r.qty)
                val rateTxt = if (r.isReceipt) "-" else fmtMoney(r.rate)
                val nameCell = if (includeNameCol) "<td class='l'>${r.customerName}</td>" else ""
                body.append(
                    "<tr>" +
                        "<td class='l'>${r.dateStr}</td>" +
                        nameCell +
                        "<td>${fmtMoney(r.opBal)}</td>" +
                        "<td>$qtyTxt</td>" +
                        "<td>$rateTxt</td>" +
                        "<td>${fmtMoney(r.amount)}</td>" +
                        "<td>${fmtMoney(r.income)}</td>" +
                        "<td>${fmtMoney(r.discount)}</td>" +
                        "<td style='font-weight:bold;'>${fmtMoney(r.closingBal)}</td>" +
                        "</tr>"
                )
            }
            body.append(
                "<tr class='tot'>" +
                    "<td colspan='$colSpanTot' class='l'>GRAND TOTAL</td>" +
                    "<td>${fmtMoney(firstOpBal)}</td>" +
                    "<td>${fmtQty(totQty)}</td>" +
                    "<td>-</td>" +
                    "<td>${fmtMoney(totAmt)}</td>" +
                    "<td>${fmtMoney(totIncome)}</td>" +
                    "<td>${fmtMoney(totDiscount)}</td>" +
                    "<td>${fmtMoney(finalClosingBal)}</td>" +
                    "</tr>"
            )
        }

        val nameHeaderHtml = if (includeNameCol) "<th>Name</th>" else ""

        generatedPdfHtml = """
            <html>
            <head>
            <style>
                * { box-sizing: border-box; }
                @page { size: A4 portrait; margin: 5mm; }
                body { font-family: Arial, sans-serif; color: #000; margin: 0; padding: 0; font-size: 11px; }
                .center { text-align: center; }
                h1 { font-size: 19px; margin: 0; }
                h2 { font-size: 12px; margin: 2px 0; }
                h3 { font-size: 14px; margin: 4px 0 6px 0; text-decoration: underline; }
                .meta { width: 100%; margin-bottom: 6px; font-weight: bold; font-size: 11.5px; }
                .meta td { border: none; padding: 2px 0; }
                .sum-box { width: 100%; border-collapse: collapse; margin-bottom: 8px; }
                .sum-box th, .sum-box td { border: 1px solid #000; padding: 5px; text-align: center; }
                .sum-box th { background: #E2E8F0; font-size: 10.5px; }
                .sum-box td { font-size: 12.5px; font-weight: bold; }
                table.grid { width: 100%; border-collapse: collapse; font-size: 11px; }
                table.grid th, table.grid td { border: 1px solid #000; padding: 4.5px 4px; text-align: right; }
                table.grid th { background: #E0E0E0; text-align: center; font-weight: bold; }
                td.l { text-align: left !important; }
                tr.tot td { background: #DBEAFE; font-weight: bold; border-top: 2px solid #000; border-bottom: 2px solid #000; }
            </style>
            </head>
            <body>
                <div class="center">
                    <h1>THIRUVENI COCONUTS</h1>
                    <h2>SHOP NO B98, PERIYAR VEGETABLE MARKET, KOYAMBEDU</h2>
                    <h3>CUSTOMER LEDGER STATEMENT</h3>
                </div>
                <table class="meta">
                    <tr>
                        <td style="text-align:left;">CUSTOMER: $selectedCustomer</td>
                        <td style="text-align:right;">PERIOD: $fromStr to $toStr</td>
                    </tr>
                </table>
                <table class="sum-box">
                    <tr>
                        <th>OPENING BALANCE</th>
                        <th>TOTAL AMOUNT</th>
                        <th>INCOME + DISCOUNT</th>
                        <th>CLOSING BALANCE</th>
                    </tr>
                    <tr>
                        <td>Rs. ${fmtMoney(firstOpBal)}</td>
                        <td>Rs. ${fmtMoney(totAmt)}</td>
                        <td>Rs. ${fmtMoney(totIncome + totDiscount)}</td>
                        <td>Rs. ${fmtMoney(finalClosingBal)}</td>
                    </tr>
                </table>
                <table class="grid">
                    <thead>
                        <tr>
                            <th>Date</th>
                            $nameHeaderHtml
                            <th>Op.Bal</th>
                            <th>Qty</th>
                            <th>Rate</th>
                            <th>Amount</th>
                            <th>Income</th>
                            <th>Discount</th>
                            <th>Closing Balance</th>
                        </tr>
                    </thead>
                    <tbody>$body</tbody>
                </table>
            </body>
            </html>
        """.trimIndent()
    }

    private fun exportA4Pdf() {
        if (generatedPdfHtml.isEmpty()) {
            Toast.makeText(this, "Please tap SUBMIT first to generate statement", Toast.LENGTH_SHORT).show()
            return
        }
        val docName = "Customer_Ledger_${etFromDate.text}_to_${etToDate.text}"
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
        printWebView.loadDataWithBaseURL(null, generatedPdfHtml, "text/HTML", "UTF-8", null)
        Toast.makeText(this, "Preparing A4 PDF...", Toast.LENGTH_SHORT).show()
    }
}
