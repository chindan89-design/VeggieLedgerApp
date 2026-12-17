package com.shop.veggieledger

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.Gravity
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Calendar
import java.util.Locale
import java.util.TreeMap
import kotlin.math.abs

class MonthlyReportActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var spMonth: Spinner
    private lateinit var spYear: Spinner
    private lateinit var spItem: Spinner
    private lateinit var containerLayout: LinearLayout
    private lateinit var printWebView: WebView

    private val monthNames = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )
    private val yearOptions = listOf("2024", "2025", "2026", "2027", "2028", "2029", "2030")
    private val itemOptions = listOf("All Items", "COCONUT", "Onion", "Tomato", "Potato")

    private var lastA4Html: String = ""
    private var currentReportTitle: String = ""

    private val headerBlue = Color.parseColor("#1D4ED8")
    private val headerDark = Color.parseColor("#0F172A")
    private val pageBg = Color.parseColor("#EEF2F6")
    private val cardWhite = Color.WHITE
    private val greenDark = Color.parseColor("#166534")
    private val redDark = Color.parseColor("#B91C1C")
    private val orangeBtn = Color.parseColor("#EA580C")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = "Monthly Report"

        buildBaseUi()
        generateMonthlyReport()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun fmt(v: Double): String {
        return if (abs(v) < 0.005) "0.00" else String.format(Locale.US, "%.2f", v)
    }

    private fun fmtQty(v: Double): String {
        return if (abs(v - v.toLong()) < 0.005) v.toLong().toString()
        else String.format(Locale.US, "%.2f", v)
    }

    private fun roundBg(fill: Int, radiusDp: Int = 10, stroke: Int = Color.TRANSPARENT): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            cornerRadius = dp(radiusDp).toFloat()
            if (stroke != Color.TRANSPARENT) setStroke(dp(1), stroke)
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

    private fun extractDateMonthYear(doc: DocumentSnapshot): Triple<String, Int, Int>? {
        val rawDate = doc.get("date") ?: doc.get("salesDate") ?: doc.get("purchaseDate") ?: doc.get("billDate")
        if (rawDate is Number) {
            return numericDateToInfo(rawDate.toLong())
        }
        val str = safeString(doc, "date", "salesDate", "purchaseDate", "billDate")
        if (str.isEmpty()) return null
        val asLong = str.toLongOrNull()
        if (asLong != null) return numericDateToInfo(asLong)

        val clean = str.trim().substringBefore(" ")
        val parts = clean.split("-", "/", ".")
        if (parts.size != 3) return null
        val p0 = parts[0].trim().toIntOrNull() ?: return null
        val p1 = parts[1].trim().toIntOrNull() ?: return null
        val p2 = parts[2].trim().toIntOrNull() ?: return null

        val y: Int
        val m: Int
        if (p0 > 1000) {
            y = p0
            m = p1
        } else {
            m = p1
            y = if (p2 < 100) 2000 + p2 else p2
        }
        return Triple(clean, m, y)
    }

    private fun numericDateToInfo(num: Long): Triple<String, Int, Int>? {
        val c = Calendar.getInstance()
        if (num in 30000..70000) {
            c.clear()
            c.set(1899, Calendar.DECEMBER, 30, 12, 0, 0)
            c.add(Calendar.DAY_OF_YEAR, num.toInt())
        } else {
            val ms = when {
                num > 100000000000L -> num
                num > 1000000000L -> num * 1000L
                else -> return null
            }
            c.timeInMillis = ms
        }
        val d = c.get(Calendar.DAY_OF_MONTH)
        val m = c.get(Calendar.MONTH) + 1
        val y = c.get(Calendar.YEAR)
        val disp = String.format(Locale.US, "%02d-%02d-%04d", d, m, y)
        return Triple(disp, m, y)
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

    private fun buildBaseUi() {
        val root = ScrollView(this).apply {
            setBackgroundColor(pageBg)
            setPadding(dp(10), dp(10), dp(10), dp(16))
        }
        val mainCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(mainCol)

        // Filter Card
        val filterCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 12, Color.parseColor("#CBD5E1"))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

        filterCard.addView(TextView(this).apply {
            text = "THIRUVENI COCONUTS — MONTHLY REPORT"
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(headerDark)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
        })

        val rowSpinners = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
        }

        val cal = Calendar.getInstance()
        val currMonthIdx = cal.get(Calendar.MONTH)
        val currYearStr = cal.get(Calendar.YEAR).toString()

        spMonth = Spinner(this).apply {
            adapter = ArrayAdapter(this@MonthlyReportActivity, android.R.layout.simple_spinner_dropdown_item, monthNames)
            setSelection(currMonthIdx)
            background = roundBg(Color.parseColor("#EFF6FF"), 8, Color.parseColor("#93C5FD"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f).apply {
                marginEnd = dp(4)
            }
        }

        spYear = Spinner(this).apply {
            adapter = ArrayAdapter(this@MonthlyReportActivity, android.R.layout.simple_spinner_dropdown_item, yearOptions)
            val yIdx = yearOptions.indexOf(currYearStr)
            if (yIdx >= 0) setSelection(yIdx)
            background = roundBg(Color.parseColor("#EFF6FF"), 8, Color.parseColor("#93C5FD"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f).apply {
                marginEnd = dp(4)
            }
        }

        spItem = Spinner(this).apply {
            adapter = ArrayAdapter(this@MonthlyReportActivity, android.R.layout.simple_spinner_dropdown_item, itemOptions)
            setSelection(0)
            background = roundBg(Color.parseColor("#EFF6FF"), 8, Color.parseColor("#93C5FD"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f)
        }

        rowSpinners.addView(spMonth)
        rowSpinners.addView(spYear)
        rowSpinners.addView(spItem)
        filterCard.addView(rowSpinners)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val btnGenerate = Button(this).apply {
            text = "GENERATE REPORT"
            setBackgroundColor(headerBlue)
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f).apply {
                marginEnd = dp(5)
            }
            setOnClickListener { generateMonthlyReport() }
        }
        val btnPrint = Button(this).apply {
            text = "PRINT A4 PDF"
            setBackgroundColor(orangeBtn)
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(5)
            }
            setOnClickListener { printA4Report() }
        }
        btnRow.addView(btnGenerate)
        btnRow.addView(btnPrint)
        filterCard.addView(btnRow)

        mainCol.addView(filterCard)

        containerLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        mainCol.addView(containerLayout)

        setContentView(root)
    }

    private fun makeCell(
        text: String,
        right: Boolean,
        bold: Boolean,
        bg: Int,
        colorHex: Int = Color.BLACK
    ): TextView {
        return TextView(this).apply {
            this.text = text
            setTextColor(colorHex)
            setBackgroundColor(bg)
            textSize = 12.5f
            setPadding(dp(8), dp(7), dp(8), dp(7))
            gravity = if (right) Gravity.END or Gravity.CENTER_VERTICAL else Gravity.START or Gravity.CENTER_VERTICAL
            if (bold) setTypeface(null, Typeface.BOLD)
            layoutParams = TableRow.LayoutParams(
                TableRow.LayoutParams.WRAP_CONTENT,
                TableRow.LayoutParams.MATCH_PARENT
            ).apply {
                setMargins(1, 1, 1, 1)
            }
        }
    }

    private fun addSectionTableCard(
        title: String,
        headers: List<String>,
        rightCols: Set<Int>,
        rows: List<List<String>>,
        highlightLastRow: Boolean = false
    ) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 10, Color.parseColor("#CBD5E1"))
            setPadding(dp(10), dp(8), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

        card.addView(TextView(this).apply {
            text = title
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setBackgroundColor(headerBlue)
            setPadding(dp(10), dp(7), dp(10), dp(7))
        })

        val hScroll = HorizontalScrollView(this)
        val tbl = TableLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            setPadding(1, 1, 1, 1)
        }

        if (headers.isNotEmpty()) {
            val hdr = TableRow(this).apply { setBackgroundColor(Color.BLACK) }
            headers.forEachIndexed { idx, h ->
                hdr.addView(makeCell(h, idx in rightCols, true, Color.parseColor("#E2E8F0")))
            }
            tbl.addView(hdr)
        }

        rows.forEachIndexed { rIdx, r ->
            val isLast = highlightLastRow && rIdx == rows.size - 1
            val bg = if (isLast) Color.parseColor("#FEF08A") else if (rIdx % 2 == 0) Color.WHITE else Color.parseColor("#F8FAFC")
            val tr = TableRow(this).apply { setBackgroundColor(Color.BLACK) }
            r.forEachIndexed { cIdx, valStr ->
                tr.addView(makeCell(valStr, cIdx in rightCols, isLast || cIdx == 0, bg))
            }
            tbl.addView(tr)
        }

        hScroll.addView(tbl)
        card.addView(hScroll)
        containerLayout.addView(card)
    }

    private fun generateMonthlyReport() {
        val targetMonth = spMonth.selectedItemPosition + 1
        val targetMonthName = monthNames[spMonth.selectedItemPosition]
        val targetYear = yearOptions[spYear.selectedItemPosition].toInt()
        val selectedItem = itemOptions[spItem.selectedItemPosition]
        val filterAllItems = selectedItem.equals("All Items", ignoreCase = true)

        currentReportTitle = "$targetMonthName $targetYear  |  Item: $selectedItem"

        containerLayout.removeAllViews()
        containerLayout.addView(TextView(this).apply {
            text = "Loading Monthly Report for $currentReportTitle..."
            setPadding(dp(12), dp(12), dp(12), dp(12))
        })

        // 1. FETCH PURCHASES
        db.collection("purchases").get().addOnSuccessListener { purSnap ->
            val purchaseRows = ArrayList<List<String>>()
            var totalPurQty = 0.0
            var totalPurKudumi = 0.0
            var totalPurKeethu = 0.0
            var totalPurNetKgs = 0.0
            var totalPurchaseAmt = 0.0

            for (doc in purSnap) {
                val dInfo = extractDateMonthYear(doc) ?: continue
                val (dispDate, m, y) = dInfo
                if (m != targetMonth || y != targetYear) continue

                val itm = safeString(doc, "itemName").ifEmpty { "COCONUT" }
                if (!filterAllItems && !itm.equals(selectedItem, ignoreCase = true)) continue

                val sup = safeString(doc, "supplierName", "name").ifEmpty { "Supplier" }
                val qty = safeDouble(doc, "grossKgs").let { if (it > 0.0) it else safeDouble(doc, "totalKgs", "kgs", "netKgs") }
                val kudumi = safeDouble(doc, "kudumiKgs")
                val keethu = safeDouble(doc, "keethuKgs")
                val netKgs = safeDouble(doc, "totalKgs", "kgs", "netKgs")
                val rate = safeDouble(doc, "rate", "ratePerKg")
                val amt = safeDouble(doc, "grandTotal", "amount")

                totalPurQty += qty
                totalPurKudumi += kudumi
                totalPurKeethu += keethu
                totalPurNetKgs += netKgs
                totalPurchaseAmt += amt

                purchaseRows.add(
                    listOf(
                        dispDate,
                        sup,
                        itm,
                        fmtQty(qty),
                        fmtQty(kudumi),
                        fmtQty(keethu),
                        fmtQty(netKgs),
                        fmt(rate),
                        fmt(amt)
                    )
                )
            }

            purchaseRows.sortBy { it[0] }
            purchaseRows.add(
                listOf(
                    "TOTAL",
                    "${purchaseRows.size} Bills",
                    selectedItem,
                    fmtQty(totalPurQty),
                    fmtQty(totalPurKudumi),
                    fmtQty(totalPurKeethu),
                    fmtQty(totalPurNetKgs),
                    "-",
                    fmt(totalPurchaseAmt)
                )
            )

            // 2. FETCH SALES
            db.collection("sales").get().addOnSuccessListener { salSnap ->
                var totalSalesAmt = 0.0
                var totalSalesKgs = 0.0

                for (doc in salSnap) {
                    val dInfo = extractDateMonthYear(doc) ?: continue
                    val (_, m, y) = dInfo
                    if (m != targetMonth || y != targetYear) continue

                    val itm = safeString(doc, "itemName").ifEmpty { "COCONUT" }
                    if (!filterAllItems && !itm.equals(selectedItem, ignoreCase = true)) continue

                    totalSalesAmt += safeDouble(doc, "grandTotal", "amount", "totalAmount")
                    totalSalesKgs += safeDouble(doc, "qtyKgs", "netKgs", "kgs", "qty")
                }

                // 3. FETCH EXPENSES (Check both expenses_income and expenses collections)
                fun finishWithExpenses(expDocs: List<DocumentSnapshot>) {
                    val catMap = TreeMap<String, MutableMap<String, Double>>()
                    var totalExpenses = 0.0

                    for (doc in expDocs) {
                        val dInfo = extractDateMonthYear(doc) ?: continue
                        val (_, m, y) = dInfo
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

                    // RENDER ON SCREEN
                    containerLayout.removeAllViews()

                    // Section 1: Purchase List
                    addSectionTableCard(
                        "1. TOTAL PURCHASE LIST ($currentReportTitle)",
                        listOf("Date", "Supplier Name", "Item", "Qty", "Kudumi", "Keethu", "Net Kgs", "Rate", "Amount"),
                        setOf(3, 4, 5, 6, 7, 8),
                        purchaseRows,
                        highlightLastRow = true
                    )

                    // Section 2: Sales & Gross Profit
                    addSectionTableCard(
                        "2. MONTHLY SALES & GROSS PROFIT",
                        listOf("Particulars", "Amount (Rs)"),
                        setOf(1),
                        listOf(
                            listOf("Total Purchase Amount", fmt(totalPurchaseAmt)),
                            listOf("Total Sales Amount (${fmtQty(totalSalesKgs)} Kgs)", fmt(totalSalesAmt)),
                            listOf("Purchase − Sales (Gross Profit)", fmt(grossProfit))
                        ),
                        highlightLastRow = true
                    )

                    // Section 3: Expenses Category-wise
                    val expRows = ArrayList<List<String>>()
                    for ((catName, itemsMap) in catMap) {
                        var catSub = 0.0
                        expRows.add(listOf("▸ $catName", ""))
                        for ((lbl, amt) in itemsMap) {
                            catSub += amt
                            expRows.add(listOf("    $lbl", fmt(amt)))
                        }
                        expRows.add(listOf("  Subtotal ($catName)", fmt(catSub)))
                    }
                    if (expRows.isEmpty()) {
                        expRows.add(listOf("No expenses recorded in $targetMonthName $targetYear", "0.00"))
                    }
                    expRows.add(listOf("TOTAL EXPENSES", fmt(totalExpenses)))

                    addSectionTableCard(
                        "3. EXPENSES (CATEGORY-WISE)",
                        listOf("Category / Particulars", "Amount (Rs)"),
                        setOf(1),
                        expRows,
                        highlightLastRow = true
                    )

                    // Section 4: Final Profit / Loss Card
                    val finalCard = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        background = roundBg(if (finalProfitLoss >= 0) Color.parseColor("#DCFCE7") else Color.parseColor("#FEE2E2"), 12, Color.parseColor("#94A3B8"))
                        setPadding(dp(16), dp(14), dp(16), dp(14))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        )
                    }
                    finalCard.addView(TextView(this).apply {
                        text = "PROFIT / LOSS"
                        textSize = 13f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(headerDark)
                        gravity = Gravity.CENTER
                    })
                    finalCard.addView(TextView(this).apply {
                        text = "Rs. ${fmt(finalProfitLoss)}"
                        textSize = 24f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(if (finalProfitLoss >= 0) greenDark else redDark)
                        gravity = Gravity.CENTER
                        setPadding(0, dp(4), 0, 0)
                    })
                    containerLayout.addView(finalCard)

                    // BUILD A4 HTML FOR PRINT
                    buildA4Html(purchaseRows, totalPurchaseAmt, totalSalesAmt, totalSalesKgs, grossProfit, expRows, totalExpenses, finalProfitLoss)
                }

                db.collection("expenses_income").get().addOnSuccessListener { eiSnap ->
                    if (!eiSnap.isEmpty) {
                        finishWithExpenses(eiSnap.documents)
                    } else {
                        db.collection("expenses").get().addOnSuccessListener { eSnap ->
                            finishWithExpenses(eSnap.documents)
                        }
                    }
                }.addOnFailureListener {
                    db.collection("expenses").get().addOnSuccessListener { eSnap ->
                        finishWithExpenses(eSnap.documents)
                    }
                }
            }
        }
    }

    private fun rowsToHtml(rows: List<List<String>>, rightCols: Set<Int>, highlightLast: Boolean): String {
        val sb = StringBuilder()
        rows.forEachIndexed { idx, r ->
            val cls = if (highlightLast && idx == rows.size - 1) " class='hi'" else ""
            sb.append("<tr$cls>")
            r.forEachIndexed { cIdx, v ->
                val a = if (cIdx in rightCols) " class='r'" else ""
                sb.append("<td$a>$v</td>")
            }
            sb.append("</tr>")
        }
        return sb.toString()
    }

    private fun buildA4Html(
        purchaseRows: List<List<String>>,
        totalPur: Double,
        totalSal: Double,
        totalSalKgs: Double,
        grossProfit: Double,
        expRows: List<List<String>>,
        totalExp: Double,
        finalPl: Double
    ) {
        lastA4Html = """
            <html>
            <head>
            <style>
                * { box-sizing: border-box; }
                @page { size: A4 portrait; margin: 6mm; }
                body { font-family: Arial, sans-serif; color: #000; font-size: 10.5px; margin: 0; }
                .hdr { text-align: center; margin-bottom: 8px; }
                h1 { font-size: 16px; margin: 0; }
                p { font-size: 11px; margin: 2px 0; font-weight: bold; }
                table { width: 100%; border-collapse: collapse; margin-bottom: 10px; }
                th, td { border: 1px solid #000; padding: 3.5px 5px; }
                th { background: #E2E8F0; text-align: left; }
                td.r, th.r { text-align: right; }
                tr.hi td { background: #FEF08A; font-weight: bold; }
                .final { border: 2px solid #000; padding: 10px; text-align: center; font-size: 15px; font-weight: bold; background: #F1F5F9; }
            </style>
            </head>
            <body>
                <div class="hdr">
                    <h1>THIRUVENI COCONUTS — MONTHLY REPORT</h1>
                    <p>$currentReportTitle</p>
                </div>
                <table>
                    <tr><th colspan="9">1. TOTAL PURCHASE LIST</th></tr>
                    <tr>
                        <th>Date</th><th>Supplier Name</th><th>Item</th>
                        <th class="r">Qty</th><th class="r">Kudumi</th><th class="r">Keethu</th>
                        <th class="r">Net Kgs</th><th class="r">Rate</th><th class="r">Amount</th>
                    </tr>
                    ${rowsToHtml(purchaseRows, setOf(3, 4, 5, 6, 7, 8), true)}
                </table>
                <table>
                    <tr><th colspan="2">2. MONTHLY SALES &amp; GROSS PROFIT</th></tr>
                    <tr><td>Total Purchase Amount</td><td class="r">${fmt(totalPur)}</td></tr>
                    <tr><td>Total Sales Amount (${fmtQty(totalSalKgs)} Kgs)</td><td class="r">${fmt(totalSal)}</td></tr>
                    <tr class="hi"><td>Purchase &minus; Sales (Gross Profit)</td><td class="r">${fmt(grossProfit)}</td></tr>
                </table>
                <table>
                    <tr><th colspan="2">3. EXPENSES (CATEGORY-WISE)</th></tr>
                    ${rowsToHtml(expRows, setOf(1), true)}
                </table>
                <div class="final">
                    NET PROFIT / LOSS : Rs. ${fmt(finalPl)}
                </div>
            </body>
            </html>
        """.trimIndent()
    }

    private fun printA4Report() {
        if (lastA4Html.isEmpty()) return
        printWebView = WebView(this)
        printWebView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = getSystemService(Context.PRINT_SERVICE) as PrintManager
                val adapter = printWebView.createPrintDocumentAdapter("Monthly_Report")
                val builder = PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                printManager.print("Monthly Report A4", adapter, builder.build())
            }
        }
        printWebView.loadDataWithBaseURL(null, lastA4Html, "text/HTML", "UTF-8", null)
        Toast.makeText(this, "Preparing Monthly Report A4 PDF...", Toast.LENGTH_SHORT).show()
    }
}
