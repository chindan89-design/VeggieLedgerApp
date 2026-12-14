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
import android.widget.HorizontalScrollView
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
import java.util.TreeMap
import kotlin.math.abs

class DailyClosingActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var etClosingDate: EditText
    private lateinit var containerLayout: LinearLayout
    private lateinit var printWebView: WebView

    private var selectedDateStr: String = ""
    private var lastA4Html: String = ""

    data class SaleLineItem(
        val billNo: String,
        val billNumInt: Int,
        val name: String,
        val itemName: String,
        val bags: Int,
        val kgs: Double,
        val rate: Double,
        val amount: Double,
        val cash: Double,
        val gpay: Double,
        val credit: Double
    )

    data class PurchaseDetailRow(
        val supplier: String,
        val nos: Int,
        val grossKgs: Double,
        val kudumiKgs: Double,
        val netKgs: Double,
        val rate: Double,
        val amount: Double
    )

    data class PartyOsRow(
        val name: String,
        val opBal: Double,
        val txnAmt: Double,
        val paidAmt: Double,
        val clBal: Double
    )

    data class ReceiptPartyRow(
        val name: String,
        val cash: Double,
        val bankGpay: Double
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = "Daily Account Closing Report"

        val cal = Calendar.getInstance()
        selectedDateStr = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(cal.time)

        buildBaseUi(cal)
        loadAllSectionsData()
    }

    private fun fmt(v: Double): String {
        return if (abs(v) < 0.005) "-" else {
            if (abs(v - v.toLong()) < 0.005) v.toLong().toString()
            else String.format(Locale.US, "%.2f", v)
        }
    }

    private fun fmtDec(v: Double): String {
        return if (abs(v) < 0.005) "0.00" else String.format(Locale.US, "%.2f", v)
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
        val src = safeString(doc, "source")
        if (src.equals("AUTO_SALES", ignoreCase = true)) return true
        val recNo = safeString(doc, "receiptNo").uppercase(Locale.getDefault())
        return recNo.startsWith("AUTO-") || recNo.startsWith("REC-SAL-")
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

    private fun buildBaseUi(cal: Calendar) {
        val rootScroll = ScrollView(this)
        rootScroll.setBackgroundColor(Color.parseColor("#ECEFF1"))
        rootScroll.setPadding(12, 12, 12, 18)

        val mainCol = LinearLayout(this)
        mainCol.orientation = LinearLayout.VERTICAL
        rootScroll.addView(mainCol)

        val topCard = LinearLayout(this)
        topCard.orientation = LinearLayout.VERTICAL
        topCard.setBackgroundColor(Color.WHITE)
        topCard.setPadding(14, 14, 14, 14)
        val topLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        topLp.setMargins(0, 0, 0, 10)
        topCard.layoutParams = topLp

        val tvHeading = TextView(this)
        tvHeading.text = "THIRUVENI COCONUTS - DAYBOOK REPORT"
        tvHeading.textSize = 15.5f
        tvHeading.setTypeface(null, Typeface.BOLD)
        tvHeading.setTextColor(Color.parseColor("#1B5E20"))
        tvHeading.gravity = Gravity.CENTER
        tvHeading.setPadding(0, 0, 0, 8)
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
        btnPrint.text = "PRINT 1-PAGE A4"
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

    private fun makeCell(
        text: String,
        right: Boolean,
        bold: Boolean,
        bg: Int,
        textColor: Int = Color.BLACK
    ): TextView {
        return TextView(this).apply {
            this.text = text
            setTextColor(textColor)
            setBackgroundColor(bg)
            textSize = 12f
            setPadding(10, 8, 10, 8)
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

    private fun addMultiColCard(
        title: String,
        headers: List<String>,
        rightCols: Set<Int>,
        rows: List<List<String>>,
        highlightLastRow: Boolean = false
    ) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(12, 10, 12, 10)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, 10)
            }
        }

        val tvSec = TextView(this).apply {
            text = title
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1B5E20"))
            setPadding(10, 8, 10, 8)
        }
        card.addView(tvSec)

        val hScroll = HorizontalScrollView(this)
        val tbl = TableLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            setPadding(1, 1, 1, 1)
        }

        if (headers.isNotEmpty()) {
            val hdrRow = TableRow(this).apply { setBackgroundColor(Color.BLACK) }
            headers.forEachIndexed { cIdx, h ->
                hdrRow.addView(makeCell(h, cIdx in rightCols, true, Color.parseColor("#E0E0E0")))
            }
            tbl.addView(hdrRow)
        }

        rows.forEachIndexed { rIdx, r ->
            val isLast = (rIdx == rows.size - 1) && highlightLastRow
            val bg = if (isLast) Color.parseColor("#FFF9C4") else if (rIdx % 2 == 0) Color.WHITE else Color.parseColor("#F8FAFC")
            val tr = TableRow(this).apply { setBackgroundColor(Color.BLACK) }
            r.forEachIndexed { cIdx, cellVal ->
                tr.addView(makeCell(cellVal, cIdx in rightCols, isLast || cIdx == 0, bg))
            }
            tbl.addView(tr)
        }

        hScroll.addView(tbl)
        card.addView(hScroll)
        containerLayout.addView(card)
    }

    private fun loadAllSectionsData() {
        containerLayout.removeAllViews()
        val loadingTv = TextView(this).apply {
            text = "Generating Single-Page Daybook Report for $selectedDateStr..."
            setPadding(16, 16, 16, 16)
        }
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

                                        // ====================================================
                                        // 0. SALES LEDGER (BILL NO SORTED) + RATE-WISE SUMMARY
                                        // ====================================================
                                        val todaySalesList = ArrayList<SaleLineItem>()
                                        val onionTodayRows = ArrayList<SaleLineItem>()
                                        val rateSummaryMap = TreeMap<Double, DoubleArray>(compareByDescending { it })

                                        var cashSales = 0.0
                                        var gpaySales = 0.0
                                        var creditSales = 0.0
                                        var prevCashSales = 0.0
                                        var prevGpaySales = 0.0
                                        var prevSalesAll = 0.0
                                        var prevCocoSalesKgs = 0.0
                                        var todayCocoSalesKgs = 0.0
                                        var prevOnionSalesKgs = 0.0
                                        var prevOnionSalesBags = 0

                                        for (doc in salSnap) {
                                            val dYmd = extractYmd(doc)
                                            if (dYmd <= 0 || dYmd > targetYmd) continue

                                            val (sCash, sGpay, sCredit) = extractSaleBreakdown(doc)
                                            val tot = sCash + sGpay + sCredit
                                            val itemNm = safeString(doc, "itemName").ifEmpty { "COCONUT" }
                                            val isOnion = itemNm.equals("Onion", ignoreCase = true)
                                            val kgs = safeDouble(doc, "qtyKgs", "netKgs", "kgs", "qty", "quantity")
                                            val rate = safeDouble(doc, "rate", "ratePerKg", "price")
                                            val bags = safeDouble(doc, "bags").toInt()

                                            if (dYmd < targetYmd) {
                                                prevSalesAll += tot
                                                prevCashSales += sCash
                                                prevGpaySales += sGpay
                                                if (isOnion) {
                                                    prevOnionSalesKgs += kgs
                                                    prevOnionSalesBags += bags
                                                } else {
                                                    prevCocoSalesKgs += kgs
                                                }
                                            } else {
                                                cashSales += sCash
                                                gpaySales += sGpay
                                                creditSales += sCredit
                                                if (!isOnion) todayCocoSalesKgs += kgs

                                                val bNo = safeString(doc, "billNo").ifEmpty { doc.id }
                                                val bNum = bNo.filter { it.isDigit() }.toIntOrNull() ?: Int.MAX_VALUE
                                                val rawParty = safeString(doc, "customerName", "name", "partyName").ifEmpty { "Cash" }
                                                val cPerson = safeString(doc, "cashPersonName")
                                                val dispParty = if (rawParty.equals("Cash", true) && cPerson.isNotEmpty()) {
                                                    "Cash ($cPerson)"
                                                } else {
                                                    rawParty
                                                }

                                                val line = SaleLineItem(
                                                    billNo = bNo,
                                                    billNumInt = bNum,
                                                    name = dispParty,
                                                    itemName = itemNm,
                                                    bags = bags,
                                                    kgs = kgs,
                                                    rate = rate,
                                                    amount = tot,
                                                    cash = sCash,
                                                    gpay = sGpay,
                                                    credit = sCredit
                                                )
                                                todaySalesList.add(line)
                                                if (isOnion) onionTodayRows.add(line)

                                                val arr = rateSummaryMap.getOrPut(rate) { doubleArrayOf(0.0, 0.0, 0.0) }
                                                arr[0] += kgs
                                                arr[1] += (kgs * rate)
                                                arr[2] += tot
                                            }
                                        }

                                        todaySalesList.sortWith(
                                            compareBy<SaleLineItem> { it.billNumInt }.thenBy { it.billNo }
                                        )
                                        val todaySalesTotal = cashSales + gpaySales + creditSales

                                        // ====================================================
                                        // 1. PURCHASE DETAILS & 2. PARTY OUTSTANDING (SUPPLIER)
                                        // ====================================================
                                        val todayPurchases = ArrayList<PurchaseDetailRow>()
                                        var purCash = 0.0
                                        var purCredit = 0.0
                                        var totalPurAll = 0.0
                                        var prevCashPurOut = 0.0
                                        var todayCashPurOut = 0.0
                                        var prevCocoPurKgs = 0.0
                                        var todayCocoPurKgs = 0.0
                                        var prevOnionPurKgs = 0.0
                                        var prevOnionPurBags = 0
                                        var todayOnionPurKgs = 0.0
                                        var todayOnionPurBags = 0

                                        val supOpMap = LinkedHashMap<String, Double>()
                                        val supDispName = LinkedHashMap<String, String>()
                                        val supPrevPur = HashMap<String, Double>()
                                        val supTodayPur = HashMap<String, Double>()
                                        val supPrevPaid = HashMap<String, Double>()
                                        val supTodayPaid = HashMap<String, Double>()

                                        for (doc in supSnap) {
                                            val nm = safeString(doc, "name", "supplierName")
                                            if (nm.isEmpty()) continue
                                            val k = normName(nm)
                                            supDispName[k] = nm
                                            supOpMap[k] = safeDouble(doc, "opbal", "openingBalance")
                                        }

                                        for (doc in purSnap) {
                                            val dYmd = extractYmd(doc)
                                            if (dYmd <= 0 || dYmd > targetYmd) continue

                                            val tot = safeDouble(doc, "grandTotal", "amount")
                                            val mode = safeString(doc, "payMode", "paymentMode").ifEmpty { "Credit" }
                                            val isCashPur = mode.equals("Cash", ignoreCase = true)
                                            val supNm = safeString(doc, "supplierName", "name").ifEmpty { "Supplier" }
                                            val sKey = normName(supNm)
                                            supDispName.putIfAbsent(sKey, supNm)

                                            val itm = safeString(doc, "itemName").ifEmpty { "COCONUT" }
                                            val isOnion = itm.equals("Onion", ignoreCase = true)
                                            val netKgs = safeDouble(doc, "totalKgs", "kgs", "netKgs")
                                            val grossKgs = safeDouble(doc, "grossKgs").let { if (it > 0.0) it else netKgs }
                                            val kudumiKgs = safeDouble(doc, "kudumiKgs")
                                            val nos = safeDouble(doc, "coconutNos", "totalCoconutNos", "nos").toInt()
                                            val bags = safeDouble(doc, "totalBags", "bags").toInt()
                                            val rt = safeDouble(doc, "rate", "ratePerKg")

                                            totalPurAll += tot
                                            if (dYmd < targetYmd) {
                                                supPrevPur[sKey] = (supPrevPur[sKey] ?: 0.0) + tot
                                                if (isCashPur) {
                                                    prevCashPurOut += tot
                                                    supPrevPaid[sKey] = (supPrevPaid[sKey] ?: 0.0) + tot
                                                }
                                                if (isOnion) {
                                                    prevOnionPurKgs += netKgs
                                                    prevOnionPurBags += bags
                                                } else {
                                                    prevCocoPurKgs += netKgs
                                                }
                                            } else {
                                                supTodayPur[sKey] = (supTodayPur[sKey] ?: 0.0) + tot
                                                if (isCashPur) {
                                                    purCash += tot
                                                    todayCashPurOut += tot
                                                    supTodayPaid[sKey] = (supTodayPaid[sKey] ?: 0.0) + tot
                                                } else {
                                                    purCredit += tot
                                                }
                                                if (isOnion) {
                                                    todayOnionPurKgs += netKgs
                                                    todayOnionPurBags += bags
                                                } else {
                                                    todayCocoPurKgs += netKgs
                                                }
                                                todayPurchases.add(
                                                    PurchaseDetailRow(
                                                        supplier = supNm,
                                                        nos = nos,
                                                        grossKgs = grossKgs,
                                                        kudumiKgs = kudumiKgs,
                                                        netKgs = netKgs,
                                                        rate = rt,
                                                        amount = tot
                                                    )
                                                )
                                            }
                                        }
                                        val todayPurchaseTot = purCash + purCredit

                                        var prevCashSupPayOut = 0.0
                                        var todayCashSupPayOut = 0.0
                                        for (doc in paySnap) {
                                            val dYmd = extractYmd(doc)
                                            if (dYmd <= 0 || dYmd > targetYmd) continue

                                            val amt = safeDouble(doc, "amount", "totalSettled")
                                            val disc = safeDouble(doc, "discount")
                                            val pMode = safeString(doc, "payMode", "paymentMode").ifEmpty { "Cash" }
                                            val isCashMode = pMode.equals("Cash", ignoreCase = true)
                                            val supNm = safeString(doc, "supplierName", "name")
                                            val sKey = normName(supNm)

                                            if (dYmd < targetYmd) {
                                                if (sKey.isNotEmpty()) supPrevPaid[sKey] = (supPrevPaid[sKey] ?: 0.0) + amt + disc
                                                if (isCashMode) prevCashSupPayOut += amt
                                            } else {
                                                if (sKey.isNotEmpty()) supTodayPaid[sKey] = (supTodayPaid[sKey] ?: 0.0) + amt + disc
                                                if (isCashMode) todayCashSupPayOut += amt
                                            }
                                        }

                                        val partyOsRows = ArrayList<PartyOsRow>()
                                        val allSupKeys = (supOpMap.keys + supPrevPur.keys + supTodayPur.keys + supTodayPaid.keys).toSet()
                                        for (k in allSupKeys) {
                                            val op = ((supOpMap[k] ?: 0.0) + (supPrevPur[k] ?: 0.0) - (supPrevPaid[k] ?: 0.0)).coerceAtLeast(0.0)
                                            val pur = supTodayPur[k] ?: 0.0
                                            val pay = supTodayPaid[k] ?: 0.0
                                            val cl = (op + pur - pay).coerceAtLeast(0.0)
                                            if (op > 0.0 || pur > 0.0 || pay > 0.0 || cl > 0.0) {
                                                partyOsRows.add(PartyOsRow(supDispName[k] ?: k, op, pur, pay, cl))
                                            }
                                        }

                                        // ====================================================
                                        // 3. CREDIT BILL RECEIVED (CASH & BANK/GPAY)
                                        // ====================================================
                                        val receiptRowsToday = ArrayList<ReceiptPartyRow>()
                                        var creditRecCash = 0.0
                                        var creditRecGpay = 0.0
                                        var prevCreditRecCash = 0.0
                                        var prevCreditRecGpay = 0.0
                                        var todayCustDiscount = 0.0
                                        var prevCustDiscount = 0.0

                                        val custTodayInc = HashMap<String, Double>()
                                        val custPrevInc = HashMap<String, Double>()

                                        for (doc in recSnap) {
                                            val dYmd = extractYmd(doc)
                                            if (dYmd <= 0 || dYmd > targetYmd) continue
                                            if (isAutoSaleReceipt(doc)) continue

                                            val mode = safeString(doc, "payMode", "paymentMode").ifEmpty { "Cash" }
                                            val amt = safeDouble(doc, "amount", "paidAmount")
                                            val disc = safeDouble(doc, "discount")
                                            val isGpay = mode.contains("GPay", true) || mode.contains("UPI", true) || mode.contains("Bank", true)
                                            val cNm = safeString(doc, "customerName", "name", "partyName").ifEmpty { "Customer" }
                                            val cKey = normName(cNm)

                                            if (dYmd < targetYmd) {
                                                prevCustDiscount += disc
                                                if (cKey.isNotEmpty() && cKey != "cash") {
                                                    custPrevInc[cKey] = (custPrevInc[cKey] ?: 0.0) + amt + disc
                                                }
                                                if (isGpay) prevCreditRecGpay += amt else prevCreditRecCash += amt
                                            } else {
                                                todayCustDiscount += disc
                                                if (cKey.isNotEmpty() && cKey != "cash") {
                                                    custTodayInc[cKey] = (custTodayInc[cKey] ?: 0.0) + amt + disc
                                                }
                                                if (isGpay) {
                                                    creditRecGpay += amt
                                                    receiptRowsToday.add(ReceiptPartyRow(cNm, 0.0, amt))
                                                } else {
                                                    creditRecCash += amt
                                                    receiptRowsToday.add(ReceiptPartyRow(cNm, amt, 0.0))
                                                }
                                            }
                                        }

                                        // ====================================================
                                        // 6. EXPENSES & 7. OTHER INCOMES (ITEMIZED)
                                        // ====================================================
                                        val otherExpItems = ArrayList<Pair<String, Double>>()
                                        val vehicleExpItems = ArrayList<Pair<String, Double>>()
                                        val shopExpItems = ArrayList<Pair<String, Double>>()
                                        val otherIncomeItems = ArrayList<Pair<String, Double>>()

                                        var otherExp = 0.0
                                        var shopExp = 0.0
                                        var vehicleExp = 0.0
                                        var otherCashIncome = 0.0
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
                                            if (amt <= 0.0) continue

                                            if (dYmd < targetYmd) {
                                                if (type.equals("Income", ignoreCase = true)) {
                                                    if (isCashMode) prevOtherCashIncome += amt
                                                } else {
                                                    if (isCashMode) prevCashExpenses += amt
                                                }
                                            } else {
                                                val lbl = extractExpenseItemLabel(doc, cat)
                                                if (type.equals("Income", ignoreCase = true)) {
                                                    if (isCashMode) otherCashIncome += amt
                                                    otherIncomeItems.add(lbl to amt)
                                                } else {
                                                    if (isCashMode) todayCashExpenses += amt
                                                    when {
                                                        cat.contains("Shop", ignoreCase = true) -> {
                                                            shopExp += amt
                                                            shopExpItems.add(lbl to amt)
                                                        }
                                                        cat.contains("Vehicle", ignoreCase = true) -> {
                                                            vehicleExp += amt
                                                            vehicleExpItems.add(lbl to amt)
                                                        }
                                                        else -> {
                                                            otherExp += amt
                                                            otherExpItems.add(lbl to amt)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        val totalExpenses = otherExp + shopExp + vehicleExp

                                        // ====================================================
                                        // 7. COLLECTION & CASH CLOSING
                                        // ====================================================
                                        val openingCashBalance = (
                                            (prevCashSales + prevCreditRecCash + prevOtherCashIncome) -
                                                (prevCashExpenses + prevCashPurOut + prevCashSupPayOut)
                                            ).coerceAtLeast(0.0)

                                        val collectionTotal = openingCashBalance + cashSales + creditRecCash + otherCashIncome
                                        val todayCashOutflow = todayCashExpenses + todayCashPurOut + todayCashSupPayOut
                                        val todayClosingBalance = collectionTotal - todayCashOutflow

                                        // ====================================================
                                        // 8. STOCK DETAILS (COCONUT)
                                        // ====================================================
                                        val opCocoStock = (prevCocoPurKgs - prevCocoSalesKgs).coerceAtLeast(0.0)
                                        val totalCocoAvail = opCocoStock + todayCocoPurKgs
                                        val clCocoStock = (totalCocoAvail - todayCocoSalesKgs).coerceAtLeast(0.0)

                                        // ====================================================
                                        // 9. INCOME & 10. OUTSTANDING & 11. PROFIT & LOSS
                                        // ====================================================
                                        val incomeDetailsTotal = cashSales + gpaySales + creditRecCash + creditRecGpay

                                        var custMasterOp = 0.0
                                        val custOpMap = LinkedHashMap<String, Double>()
                                        val custDispMap = LinkedHashMap<String, String>()
                                        for (doc in custSnap) {
                                            val nm = safeString(doc, "name", "customerName")
                                            if (nm.isEmpty() || nm.equals("Cash", true)) continue
                                            val k = normName(nm)
                                            val op = safeDouble(doc, "opbal", "openingBalance")
                                            custDispMap[k] = nm
                                            custOpMap[k] = op
                                            custMasterOp += op
                                        }

                                        val custPrevSales = HashMap<String, Double>()
                                        val custTodaySales = HashMap<String, Double>()
                                        for (doc in salSnap) {
                                            val dYmd = extractYmd(doc)
                                            if (dYmd <= 0 || dYmd > targetYmd) continue
                                            val cNm = safeString(doc, "customerName", "name", "partyName")
                                            if (cNm.isEmpty() || cNm.equals("Cash", true)) continue
                                            val k = normName(cNm)
                                            custDispMap.putIfAbsent(k, cNm)
                                            val (sc, sg, scr) = extractSaleBreakdown(doc)
                                            val tot = sc + sg + scr
                                            if (dYmd < targetYmd) {
                                                custPrevSales[k] = (custPrevSales[k] ?: 0.0) + tot
                                                custPrevInc[k] = (custPrevInc[k] ?: 0.0) + sc + sg
                                            } else {
                                                custTodaySales[k] = (custTodaySales[k] ?: 0.0) + tot
                                                custTodayInc[k] = (custTodayInc[k] ?: 0.0) + sc + sg
                                            }
                                        }

                                        val prevIncAll = prevCashSales + prevGpaySales + prevCreditRecCash + prevCreditRecGpay
                                        val vertOpOut = (custMasterOp + prevSalesAll - prevIncAll - prevCustDiscount).coerceAtLeast(0.0)
                                        val vertClosingOut = (vertOpOut + todaySalesTotal - incomeDetailsTotal - todayCustDiscount).coerceAtLeast(0.0)

                                        // 11. PROFIT & LOSS (Using average purchase rate on sold kgs)
                                        val avgPurRate = if (todayCocoPurKgs > 0.0) {
                                            todayPurchaseTot / todayCocoPurKgs
                                        } else {
                                            val bRate = stockSnap.documents.firstOrNull {
                                                safeString(it, "itemName", "name").equals("COCONUT", true)
                                            }?.let { safeDouble(it, "rate", "purchaseRate") } ?: 0.0
                                            bRate
                                        }
                                        val cogsVal = if (avgPurRate > 0.0) (todayCocoSalesKgs * avgPurRate) else todayPurchaseTot
                                        val grossMargin = todaySalesTotal - cogsVal
                                        val netProfitLoss = grossMargin - shopExp

                                        // ====================================================
                                        // 12. CUSTOMER OUTSTANDING (ACTIVE TODAY)
                                        // ====================================================
                                        val activeCustRows = ArrayList<PartyOsRow>()
                                        val activeKeys = (custTodaySales.keys + custTodayInc.keys).toSet()
                                        for (k in activeKeys) {
                                            val op = ((custOpMap[k] ?: 0.0) + (custPrevSales[k] ?: 0.0) - (custPrevInc[k] ?: 0.0)).coerceAtLeast(0.0)
                                            val sal = custTodaySales[k] ?: 0.0
                                            val inc = custTodayInc[k] ?: 0.0
                                            val cl = (op + sal - inc).coerceAtLeast(0.0)
                                            activeCustRows.add(PartyOsRow(custDispMap[k] ?: k, op, sal, inc, cl))
                                        }

                                        // ====================================================
                                        // 13. ONION OPENING & LOT SALES SUMMARY
                                        // ====================================================
                                        val opOnionKgs = (prevOnionPurKgs - prevOnionSalesKgs).coerceAtLeast(0.0)
                                        val opOnionBags = (prevOnionPurBags - prevOnionSalesBags).coerceAtLeast(0)

                                        // RENDER ALL SECTIONS ON SCREEN
                                        containerLayout.removeAllViews()

                                        // SECTION 0A: SALES LEDGER TABLE
                                        val salesGridRows = ArrayList<List<String>>()
                                        var sTotKgs = 0.0
                                        for (s in todaySalesList) {
                                            sTotKgs += s.kgs
                                            salesGridRows.add(
                                                listOf(
                                                    s.billNo,
                                                    s.name,
                                                    fmt(s.kgs),
                                                    fmt(s.rate),
                                                    fmt(s.amount),
                                                    fmt(s.cash),
                                                    fmt(s.gpay),
                                                    fmt(s.credit)
                                                )
                                            )
                                        }
                                        salesGridRows.add(
                                            listOf(
                                                "TOTAL",
                                                "${todaySalesList.size} Bills",
                                                fmt(sTotKgs),
                                                "-",
                                                fmt(todaySalesTotal),
                                                fmt(cashSales),
                                                fmt(gpaySales),
                                                fmt(creditSales)
                                            )
                                        )
                                        addMultiColCard(
                                            "SALES LEDGER (BILL NO ORDER)",
                                            listOf("Bill", "Name", "KG", "Rate", "Amount", "Cash", "GPay", "Credit"),
                                            setOf(2, 3, 4, 5, 6, 7),
                                            salesGridRows,
                                            highlightLastRow = true
                                        )

                                        // SECTION 0B: RATE-WISE SALES SUMMARY
                                        val rateGridRows = ArrayList<List<String>>()
                                        var rTotKgs = 0.0
                                        var rTotCalc = 0.0
                                        var rTotNoted = 0.0
                                        for ((rt, arr) in rateSummaryMap) {
                                            rTotKgs += arr[0]
                                            rTotCalc += arr[1]
                                            rTotNoted += arr[2]
                                            rateGridRows.add(
                                                listOf(fmt(arr[0]), fmtDec(rt), fmt(arr[1]), fmt(arr[2]))
                                            )
                                        }
                                        rateGridRows.add(
                                            listOf(fmt(rTotKgs), "TOTAL", fmt(rTotCalc), fmt(rTotNoted))
                                        )
                                        addMultiColCard(
                                            "SALES RATE-WISE SUMMARY (KG × RATE = NOTED)",
                                            listOf("KG", "Rate", "KG × Rate", "Noted Amt"),
                                            setOf(0, 1, 2, 3),
                                            rateGridRows,
                                            highlightLastRow = true
                                        )

                                        // SECTION 1: PURCHASE DETAILS
                                        val purGridRows = ArrayList<List<String>>()
                                        for (p in todayPurchases) {
                                            purGridRows.add(
                                                listOf(
                                                    p.supplier,
                                                    p.nos.toString(),
                                                    fmt(p.grossKgs),
                                                    fmt(p.kudumiKgs),
                                                    fmt(p.netKgs),
                                                    fmtDec(p.rate),
                                                    fmt(p.amount)
                                                )
                                            )
                                        }
                                        if (purGridRows.isEmpty()) {
                                            purGridRows.add(listOf("No Purchases Today", "-", "-", "-", "-", "-", "-"))
                                        }
                                        addMultiColCard(
                                            "1. PURCHASE DETAILS",
                                            listOf("Supplier", "Nos", "Gross", "Kudumi", "Net KG", "Rate", "Amount"),
                                            setOf(1, 2, 3, 4, 5, 6),
                                            purGridRows,
                                            highlightLastRow = false
                                        )

                                        // SECTION 2: PARTY OUTSTANDING (SUPPLIER)
                                        val supOsGridRows = ArrayList<List<String>>()
                                        var totSupOp = 0.0
                                        var totSupPur = 0.0
                                        var totSupPay = 0.0
                                        var totSupCl = 0.0
                                        for (r in partyOsRows) {
                                            totSupOp += r.opBal
                                            totSupPur += r.txnAmt
                                            totSupPay += r.paidAmt
                                            totSupCl += r.clBal
                                            supOsGridRows.add(
                                                listOf(r.name, fmt(r.opBal), fmt(r.txnAmt), fmt(r.paidAmt), fmt(r.clBal))
                                            )
                                        }
                                        supOsGridRows.add(
                                            listOf("TOTAL", fmt(totSupOp), fmt(totSupPur), fmt(totSupPay), fmt(totSupCl))
                                        )
                                        addMultiColCard(
                                            "2. PARTY OUTSTANDING (SUPPLIER)",
                                            listOf("Name", "Op.Bal", "Purchase", "Payment", "O/S"),
                                            setOf(1, 2, 3, 4),
                                            supOsGridRows,
                                            highlightLastRow = true
                                        )

                                        // SECTION 3: CREDIT BILL RECEIVED
                                        val recGridRows = ArrayList<List<String>>()
                                        for (rc in receiptRowsToday) {
                                            recGridRows.add(listOf(rc.name, fmt(rc.cash), fmt(rc.bankGpay)))
                                        }
                                        recGridRows.add(listOf("TOTAL RECEIVED", fmt(creditRecCash), fmt(creditRecGpay)))
                                        addMultiColCard(
                                            "3. CREDIT BILL RECEIVED (CASH & BANK / GPAY)",
                                            listOf("Name", "Cash", "Bank / GPay"),
                                            setOf(1, 2),
                                            recGridRows,
                                            highlightLastRow = true
                                        )

                                        // SECTION 4 & 5: TOTAL SALES & CASH RECEIVED
                                        addMultiColCard(
                                            "4. TOTAL SALES & 5. CASH RECEIVED",
                                            listOf("Particulars", "Amount"),
                                            setOf(1),
                                            listOf(
                                                listOf("Cash Sales", fmt(cashSales)),
                                                listOf("GPay Sales", fmt(gpaySales)),
                                                listOf("Credit Sales", fmt(creditSales)),
                                                listOf("4. TOTAL SALES", fmt(todaySalesTotal)),
                                                listOf("5. CASH RECEIVED (Cash Sales + Cash Credit)", fmt(cashSales + creditRecCash))
                                            ),
                                            highlightLastRow = true
                                        )

                                        // SECTION 6 & 7: EXPENSES & COLLECTION CLOSING
                                        val expCollRows = ArrayList<List<String>>()
                                        expCollRows.add(listOf("Opening Cash Balance (Op.Bal)", fmt(openingCashBalance)))
                                        expCollRows.add(listOf("(+) Cash Sales", fmt(cashSales)))
                                        expCollRows.add(listOf("(+) Cash Credit Received", fmt(creditRecCash)))
                                        for (inc in otherIncomeItems) {
                                            expCollRows.add(listOf("(+) ${inc.first}", fmt(inc.second)))
                                        }
                                        expCollRows.add(listOf("7. TOTAL COLLECTION", fmt(collectionTotal)))
                                        for (e in otherExpItems) expCollRows.add(listOf("(-) Other Exp: ${e.first}", fmt(e.second)))
                                        for (e in vehicleExpItems) expCollRows.add(listOf("(-) Vehicle Exp: ${e.first}", fmt(e.second)))
                                        for (e in shopExpItems) expCollRows.add(listOf("(-) Shop Exp: ${e.first}", fmt(e.second)))
                                        expCollRows.add(listOf("6. TOTAL EXPENSES", fmt(totalExpenses)))
                                        expCollRows.add(listOf("CLOSING CASH BALANCE (Cl.Bal)", fmt(todayClosingBalance)))

                                        addMultiColCard(
                                            "6. EXPENSES & 7. COLLECTION / CLOSING CASH",
                                            listOf("Particulars", "Amount"),
                                            setOf(1),
                                            expCollRows,
                                            highlightLastRow = true
                                        )

                                        // SECTION 8, 9, 10, 11: STOCK, INCOME, OUTSTANDING, PROFIT & LOSS
                                        addMultiColCard(
                                            "8. STOCK  |  9. INCOME  |  10. OUTSTANDING  |  11. PROFIT & LOSS",
                                            listOf("Section / Particulars", "Value"),
                                            setOf(1),
                                            listOf(
                                                listOf("8. Op.Stock + Purchase - Sales = Closing Stock (Kgs)", "${fmt(opCocoStock)} + ${fmt(todayCocoPurKgs)} - ${fmt(todayCocoSalesKgs)} = ${fmt(clCocoStock)}"),
                                                listOf("9. Income Details (Cash + GPay Sales + Credit Rec)", fmt(incomeDetailsTotal)),
                                                listOf("10. Op O/S + Sales - Income = Closing O/S", "${fmt(vertOpOut)} + ${fmt(todaySalesTotal)} - ${fmt(incomeDetailsTotal)} = ${fmt(vertClosingOut)}"),
                                                listOf("11. Gross Profit - Shop Exp (${fmt(shopExp)}) = Net Profit", fmt(netProfitLoss))
                                            ),
                                            highlightLastRow = true
                                        )

                                        // SECTION 12: CUSTOMER OUTSTANDING (ACTIVE TODAY)
                                        val custGridRows = ArrayList<List<String>>()
                                        var cTotOp = 0.0
                                        var cTotSal = 0.0
                                        var cTotInc = 0.0
                                        var cTotCl = 0.0
                                        for (c in activeCustRows) {
                                            cTotOp += c.opBal
                                            cTotSal += c.txnAmt
                                            cTotInc += c.paidAmt
                                            cTotCl += c.clBal
                                            custGridRows.add(
                                                listOf(c.name, fmt(c.opBal), fmt(c.txnAmt), fmt(c.paidAmt), fmt(c.clBal))
                                            )
                                        }
                                        custGridRows.add(
                                            listOf("ACTIVE TOTAL", fmt(cTotOp), fmt(cTotSal), fmt(cTotInc), fmt(cTotCl))
                                        )
                                        addMultiColCard(
                                            "12. CUSTOMER OUTSTANDING (TODAY ACTIVE)",
                                            listOf("Name", "Op.Bal", "Sales", "Income", "O/S"),
                                            setOf(1, 2, 3, 4),
                                            custGridRows,
                                            highlightLastRow = true
                                        )

                                        // SECTION 13: ONION OPENING & SALES
                                        val onionRows = ArrayList<List<String>>()
                                        var onTotKgs = 0.0
                                        var onTotBags = 0
                                        var onTotAmt = 0.0
                                        for (o in onionTodayRows) {
                                            onTotKgs += o.kgs
                                            onTotBags += o.bags
                                            onTotAmt += o.amount
                                            onionRows.add(
                                                listOf(o.billNo, fmt(o.kgs), fmtDec(o.rate), o.bags.toString(), fmt(o.amount), o.name)
                                            )
                                        }
                                        onionRows.add(
                                            listOf("TOTAL (Op:${fmt(opOnionKgs)}kg/${opOnionBags}b)", fmt(onTotKgs), "-", onTotBags.toString(), fmt(onTotAmt), "-")
                                        )
                                        addMultiColCard(
                                            "13. ONION OPENING & SALES DETAILS",
                                            listOf("Lot/Bill", "Kgs", "Rate", "Bags", "Amount", "Name"),
                                            setOf(1, 2, 3, 4),
                                            onionRows,
                                            highlightLastRow = true
                                        )

                                        // BUILD COMPACT 1-PAGE A4 HTML
                                        buildSinglePageA4Html(
                                            salesGridRows, rateGridRows, purGridRows, supOsGridRows,
                                            recGridRows, cashSales, gpaySales, creditSales, todaySalesTotal,
                                            creditRecCash, openingCashBalance, otherIncomeItems, collectionTotal,
                                            otherExpItems, vehicleExpItems, shopExpItems, totalExpenses, todayClosingBalance,
                                            opCocoStock, todayCocoPurKgs, todayCocoSalesKgs, clCocoStock,
                                            incomeDetailsTotal, vertOpOut, vertClosingOut, shopExp, netProfitLoss,
                                            custGridRows, onionRows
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

    private fun buildTableRowsHtml(rows: List<List<String>>, rightCols: Set<Int>, highlightLast: Boolean): String {
        val sb = StringBuilder()
        rows.forEachIndexed { idx, r ->
            val cls = if (highlightLast && idx == rows.size - 1) " class='hi'" else ""
            sb.append("<tr$cls>")
            r.forEachIndexed { cIdx, v ->
                val align = if (cIdx in rightCols) " class='r'" else ""
                sb.append("<td$align>$v</td>")
            }
            sb.append("</tr>")
        }
        return sb.toString()
    }

    private fun buildSinglePageA4Html(
        salesRows: List<List<String>>,
        rateRows: List<List<String>>,
        purRows: List<List<String>>,
        supOsRows: List<List<String>>,
        recRows: List<List<String>>,
        cashSales: Double,
        gpaySales: Double,
        creditSales: Double,
        todaySalesTotal: Double,
        creditRecCash: Double,
        openingCash: Double,
        otherIncItems: List<Pair<String, Double>>,
        collectionTotal: Double,
        otherExpItems: List<Pair<String, Double>>,
        vehExpItems: List<Pair<String, Double>>,
        shopExpItems: List<Pair<String, Double>>,
        totalExpenses: Double,
        closingCash: Double,
        opStk: Double,
        purStk: Double,
        salStk: Double,
        clStk: Double,
        incTot: Double,
        opOs: Double,
        clOs: Double,
        shopExp: Double,
        netPl: Double,
        custOsRows: List<List<String>>,
        onionRows: List<List<String>>
    ) {
        val collExpSb = StringBuilder()
        collExpSb.append("<tr><td>Op.Bal</td><td class='r'>${fmt(openingCash)}</td></tr>")
        collExpSb.append("<tr><td>Cash Sales</td><td class='r'>${fmt(cashSales)}</td></tr>")
        collExpSb.append("<tr><td>Cash Credit</td><td class='r'>${fmt(creditRecCash)}</td></tr>")
        for (i in otherIncItems) {
            collExpSb.append("<tr><td>${i.first}</td><td class='r'>${fmt(i.second)}</td></tr>")
        }
        collExpSb.append("<tr class='hi'><td>7. Total Collection</td><td class='r'>${fmt(collectionTotal)}</td></tr>")
        for (e in otherExpItems) collExpSb.append("<tr><td>Other: ${e.first}</td><td class='r'>${fmt(e.second)}</td></tr>")
        for (e in vehExpItems) collExpSb.append("<tr><td>Veh: ${e.first}</td><td class='r'>${fmt(e.second)}</td></tr>")
        for (e in shopExpItems) collExpSb.append("<tr><td>Shop: ${e.first}</td><td class='r'>${fmt(e.second)}</td></tr>")
        collExpSb.append("<tr class='hi'><td>6. Total Expenses</td><td class='r'>${fmt(totalExpenses)}</td></tr>")
        collExpSb.append("<tr class='hi'><td>CLOSING CASH (Cl.Bal)</td><td class='r'>${fmt(closingCash)}</td></tr>")

        lastA4Html = """
            <html>
            <head>
            <style>
                * { box-sizing: border-box; }
                @page { size: A4 portrait; margin: 3mm; }
                body { font-family: Arial, sans-serif; color: #000; margin: 0; padding: 0; font-size: 8.2px; line-height: 1.15; }
                .hdr { text-align: center; margin-bottom: 3px; }
                .hdr h1 { font-size: 13px; margin: 0; }
                .hdr p { font-size: 9px; margin: 1px 0; font-weight: bold; }
                .grid2 { display: flex; justify-content: space-between; gap: 5px; }
                .col { width: 49.7%; }
                table { width: 100%; border-collapse: collapse; margin-bottom: 3.5px; }
                th, td { border: 0.7px solid #000; padding: 1.8px 3px; }
                th { background: #E2E8F0; text-align: left; font-size: 8px; }
                td.r, th.r { text-align: right; }
                tr.hi td { background: #FEF08A; font-weight: bold; }
            </style>
            </head>
            <body>
                <div class="hdr">
                    <h1>THIRUVENI COCONUTS — DAILY DAYBOOK REPORT</h1>
                    <p>SHOP NO B98, PERIYAR VEGETABLE MARKET, KOYAMBEDU  |  DATE: $selectedDateStr</p>
                </div>
                <div class="grid2">
                    <div class="col">
                        <table>
                            <tr><th colspan="8">SALES LEDGER (BILL NO ORDER)</th></tr>
                            <tr><th>Bill</th><th>Name</th><th class="r">KG</th><th class="r">Rate</th><th class="r">Amt</th><th class="r">Cash</th><th class="r">GPay</th><th class="r">Credit</th></tr>
                            ${buildTableRowsHtml(salesRows, setOf(2, 3, 4, 5, 6, 7), true)}
                        </table>

                        <table>
                            <tr><th colspan="4">SALES RATE-WISE SUMMARY</th></tr>
                            <tr><th class="r">KG</th><th class="r">Rate</th><th class="r">KG × Rate</th><th class="r">Noted Amt</th></tr>
                            ${buildTableRowsHtml(rateRows, setOf(0, 1, 2, 3), true)}
                        </table>

                        <table>
                            <tr><th colspan="7">1. PURCHASE DETAILS</th></tr>
                            <tr><th>Supplier</th><th class="r">Nos</th><th class="r">Gross</th><th class="r">Kud</th><th class="r">NetKG</th><th class="r">Rate</th><th class="r">Amt</th></tr>
                            ${buildTableRowsHtml(purRows, setOf(1, 2, 3, 4, 5, 6), false)}
                        </table>

                        <table>
                            <tr><th colspan="5">2. PARTY OUTSTANDING (SUPPLIER)</th></tr>
                            <tr><th>Name</th><th class="r">Op.Bal</th><th class="r">Pur</th><th class="r">Pay</th><th class="r">O/S</th></tr>
                            ${buildTableRowsHtml(supOsRows, setOf(1, 2, 3, 4), true)}
                        </table>
                    </div>

                    <div class="col">
                        <table>
                            <tr><th colspan="3">3. CREDIT BILL RECEIVED</th></tr>
                            <tr><th>Name</th><th class="r">Cash</th><th class="r">Bank / GPay</th></tr>
                            ${buildTableRowsHtml(recRows, setOf(1, 2), true)}
                        </table>

                        <table>
                            <tr><th colspan="2">4. TOTAL SALES &amp; 5. CASH RECEIVED</th></tr>
                            <tr><td>Cash: ${fmt(cashSales)} | GPay: ${fmt(gpaySales)} | Credit: ${fmt(creditSales)}</td><td class="r">${fmt(todaySalesTotal)}</td></tr>
                            <tr class="hi"><td>5. Cash Received (Cash Sales + Cash Credit)</td><td class="r">${fmt(cashSales + creditRecCash)}</td></tr>
                        </table>

                        <table>
                            <tr><th colspan="2">6. EXPENSES &amp; 7. COLLECTION / CLOSING CASH</th></tr>
                            $collExpSb
                        </table>

                        <table>
                            <tr><th colspan="2">8. STOCK | 9. INCOME | 10. O/S | 11. P&amp;L</th></tr>
                            <tr><td>8. Stock: Op ${fmt(opStk)} + Pur ${fmt(purStk)} - Sal ${fmt(salStk)}</td><td class="r">${fmt(clStk)}</td></tr>
                            <tr><td>9. Total Income Details</td><td class="r">${fmt(incTot)}</td></tr>
                            <tr><td>10. O/S: Op ${fmt(opOs)} + Sal ${fmt(todaySalesTotal)} - Inc ${fmt(incTot)}</td><td class="r">${fmt(clOs)}</td></tr>
                            <tr class="hi"><td>11. Profit &amp; Loss (After Shop Exp ${fmt(shopExp)})</td><td class="r">${fmt(netPl)}</td></tr>
                        </table>

                        <table>
                            <tr><th colspan="5">12. CUSTOMER OUTSTANDING (ACTIVE)</th></tr>
                            <tr><th>Name</th><th class="r">Op.Bal</th><th class="r">Sales</th><th class="r">Inc</th><th class="r">O/S</th></tr>
                            ${buildTableRowsHtml(custOsRows, setOf(1, 2, 3, 4), true)}
                        </table>

                        <table>
                            <tr><th colspan="6">13. ONION OPENING &amp; SALES</th></tr>
                            <tr><th>Lot</th><th class="r">Kgs</th><th class="r">Rate</th><th class="r">Bags</th><th class="r">Amt</th><th>Name</th></tr>
                            ${buildTableRowsHtml(onionRows, setOf(1, 2, 3, 4), true)}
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
                val printAdapter = printWebView.createPrintDocumentAdapter("Daybook_Report_$selectedDateStr")
                val builder = PrintAttributes.Builder()
                builder.setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                builder.setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                printManager.print("Daybook Report A4", printAdapter, builder.build())
            }
        }
        printWebView.loadDataWithBaseURL(null, lastA4Html, "text/HTML", "UTF-8", null)
        Toast.makeText(this, "Preparing 1-Page Daybook A4 PDF...", Toast.LENGTH_SHORT).show()
    }
}
