package com.shop.veggieledger

import android.app.DatePickerDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.Gravity
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

class DailyClosingActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var etClosingDate: EditText
    private lateinit var containerLayout: LinearLayout
    private lateinit var printWebView: WebView

    private var selectedDateStr: String = ""
    private var lastA4Html: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = "Daily Account Closing Report"

        val cal = Calendar.getInstance()
        selectedDateStr = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(cal.time)

        buildBaseUi(cal)
        loadAllSectionsData()
    }

    private fun fmt(v: Double): String {
        return if (abs(v) < 0.005) "-" else String.format(Locale.US, "%.2f", v)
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

    private fun extractYmd(doc: DocumentSnapshot): Int {
        val rawDate = doc.get("date") ?: doc.get("salesDate") ?: doc.get("purchaseDate") ?: doc.get("billDate")
        if (rawDate is Number) {
            return numericDateToYmd(rawDate.toLong())
        }
        val str = safeString(doc, "date", "salesDate", "purchaseDate", "billDate")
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
        val recNo = safeString(doc, "receiptNo").uppercase(Locale.getDefault())
        return recNo.startsWith("AUTO-")
    }

    private fun extractSaleBreakdown(doc: DocumentSnapshot): Triple<Double, Double, Double> {
        val tot = safeDouble(doc, "grandTotal", "amount", "totalAmount")
        val cash = safeDouble(doc, "cash", "cashAmt", "cashAmount")
        val gpay = safeDouble(doc, "gpay", "gpayAmt", "upi", "upiAmount")
        val credit = safeDouble(doc, "credit", "creditAmt", "creditAmount", "balanceAmount")

        if (cash > 0.0 || gpay > 0.0 || credit > 0.0) {
            return Triple(cash, gpay, credit)
        }

        val mode = safeString(doc, "paymentMode", "payMode", "paymentTag").uppercase(Locale.getDefault())
        return when {
            mode.contains("CASH") -> Triple(tot, 0.0, 0.0)
            mode.contains("GPAY") || mode.contains("UPI") || mode.contains("BANK") -> Triple(0.0, tot, 0.0)
            else -> Triple(0.0, 0.0, tot)
        }
    }

    private fun buildBaseUi(cal: Calendar) {
        val rootScroll = ScrollView(this)
        rootScroll.setBackgroundColor(Color.parseColor("#ECEFF1"))
        rootScroll.setPadding(14, 14, 14, 14)

        val mainCol = LinearLayout(this)
        mainCol.orientation = LinearLayout.VERTICAL
        rootScroll.addView(mainCol)

        val topCard = LinearLayout(this)
        topCard.orientation = LinearLayout.VERTICAL
        topCard.setBackgroundColor(Color.WHITE)
        topCard.setPadding(16, 16, 16, 16)
        val topLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        topLp.setMargins(0, 0, 0, 12)
        topCard.layoutParams = topLp

        val tvHeading = TextView(this)
        tvHeading.text = "THIRUVENI COCONUTS - DAILY CLOSING REPORT"
        tvHeading.textSize = 15.5f
        tvHeading.setTypeface(null, Typeface.BOLD)
        tvHeading.setTextColor(Color.parseColor("#1B5E20"))
        tvHeading.gravity = Gravity.CENTER
        tvHeading.setPadding(0, 0, 0, 10)
        topCard.addView(tvHeading)

        val rowCtrl = LinearLayout(this)
        rowCtrl.orientation = LinearLayout.HORIZONTAL
        rowCtrl.weightSum = 2f

        etClosingDate = EditText(this)
        etClosingDate.setText(selectedDateStr)
        etClosingDate.isFocusable = false
        etClosingDate.isClickable = true
        etClosingDate.setTypeface(null, Typeface.BOLD)
        etClosingDate.setBackgroundResource(android.R.drawable.edit_text)
        val lpDate = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        lpDate.setMargins(0, 0, 6, 0)
        etClosingDate.layoutParams = lpDate
        etClosingDate.setOnClickListener {
            DatePickerDialog(this, { _, y, m, d ->
                cal.set(y, m, d)
                selectedDateStr = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(cal.time)
                etClosingDate.setText(selectedDateStr)
                loadAllSectionsData()
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
        }

        val btnPrint = Button(this)
        btnPrint.text = "PRINT A4 REPORT"
        btnPrint.setBackgroundColor(Color.parseColor("#E65100"))
        btnPrint.setTextColor(Color.WHITE)
        btnPrint.setTypeface(null, Typeface.BOLD)
        val lpBtn = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        lpBtn.setMargins(6, 0, 0, 0)
        btnPrint.layoutParams = lpBtn
        btnPrint.setOnClickListener { printA4ClosingSheet() }

        rowCtrl.addView(etClosingDate)
        rowCtrl.addView(btnPrint)
        topCard.addView(rowCtrl)
        mainCol.addView(topCard)

        containerLayout = LinearLayout(this)
        containerLayout.orientation = LinearLayout.VERTICAL
        mainCol.addView(containerLayout)

        setContentView(rootScroll)
    }

    private fun addTwoColCard(title: String, rows: List<Pair<String, String>>, highlightLastRow: Boolean = false) {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setBackgroundColor(Color.WHITE)
        card.setPadding(14, 12, 14, 12)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(0, 0, 0, 10)
        card.layoutParams = lp

        val tvSec = TextView(this)
        tvSec.text = title
        tvSec.textSize = 13.5f
        tvSec.setTypeface(null, Typeface.BOLD)
        tvSec.setTextColor(Color.WHITE)
        tvSec.setBackgroundColor(Color.parseColor("#1B5E20"))
        tvSec.setPadding(12, 9, 12, 9)
        card.addView(tvSec)

        val tbl = TableLayout(this)
        tbl.setBackgroundColor(Color.BLACK)
        tbl.setPadding(1, 1, 1, 1)
        tbl.isStretchAllColumns = true

        for (i in rows.indices) {
            val isLast = (i == rows.size - 1) && highlightLastRow
            val bg = if (isLast) Color.parseColor("#FFF9C4") else if (i % 2 == 0) Color.WHITE else Color.parseColor("#F9FBE7")

            val tr = TableRow(this)
            tr.setBackgroundColor(Color.BLACK)

            val tvL = TextView(this)
            tvL.text = rows[i].first
            tvL.setTextColor(Color.BLACK)
            tvL.setBackgroundColor(bg)
            tvL.textSize = 13.5f
            tvL.setPadding(12, 10, 12, 10)
            if (isLast) tvL.setTypeface(null, Typeface.BOLD)
            val lp1 = TableRow.LayoutParams(0, TableRow.LayoutParams.MATCH_PARENT, 1.3f)
            lp1.setMargins(1, 1, 1, 1)
            tvL.layoutParams = lp1

            val tvR = TextView(this)
            tvR.text = rows[i].second
            tvR.setTextColor(if (isLast) Color.parseColor("#D84315") else Color.BLACK)
            tvR.setBackgroundColor(bg)
            tvR.textSize = 13.5f
            tvR.gravity = Gravity.END
            tvR.setPadding(12, 10, 12, 10)
            tvR.setTypeface(null, Typeface.BOLD)
            val lp2 = TableRow.LayoutParams(0, TableRow.LayoutParams.MATCH_PARENT, 0.7f)
            lp2.setMargins(1, 1, 1, 1)
            tvR.layoutParams = lp2

            tr.addView(tvL)
            tr.addView(tvR)
            tbl.addView(tr)
        }

        card.addView(tbl)
        containerLayout.addView(card)
    }

    private fun addThreeColCreditRecCard(cashAmt: Double, gpayAmt: Double) {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setBackgroundColor(Color.WHITE)
        card.setPadding(14, 12, 14, 12)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(0, 0, 0, 10)
        card.layoutParams = lp

        val tvSec = TextView(this)
        tvSec.text = "3. CREDIT BILL RECEIVED (CASH & GPAY)"
        tvSec.textSize = 13.5f
        tvSec.setTypeface(null, Typeface.BOLD)
        tvSec.setTextColor(Color.WHITE)
        tvSec.setBackgroundColor(Color.parseColor("#1B5E20"))
        tvSec.setPadding(12, 9, 12, 9)
        card.addView(tvSec)

        val tbl = TableLayout(this)
        tbl.setBackgroundColor(Color.BLACK)
        tbl.setPadding(1, 1, 1, 1)
        tbl.isStretchAllColumns = true

        val hdr = TableRow(this)
        hdr.setBackgroundColor(Color.BLACK)
        hdr.addView(makeGridCell("PARTICULARS", false, true, Color.parseColor("#E0E0E0"), 1.2f))
        hdr.addView(makeGridCell("CASH", true, true, Color.parseColor("#E0E0E0"), 0.9f))
        hdr.addView(makeGridCell("GPAY", true, true, Color.parseColor("#E0E0E0"), 0.9f))
        tbl.addView(hdr)

        val valRow = TableRow(this)
        valRow.setBackgroundColor(Color.BLACK)
        valRow.addView(makeGridCell("Credit Bill Received", false, true, Color.parseColor("#FFF9C4"), 1.2f))
        valRow.addView(makeGridCell(fmt(cashAmt), true, true, Color.parseColor("#FFF9C4"), 0.9f))
        valRow.addView(makeGridCell(fmt(gpayAmt), true, true, Color.parseColor("#FFF9C4"), 0.9f))
        tbl.addView(valRow)

        card.addView(tbl)
        containerLayout.addView(card)
    }

    private fun makeGridCell(text: String, right: Boolean, bold: Boolean, bg: Int, weight: Float): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.setTextColor(Color.BLACK)
        tv.setBackgroundColor(bg)
        tv.textSize = 13.5f
        tv.setPadding(10, 10, 10, 10)
        tv.gravity = if (right) Gravity.END else Gravity.START
        if (bold) tv.setTypeface(null, Typeface.BOLD)
        val lp = TableRow.LayoutParams(0, TableRow.LayoutParams.MATCH_PARENT, weight)
        lp.setMargins(1, 1, 1, 1)
        tv.layoutParams = lp
        return tv
    }

    private fun loadAllSectionsData() {
        containerLayout.removeAllViews()
        val loadingTv = TextView(this)
        loadingTv.text = "Generating Daily Closing Report for $selectedDateStr..."
        loadingTv.setPadding(16, 16, 16, 16)
        containerLayout.addView(loadingTv)

        val targetYmd = dateToYmd(selectedDateStr)

        db.collection("purchases").get().addOnSuccessListener { purSnap ->
            db.collection("suppliers").get().addOnSuccessListener { supSnap ->
                db.collection("payments").get().addOnSuccessListener { paySnap ->
                    db.collection("sales").get().addOnSuccessListener { salSnap ->
                        db.collection("receipts").get().addOnSuccessListener { recSnap ->
                            db.collection("expenses").get().addOnSuccessListener { expSnap ->
                                db.collection("customers").get().addOnSuccessListener { custSnap ->
                                    db.collection("stock_batches").get().addOnSuccessListener { stockSnap ->

                                        // 1. PURCHASE DETAILS
                                        var purCash = 0.0
                                        var purCredit = 0.0
                                        var totalPurAll = 0.0
                                        var prevCashPurOut = 0.0
                                        var todayCashPurOut = 0.0

                                        for (doc in purSnap) {
                                            val dYmd = extractYmd(doc)
                                            val tot = safeDouble(doc, "grandTotal", "amount")
                                            val mode = safeString(doc, "payMode", "paymentMode").ifEmpty { "Credit" }
                                            val isCashPur = mode.equals("Cash", ignoreCase = true)

                                            if (dYmd in 1..targetYmd) totalPurAll += tot
                                            if (dYmd in 1 until targetYmd && isCashPur) {
                                                prevCashPurOut += tot
                                            }
                                            if (dYmd == targetYmd) {
                                                if (isCashPur) {
                                                    purCash += tot
                                                    todayCashPurOut += tot
                                                } else {
                                                    purCredit += tot
                                                }
                                            }
                                        }
                                        val todayPurchaseTot = purCash + purCredit

                                        // 2. SUPPLIER OUTSTANDING & CASH PAYMENTS
                                        var supMasterOp = 0.0
                                        for (doc in supSnap) {
                                            supMasterOp += safeDouble(doc, "opbal", "openingBalance")
                                        }
                                        var totalSupPaid = 0.0
                                        var prevCashSupPayOut = 0.0
                                        var todayCashSupPayOut = 0.0

                                        for (doc in paySnap) {
                                            val dYmd = extractYmd(doc)
                                            val amt = safeDouble(doc, "amount", "totalSettled")
                                            val disc = safeDouble(doc, "discount")
                                            val pMode = safeString(doc, "payMode", "paymentMode").ifEmpty { "Cash" }
                                            val isCashMode = pMode.equals("Cash", ignoreCase = true)

                                            if (dYmd in 1..targetYmd) {
                                                totalSupPaid += amt + disc
                                            }
                                            if (dYmd in 1 until targetYmd && isCashMode) {
                                                prevCashSupPayOut += amt
                                            }
                                            if (dYmd == targetYmd && isCashMode) {
                                                todayCashSupPayOut += amt
                                            }
                                        }
                                        totalSupPaid += prevCashPurOut + todayCashPurOut
                                        val supplierClosingOut = (supMasterOp + totalPurAll - totalSupPaid).coerceAtLeast(0.0)

                                        // 3. CREDIT BILL RECEIVED (Exclude Auto-Cash-Sale receipts to prevent double count)
                                        var creditRecCash = 0.0
                                        var creditRecGpay = 0.0
                                        var prevCreditRecCash = 0.0
                                        var prevCreditRecGpay = 0.0
                                        var todayCustDiscount = 0.0
                                        var prevCustDiscount = 0.0
                                        val receiptLinkedBills = HashSet<String>()

                                        for (doc in recSnap) {
                                            val dYmd = extractYmd(doc)
                                            val linked = safeString(doc, "billNo", "saleId").lowercase(Locale.getDefault())
                                            if (linked.isNotEmpty()) receiptLinkedBills.add(linked)

                                            if (isAutoSaleReceipt(doc)) continue

                                            val mode = safeString(doc, "payMode", "paymentMode").ifEmpty { "Cash" }
                                            val amt = safeDouble(doc, "amount", "paidAmount")
                                            val disc = safeDouble(doc, "discount")
                                            val isGpay = mode.contains("GPay", true) || mode.contains("UPI", true) || mode.contains("Bank", true)

                                            if (dYmd in 1 until targetYmd) {
                                                prevCustDiscount += disc
                                                if (isGpay) prevCreditRecGpay += amt else prevCreditRecCash += amt
                                            } else if (dYmd == targetYmd) {
                                                todayCustDiscount += disc
                                                if (isGpay) creditRecGpay += amt else creditRecCash += amt
                                            }
                                        }

                                        // 4. SALES (Supports Split Cash + GPay + Credit & Numeric Dates)
                                        var cashSales = 0.0
                                        var gpaySales = 0.0
                                        var creditSales = 0.0
                                        var prevCashSales = 0.0
                                        var prevGpaySales = 0.0
                                        var prevSalesAll = 0.0

                                        for (doc in salSnap) {
                                            val dYmd = extractYmd(doc)
                                            if (dYmd <= 0 || dYmd > targetYmd) continue

                                            val (sCash, sGpay, sCredit) = extractSaleBreakdown(doc)
                                            val tot = sCash + sGpay + sCredit

                                            if (dYmd < targetYmd) {
                                                prevSalesAll += tot
                                                prevCashSales += sCash
                                                prevGpaySales += sGpay
                                            } else {
                                                cashSales += sCash
                                                gpaySales += sGpay
                                                creditSales += sCredit
                                            }
                                        }
                                        val todaySalesTotal = cashSales + gpaySales + creditSales

                                        // 5. CASH RECEIVED TODAY
                                        val cashReceivedTotal = cashSales + creditRecCash

                                        // 6. EXPENSES & OTHER INCOME
                                        var otherExp = 0.0
                                        var shopExp = 0.0
                                        var vehicleExp = 0.0
                                        var otherCashIncome = 0.0
                                        var otherBankIncome = 0.0

                                        var prevCashExpenses = 0.0
                                        var prevOtherCashIncome = 0.0
                                        var todayCashExpenses = 0.0

                                        for (doc in expSnap) {
                                            val dYmd = extractYmd(doc)
                                            if (dYmd <= 0 || dYmd > targetYmd) continue

                                            val type = safeString(doc, "type").ifEmpty { "Expense" }
                                            val cat = safeString(doc, "category").ifEmpty { "Other Expenses" }
                                            val amt = safeDouble(doc, "amount", "expenseAmount")
                                            val mode = safeString(doc, "payMode", "paymentMode").ifEmpty { "Cash" }
                                            val isCashMode = mode.equals("Cash", ignoreCase = true)

                                            if (dYmd < targetYmd) {
                                                if (type.equals("Income", ignoreCase = true)) {
                                                    if (isCashMode) prevOtherCashIncome += amt
                                                } else {
                                                    if (isCashMode) prevCashExpenses += amt
                                                }
                                            } else {
                                                if (type.equals("Income", ignoreCase = true)) {
                                                    if (mode.equals("Bank", ignoreCase = true)) otherBankIncome += amt
                                                    else otherCashIncome += amt
                                                } else {
                                                    if (isCashMode) todayCashExpenses += amt
                                                    when {
                                                        cat.equals("Shop Expenses", ignoreCase = true) -> shopExp += amt
                                                        cat.equals("Vehicle Expenses", ignoreCase = true) -> vehicleExp += amt
                                                        else -> otherExp += amt
                                                    }
                                                }
                                            }
                                        }
                                        val totalExpenses = otherExp + shopExp + vehicleExp

                                        // 7. OPENING CASH + COLLECTION & TODAY CLOSING BALANCE
                                        val openingCashBalance = (
                                            (prevCashSales + prevCreditRecCash + prevOtherCashIncome) -
                                                (prevCashExpenses + prevCashPurOut + prevCashSupPayOut)
                                            ).coerceAtLeast(0.0)

                                        val collectionTotal = cashSales + creditRecCash + otherCashIncome
                                        val todayCashOutflow = todayCashExpenses + todayCashPurOut + todayCashSupPayOut
                                        val todayClosingBalance = openingCashBalance + collectionTotal - todayCashOutflow

                                        // 8. STOCK INQUIRY
                                        val stockMap = HashMap<String, Pair<Int, Double>>()
                                        for (doc in stockSnap) {
                                            val iName = safeString(doc, "itemName", "name")
                                            if (iName.isEmpty()) continue
                                            val bgs = safeDouble(doc, "availableBags", "bags").toInt()
                                            val kgs = safeDouble(doc, "grossKgs", "availableKgs", "netKgs")
                                            if (kgs <= 0.005 && bgs <= 0) continue
                                            val curr = stockMap[iName] ?: Pair(0, 0.0)
                                            stockMap[iName] = Pair(curr.first + bgs, curr.second + kgs)
                                        }

                                        // 9. INCOME DETAILS
                                        val incomeDetailsTotal = cashSales + gpaySales + creditRecCash + creditRecGpay

                                        // 10. CUSTOMER OUTSTANDING (VERTICAL)
                                        var custMasterOp = 0.0
                                        for (doc in custSnap) {
                                            custMasterOp += safeDouble(doc, "opbal", "openingBalance")
                                        }
                                        val prevIncAll = prevCashSales + prevGpaySales + prevCreditRecCash + prevCreditRecGpay
                                        val vertOpOut = (custMasterOp + prevSalesAll - prevIncAll - prevCustDiscount).coerceAtLeast(0.0)
                                        val vertClosingOut = (vertOpOut + todaySalesTotal - incomeDetailsTotal - todayCustDiscount).coerceAtLeast(0.0)

                                        // 11. PROFIT & LOSS
                                        val netProfitLoss = todaySalesTotal - todayPurchaseTot - totalExpenses - todayCustDiscount

                                        // RENDER ALL 11 SECTIONS
                                        containerLayout.removeAllViews()

                                        addTwoColCard(
                                            "1. PURCHASE DETAILS & 2. SUPPLIER OUTSTANDING",
                                            listOf(
                                                "Cash Purchase" to fmt(purCash),
                                                "Credit Purchase" to fmt(purCredit),
                                                "Today Total Purchase" to fmt(todayPurchaseTot),
                                                "2. Supplier Closing Outstanding" to fmt(supplierClosingOut)
                                            ),
                                            highlightLastRow = true
                                        )

                                        addThreeColCreditRecCard(creditRecCash, creditRecGpay)

                                        addTwoColCard(
                                            "4. TODAY SALES & 5. CASH RECEIVED",
                                            listOf(
                                                "Cash Sales" to fmt(cashSales),
                                                "GPay Sales" to fmt(gpaySales),
                                                "Credit Sales" to fmt(creditSales),
                                                "4. Today Total Sales" to fmt(todaySalesTotal),
                                                "5. Cash Received (Cash Sales + Credit Bill via Cash)" to fmt(cashReceivedTotal)
                                            ),
                                            highlightLastRow = true
                                        )

                                        addTwoColCard(
                                            "6. EXPENSES & 7. COLLECTION CLOSING BALANCE",
                                            listOf(
                                                "Opening Cash Balance" to fmt(openingCashBalance),
                                                "6A. Other Expenses" to fmt(otherExp),
                                                "6B. Shop Expenses" to fmt(shopExp),
                                                "6C. Vehicle Expenses" to fmt(vehicleExp),
                                                "Total Expenses" to fmt(totalExpenses),
                                                "7. Today Cash Collection (Cash Sales + Credit Cash + Other Inc)" to fmt(collectionTotal),
                                                "TODAY CLOSING CASH (Opening + Collection - Cash Out)" to fmt(todayClosingBalance)
                                            ),
                                            highlightLastRow = true
                                        )

                                        val stockRows = arrayListOf<Pair<String, String>>()
                                        for ((item, pair) in stockMap.toSortedMap()) {
                                            stockRows.add(item to "${pair.first} Bags  |  ${fmt(pair.second)} Kgs")
                                        }
                                        if (stockRows.isEmpty()) stockRows.add("Stock" to "No active batches")
                                        addTwoColCard("8. STOCK INQUIRY", stockRows)

                                        addTwoColCard(
                                            "9. INCOME DETAILS",
                                            listOf(
                                                "Cash Sales" to fmt(cashSales),
                                                "GPay Sales" to fmt(gpaySales),
                                                "Credit Bill Received via Cash" to fmt(creditRecCash),
                                                "Credit Bill Received via GPay" to fmt(creditRecGpay),
                                                "Total Income Details" to fmt(incomeDetailsTotal)
                                            ),
                                            highlightLastRow = true
                                        )

                                        addTwoColCard(
                                            "10. CUSTOMER OUTSTANDING (VERTICAL)",
                                            listOf(
                                                "Opening Outstanding" to fmt(vertOpOut),
                                                "(+) Today Sales" to fmt(todaySalesTotal),
                                                "(-) Today Income" to fmt(incomeDetailsTotal),
                                                "(-) Today Discount" to fmt(todayCustDiscount),
                                                "Closing Outstanding" to fmt(vertClosingOut)
                                            ),
                                            highlightLastRow = true
                                        )

                                        addTwoColCard(
                                            "11. PROFIT AND LOSS",
                                            listOf(
                                                "Today Sales" to fmt(todaySalesTotal),
                                                "(-) Today Purchase" to fmt(todayPurchaseTot),
                                                "(-) Total Expenses & Discount" to fmt(totalExpenses + todayCustDiscount),
                                                "Net Profit / (Loss)" to fmt(netProfitLoss)
                                            ),
                                            highlightLastRow = true
                                        )

                                        buildA4ClosingHtml(
                                            purCash, purCredit, todayPurchaseTot, supplierClosingOut,
                                            creditRecCash, creditRecGpay,
                                            cashSales, gpaySales, creditSales, todaySalesTotal, cashReceivedTotal,
                                            openingCashBalance, otherExp, shopExp, vehicleExp, totalExpenses,
                                            otherCashIncome, collectionTotal, todayClosingBalance,
                                            stockRows, incomeDetailsTotal,
                                            vertOpOut, incomeDetailsTotal, todayCustDiscount, vertClosingOut,
                                            netProfitLoss
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun buildA4ClosingHtml(
        purCash: Double, purCredit: Double, purTot: Double, supOut: Double,
        recCash: Double, recGpay: Double,
        salCash: Double, salGpay: Double, salCredit: Double, salTot: Double, cashRecTot: Double,
        openingCash: Double, expOther: Double, expShop: Double, expVeh: Double, expTot: Double,
        otherInc: Double, collTot: Double, closingCash: Double,
        stockRows: List<Pair<String, String>>, incTot: Double,
        opOut: Double, todayIncOut: Double, todayDiscOut: Double, clOut: Double,
        netPl: Double
    ) {
        val stockHtml = StringBuilder()
        for (s in stockRows) {
            stockHtml.append("<tr><td>${s.first}</td><td class='r'>${s.second}</td></tr>")
        }

        lastA4Html = """
            <html>
            <head>
            <style>
                * { box-sizing: border-box; }
                @page { size: A4 portrait; margin: 4mm; }
                body { font-family: Arial, sans-serif; color: #000; margin: 0; padding: 0; font-size: 11px; }
                .center { text-align: center; }
                h1 { font-size: 18px; margin: 0; }
                h2 { font-size: 11.5px; margin: 1px 0 3px 0; }
                h3 { font-size: 13.5px; margin: 2px 0 5px 0; text-decoration: underline; }
                .cols { display: flex; justify-content: space-between; gap: 8px; }
                .col { width: 49.5%; }
                table { width: 100%; border-collapse: collapse; margin-bottom: 6px; }
                th, td { border: 1px solid #000; padding: 3.5px 5px; }
                th { background: #E0E0E0; text-align: left; font-size: 11px; }
                td.r { text-align: right; font-weight: bold; }
                tr.hi td { background: #FFF9C4; font-weight: bold; }
            </style>
            </head>
            <body>
                <div class="center">
                    <h1>THIRUVENI COCONUTS</h1>
                    <h2>SHOP NO B98, PERIYAR VEGETABLE MARKET, KOYAMBEDU</h2>
                    <h3>DAILY ACCOUNT CLOSING REPORT  |  DATE: $selectedDateStr</h3>
                </div>
                <div class="cols">
                    <div class="col">
                        <table>
                            <tr><th colspan="2">1. PURCHASE DETAILS &amp; 2. SUPPLIER OUTSTANDING</th></tr>
                            <tr><td>Cash Purchase</td><td class="r">${fmt(purCash)}</td></tr>
                            <tr><td>Credit Purchase</td><td class="r">${fmt(purCredit)}</td></tr>
                            <tr><td>Today Total Purchase</td><td class="r">${fmt(purTot)}</td></tr>
                            <tr class="hi"><td>2. Supplier Closing Outstanding</td><td class="r">${fmt(supOut)}</td></tr>
                        </table>

                        <table>
                            <tr><th colspan="3">3. CREDIT BILL RECEIVED</th></tr>
                            <tr><th>Particulars</th><th style="text-align:right;">CASH</th><th style="text-align:right;">GPAY</th></tr>
                            <tr class="hi"><td>Credit Bill Received</td><td class="r">${fmt(recCash)}</td><td class="r">${fmt(recGpay)}</td></tr>
                        </table>

                        <table>
                            <tr><th colspan="2">4. TODAY SALES &amp; 5. CASH RECEIVED</th></tr>
                            <tr><td>Cash Sales</td><td class="r">${fmt(salCash)}</td></tr>
                            <tr><td>GPay Sales</td><td class="r">${fmt(salGpay)}</td></tr>
                            <tr><td>Credit Sales</td><td class="r">${fmt(salCredit)}</td></tr>
                            <tr class="hi"><td>4. Today Total Sales</td><td class="r">${fmt(salTot)}</td></tr>
                            <tr class="hi"><td>5. Cash Received (Cash Sales + Credit Cash)</td><td class="r">${fmt(cashRecTot)}</td></tr>
                        </table>

                        <table>
                            <tr><th colspan="2">6. EXPENSES &amp; 7. COLLECTION CLOSING</th></tr>
                            <tr><td>Opening Cash Balance</td><td class="r">${fmt(openingCash)}</td></tr>
                            <tr><td>6A. Other Expenses</td><td class="r">${fmt(expOther)}</td></tr>
                            <tr><td>6B. Shop Expenses</td><td class="r">${fmt(expShop)}</td></tr>
                            <tr><td>6C. Vehicle Expenses</td><td class="r">${fmt(expVeh)}</td></tr>
                            <tr class="hi"><td>Total Expenses</td><td class="r">${fmt(expTot)}</td></tr>
                            <tr><td>7. Collection (Cash Sales + Credit Cash + Other Inc ${fmt(otherInc)})</td><td class="r">${fmt(collTot)}</td></tr>
                            <tr class="hi"><td>TODAY CLOSING CASH</td><td class="r">${fmt(closingCash)}</td></tr>
                        </table>
                    </div>

                    <div class="col">
                        <table>
                            <tr><th colspan="2">8. STOCK INQUIRY</th></tr>
                            $stockHtml
                        </table>

                        <table>
                            <tr><th colspan="2">9. INCOME DETAILS</th></tr>
                            <tr><td>Cash Sales</td><td class="r">${fmt(salCash)}</td></tr>
                            <tr><td>GPay Sales</td><td class="r">${fmt(salGpay)}</td></tr>
                            <tr><td>Credit Bill Received via Cash</td><td class="r">${fmt(recCash)}</td></tr>
                            <tr><td>Credit Bill Received via GPay</td><td class="r">${fmt(recGpay)}</td></tr>
                            <tr class="hi"><td>Total Income Details</td><td class="r">${fmt(incTot)}</td></tr>
                        </table>

                        <table>
                            <tr><th colspan="2">10. CUSTOMER OUTSTANDING (VERTICAL)</th></tr>
                            <tr><td>Opening Outstanding</td><td class="r">${fmt(opOut)}</td></tr>
                            <tr><td>(+) Today Sales</td><td class="r">${fmt(salTot)}</td></tr>
                            <tr><td>(-) Today Income</td><td class="r">${fmt(todayIncOut)}</td></tr>
                            <tr><td>(-) Today Discount</td><td class="r">${fmt(todayDiscOut)}</td></tr>
                            <tr class="hi"><td>Closing Outstanding</td><td class="r">${fmt(clOut)}</td></tr>
                        </table>

                        <table>
                            <tr><th colspan="2">11. PROFIT AND LOSS</th></tr>
                            <tr><td>Today Sales</td><td class="r">${fmt(salTot)}</td></tr>
                            <tr><td>(-) Today Purchase</td><td class="r">${fmt(purTot)}</td></tr>
                            <tr><td>(-) Expenses &amp; Discount</td><td class="r">${fmt(expTot + todayDiscOut)}</td></tr>
                            <tr class="hi"><td>Net Profit / (Loss)</td><td class="r">${fmt(netPl)}</td></tr>
                        </table>
                    </div>
                </div>
            </body>
            </html>
        """.trimIndent()
    }

    private fun printA4ClosingSheet() {
        if (lastA4Html.isEmpty()) return
        printWebView = WebView(this)
        printWebView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = getSystemService(Context.PRINT_SERVICE) as PrintManager
                val printAdapter = printWebView.createPrintDocumentAdapter("Daily_Closing_Report_$selectedDateStr")
                val builder = PrintAttributes.Builder()
                builder.setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                builder.setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                printManager.print("Daily Closing Report A4", printAdapter, builder.build())
            }
        }
        printWebView.loadDataWithBaseURL(null, lastA4Html, "text/HTML", "UTF-8", null)
        Toast.makeText(this, "Preparing Daily Closing Report A4...", Toast.LENGTH_SHORT).show()
    }
}
