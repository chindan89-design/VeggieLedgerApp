package com.shop.veggieledger

import android.app.DatePickerDialog
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TreeMap
import kotlin.math.abs

class CoconutDayBookActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var etDayBookDate: EditText
    private lateinit var tvSummaryStrip: TextView
    private lateinit var contentContainer: LinearLayout
    private lateinit var printWebView: WebView

    private var selectedDateStr: String = ""
    private var shareText: String = ""
    private var printableHtml: String = ""

    private var lastOpBal: Double = 0.0
    private var lastCashSalesTotal: Double = 0.0
    private var lastTodayCollection: Double = 0.0
    private var lastTotalAvailable: Double = 0.0
    private var lastTotalExpense: Double = 0.0
    private var lastClosingBal: Double = 0.0
    private val lastRateSummaryList = ArrayList<RateSummaryRow>()
    private val lastCollectionTree = LinkedHashMap<String, ArrayList<TreeEntry>>()
    private val lastExpenseCategoryMap = LinkedHashMap<String, ArrayList<TreeEntry>>()

    data class TreeEntry(val label: String, val subInfo: String, val amount: Double)

    data class RateSummaryRow(
        val rate: Double,
        val totalKgs: Double,
        val calcAmount: Double,
        val notedAmount: Double
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            supportActionBar?.title = "Coconut Day Book"
            buildUi()

            val cal = Calendar.getInstance()
            val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
            selectedDateStr = sdf.format(cal.time)
            etDayBookDate.setText(selectedDateStr)

            etDayBookDate.setOnClickListener {
                DatePickerDialog(this, { _, y, m, d ->
                    cal.set(y, m, d)
                    selectedDateStr = sdf.format(cal.time)
                    etDayBookDate.setText(selectedDateStr)
                    loadCoconutDayBook()
                }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
            }

            loadCoconutDayBook()
        } catch (e: Exception) {
            Toast.makeText(this, "Error opening Day Book: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun safeDouble(doc: DocumentSnapshot, vararg keys: String): Double {
        for (k in keys) {
            val raw = doc.get(k) ?: continue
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

    private fun safeString(doc: DocumentSnapshot, vararg keys: String): String {
        for (k in keys) {
            val s = doc.get(k)?.toString()?.trim()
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

    private fun fmt(v: Double): String {
        return if (abs(v) < 0.005) "0.00" else String.format(Locale.US, "%.2f", v)
    }

    private fun fmtQty(v: Double): String {
        return if (abs(v) < 0.005) "0" else {
            if (abs(v - v.toLong()) < 0.005) v.toLong().toString()
            else String.format(Locale.US, "%.2f", v)
        }
    }

    private fun extractYmd(doc: DocumentSnapshot): Int {
        val rawDate = doc.get("date") ?: doc.get("salesDate") ?: doc.get("billDate")
        if (rawDate is Number) {
            return numericDateToYmd(rawDate.toLong())
        }
        val str = safeString(doc, "date", "salesDate", "billDate")
        if (str.isEmpty()) return -1
        val asLong = str.toLongOrNull()
        if (asLong != null) return numericDateToYmd(asLong)
        return dateToYmd(str)
    }

    private fun numericDateToYmd(num: Long): Int {
        if (num in 30000..70000) {
            val baseCal = Calendar.getInstance().apply {
                clear()
                set(1899, Calendar.DECEMBER, 30, 12, 0, 0)
                add(Calendar.DAY_OF_YEAR, num.toInt())
            }
            return (baseCal.get(Calendar.YEAR) * 10000) +
                ((baseCal.get(Calendar.MONTH) + 1) * 100) +
                baseCal.get(Calendar.DAY_OF_MONTH)
        }
        val ms = when {
            num > 100000000000L -> num
            num > 1000000000L -> num * 1000L
            else -> return -1
        }
        val c = Calendar.getInstance().apply { timeInMillis = ms }
        return (c.get(Calendar.YEAR) * 10000) + ((c.get(Calendar.MONTH) + 1) * 100) + c.get(Calendar.DAY_OF_MONTH)
    }

    private fun dateToYmd(dateStr: String): Int {
        val clean = dateStr.trim().substringBefore(" ")
        val parts = clean.split("-", "/", ".")
        if (parts.size != 3) return -1
        val p0 = parts[0].trim().toIntOrNull() ?: return -1
        val p1 = parts[1].trim().toIntOrNull() ?: return -1
        val p2 = parts[2].trim().toIntOrNull() ?: return -1
        return if (p0 > 1000) (p0 * 10000) + (p1 * 100) + p2
        else ((if (p2 < 100) 2000 + p2 else p2) * 10000) + (p1 * 100) + p0
    }

    private fun isAutoSaleReceipt(doc: DocumentSnapshot): Boolean {
        if (doc.getBoolean("isAutoCashSaleReceipt") == true) return true
        val src = safeString(doc, "source")
        if (src.equals("AUTO_SALES", ignoreCase = true)) return true
        val rNo = safeString(doc, "receiptNo", "id").uppercase(Locale.getDefault())
        return rNo.startsWith("AUTO-") || rNo.startsWith("REC-SAL-")
    }

    private fun buildUi() {
        val rootScroll = ScrollView(this)
        rootScroll.setBackgroundColor(Color.parseColor("#ECEFF1"))
        rootScroll.setPadding(16, 16, 16, 16)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        rootScroll.addView(root)

        val topCard = LinearLayout(this)
        topCard.orientation = LinearLayout.VERTICAL
        topCard.setBackgroundColor(Color.WHITE)
        topCard.setPadding(18, 16, 18, 16)
        val topLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        topLp.setMargins(0, 0, 0, 12)
        topCard.layoutParams = topLp

        val title = TextView(this)
        title.text = "COCONUT DAY BOOK"
        title.textSize = 18f
        title.setTypeface(null, Typeface.BOLD)
        title.setTextColor(Color.parseColor("#1B5E20"))
        title.gravity = Gravity.CENTER
        title.setPadding(0, 0, 0, 10)
        topCard.addView(title)

        val lblDate = TextView(this)
        lblDate.text = "Select Date"
        lblDate.textSize = 12f
        lblDate.setTypeface(null, Typeface.BOLD)
        lblDate.setTextColor(Color.parseColor("#1B5E20"))
        topCard.addView(lblDate)

        etDayBookDate = EditText(this)
        etDayBookDate.isFocusable = false
        etDayBookDate.isClickable = true
        etDayBookDate.setBackgroundResource(android.R.drawable.edit_text)
        topCard.addView(etDayBookDate)

        val btnRow = LinearLayout(this)
        btnRow.orientation = LinearLayout.HORIZONTAL
        btnRow.weightSum = 3f
        btnRow.setPadding(0, 8, 0, 0)

        val btnRefresh = Button(this)
        btnRefresh.text = "VIEW"
        btnRefresh.setBackgroundColor(Color.parseColor("#1B5E20"))
        btnRefresh.setTextColor(Color.WHITE)
        btnRefresh.setTypeface(null, Typeface.BOLD)
        btnRefresh.textSize = 12f
        val lp1 = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f)
        lp1.setMargins(0, 0, 4, 0)
        btnRefresh.layoutParams = lp1
        btnRefresh.setOnClickListener { loadCoconutDayBook() }

        val btnSharePdf = Button(this)
        btnSharePdf.text = "SHARE PDF"
        btnSharePdf.setBackgroundColor(Color.parseColor("#25D366"))
        btnSharePdf.setTextColor(Color.WHITE)
        btnSharePdf.setTypeface(null, Typeface.BOLD)
        btnSharePdf.textSize = 12f
        val lp2 = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f)
        lp2.setMargins(4, 0, 4, 0)
        btnSharePdf.layoutParams = lp2
        btnSharePdf.setOnClickListener { generateAndShareDayBookPdf() }

        val btnPrint = Button(this)
        btnPrint.text = "PRINT"
        btnPrint.setBackgroundColor(Color.parseColor("#E65100"))
        btnPrint.setTextColor(Color.WHITE)
        btnPrint.setTypeface(null, Typeface.BOLD)
        btnPrint.textSize = 12f
        val lp3 = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f)
        lp3.setMargins(4, 0, 0, 0)
        btnPrint.layoutParams = lp3
        btnPrint.setOnClickListener { printDayBookPdf() }

        btnRow.addView(btnRefresh)
        btnRow.addView(btnSharePdf)
        btnRow.addView(btnPrint)
        topCard.addView(btnRow)
        root.addView(topCard)

        tvSummaryStrip = TextView(this)
        tvSummaryStrip.text = "Loading Coconut Day Book..."
        tvSummaryStrip.setBackgroundColor(Color.parseColor("#FFF9C4"))
        tvSummaryStrip.setTextColor(Color.parseColor("#D84315"))
        tvSummaryStrip.setTypeface(null, Typeface.BOLD)
        tvSummaryStrip.textSize = 13.5f
        tvSummaryStrip.setPadding(16, 12, 16, 12)
        val sumLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        sumLp.setMargins(0, 0, 0, 12)
        tvSummaryStrip.layoutParams = sumLp
        root.addView(tvSummaryStrip)

        contentContainer = LinearLayout(this)
        contentContainer.orientation = LinearLayout.VERTICAL
        root.addView(contentContainer)

        setContentView(rootScroll)
    }

    private fun isCoconutSaleDoc(doc: DocumentSnapshot): Boolean {
        val rawItems = doc.get("items") as? List<*>
        if (rawItems != null && rawItems.isNotEmpty()) {
            for (entry in rawItems) {
                val m = entry as? Map<*, *> ?: continue
                val iName = (m["itemName"]?.toString() ?: "").trim()
                if (iName.equals("Coconut", ignoreCase = true)) return true
            }
        }
        val singleItem = safeString(doc, "itemName")
        return singleItem.equals("Coconut", ignoreCase = true)
    }

    private fun getCoconutAmountFromSaleDoc(doc: DocumentSnapshot): Double {
        val rawItems = doc.get("items") as? List<*>
        if (rawItems != null && rawItems.isNotEmpty()) {
            var sum = 0.0
            for (entry in rawItems) {
                val m = entry as? Map<*, *> ?: continue
                val iName = (m["itemName"]?.toString() ?: "").trim()
                if (iName.equals("Coconut", ignoreCase = true)) {
                    val amt = (m["amount"] as? Number)?.toDouble() ?: 0.0
                    val bChg = (m["bagCharge"] as? Number)?.toDouble() ?: 0.0
                    val wCol = (m["weighCoolie"] as? Number)?.toDouble() ?: 0.0
                    sum += (amt + bChg + wCol)
                }
            }
            if (sum > 0.0) return sum
        }
        val singleItem = safeString(doc, "itemName")
        if (singleItem.equals("Coconut", ignoreCase = true)) {
            return safeDouble(doc, "grandTotal", "amount")
        }
        return 0.0
    }

    private fun normalizeExpenseCategory(rawCat: String): String {
        val c = rawCat.trim()
        if (c.isEmpty()) return "Other Expenses"
        return when {
            c.equals("shop", ignoreCase = true) || c.equals("shop expenses", ignoreCase = true) -> "Shop Expenses"
            c.equals("vehicle", ignoreCase = true) || c.equals("vehicle expenses", ignoreCase = true) -> "Vehicle Expenses"
            c.equals("other", ignoreCase = true) || c.equals("other expenses", ignoreCase = true) -> "Other Expenses"
            else -> c
        }
    }

    private fun isIgnoredHeaderOrMode(text: String, categoryLabel: String): Boolean {
        val t = text.trim()
        if (t.isEmpty() || t == "-") return true
        val cat = categoryLabel.trim()
        val catSingular = cat.removeSuffix("s").trim()
        return t.equals(cat, ignoreCase = true) ||
            (catSingular.isNotEmpty() && t.equals(catSingular, ignoreCase = true)) ||
            t.equals("Shop Expenses", ignoreCase = true) ||
            t.equals("Shop Expense", ignoreCase = true) ||
            t.equals("Vehicle Expenses", ignoreCase = true) ||
            t.equals("Vehicle Expense", ignoreCase = true) ||
            t.equals("Other Expenses", ignoreCase = true) ||
            t.equals("Other Expense", ignoreCase = true) ||
            t.equals("Expenses", ignoreCase = true) ||
            t.equals("Expense", ignoreCase = true) ||
            t.equals("Income", ignoreCase = true) ||
            t.equals("Incomes", ignoreCase = true) ||
            t.equals("Cash", ignoreCase = true) ||
            t.equals("GPay", ignoreCase = true) ||
            t.equals("UPI", ignoreCase = true) ||
            t.equals("Bank", ignoreCase = true)
    }

    private fun extractExpenseOrIncomeParts(doc: DocumentSnapshot, categoryLabel: String): List<String> {
        val preferredKeys = listOf(
            "expense",
            "expenses",
            "expenseName",
            "account",
            "accountName",
            "head",
            "subCategory",
            "title",
            "name",
            "description",
            "desc",
            "expenseDescription",
            "incomeDescription",
            "remarks",
            "remark",
            "particulars",
            "particular",
            "note",
            "notes",
            "narration",
            "details"
        )
        val result = arrayListOf<String>()

        for (k in preferredKeys) {
            val v = safeString(doc, k)
            if (!isIgnoredHeaderOrMode(v, categoryLabel)) {
                if (result.none { it.equals(v, ignoreCase = true) }) {
                    result.add(v)
                }
            }
        }

        val skipKeys = setOf(
            "date", "type", "category", "expenseCategory", "incomeCategory",
            "payMode", "paymentMode", "mode", "amount", "expenseAmount",
            "incomeAmount", "timestamp", "createdAt", "updatedAt", "id"
        )
        doc.data?.forEach { (k, v) ->
            if (k !in skipKeys && k !in preferredKeys && v is String) {
                val s = v.trim()
                if (!isIgnoredHeaderOrMode(s, categoryLabel) && result.none { it.equals(s, ignoreCase = true) }) {
                    result.add(s)
                }
            }
        }

        return result
    }

    private fun stripRedundantIncomePrefix(rawText: String): String {
        var cleaned = rawText.trim()
        val prefixes = listOf(
            "Other Incomes - ",
            "Other Incomes-",
            "Other Income - ",
            "Other Income-",
            "Other Incomes : ",
            "Other Income : ",
            "Incomes - ",
            "Income - ",
            "Other Incomes ",
            "Other Income "
        )
        for (p in prefixes) {
            if (cleaned.startsWith(p, ignoreCase = true)) {
                cleaned = cleaned.substring(p.length).trim()
                break
            }
        }
        return cleaned.ifEmpty { "Income" }
    }

    private fun formatIncomeCategoryAndDescription(doc: DocumentSnapshot): String {
        val parts = extractExpenseOrIncomeParts(doc, "Other Incomes")
        return if (parts.isNotEmpty()) {
            stripRedundantIncomePrefix(parts.joinToString(" "))
        } else {
            val rawCat = safeString(doc, "category", "account", "accountName")
            stripRedundantIncomePrefix(rawCat)
        }
    }

    private fun formatExpenseAndDescription(doc: DocumentSnapshot, categoryLabel: String): String {
        val parts = extractExpenseOrIncomeParts(doc, categoryLabel)
        return if (parts.isNotEmpty()) {
            parts.joinToString(" ")
        } else {
            "-"
        }
    }

    private fun loadCoconutDayBook() {
        contentContainer.removeAllViews()
        tvSummaryStrip.text = "Calculating Coconut Day Book for $selectedDateStr..."
        val targetYmd = dateToYmd(selectedDateStr)

        db.collection("sales").get().addOnSuccessListener { salSnap ->
            db.collection("receipts").get().addOnSuccessListener { recSnap ->
                db.collection("expenses").get().addOnSuccessListener { expSnap ->
                    try {
                        val coconutBillNos = HashSet<String>()
                        val coconutCustomerIds = HashSet<String>()
                        val coconutCustomerNames = HashSet<String>()
                        val coconutBaseAliases = HashSet<String>()

                        // Rate-wise Sales Summary Accumulator (Sorted High Rate -> Low Rate)
                        val rateAggMap = TreeMap<Double, DoubleArray>(compareByDescending { it })

                        for (sDoc in salSnap.documents) {
                            if (isCoconutSaleDoc(sDoc)) {
                                val bNo = safeString(sDoc, "billNo").lowercase(Locale.getDefault())
                                if (bNo.isNotEmpty()) coconutBillNos.add(bNo)
                                coconutBillNos.add(sDoc.id.lowercase(Locale.getDefault()))

                                val cid = safeString(sDoc, "customerId")
                                val cname = safeString(sDoc, "customerName", "name", "partyName")
                                if (cid.isNotEmpty()) coconutCustomerIds.add(cid)
                                if (cname.isNotEmpty()) {
                                    coconutCustomerNames.add(normName(cname))
                                    val bAlias = baseAliasKey(cname)
                                    if (bAlias.isNotEmpty() && bAlias != "cash") {
                                        coconutBaseAliases.add(bAlias)
                                    }
                                }
                            }

                            // Collect today's sales for Section 1: Rate-wise Sales Summary
                            val dYmd = extractYmd(sDoc)
                            if (dYmd == targetYmd) {
                                val rawItems = sDoc.get("items") as? List<*>
                                if (rawItems != null && rawItems.isNotEmpty()) {
                                    for (entry in rawItems) {
                                        val m = entry as? Map<*, *> ?: continue
                                        val kgs = (m["netKgs"] as? Number)?.toDouble()
                                            ?: (m["qtyKgs"] as? Number)?.toDouble()
                                            ?: (m["kgs"] as? Number)?.toDouble()
                                            ?: (m["qty"] as? Number)?.toDouble() ?: 0.0
                                        val rt = (m["rate"] as? Number)?.toDouble()
                                            ?: (m["ratePerKg"] as? Number)?.toDouble() ?: 0.0
                                        val noted = (m["grandTotal"] as? Number)?.toDouble()
                                            ?: (m["amount"] as? Number)?.toDouble()
                                            ?: (kgs * rt)
                                        if (kgs > 0.0 || noted > 0.0) {
                                            val arr = rateAggMap.getOrPut(rt) { doubleArrayOf(0.0, 0.0, 0.0) }
                                            arr[0] += kgs
                                            arr[1] += (kgs * rt)
                                            arr[2] += noted
                                        }
                                    }
                                } else {
                                    val kgs = safeDouble(sDoc, "qtyKgs", "netKgs", "kgs", "qty", "quantity")
                                    val rt = safeDouble(sDoc, "rate", "ratePerKg", "price")
                                    val noted = safeDouble(sDoc, "grandTotal", "amount", "totalAmount").let {
                                        if (it > 0.0) it else (kgs * rt)
                                    }
                                    if (kgs > 0.0 || noted > 0.0) {
                                        val arr = rateAggMap.getOrPut(rt) { doubleArrayOf(0.0, 0.0, 0.0) }
                                        arr[0] += kgs
                                        arr[1] += (kgs * rt)
                                        arr[2] += noted
                                    }
                                }
                            }
                        }

                        val rateSummaryList = ArrayList<RateSummaryRow>()
                        for ((rt, vals) in rateAggMap) {
                            rateSummaryList.add(
                                RateSummaryRow(
                                    rate = rt,
                                    totalKgs = vals[0],
                                    calcAmount = vals[1],
                                    notedAmount = vals[2]
                                )
                            )
                        }

                        var prevCashIn = 0.0
                        var prevCashOut = 0.0
                        var todayCashSalesSum = 0.0

                        val collectionTree = LinkedHashMap<String, ArrayList<TreeEntry>>()
                        collectionTree["Credit Bill Received by Cash"] = arrayListOf()
                        collectionTree["Credit Bill Received by GPay / Bank"] = arrayListOf()
                        collectionTree["Other Incomes"] = arrayListOf()

                        // 1. Cash Sales (Coconut)
                        for (sDoc in salSnap.documents) {
                            val cocoAmt = getCoconutAmountFromSaleDoc(sDoc)
                            if (cocoAmt <= 0.0) continue

                            val dYmd = extractYmd(sDoc)
                            val mode = safeString(sDoc, "paymentMode", "payMode").ifEmpty { "Credit" }
                            val grandTot = safeDouble(sDoc, "grandTotal", "amount")
                            val storedCash = safeDouble(sDoc, "cash", "cashAmount", "cashAmt")
                            val storedGpay = safeDouble(sDoc, "gpay", "gpayAmount", "gpayAmt")

                            val rawCashIn = when {
                                storedCash > 0.0 -> storedCash
                                mode.equals("Cash", ignoreCase = true) && storedGpay <= 0.0 -> grandTot
                                else -> 0.0
                            }
                            if (rawCashIn <= 0.0) continue

                            val ratio = if (grandTot > 0.0) (cocoAmt / grandTot).coerceIn(0.0, 1.0) else 1.0
                            val cocoCashAmt = rawCashIn * ratio

                            if (dYmd in 1 until targetYmd) {
                                prevCashIn += cocoCashAmt
                            } else if (dYmd == targetYmd) {
                                todayCashSalesSum += cocoCashAmt
                            }
                        }

                        // 2. Credit Bill Received
                        for (rDoc in recSnap.documents) {
                            if (isAutoSaleReceipt(rDoc)) continue

                            val dYmd = extractYmd(rDoc)
                            val amt = safeDouble(rDoc, "amount", "paidAmount")
                            if (amt <= 0.0) continue

                            val mode = safeString(rDoc, "payMode", "paymentMode", "mode").ifEmpty { "Cash" }
                            val isGpayOrBank = mode.contains("GPay", ignoreCase = true) ||
                                mode.contains("UPI", ignoreCase = true) ||
                                mode.contains("Bank", ignoreCase = true)

                            val cid = safeString(rDoc, "customerId")
                            val cname = safeString(rDoc, "customerName", "name", "partyName").ifEmpty { "Customer" }
                            if (cname.equals("Cash", ignoreCase = true) || cname.startsWith("Cash ", ignoreCase = true)) {
                                continue
                            }

                            val rNo = safeString(rDoc, "receiptNo").ifEmpty { "REC" }
                            val normCname = normName(cname)
                            val baseCname = baseAliasKey(cname)

                            var matchesCoconut = (cid.isNotEmpty() && coconutCustomerIds.contains(cid)) ||
                                coconutCustomerNames.contains(normCname) ||
                                (baseCname.isNotEmpty() && coconutBaseAliases.contains(baseCname))

                            val rawAllocs = rDoc.get("billAllocations") as? List<*>
                            if (rawAllocs != null) {
                                for (a in rawAllocs) {
                                    val m = a as? Map<*, *> ?: continue
                                    val bId = (m["billDocId"]?.toString() ?: "").lowercase(Locale.getDefault())
                                    val bNo = (m["billNo"]?.toString() ?: "").lowercase(Locale.getDefault())
                                    if (coconutBillNos.contains(bId) || coconutBillNos.contains(bNo)) {
                                        matchesCoconut = true
                                    }
                                }
                            }

                            if (!matchesCoconut && coconutCustomerNames.isNotEmpty()) {
                                val hasAnyOtherItemSale = salSnap.documents.any { s ->
                                    !isCoconutSaleDoc(s) && normName(safeString(s, "customerName", "name")) == normCname
                                }
                                if (!hasAnyOtherItemSale) {
                                    matchesCoconut = true
                                }
                            }

                            if (!matchesCoconut) continue

                            if (dYmd in 1 until targetYmd) {
                                if (!isGpayOrBank) {
                                    prevCashIn += amt
                                }
                            } else if (dYmd == targetYmd) {
                                if (isGpayOrBank) {
                                    collectionTree["Credit Bill Received by GPay / Bank"]?.add(
                                        TreeEntry("$cname ($rNo)", mode, amt)
                                    )
                                } else {
                                    collectionTree["Credit Bill Received by Cash"]?.add(
                                        TreeEntry("$cname ($rNo)", mode, amt)
                                    )
                                }
                            }
                        }

                        // 3. Other Incomes & Category-wise Expenses
                        val expenseCategoryMap = LinkedHashMap<String, ArrayList<TreeEntry>>()

                        for (eDoc in expSnap.documents) {
                            val dYmd = extractYmd(eDoc)
                            val type = safeString(eDoc, "type").ifEmpty { "Expense" }
                            val rawCat = safeString(eDoc, "category", "expenseCategory", "account")
                            val catName = normalizeExpenseCategory(rawCat)
                            val amt = safeDouble(eDoc, "amount", "expenseAmount")
                            val mode = safeString(eDoc, "payMode", "paymentMode").ifEmpty { "Cash" }
                            val isCashMode = mode.equals("Cash", ignoreCase = true)
                            if (amt <= 0.0) continue

                            if (type.equals("Income", ignoreCase = true)) {
                                if (dYmd in 1 until targetYmd) {
                                    if (isCashMode) prevCashIn += amt
                                } else if (dYmd == targetYmd) {
                                    val incLabel = formatIncomeCategoryAndDescription(eDoc)
                                    collectionTree["Other Incomes"]?.add(TreeEntry(incLabel, mode, amt))
                                }
                            } else {
                                if (dYmd in 1 until targetYmd) {
                                    if (isCashMode) prevCashOut += amt
                                } else if (dYmd == targetYmd) {
                                    val labelText = formatExpenseAndDescription(eDoc, catName)
                                    val list = expenseCategoryMap.getOrPut(catName) { arrayListOf() }
                                    list.add(TreeEntry(labelText, mode, amt))
                                }
                            }
                        }

                        val openingBalance = (prevCashIn - prevCashOut).coerceAtLeast(0.0)

                        var cashReceiptsToday = 0.0
                        collectionTree["Credit Bill Received by Cash"]?.forEach { cashReceiptsToday += it.amount }

                        var gpayReceiptsToday = 0.0
                        collectionTree["Credit Bill Received by GPay / Bank"]?.forEach { gpayReceiptsToday += it.amount }

                        var otherCashIncomeToday = 0.0
                        collectionTree["Other Incomes"]?.forEach {
                            if (it.subInfo.equals("Cash", ignoreCase = true)) otherCashIncomeToday += it.amount
                        }

                        val todayCashCollectionTotal = todayCashSalesSum + cashReceiptsToday + otherCashIncomeToday
                        val todayAllCollectionTotal = todayCashCollectionTotal + gpayReceiptsToday

                        var todayCashExpenseTotal = 0.0
                        var todayAllExpenseTotal = 0.0
                        for ((_, list) in expenseCategoryMap) {
                            for (item in list) {
                                todayAllExpenseTotal += item.amount
                                if (item.subInfo.equals("Cash", ignoreCase = true)) {
                                    todayCashExpenseTotal += item.amount
                                }
                            }
                        }

                        val totalAvailableCash = openingBalance + todayCashCollectionTotal
                        val closingCashBalance = totalAvailableCash - todayCashExpenseTotal

                        lastOpBal = openingBalance
                        lastCashSalesTotal = todayCashSalesSum
                        lastTodayCollection = todayAllCollectionTotal
                        lastTotalAvailable = totalAvailableCash
                        lastTotalExpense = todayAllExpenseTotal
                        lastClosingBal = closingCashBalance
                        lastRateSummaryList.clear()
                        lastRateSummaryList.addAll(rateSummaryList)
                        lastCollectionTree.clear()
                        lastCollectionTree.putAll(collectionTree)
                        lastExpenseCategoryMap.clear()
                        lastExpenseCategoryMap.putAll(expenseCategoryMap)

                        tvSummaryStrip.text = String.format(
                            Locale.US,
                            "Op.Cash: Rs. %s  |  Collection: Rs. %s  |  Exp: Rs. %s  |  Cl.Cash: Rs. %s",
                            fmt(openingBalance), fmt(todayAllCollectionTotal), fmt(todayAllExpenseTotal), fmt(closingCashBalance)
                        )

                        renderDayBookCards(
                            rateSummaryList,
                            openingBalance,
                            todayCashSalesSum,
                            collectionTree,
                            todayAllCollectionTotal,
                            totalAvailableCash,
                            expenseCategoryMap,
                            todayAllExpenseTotal,
                            closingCashBalance
                        )
                    } catch (ex: Exception) {
                        tvSummaryStrip.text = "Calculation Error: ${ex.message}"
                    }
                }.addOnFailureListener { e ->
                    tvSummaryStrip.text = "Expenses load error: ${e.message}"
                }
            }.addOnFailureListener { e ->
                tvSummaryStrip.text = "Receipts load error: ${e.message}"
            }
        }.addOnFailureListener { e ->
            tvSummaryStrip.text = "Sales load error: ${e.message}"
        }
    }

    private fun generateAndShareDayBookPdf() {
        if (lastRateSummaryList.isEmpty() && lastCollectionTree.isEmpty() && lastExpenseCategoryMap.isEmpty() && abs(lastCashSalesTotal) < 0.005) {
            Toast.makeText(this, "Please wait for Day Book data to load", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val pdfDoc = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val margin = 32f
            var pageNum = 1

            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
            var page = pdfDoc.startPage(pageInfo)
            var canvas: Canvas = page.canvas

            val boldType = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            val regType = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)

            val pShop = Paint().apply {
                color = Color.BLACK
                textSize = 18f
                typeface = boldType
                textAlign = Paint.Align.CENTER
            }
            val pAddr = Paint().apply {
                color = Color.DKGRAY
                textSize = 10.5f
                typeface = boldType
                textAlign = Paint.Align.CENTER
            }
            val pDocTitle = Paint().apply {
                color = Color.parseColor("#1B5E20")
                textSize = 13.5f
                typeface = boldType
                textAlign = Paint.Align.CENTER
            }
            val pSecHdr = Paint().apply {
                color = Color.WHITE
                textSize = 11f
                typeface = boldType
                textAlign = Paint.Align.LEFT
            }
            val pCatLeft = Paint().apply {
                color = Color.BLACK
                textSize = 10.5f
                typeface = boldType
                textAlign = Paint.Align.LEFT
            }
            val pCatRight = Paint().apply {
                color = Color.BLACK
                textSize = 10.5f
                typeface = boldType
                textAlign = Paint.Align.RIGHT
            }
            val pChildLeft = Paint().apply {
                color = Color.DKGRAY
                textSize = 9.8f
                typeface = regType
                textAlign = Paint.Align.LEFT
            }
            val pChildRight = Paint().apply {
                color = Color.BLACK
                textSize = 9.8f
                typeface = regType
                textAlign = Paint.Align.RIGHT
            }
            val pFill = Paint().apply { style = Paint.Style.FILL }
            val pBorder = Paint().apply {
                color = Color.BLACK
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }

            fun newPageIfNeeded(currentY: Float, neededHeight: Float): Float {
                if (currentY + neededHeight > pageHeight - margin) {
                    pdfDoc.finishPage(page)
                    pageNum++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                    page = pdfDoc.startPage(pageInfo)
                    canvas = page.canvas
                    return margin + 18f
                }
                return currentY
            }

            val cx = pageWidth / 2f
            var y = 40f

            canvas.drawText("THIRUVENI COCONUTS", cx, y, pShop)
            y += 16f
            canvas.drawText("SHOP NO B98, PERIYAR VEGETABLE MARKET, KOYAMBEDU, CHENNAI - 107", cx, y, pAddr)
            y += 20f
            canvas.drawText("COCONUT DAY BOOK  |  DATE: $selectedDateStr", cx, y, pDocTitle)
            y += 14f

            // SECTION 1: SALES SUMMARY (RATE-WISE)
            pFill.color = Color.parseColor("#0D47A1")
            canvas.drawRect(margin, y, pageWidth - margin, y + 22f, pFill)
            canvas.drawRect(margin, y, pageWidth - margin, y + 22f, pBorder)
            canvas.drawText("1. SALES SUMMARY (RATE-WISE)", margin + 8f, y + 15f, pSecHdr)
            y += 22f

            val c1 = margin + 95f
            val c2 = margin + 215f
            val c3 = margin + 370f
            val c4 = pageWidth - margin - 8f

            pFill.color = Color.parseColor("#E3F2FD")
            canvas.drawRect(margin, y, pageWidth - margin, y + 20f, pFill)
            canvas.drawRect(margin, y, pageWidth - margin, y + 20f, pBorder)
            pCatRight.color = Color.parseColor("#0D47A1")
            canvas.drawText("Rate", c1, y + 14f, pCatRight)
            canvas.drawText("Kgs", c2, y + 14f, pCatRight)
            canvas.drawText("Kgs x Rate", c3, y + 14f, pCatRight)
            canvas.drawText("Noted Amt", c4, y + 14f, pCatRight)
            y += 20f

            var sumRateKgs = 0.0
            var sumRateCalc = 0.0
            var sumRateNoted = 0.0

            for (r in lastRateSummaryList) {
                y = newPageIfNeeded(y, 19f)
                sumRateKgs += r.totalKgs
                sumRateCalc += r.calcAmount
                sumRateNoted += r.notedAmount

                canvas.drawRect(margin, y, pageWidth - margin, y + 19f, pBorder)
                pChildRight.color = Color.BLACK
                canvas.drawText(fmt(r.rate), c1, y + 13.5f, pChildRight)
                canvas.drawText(fmtQty(r.totalKgs), c2, y + 13.5f, pChildRight)
                canvas.drawText(fmt(r.calcAmount), c3, y + 13.5f, pChildRight)
                canvas.drawText(fmt(r.notedAmount), c4, y + 13.5f, pChildRight)
                y += 19f
            }

            y = newPageIfNeeded(y, 20f)
            pFill.color = Color.parseColor("#FFF9C4")
            canvas.drawRect(margin, y, pageWidth - margin, y + 20f, pFill)
            canvas.drawRect(margin, y, pageWidth - margin, y + 20f, pBorder)
            pCatRight.color = Color.BLACK
            canvas.drawText("TOTAL", c1, y + 14f, pCatRight)
            canvas.drawText(fmtQty(sumRateKgs), c2, y + 14f, pCatRight)
            canvas.drawText(fmt(sumRateCalc), c3, y + 14f, pCatRight)
            canvas.drawText(fmt(sumRateNoted), c4, y + 14f, pCatRight)
            y += 28f

            // SECTION 2: OPENING CASH BALANCE
            y = newPageIfNeeded(y, 32f)
            pFill.color = Color.parseColor("#E3F2FD")
            canvas.drawRect(margin, y, pageWidth - margin, y + 24f, pFill)
            canvas.drawRect(margin, y, pageWidth - margin, y + 24f, pBorder)
            pCatLeft.color = Color.parseColor("#0D47A1")
            pCatRight.color = Color.parseColor("#0D47A1")
            canvas.drawText("2. OPENING CASH BALANCE (OP. BAL)", margin + 8f, y + 16f, pCatLeft)
            canvas.drawText("Rs. ${fmt(lastOpBal)}", pageWidth - margin - 8f, y + 16f, pCatRight)
            y += 32f

            // SECTION 3: INCOMES / COLLECTION
            y = newPageIfNeeded(y, 44f)
            pFill.color = Color.parseColor("#1B5E20")
            canvas.drawRect(margin, y, pageWidth - margin, y + 22f, pFill)
            canvas.drawRect(margin, y, pageWidth - margin, y + 22f, pBorder)
            canvas.drawText("3. INCOMES / COLLECTION", margin + 8f, y + 15f, pSecHdr)
            y += 22f

            pFill.color = Color.parseColor("#F1F8E9")
            canvas.drawRect(margin, y, pageWidth - margin, y + 20f, pFill)
            canvas.drawRect(margin, y, pageWidth - margin, y + 20f, pBorder)
            pCatLeft.color = Color.parseColor("#1B5E20")
            pCatRight.color = Color.BLACK
            canvas.drawText("Cash Sales", margin + 8f, y + 14f, pCatLeft)
            canvas.drawText("Rs. ${fmt(lastCashSalesTotal)}", pageWidth - margin - 8f, y + 14f, pCatRight)
            y += 20f

            for ((catName, children) in lastCollectionTree) {
                y = newPageIfNeeded(y, 22f)
                var catSum = 0.0
                for (c in children) catSum += c.amount

                pFill.color = Color.parseColor("#F1F8E9")
                canvas.drawRect(margin, y, pageWidth - margin, y + 20f, pFill)
                canvas.drawRect(margin, y, pageWidth - margin, y + 20f, pBorder)
                pCatLeft.color = Color.parseColor("#1B5E20")
                pCatRight.color = Color.BLACK

                val arrow = if (children.isNotEmpty()) "▼" else "•"
                canvas.drawText("$arrow  $catName (${children.size})", margin + 8f, y + 14f, pCatLeft)
                canvas.drawText("Rs. ${fmt(catSum)}", pageWidth - margin - 8f, y + 14f, pCatRight)
                y += 20f

                for (idx in children.indices) {
                    y = newPageIfNeeded(y, 18f)
                    val item = children[idx]
                    val branch = if (idx == children.size - 1) "└── " else "├── "
                    canvas.drawRect(margin, y, pageWidth - margin, y + 18f, pBorder)
                    canvas.drawText("$branch${item.label} (${item.subInfo})", margin + 22f, y + 13f, pChildLeft)
                    canvas.drawText(fmt(item.amount), pageWidth - margin - 8f, y + 13f, pChildRight)
                    y += 18f
                }
            }

            y = newPageIfNeeded(y, 20f)
            pFill.color = Color.parseColor("#E8F5E9")
            canvas.drawRect(margin, y, pageWidth - margin, y + 20f, pFill)
            canvas.drawRect(margin, y, pageWidth - margin, y + 20f, pBorder)
            pCatLeft.color = Color.BLACK
            pCatRight.color = Color.parseColor("#1B5E20")
            canvas.drawText("Today Collection Total", margin + 8f, y + 14f, pCatLeft)
            canvas.drawText("Rs. ${fmt(lastTodayCollection)}", pageWidth - margin - 8f, y + 14f, pCatRight)
            y += 20f

            y = newPageIfNeeded(y, 22f)
            pFill.color = Color.parseColor("#FFF9C4")
            canvas.drawRect(margin, y, pageWidth - margin, y + 22f, pFill)
            canvas.drawRect(margin, y, pageWidth - margin, y + 22f, pBorder)
            pCatLeft.color = Color.BLACK
            pCatRight.color = Color.parseColor("#1B5E20")
            canvas.drawText("Total Cash Available (Op.Cash + Cash In)", margin + 8f, y + 15f, pCatLeft)
            canvas.drawText("Rs. ${fmt(lastTotalAvailable)}", pageWidth - margin - 8f, y + 15f, pCatRight)
            y += 30f

            // SECTION 4: EXPENSES
            y = newPageIfNeeded(y, 44f)
            pFill.color = Color.parseColor("#C62828")
            canvas.drawRect(margin, y, pageWidth - margin, y + 22f, pFill)
            canvas.drawRect(margin, y, pageWidth - margin, y + 22f, pBorder)
            canvas.drawText("4. EXPENSES (CATEGORY-WISE)", margin + 8f, y + 15f, pSecHdr)
            y += 22f

            for ((catName, items) in lastExpenseCategoryMap) {
                y = newPageIfNeeded(y, 22f)
                var catSum = 0.0
                for (it in items) catSum += it.amount

                pFill.color = Color.parseColor("#FFEBEE")
                canvas.drawRect(margin, y, pageWidth - margin, y + 20f, pFill)
                canvas.drawRect(margin, y, pageWidth - margin, y + 20f, pBorder)
                pCatLeft.color = Color.parseColor("#C62828")
                pCatRight.color = Color.BLACK
                canvas.drawText("$catName (${items.size})", margin + 8f, y + 14f, pCatLeft)
                canvas.drawText("Rs. ${fmt(catSum)}", pageWidth - margin - 8f, y + 14f, pCatRight)
                y += 20f

                for (item in items) {
                    y = newPageIfNeeded(y, 19f)
                    canvas.drawRect(margin, y, pageWidth - margin, y + 19f, pBorder)
                    canvas.drawText(item.label, margin + 16f, y + 13.5f, pChildLeft)
                    canvas.drawText(fmt(item.amount), pageWidth - margin - 8f, y + 13.5f, pChildRight)
                    y += 19f
                }
            }

            y = newPageIfNeeded(y, 22f)
            pFill.color = Color.parseColor("#FFF9C4")
            canvas.drawRect(margin, y, pageWidth - margin, y + 22f, pFill)
            canvas.drawRect(margin, y, pageWidth - margin, y + 22f, pBorder)
            pCatLeft.color = Color.BLACK
            pCatRight.color = Color.parseColor("#C62828")
            canvas.drawText("Total Expenses (-)", margin + 8f, y + 15f, pCatLeft)
            canvas.drawText("Rs. ${fmt(lastTotalExpense)}", pageWidth - margin - 8f, y + 15f, pCatRight)
            y += 30f

            // SECTION 5: CLOSING CASH BALANCE
            y = newPageIfNeeded(y, 28f)
            val clHex = if (lastClosingBal >= 0.0) "#1B5E20" else "#C62828"
            val clBgHex = if (lastClosingBal >= 0.0) "#C8E6C9" else "#FFCDD2"
            pFill.color = Color.parseColor(clBgHex)
            canvas.drawRect(margin, y, pageWidth - margin, y + 26f, pFill)
            canvas.drawRect(margin, y, pageWidth - margin, y + 26f, pBorder)
            pCatLeft.color = Color.parseColor(clHex)
            pCatRight.color = Color.parseColor(clHex)
            canvas.drawText("5. CLOSING CASH BALANCE", margin + 8f, y + 17f, pCatLeft)
            canvas.drawText("Rs. ${fmt(lastClosingBal)}", pageWidth - margin - 8f, y + 17f, pCatRight)

            pdfDoc.finishPage(page)

            val safeDate = selectedDateStr.replace("[^0-9A-Za-z_-]".toRegex(), "-")
            val fileName = "Coconut_DayBook_${safeDate}_${System.currentTimeMillis()}.pdf"

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/VeggieReports")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val resolver = contentResolver
            val collectionUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Downloads.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Files.getContentUri("external")
            }

            val pdfUri = resolver.insert(collectionUri, values)
            if (pdfUri == null) {
                pdfDoc.close()
                Toast.makeText(this, "Unable to create PDF file", Toast.LENGTH_SHORT).show()
                return
            }

            resolver.openOutputStream(pdfUri)?.use { out ->
                pdfDoc.writeTo(out)
                out.flush()
            }
            pdfDoc.close()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(pdfUri, values, null, null)
            }

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, pdfUri)
                putExtra(Intent.EXTRA_SUBJECT, "Coconut Day Book - $selectedDateStr")
                putExtra(Intent.EXTRA_TEXT, shareText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            try {
                shareIntent.setPackage("com.whatsapp")
                startActivity(shareIntent)
            } catch (e: Exception) {
                try {
                    shareIntent.setPackage("com.whatsapp.w4b")
                    startActivity(shareIntent)
                } catch (ex: Exception) {
                    shareIntent.setPackage(null)
                    startActivity(Intent.createChooser(shareIntent, "Send Coconut Day Book PDF"))
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, "PDF Error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun renderDayBookCards(
        rateSummaryList: List<RateSummaryRow>,
        opBal: Double,
        cashSalesTotal: Double,
        collectionTree: LinkedHashMap<String, ArrayList<TreeEntry>>,
        todayCollection: Double,
        totalWithOpBal: Double,
        expenseCategoryMap: LinkedHashMap<String, ArrayList<TreeEntry>>,
        totalExpense: Double,
        closingBal: Double
    ) {
        contentContainer.removeAllViews()
        val shareSb = StringBuilder("COCONUT DAY BOOK - $selectedDateStr\n\n")
        val htmlSb = StringBuilder()

        // ============================================================
        // 1. SALES SUMMARY (RATE-WISE) CARD
        // ============================================================
        val rateCard = LinearLayout(this)
        rateCard.orientation = LinearLayout.VERTICAL
        rateCard.setBackgroundColor(Color.WHITE)
        rateCard.setPadding(14, 14, 14, 14)
        val rcLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        rcLp.setMargins(0, 0, 0, 12)
        rateCard.layoutParams = rcLp

        val tvRateHdr = TextView(this)
        tvRateHdr.text = "1. SALES SUMMARY (RATE-WISE)"
        tvRateHdr.textSize = 14f
        tvRateHdr.setTypeface(null, Typeface.BOLD)
        tvRateHdr.setTextColor(Color.WHITE)
        tvRateHdr.setBackgroundColor(Color.parseColor("#0D47A1"))
        tvRateHdr.setPadding(14, 12, 14, 12)
        rateCard.addView(tvRateHdr)

        // Table Column Header Row
        val rateColRow = LinearLayout(this)
        rateColRow.orientation = LinearLayout.HORIZONTAL
        rateColRow.setBackgroundColor(Color.parseColor("#E3F2FD"))
        rateColRow.setPadding(10, 10, 10, 10)
        val rColLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        rColLp.setMargins(0, 6, 0, 2)
        rateColRow.layoutParams = rColLp

        fun makeRateCell(txt: String, weight: Float, colorInt: Int, bold: Boolean = false): TextView {
            return TextView(this).apply {
                text = txt
                textSize = 12f
                setTextColor(colorInt)
                if (bold) setTypeface(null, Typeface.BOLD)
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight)
            }
        }

        rateColRow.addView(makeRateCell("Rate", 0.9f, Color.parseColor("#0D47A1"), true))
        rateColRow.addView(makeRateCell("Kgs", 0.95f, Color.parseColor("#0D47A1"), true))
        rateColRow.addView(makeRateCell("Kgs × Rate", 1.15f, Color.parseColor("#0D47A1"), true))
        rateColRow.addView(makeRateCell("Noted Amt", 1.15f, Color.parseColor("#0D47A1"), true))
        rateCard.addView(rateColRow)

        shareSb.append("=== 1. SALES SUMMARY (RATE-WISE) ===\n")
        htmlSb.append("<tr class='sec'><td colspan='4'>1. SALES SUMMARY (RATE-WISE)</td></tr>")
        htmlSb.append("<tr class='subhdr'><th style='text-align:right;'>Rate</th><th style='text-align:right;'>Kgs</th><th style='text-align:right;'>Kgs × Rate</th><th style='text-align:right;'>Noted Amt</th></tr>")

        var totRateKgs = 0.0
        var totRateCalc = 0.0
        var totRateNoted = 0.0

        if (rateSummaryList.isEmpty()) {
            val tvEmpty = TextView(this).apply {
                text = "No sales recorded on $selectedDateStr"
                textSize = 12.5f
                setTextColor(Color.DKGRAY)
                setPadding(10, 10, 10, 10)
            }
            rateCard.addView(tvEmpty)
            htmlSb.append("<tr><td colspan='4' style='text-align:center;'>No sales recorded</td></tr>")
        } else {
            rateSummaryList.forEachIndexed { idx, r ->
                totRateKgs += r.totalKgs
                totRateCalc += r.calcAmount
                totRateNoted += r.notedAmount

                val dataRow = LinearLayout(this)
                dataRow.orientation = LinearLayout.HORIZONTAL
                dataRow.setBackgroundColor(if (idx % 2 == 0) Color.WHITE else Color.parseColor("#F8FAFC"))
                dataRow.setPadding(10, 9, 10, 9)

                dataRow.addView(makeRateCell(fmt(r.rate), 0.9f, Color.BLACK, true))
                dataRow.addView(makeRateCell(fmtQty(r.totalKgs), 0.95f, Color.BLACK, false))
                dataRow.addView(makeRateCell(fmt(r.calcAmount), 1.15f, Color.DKGRAY, false))
                dataRow.addView(makeRateCell(fmt(r.notedAmount), 1.15f, Color.parseColor("#1B5E20"), true))
                rateCard.addView(dataRow)

                shareSb.append("Rate ${fmt(r.rate)} : ${fmtQty(r.totalKgs)} Kgs | Calc: ${fmt(r.calcAmount)} | Noted: ${fmt(r.notedAmount)}\n")
                htmlSb.append("<tr><td class='r'>${fmt(r.rate)}</td><td class='r'>${fmtQty(r.totalKgs)}</td><td class='r'>${fmt(r.calcAmount)}</td><td class='r'>${fmt(r.notedAmount)}</td></tr>")
            }

            // Grand Total Row for Rate-wise Summary
            val rateTotRow = LinearLayout(this)
            rateTotRow.orientation = LinearLayout.HORIZONTAL
            rateTotRow.setBackgroundColor(Color.parseColor("#FFF9C4"))
            rateTotRow.setPadding(10, 11, 10, 11)
            val rtLp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            rtLp.setMargins(0, 4, 0, 0)
            rateTotRow.layoutParams = rtLp

            rateTotRow.addView(makeRateCell("TOTAL", 0.9f, Color.BLACK, true))
            rateTotRow.addView(makeRateCell(fmtQty(totRateKgs), 0.95f, Color.BLACK, true))
            rateTotRow.addView(makeRateCell(fmt(totRateCalc), 1.15f, Color.BLACK, true))
            rateTotRow.addView(makeRateCell(fmt(totRateNoted), 1.15f, Color.parseColor("#0D47A1"), true))
            rateCard.addView(rateTotRow)

            shareSb.append("TOTAL SALES : ${fmtQty(totRateKgs)} Kgs | Calc: Rs. ${fmt(totRateCalc)} | Noted: Rs. ${fmt(totRateNoted)}\n\n")
            htmlSb.append("<tr class='tot'><td class='r'>TOTAL</td><td class='r'>${fmtQty(totRateKgs)}</td><td class='r'>${fmt(totRateCalc)}</td><td class='r'>${fmt(totRateNoted)}</td></tr>")
        }

        contentContainer.addView(rateCard)

        // ============================================================
        // 2. OPENING CASH BALANCE
        // ============================================================
        shareSb.append("Opening Cash Balance : Rs. ${fmt(opBal)}\n\n")
        contentContainer.addView(
            makeSingleBannerCard("2. OPENING CASH BALANCE (OP. BAL)", "Rs. ${fmt(opBal)}", "#1565C0", "#E3F2FD")
        )
        htmlSb.append("<tr class='op'><td colspan='3'>2. OPENING CASH BALANCE (OP. BAL)</td><td class='r'>${fmt(opBal)}</td></tr>")

        // ============================================================
        // 3. INCOMES / COLLECTION
        // ============================================================
        val colCard = LinearLayout(this)
        colCard.orientation = LinearLayout.VERTICAL
        colCard.setBackgroundColor(Color.WHITE)
        colCard.setPadding(14, 14, 14, 14)
        val colLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        colLp.setMargins(0, 0, 0, 12)
        colCard.layoutParams = colLp

        val tvColHdr = TextView(this)
        tvColHdr.text = "3. INCOMES / COLLECTION"
        tvColHdr.textSize = 14f
        tvColHdr.setTypeface(null, Typeface.BOLD)
        tvColHdr.setTextColor(Color.WHITE)
        tvColHdr.setBackgroundColor(Color.parseColor("#1B5E20"))
        tvColHdr.setPadding(14, 12, 14, 12)
        colCard.addView(tvColHdr)

        shareSb.append("=== 3. INCOMES / COLLECTION ===\n")

        val cashSalesRow = LinearLayout(this)
        cashSalesRow.orientation = LinearLayout.HORIZONTAL
        cashSalesRow.gravity = Gravity.CENTER_VERTICAL
        cashSalesRow.setBackgroundColor(Color.parseColor("#F1F8E9"))
        cashSalesRow.setPadding(14, 14, 14, 14)
        val csLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        csLp.setMargins(0, 8, 0, 2)
        cashSalesRow.layoutParams = csLp

        val tvCashLbl = TextView(this)
        tvCashLbl.text = "Cash Sales"
        tvCashLbl.textSize = 13.5f
        tvCashLbl.setTypeface(null, Typeface.BOLD)
        tvCashLbl.setTextColor(Color.parseColor("#1B5E20"))
        tvCashLbl.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

        val tvCashAmt = TextView(this)
        tvCashAmt.text = "Rs. ${fmt(cashSalesTotal)}"
        tvCashAmt.textSize = 13.5f
        tvCashAmt.setTypeface(null, Typeface.BOLD)
        tvCashAmt.setTextColor(Color.BLACK)
        tvCashAmt.gravity = Gravity.END

        cashSalesRow.addView(tvCashLbl)
        cashSalesRow.addView(tvCashAmt)
        colCard.addView(cashSalesRow)

        shareSb.append("• Cash Sales : Rs. ${fmt(cashSalesTotal)}\n")
        htmlSb.append("<tr class='cat'><td colspan='2'>Cash Sales</td><td>Total Cash Sales</td><td class='r'>${fmt(cashSalesTotal)}</td></tr>")

        appendTreeBranches(colCard, "#1B5E20", "#F1F8E9", collectionTree, shareSb, htmlSb)

        colCard.addView(makeSummaryStripRow("Today Collection Total", "Rs. ${fmt(todayCollection)}", "#E8F5E9", "#1B5E20"))
        htmlSb.append("<tr class='tot'><td colspan='3'>Today Collection Total</td><td class='r'>${fmt(todayCollection)}</td></tr>")

        colCard.addView(makeSummaryStripRow("Total Cash Available (Op.Cash + Cash In)", "Rs. ${fmt(totalWithOpBal)}", "#FFF9C4", "#1B5E20"))
        shareSb.append("Total Cash Available : Rs. ${fmt(totalWithOpBal)}\n\n")
        htmlSb.append("<tr class='tot'><td colspan='3'>Total Cash Available (Op.Cash + Cash In)</td><td class='r'>${fmt(totalWithOpBal)}</td></tr>")

        contentContainer.addView(colCard)

        // ============================================================
        // 4. EXPENSES (CATEGORY-WISE)
        // ============================================================
        val expSectionCard = LinearLayout(this)
        expSectionCard.orientation = LinearLayout.VERTICAL
        expSectionCard.setBackgroundColor(Color.WHITE)
        expSectionCard.setPadding(14, 14, 14, 14)
        val expSecLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        expSecLp.setMargins(0, 0, 0, 12)
        expSectionCard.layoutParams = expSecLp

        val tvExpMainHdr = TextView(this)
        tvExpMainHdr.text = "4. EXPENSES (CATEGORY-WISE)"
        tvExpMainHdr.textSize = 14f
        tvExpMainHdr.setTypeface(null, Typeface.BOLD)
        tvExpMainHdr.setTextColor(Color.WHITE)
        tvExpMainHdr.setBackgroundColor(Color.parseColor("#C62828"))
        tvExpMainHdr.setPadding(14, 12, 14, 12)
        expSectionCard.addView(tvExpMainHdr)

        shareSb.append("=== 4. EXPENSES (CATEGORY-WISE) ===\n")

        for ((catName, items) in expenseCategoryMap) {
            var catSum = 0.0
            for (it in items) catSum += it.amount

            val singleCatBox = LinearLayout(this)
            singleCatBox.orientation = LinearLayout.VERTICAL
            singleCatBox.setBackgroundColor(Color.parseColor("#FFF8F8"))
            singleCatBox.setPadding(10, 10, 10, 10)
            val scLp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            scLp.setMargins(0, 10, 0, 0)
            singleCatBox.layoutParams = scLp

            val catHeaderRow = LinearLayout(this)
            catHeaderRow.orientation = LinearLayout.HORIZONTAL
            catHeaderRow.gravity = Gravity.CENTER_VERTICAL
            catHeaderRow.setBackgroundColor(Color.parseColor("#FFCDD2"))
            catHeaderRow.setPadding(12, 10, 12, 10)

            val tvCatTitle = TextView(this)
            tvCatTitle.text = "$catName (${items.size})"
            tvCatTitle.textSize = 13.5f
            tvCatTitle.setTypeface(null, Typeface.BOLD)
            tvCatTitle.setTextColor(Color.parseColor("#B71C1C"))
            tvCatTitle.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

            val tvCatTotal = TextView(this)
            tvCatTotal.text = "Rs. ${fmt(catSum)}"
            tvCatTotal.textSize = 13.5f
            tvCatTotal.setTypeface(null, Typeface.BOLD)
            tvCatTotal.setTextColor(Color.BLACK)
            tvCatTotal.gravity = Gravity.END

            catHeaderRow.addView(tvCatTitle)
            catHeaderRow.addView(tvCatTotal)
            singleCatBox.addView(catHeaderRow)

            shareSb.append("[$catName] : Rs. ${fmt(catSum)}\n")
            htmlSb.append("<tr class='cat'><td colspan='2'>$catName (${items.size})</td><td>Category Total</td><td class='r'>${fmt(catSum)}</td></tr>")

            for (item in items) {
                val itemRow = LinearLayout(this)
                itemRow.orientation = LinearLayout.HORIZONTAL
                itemRow.gravity = Gravity.CENTER_VERTICAL
                itemRow.setBackgroundColor(Color.WHITE)
                itemRow.setPadding(14, 9, 12, 9)
                val irLp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                irLp.setMargins(0, 3, 0, 0)
                itemRow.layoutParams = irLp

                val tvItemLabel = TextView(this)
                tvItemLabel.text = item.label
                tvItemLabel.textSize = 12.5f
                tvItemLabel.setTypeface(null, Typeface.BOLD)
                tvItemLabel.setTextColor(Color.BLACK)
                tvItemLabel.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

                val tvItemAmt = TextView(this)
                tvItemAmt.text = fmt(item.amount)
                tvItemAmt.textSize = 12.5f
                tvItemAmt.setTypeface(null, Typeface.BOLD)
                tvItemAmt.setTextColor(Color.parseColor("#C62828"))
                tvItemAmt.gravity = Gravity.END

                itemRow.addView(tvItemLabel)
                itemRow.addView(tvItemAmt)
                singleCatBox.addView(itemRow)

                shareSb.append("   • ${item.label} : Rs. ${fmt(item.amount)}\n")
                htmlSb.append("<tr class='child'><td colspan='2' class='indent'>${item.label}</td><td>${item.subInfo}</td><td class='r'>${fmt(item.amount)}</td></tr>")
            }

            expSectionCard.addView(singleCatBox)
        }

        expSectionCard.addView(makeSummaryStripRow("Total Expenses (-)", "Rs. ${fmt(totalExpense)}", "#FFF9C4", "#C62828"))
        shareSb.append("Total Expenses (-) : Rs. ${fmt(totalExpense)}\n\n")
        htmlSb.append("<tr class='tot'><td colspan='3'>Total Expenses (-)</td><td class='r'>${fmt(totalExpense)}</td></tr>")

        contentContainer.addView(expSectionCard)

        // ============================================================
        // 5. CLOSING CASH BALANCE
        // ============================================================
        val clColor = if (closingBal >= 0.0) "#1B5E20" else "#C62828"
        val clBg = if (closingBal >= 0.0) "#C8E6C9" else "#FFCDD2"
        contentContainer.addView(
            makeSingleBannerCard("5. CLOSING CASH BALANCE", "Rs. ${fmt(closingBal)}", clColor, clBg)
        )

        shareSb.append("\n------------------------------\n")
        shareSb.append("Opening Cash     : Rs. ${fmt(opBal)}\n")
        shareSb.append("Today Collection : Rs. ${fmt(todayCollection)}\n")
        shareSb.append("Total Cash Avail : Rs. ${fmt(totalWithOpBal)}\n")
        shareSb.append("Total Expenses   : Rs. ${fmt(totalExpense)}\n")
        shareSb.append("CLOSING CASH     : Rs. ${fmt(closingBal)}\n")
        shareText = shareSb.toString()

        htmlSb.append("<tr class='cl'><td colspan='3'>5. CLOSING CASH BALANCE</td><td class='r'>${fmt(closingBal)}</td></tr>")

        printableHtml = """
            <html>
            <head>
            <style>
                @page { size: A4 portrait; margin: 8mm; }
                body { font-family: Arial, sans-serif; color: #000; font-size: 12px; }
                h1 { text-align: center; font-size: 19px; margin: 0; }
                h2 { text-align: center; font-size: 12px; margin: 2px 0 4px 0; }
                h3 { text-align: center; font-size: 15px; margin: 4px 0 10px 0; text-decoration: underline; }
                table { width: 100%; border-collapse: collapse; }
                th, td { border: 1px solid #000; padding: 6px; }
                th { background: #E0E0E0; text-align: left; }
                td.r { text-align: right; font-weight: bold; }
                tr.sec td { background: #0D47A1; color: #FFF; font-weight: bold; }
                tr.subhdr th { background: #E3F2FD; color: #0D47A1; }
                tr.op td { background: #E3F2FD; font-weight: bold; font-size: 13px; }
                tr.cat td { background: #F5F5F5; font-weight: bold; }
                tr.child td.indent { padding-left: 24px; }
                tr.tot td { background: #FFF9C4; font-weight: bold; }
                tr.cl td { background: #C8E6C9; font-weight: bold; font-size: 14px; }
            </style>
            </head>
            <body>
                <h1>THIRUVENI COCONUTS</h1>
                <h2>SHOP NO B98, PERIYAR VEGETABLE MARKET, KOYAMBEDU</h2>
                <h3>COCONUT DAY BOOK  |  DATE: $selectedDateStr</h3>
                <table>
                    <tbody>
                        $htmlSb
                    </tbody>
                </table>
            </body>
            </html>
        """.trimIndent()
    }

    private fun appendTreeBranches(
        card: LinearLayout,
        headerBgHex: String,
        branchBgHex: String,
        treeData: LinkedHashMap<String, ArrayList<TreeEntry>>,
        shareSb: StringBuilder,
        htmlSb: StringBuilder
    ) {
        for ((categoryName, children) in treeData) {
            var catSum = 0.0
            for (c in children) catSum += c.amount

            val parentRow = LinearLayout(this)
            parentRow.orientation = LinearLayout.HORIZONTAL
            parentRow.gravity = Gravity.CENTER_VERTICAL
            parentRow.setBackgroundColor(Color.parseColor(branchBgHex))
            parentRow.setPadding(14, 14, 14, 14)
            val pLp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            pLp.setMargins(0, 8, 0, 2)
            parentRow.layoutParams = pLp

            val arrowChar = if (children.isNotEmpty()) "▼" else "•"
            val tvNodeTitle = TextView(this)
            tvNodeTitle.text = "$arrowChar  $categoryName (${children.size})"
            tvNodeTitle.textSize = 13.5f
            tvNodeTitle.setTypeface(null, Typeface.BOLD)
            tvNodeTitle.setTextColor(Color.parseColor(headerBgHex))
            tvNodeTitle.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

            val tvNodeTotal = TextView(this)
            tvNodeTotal.text = "Rs. ${fmt(catSum)}"
            tvNodeTotal.textSize = 13.5f
            tvNodeTotal.setTypeface(null, Typeface.BOLD)
            tvNodeTotal.setTextColor(Color.BLACK)
            tvNodeTotal.gravity = Gravity.END

            parentRow.addView(tvNodeTitle)
            parentRow.addView(tvNodeTotal)
            card.addView(parentRow)

            shareSb.append("• $categoryName : Rs. ${fmt(catSum)}\n")
            htmlSb.append("<tr class='cat'><td colspan='2'>$arrowChar $categoryName (${children.size})</td><td>Category Total</td><td class='r'>${fmt(catSum)}</td></tr>")

            if (children.isNotEmpty()) {
                val childrenBox = LinearLayout(this)
                childrenBox.orientation = LinearLayout.VERTICAL
                childrenBox.setPadding(24, 4, 8, 6)
                childrenBox.visibility = View.VISIBLE

                for (idx in children.indices) {
                    val entry = children[idx]
                    val isLastChild = (idx == children.size - 1)
                    val branchPrefix = if (isLastChild) "└── " else "├── "

                    val childRow = LinearLayout(this)
                    childRow.orientation = LinearLayout.HORIZONTAL
                    childRow.gravity = Gravity.CENTER_VERTICAL
                    childRow.setPadding(6, 8, 6, 8)

                    val tvChildLabel = TextView(this)
                    tvChildLabel.text = "$branchPrefix${entry.label} (${entry.subInfo})"
                    tvChildLabel.textSize = 12.5f
                    tvChildLabel.setTextColor(Color.DKGRAY)
                    tvChildLabel.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

                    val tvChildAmt = TextView(this)
                    tvChildAmt.text = fmt(entry.amount)
                    tvChildAmt.textSize = 12.5f
                    tvChildAmt.setTypeface(null, Typeface.BOLD)
                    tvChildAmt.setTextColor(Color.BLACK)
                    tvChildAmt.gravity = Gravity.END

                    childRow.addView(tvChildLabel)
                    childRow.addView(tvChildAmt)
                    childrenBox.addView(childRow)

                    shareSb.append("   $branchPrefix${entry.label} : Rs. ${fmt(entry.amount)}\n")
                    htmlSb.append("<tr class='child'><td colspan='2' class='indent'>$branchPrefix${entry.label}</td><td>${entry.subInfo}</td><td class='r'>${fmt(entry.amount)}</td></tr>")
                }

                parentRow.setOnClickListener {
                    if (childrenBox.visibility == View.VISIBLE) {
                        childrenBox.visibility = View.GONE
                        tvNodeTitle.text = "▶  $categoryName (${children.size})"
                    } else {
                        childrenBox.visibility = View.VISIBLE
                        tvNodeTitle.text = "▼  $categoryName (${children.size})"
                    }
                }

                card.addView(childrenBox)
            }
        }
    }

    private fun makeSingleBannerCard(label: String, value: String, textColorHex: String, bgHex: String): LinearLayout {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.HORIZONTAL
        card.gravity = Gravity.CENTER_VERTICAL
        card.setBackgroundColor(Color.parseColor(bgHex))
        card.setPadding(20, 18, 20, 18)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(0, 0, 0, 12)
        card.layoutParams = lp

        val tvL = TextView(this)
        tvL.text = label
        tvL.textSize = 14.5f
        tvL.setTypeface(null, Typeface.BOLD)
        tvL.setTextColor(Color.parseColor(textColorHex))
        tvL.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

        val tvR = TextView(this)
        tvR.text = value
        tvR.textSize = 16.5f
        tvR.setTypeface(null, Typeface.BOLD)
        tvR.setTextColor(Color.parseColor(textColorHex))
        tvR.gravity = Gravity.END

        card.addView(tvL)
        card.addView(tvR)
        return card
    }

    private fun makeSummaryStripRow(label: String, value: String, bgHex: String, textHex: String): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setBackgroundColor(Color.parseColor(bgHex))
        row.setPadding(14, 12, 14, 12)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(0, 6, 0, 0)
        row.layoutParams = lp

        val tvL = TextView(this)
        tvL.text = label
        tvL.textSize = 13.5f
        tvL.setTypeface(null, Typeface.BOLD)
        tvL.setTextColor(Color.BLACK)
        tvL.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

        val tvR = TextView(this)
        tvR.text = value
        tvR.textSize = 14f
        tvR.setTypeface(null, Typeface.BOLD)
        tvR.setTextColor(Color.parseColor(textHex))
        tvR.gravity = Gravity.END

        row.addView(tvL)
        row.addView(tvR)
        return row
    }

    private fun printDayBookPdf() {
        if (printableHtml.isEmpty()) {
            Toast.makeText(this, "Please wait for Day Book to load", Toast.LENGTH_SHORT).show()
            return
        }
        printWebView = WebView(this)
        printWebView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = getSystemService(Context.PRINT_SERVICE) as PrintManager
                val printAdapter = printWebView.createPrintDocumentAdapter("Coconut_DayBook_$selectedDateStr")
                val builder = PrintAttributes.Builder()
                builder.setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                builder.setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                printManager.print("Coconut Day Book", printAdapter, builder.build())
            }
        }
        printWebView.loadDataWithBaseURL(null, printableHtml, "text/HTML", "UTF-8", null)
        Toast.makeText(this, "Preparing A4 PDF...", Toast.LENGTH_SHORT).show()
    }
}
