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
import kotlin.math.ceil
import kotlin.math.floor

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
        val totalKgs: Double,
        val less3Pct: Double,
        val netKgs: Double,
        val rate: Double,
        val amount: Double
    )

    data class SupplierOsRow(
        val name: String,
        val opBal: Double,
        val purchase: Double,
        val payment: Double,
        val less: Double,
        val clBal: Double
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
        return if (abs(v) < 0.005) "0" else {
            if (abs(v - v.toLong()) < 0.005) v.toLong().toString()
            else String.format(Locale.US, "%.2f", v)
        }
    }

    private fun fmtDash(v: Double): String {
        return if (abs(v) < 0.005) "-" else fmt(v)
    }

    private fun fmtDec(v: Double): String {
        return if (abs(v) < 0.005) "0.00" else String.format(Locale.US, "%.2f", v)
    }

    // 0.5-க்கு மேல் போனால் +1 (ceil), 0.5 அல்லது அதற்கு கீழ் இருந்தால் அதே முழு எண் (floor)
    private fun roundHalfUpStrict(value: Double): Double {
        val base = floor(value)
        val frac = value - base
        return if (frac > 0.5) ceil(value) else base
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
        val rootScroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#ECEFF1"))
            setPadding(12, 12, 12, 24)
        }

        val mainCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        rootScroll.addView(mainCol)

        val topCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(14, 14, 14, 14)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, 10)
            }
        }

        topCard.addView(TextView(this).apply {
            text = "THIRUVENI COCONUTS - DAYBOOK REPORT"
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1B5E20"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 8)
        })

        val rowCtrl = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 2f
        }

        etClosingDate = EditText(this).apply {
            setText(selectedDateStr)
            isFocusable = false
            isClickable = true
            setTypeface(null, Typeface.BOLD)
            setBackgroundResource(android.R.drawable.edit_text)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, 6, 0)
            }
            setOnClickListener {
                DatePickerDialog(this@DailyClosingActivity, { _, y, m, d ->
                    cal.set(y, m, d)
                    selectedDateStr = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(cal.time)
                    setText(selectedDateStr)
                    loadAllSectionsData()
                }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
            }
        }

        val btnPrint = Button(this).apply {
            text = "PRINT 1-PAGE A4"
            setBackgroundColor(Color.parseColor("#E65100"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(6, 0, 0, 0)
            }
            setOnClickListener { printA4ClosingSheet() }
        }

        rowCtrl.addView(etClosingDate)
        rowCtrl.addView(btnPrint)
        topCard.addView(rowCtrl)
        mainCol.addView(topCard)

        containerLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        mainCol.addView(containerLayout)

        setContentView(rootScroll)
    }

    private fun makeCard(title: String, headerColor: String = "#1B5E20"): LinearLayout {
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
        card.addView(TextView(this).apply {
            text = title
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor(headerColor))
            setPadding(10, 8, 10, 8)
        })
        containerLayout.addView(card)
        return card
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
        highlightLastRow: Boolean = false,
        highlightLastTwo: Boolean = false
    ) {
        val card = makeCard(title)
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
            val isGrand = highlightLastTwo && (rIdx == rows.size - 1)
            val isSub = highlightLastTwo && (rIdx == rows.size - 2)
            val isLast = (rIdx == rows.size - 1) && highlightLastRow
            val bg = when {
                isGrand -> Color.parseColor("#DCFCE7")
                isSub || isLast -> Color.parseColor("#FFF9C4")
                rIdx % 2 == 0 -> Color.WHITE
                else -> Color.parseColor("#F8FAFC")
            }
            val tr = TableRow(this).apply { setBackgroundColor(Color.BLACK) }
            r.forEachIndexed { cIdx, cellVal ->
                tr.addView(makeCell(cellVal, cIdx in rightCols, isGrand || isSub || isLast || cIdx == 0, bg))
            }
            tbl.addView(tr)
        }

        hScroll.addView(tbl)
        card.addView(hScroll)
    }

    private fun addPurchaseNormalFormCard(purchases: List<PurchaseDetailRow>) {
        val card = makeCard("1. PURCHASE DETAILS (NORMAL FORMAT)")
        if (purchases.isEmpty()) {
            card.addView(TextView(this).apply {
                text = "No purchases recorded today."
                setPadding(10, 10, 10, 10)
                setTextColor(Color.DKGRAY)
            })
            return
        }

        purchases.forEachIndexed { idx, p ->
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(if (idx % 2 == 0) Color.parseColor("#F8FAFC") else Color.WHITE)
                    setStroke(2, Color.parseColor("#CBD5E1"))
                    cornerRadius = 8f
                }
                setPadding(14, 10, 14, 10)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, 8, 0, 4)
                }
            }

            fun line(txt: String, bold: Boolean = false, colorHex: String = "#0F172A") {
                box.addView(TextView(this).apply {
                    text = txt
                    textSize = 13f
                    setTextColor(Color.parseColor(colorHex))
                    if (bold) setTypeface(null, Typeface.BOLD)
                    setPadding(0, 2, 0, 2)
                })
            }

            // 5-Line Exact Vertical Format
            line(p.supplier, bold = true, colorHex = "#1B5E20")
            line("${p.nos} / ${fmt(p.totalKgs)}")
            line("${p.nos} × 3% = ${fmt(p.less3Pct)}")
            line("${fmt(p.totalKgs)} − ${fmt(p.less3Pct)} = ${fmt(p.netKgs)}")
            line("${fmt(p.netKgs)} × ${fmtDec(p.rate)} = Rs. ${fmtDec(p.amount)}", bold = true, colorHex = "#1D4ED8")

            card.addView(box)
        }
    }

    private fun addExpandableExpensesCard(
        otherExpItems: List<Pair<String, Double>>,
        otherExpTotal: Double,
        vehicleExpItems: List<Pair<String, Double>>,
        vehicleExpTotal: Double,
        shopExpItems: List<Pair<String, Double>>,
        shopExpTotal: Double,
        grandTotalExpenses: Double
    ) {
        val card = makeCard("6. EXPENSES (TAP CATEGORY TO EXPAND)", "#B45309")

        fun addCategoryNode(catTitle: String, totalAmt: Double, items: List<Pair<String, Double>>) {
            val detailsBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
                setBackgroundColor(Color.parseColor("#FFFBEB"))
                setPadding(24, 6, 12, 8)
            }

            if (items.isEmpty()) {
                detailsBox.addView(TextView(this).apply {
                    text = "No entries"
                    textSize = 12f
                    setTextColor(Color.GRAY)
                })
            } else {
                for ((lbl, amt) in items) {
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, 3, 0, 3)
                    }
                    row.addView(TextView(this).apply {
                        text = "• $lbl"
                        textSize = 12.5f
                        setTextColor(Color.parseColor("#334155"))
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    row.addView(TextView(this).apply {
                        text = "Rs. ${fmtDec(amt)}"
                        textSize = 12.5f
                        setTextColor(Color.parseColor("#0F172A"))
                        gravity = Gravity.END
                    })
                    detailsBox.addView(row)
                }
            }

            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(Color.parseColor("#F1F5F9"))
                setPadding(12, 10, 12, 10)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, 6, 0, 1)
                }
            }

            val tvArrow = TextView(this).apply {
                text = "▸ "
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#B45309"))
            }
            header.addView(tvArrow)

            header.addView(TextView(this).apply {
                text = catTitle
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#0F172A"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })

            header.addView(TextView(this).apply {
                text = "Rs. ${fmtDec(totalAmt)}"
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#B91C1C"))
            })

            header.setOnClickListener {
                if (detailsBox.visibility == View.GONE) {
                    detailsBox.visibility = View.VISIBLE
                    tvArrow.text = "▾ "
                } else {
                    detailsBox.visibility = View.GONE
                    tvArrow.text = "▸ "
                }
            }

            card.addView(header)
            card.addView(detailsBox)
        }

        addCategoryNode("Other Expenses", otherExpTotal, otherExpItems)
        addCategoryNode("Vehicle Expenses", vehicleExpTotal, vehicleExpItems)
        addCategoryNode("Shop / Cash Expenses", shopExpTotal, shopExpItems)

        val totalBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#FEF08A"))
            setPadding(12, 10, 12, 10)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 8, 0, 0)
            }
        }
        totalBar.addView(TextView(this).apply {
            text = "TOTAL EXPENSES"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.BLACK)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        totalBar.addView(TextView(this).apply {
            text = "Rs. ${fmtDec(grandTotalExpenses)}"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#B91C1C"))
        })
        card.addView(totalBar)
    }

    private fun loadAllSectionsData() {
        containerLayout.removeAllViews()
        containerLayout.addView(TextView(this).apply {
            text = "Generating Daybook Report for $selectedDateStr..."
            setPadding(16, 16, 16, 16)
        })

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
                                        // 0. SALES DATA (RATE-WISE SUMMARY ONLY; LEDGER REMOVED)
                                        // ====================================================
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
                                        var todayAllSalesKgs = 0.0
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
                                                todayAllSalesKgs += kgs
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

                                                if (isOnion) {
                                                    onionTodayRows.add(
                                                        SaleLineItem(bNo, bNum, dispParty, itemNm, bags, kgs, rate, tot, sCash, sGpay, sCredit)
                                                    )
                                                }

                                                val arr = rateSummaryMap.getOrPut(rate) { doubleArrayOf(0.0, 0.0, 0.0) }
                                                arr[0] += kgs
                                                arr[1] += (kgs * rate)
                                                arr[2] += tot
                                            }
                                        }
                                        val todaySalesTotal = cashSales + gpaySales + creditSales

                                        // ====================================================
                                        // 1. PURCHASE DETAILS & 2. PARTY OUTSTANDING (SUPPLIER)
                                        // ====================================================
                                        val todayPurchases = ArrayList<PurchaseDetailRow>()
                                        var purCash = 0.0
                                        var purCredit = 0.0
                                        var prevCashPurOut = 0.0
                                        var todayCashPurOut = 0.0
                                        var prevCocoPurKgs = 0.0
                                        var todayCocoPurKgs = 0.0
                                        var prevOnionPurKgs = 0.0
                                        var prevOnionPurBags = 0
                                        var todayPurTotalKgs = 0.0
                                        var minPurchaseRate = Double.MAX_VALUE

                                        val supOpMap = LinkedHashMap<String, Double>()
                                        val supDispName = LinkedHashMap<String, String>()
                                        val supPrevPur = HashMap<String, Double>()
                                        val supTodayPur = HashMap<String, Double>()
                                        val supPrevPaid = HashMap<String, Double>()
                                        val supTodayPaid = HashMap<String, Double>()
                                        val supTodayLess = HashMap<String, Double>()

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
                                            val netKgsDoc = safeDouble(doc, "totalKgs", "kgs", "netKgs")
                                            val grossKgs = safeDouble(doc, "grossKgs").let { if (it > 0.0) it else netKgsDoc }
                                            val nos = safeDouble(doc, "coconutNos", "totalCoconutNos", "nos").toInt()
                                            val bags = safeDouble(doc, "totalBags", "bags").toInt()
                                            val rt = safeDouble(doc, "rate", "ratePerKg")

                                            if (dYmd < targetYmd) {
                                                supPrevPur[sKey] = (supPrevPur[sKey] ?: 0.0) + tot
                                                if (isCashPur) {
                                                    prevCashPurOut += tot
                                                    supPrevPaid[sKey] = (supPrevPaid[sKey] ?: 0.0) + tot
                                                }
                                                if (isOnion) {
                                                    prevOnionPurKgs += netKgsDoc
                                                    prevOnionPurBags += bags
                                                } else {
                                                    prevCocoPurKgs += netKgsDoc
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
                                                if (!isOnion) {
                                                    todayCocoPurKgs += netKgsDoc
                                                }
                                                val less3Pct = nos * 0.03
                                                val netCalcKgs = (grossKgs - less3Pct).coerceAtLeast(0.0)
                                                val calcAmt = if (rt > 0.0) netCalcKgs * rt else tot

                                                todayPurTotalKgs += grossKgs
                                                if (rt > 0.0 && rt < minPurchaseRate) {
                                                    minPurchaseRate = rt
                                                }

                                                todayPurchases.add(
                                                    PurchaseDetailRow(
                                                        supplier = supNm,
                                                        nos = nos,
                                                        totalKgs = grossKgs,
                                                        less3Pct = less3Pct,
                                                        netKgs = netCalcKgs,
                                                        rate = rt,
                                                        amount = calcAmt
                                                    )
                                                )
                                            }
                                        }
                                        val leastPurRate = if (minPurchaseRate == Double.MAX_VALUE) 0.0 else minPurchaseRate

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
                                                if (sKey.isNotEmpty()) {
                                                    supTodayPaid[sKey] = (supTodayPaid[sKey] ?: 0.0) + amt
                                                    supTodayLess[sKey] = (supTodayLess[sKey] ?: 0.0) + disc
                                                }
                                                if (isCashMode) todayCashSupPayOut += amt
                                            }
                                        }

                                        val partyOsRows = ArrayList<SupplierOsRow>()
                                        val allSupKeys = (supOpMap.keys + supPrevPur.keys + supTodayPur.keys + supTodayPaid.keys + supTodayLess.keys).toSet()
                                        for (k in allSupKeys) {
                                            val op = ((supOpMap[k] ?: 0.0) + (supPrevPur[k] ?: 0.0) - (supPrevPaid[k] ?: 0.0)).coerceAtLeast(0.0)
                                            val pur = supTodayPur[k] ?: 0.0
                                            val pay = supTodayPaid[k] ?: 0.0
                                            val less = supTodayLess[k] ?: 0.0
                                            val cl = (op + pur - pay - less).coerceAtLeast(0.0)
                                            if (op > 0.0 || pur > 0.0 || pay > 0.0 || less > 0.0 || cl > 0.0) {
                                                partyOsRows.add(SupplierOsRow(supDispName[k] ?: k, op, pur, pay, less, cl))
                                            }
                                        }

                                        // ====================================================
                                        // 3. CREDIT BILL RECEIVED (CASH & GPAY / BANK)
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
                                        val creditRecGrandTotal = creditRecCash + creditRecGpay

                                        // ====================================================
                                        // 6. EXPENSES & OTHER INCOMES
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
                                                        cat.contains("Shop", ignoreCase = true) || cat.contains("Cash", ignoreCase = true) -> {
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
                                        // 7. COLLECTION & CLOSING CASH
                                        // ====================================================
                                        val openingCashBalance = (
                                            (prevCashSales + prevCreditRecCash + prevOtherCashIncome) -
                                                (prevCashExpenses + prevCashPurOut + prevCashSupPayOut)
                                            ).coerceAtLeast(0.0)

                                        val collectionTotal = openingCashBalance + cashSales + creditRecCash + otherCashIncome
                                        val todayClosingBalance = collectionTotal - totalExpenses

                                        // ====================================================
                                        // 8. STOCK | 9. TOTAL INCOME | 10. OUTSTANDING
                                        // ====================================================
                                        val opCocoStock = (prevCocoPurKgs - prevCocoSalesKgs).coerceAtLeast(0.0)
                                        val totalCocoAvail = opCocoStock + todayCocoPurKgs
                                        val clCocoStock = (totalCocoAvail - todayCocoSalesKgs).coerceAtLeast(0.0)

                                        val totalIncomeAll = cashSales + gpaySales + creditRecCash + creditRecGpay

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
                                        val vertClosingOut = (vertOpOut + todaySalesTotal - totalIncomeAll - todayCustDiscount).coerceAtLeast(0.0)

                                        // ====================================================
                                        // 11. PROFIT & LOSS (EXACT FORMULA)
                                        // ====================================================
                                        val perKgVehicleExp = if (todayPurTotalKgs > 0.0) vehicleExp / todayPurTotalKgs else 0.0
                                        val effectiveCostRate = leastPurRate + perKgVehicleExp
                                        val soldKgForPl = if (todayCocoSalesKgs > 0.0) todayCocoSalesKgs else todayAllSalesKgs
                                        val grossPurchaseAmtPl = soldKgForPl * effectiveCostRate

                                        val rawKudumiKg = soldKgForPl * 0.03
                                        val roundedKudumiKg = roundHalfUpStrict(rawKudumiKg)
                                        val kudumiAmtPl = roundedKudumiKg * effectiveCostRate
                                        val netPurchaseAmtPl = grossPurchaseAmtPl - kudumiAmtPl

                                        val avgSalesRate = if (soldKgForPl > 0.0) todaySalesTotal / soldKgForPl else 0.0
                                        val grossProfitPl = todaySalesTotal - netPurchaseAmtPl
                                        val netProfitPl = grossProfitPl - shopExp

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
                                        // 13. ONION OPENING & SALES
                                        // ====================================================
                                        val opOnionKgs = (prevOnionPurKgs - prevOnionSalesKgs).coerceAtLeast(0.0)
                                        val opOnionBags = (prevOnionPurBags - prevOnionSalesBags).coerceAtLeast(0)

                                        // ====================================================
                                        // RENDER ON SCREEN
                                        // ====================================================
                                        containerLayout.removeAllViews()

                                        // RATE-WISE SALES SUMMARY
                                        val rateGridRows = ArrayList<List<String>>()
                                        var rTotKgs = 0.0
                                        var rTotCalc = 0.0
                                        var rTotNoted = 0.0
                                        for ((rt, arr) in rateSummaryMap) {
                                            rTotKgs += arr[0]
                                            rTotCalc += arr[1]
                                            rTotNoted += arr[2]
                                            rateGridRows.add(listOf(fmt(arr[0]), fmtDec(rt), fmtDec(arr[1]), fmtDec(arr[2])))
                                        }
                                        rateGridRows.add(listOf(fmt(rTotKgs), "TOTAL", fmtDec(rTotCalc), fmtDec(rTotNoted)))
                                        addMultiColCard(
                                            "SALES RATE-WISE SUMMARY (KG × RATE = NOTED)",
                                            listOf("KG", "Rate", "KG × Rate", "Noted Amt"),
                                            setOf(0, 1, 2, 3),
                                            rateGridRows,
                                            highlightLastRow = true
                                        )

                                        // 1. PURCHASE DETAILS (5-LINE NORMAL FORM)
                                        addPurchaseNormalFormCard(todayPurchases)

                                        // 2. PARTY OUTSTANDING (SUPPLIER) TABLE
                                        val supOsGridRows = ArrayList<List<String>>()
                                        var totSupOp = 0.0
                                        var totSupPur = 0.0
                                        var totSupPay = 0.0
                                        var totSupLess = 0.0
                                        var totSupCl = 0.0
                                        for (r in partyOsRows) {
                                            totSupOp += r.opBal
                                            totSupPur += r.purchase
                                            totSupPay += r.payment
                                            totSupLess += r.less
                                            totSupCl += r.clBal
                                            supOsGridRows.add(
                                                listOf(r.name, fmtDash(r.opBal), fmtDash(r.purchase), fmtDash(r.payment), fmtDash(r.less), fmtDash(r.clBal))
                                            )
                                        }
                                        supOsGridRows.add(
                                            listOf("TOTAL", fmtDec(totSupOp), fmtDec(totSupPur), fmtDec(totSupPay), fmtDec(totSupLess), fmtDec(totSupCl))
                                        )
                                        addMultiColCard(
                                            "2. PARTY OUTSTANDING (SUPPLIER)",
                                            listOf("Party Name", "Op.Bal", "Purchase", "Payment", "Less", "Closing Bal"),
                                            setOf(1, 2, 3, 4, 5),
                                            supOsGridRows,
                                            highlightLastRow = true
                                        )

                                        // 3. CREDIT BILL RECEIVED (CASH & GPAY/BANK + GRAND TOTAL)
                                        val recGridRows = ArrayList<List<String>>()
                                        for (rc in receiptRowsToday) {
                                            recGridRows.add(listOf(rc.name, fmtDash(rc.cash), fmtDash(rc.bankGpay)))
                                        }
                                        recGridRows.add(listOf("TOTAL (Cash / Bank)", fmtDec(creditRecCash), fmtDec(creditRecGpay)))
                                        recGridRows.add(listOf("GRAND TOTAL", "", fmtDec(creditRecGrandTotal)))
                                        addMultiColCard(
                                            "3. CREDIT BILL RECEIVED",
                                            listOf("Name", "Cash", "GPay / Bank"),
                                            setOf(1, 2),
                                            recGridRows,
                                            highlightLastTwo = true
                                        )

                                        // 4. TOTAL SALES & 5. CASH RECEIVED
                                        addMultiColCard(
                                            "4. TOTAL SALES & 5. CASH RECEIVED",
                                            listOf("Particulars", "Amount"),
                                            setOf(1),
                                            listOf(
                                                listOf("Cash Sales", fmtDec(cashSales)),
                                                listOf("GPay Sales", fmtDec(gpaySales)),
                                                listOf("Credit Sales", fmtDec(creditSales)),
                                                listOf("4. TOTAL SALES", fmtDec(todaySalesTotal)),
                                                listOf("5. CASH RECEIVED (Cash Sales + Credit Cash)", fmtDec(cashSales + creditRecCash))
                                            ),
                                            highlightLastTwo = true
                                        )

                                        // 6. EXPANDABLE TREEVIEW EXPENSES
                                        addExpandableExpensesCard(
                                            otherExpItems, otherExp,
                                            vehicleExpItems, vehicleExp,
                                            shopExpItems, shopExp,
                                            totalExpenses
                                        )

                                        // 7. COLLECTION & CLOSING CASH
                                        val collRows = ArrayList<List<String>>()
                                        collRows.add(listOf("Opening Cash Balance (Prev Closing)", fmtDec(openingCashBalance)))
                                        collRows.add(listOf("(+) Cash Sales", fmtDec(cashSales)))
                                        collRows.add(listOf("(+) Credit Bill Received (Cash)", fmtDec(creditRecCash)))
                                        for (inc in otherIncomeItems) {
                                            collRows.add(listOf("(+) ${inc.first}", fmtDec(inc.second)))
                                        }
                                        collRows.add(listOf("7. TOTAL COLLECTION", fmtDec(collectionTotal)))
                                        collRows.add(listOf("(-) Total Expenses", fmtDec(totalExpenses)))
                                        collRows.add(listOf("CLOSING CASH BALANCE", fmtDec(todayClosingBalance)))
                                        addMultiColCard(
                                            "7. COLLECTION & CLOSING CASH",
                                            listOf("Particulars", "Amount"),
                                            setOf(1),
                                            collRows,
                                            highlightLastRow = true
                                        )

                                        // 8. STOCK | 9. TOTAL INCOME | 10. OUTSTANDING
                                        addMultiColCard(
                                            "8. STOCK  |  9. TOTAL INCOME  |  10. OUTSTANDING",
                                            listOf("Section / Particulars", "Value"),
                                            setOf(1),
                                            listOf(
                                                listOf("8. Opening Stock (Kgs)", fmt(opCocoStock)),
                                                listOf("    (+) Today's Purchase (Kgs)", fmt(todayCocoPurKgs)),
                                                listOf("    Total Stock Available (Kgs)", fmt(totalCocoAvail)),
                                                listOf("    (−) Today's Sales (Kgs)", fmt(todayCocoSalesKgs)),
                                                listOf("    Closing Stock (Kgs)", fmt(clCocoStock)),
                                                listOf("9. Total Income (Cash+GPay Sales+Credit Rec)", fmtDec(totalIncomeAll)),
                                                listOf("10. Yesterday O/S + Today Sales", "${fmtDec(vertOpOut)} + ${fmtDec(todaySalesTotal)} = ${fmtDec(vertOpOut + todaySalesTotal)}"),
                                                listOf("    (−) Today Income = Closing O/S", fmtDec(vertClosingOut))
                                            ),
                                            highlightLastRow = true
                                        )

                                        // 11. PROFIT & LOSS (EXACT FORMULA)
                                        addMultiColCard(
                                            "11. PROFIT & LOSS STATEMENT",
                                            listOf("Particulars / Calculation", "Amount"),
                                            setOf(1),
                                            listOf(
                                                listOf("Least Pur. Rate (${fmtDec(leastPurRate)}) + Per KG Veh Exp (${fmtDec(perKgVehicleExp)})", "Eff. Rate: ${fmtDec(effectiveCostRate)}"),
                                                listOf("Purchase: ${fmt(soldKgForPl)} KG × ${fmtDec(effectiveCostRate)}", fmtDec(grossPurchaseAmtPl)),
                                                listOf("Less 3% Kudumi: ${fmt(roundedKudumiKg)} KG × ${fmtDec(effectiveCostRate)}", "-${fmtDec(kudumiAmtPl)}"),
                                                listOf("Net Purchase Amount", fmtDec(netPurchaseAmtPl)),
                                                listOf("Sales: ${fmt(soldKgForPl)} KG × Avg Rate ${fmtDec(avgSalesRate)}", fmtDec(todaySalesTotal)),
                                                listOf("Gross Profit (Sales − Net Purchase)", fmtDec(grossProfitPl)),
                                                listOf("Less: Shop Expenses", "-${fmtDec(shopExp)}"),
                                                listOf("NET PROFIT / LOSS", fmtDec(netProfitPl))
                                            ),
                                            highlightLastRow = true
                                        )

                                        // 12. CUSTOMER OUTSTANDING (TODAY ACTIVE)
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
                                            custGridRows.add(listOf(c.name, fmtDash(c.opBal), fmtDash(c.txnAmt), fmtDash(c.paidAmt), fmtDash(c.clBal)))
                                        }
                                        custGridRows.add(listOf("ACTIVE TOTAL", fmtDec(cTotOp), fmtDec(cTotSal), fmtDec(cTotInc), fmtDec(cTotCl)))
                                        addMultiColCard(
                                            "12. CUSTOMER OUTSTANDING (TODAY ACTIVE)",
                                            listOf("Name", "Op.Bal", "Sales", "Income", "O/S"),
                                            setOf(1, 2, 3, 4),
                                            custGridRows,
                                            highlightLastRow = true
                                        )

                                        // 13. ONION OPENING & SALES
                                        val onionRows = ArrayList<List<String>>()
                                        var onTotKgs = 0.0
                                        var onTotBags = 0
                                        var onTotAmt = 0.0
                                        for (o in onionTodayRows) {
                                            onTotKgs += o.kgs
                                            onTotBags += o.bags
                                            onTotAmt += o.amount
                                            onionRows.add(listOf(o.billNo, fmt(o.kgs), fmtDec(o.rate), o.bags.toString(), fmtDec(o.amount), o.name))
                                        }
                                        onionRows.add(listOf("TOTAL (Op:${fmt(opOnionKgs)}kg/${opOnionBags}b)", fmt(onTotKgs), "-", onTotBags.toString(), fmtDec(onTotAmt), "-"))
                                        addMultiColCard(
                                            "13. ONION OPENING & SALES DETAILS",
                                            listOf("Lot/Bill", "Kgs", "Rate", "Bags", "Amount", "Name"),
                                            setOf(1, 2, 3, 4),
                                            onionRows,
                                            highlightLastRow = true
                                        )

                                        buildSinglePageA4Html(
                                            rateGridRows, todayPurchases, supOsGridRows,
                                            recGridRows, cashSales, gpaySales, creditSales, todaySalesTotal,
                                            creditRecCash, openingCashBalance, otherIncomeItems, collectionTotal,
                                            otherExp, vehicleExp, shopExp, totalExpenses, todayClosingBalance,
                                            opCocoStock, todayCocoPurKgs, totalCocoAvail, todayCocoSalesKgs, clCocoStock,
                                            totalIncomeAll, vertOpOut, vertClosingOut,
                                            leastPurRate, perKgVehicleExp, effectiveCostRate,
                                            soldKgForPl, grossPurchaseAmtPl, roundedKudumiKg, kudumiAmtPl, netPurchaseAmtPl,
                                            avgSalesRate, grossProfitPl, netProfitPl,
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
        rateRows: List<List<String>>,
        purchases: List<PurchaseDetailRow>,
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
        otherExp: Double,
        vehExp: Double,
        shopExp: Double,
        totalExpenses: Double,
        closingCash: Double,
        opStk: Double,
        purStk: Double,
        totStk: Double,
        salStk: Double,
        clStk: Double,
        incTot: Double,
        opOs: Double,
        clOs: Double,
        leastPurRate: Double,
        perKgVehExp: Double,
        effRate: Double,
        soldKg: Double,
        grossPurPl: Double,
        kudumiKg: Double,
        kudumiAmt: Double,
        netPurPl: Double,
        avgSalRate: Double,
        grossProfit: Double,
        netProfit: Double,
        custOsRows: List<List<String>>,
        onionRows: List<List<String>>
    ) {
        val purSb = StringBuilder()
        if (purchases.isEmpty()) {
            purSb.append("<div class='pur-box'>No purchases today</div>")
        } else {
            for (p in purchases) {
                purSb.append(
                    "<div class='pur-box'>" +
                        "<b>${p.supplier}</b><br/>" +
                        "${p.nos} / ${fmt(p.totalKgs)}<br/>" +
                        "${p.nos} × 3% = ${fmt(p.less3Pct)}<br/>" +
                        "${fmt(p.totalKgs)} − ${fmt(p.less3Pct)} = ${fmt(p.netKgs)}<br/>" +
                        "<b>${fmt(p.netKgs)} × ${fmtDec(p.rate)} = Rs. ${fmtDec(p.amount)}</b>" +
                        "</div>"
                )
            }
        }

        val incSb = StringBuilder()
        for (i in otherIncItems) {
            incSb.append("<tr><td>(+) ${i.first}</td><td class='r'>${fmtDec(i.second)}</td></tr>")
        }

        lastA4Html = """
            <html>
            <head>
            <style>
                * { box-sizing: border-box; }
                @page { size: A4 portrait; margin: 3mm; }
                body { font-family: Arial, sans-serif; color: #000; margin: 0; padding: 0; font-size: 8.5px; line-height: 1.2; }
                .hdr { text-align: center; margin-bottom: 4px; }
                .hdr h1 { font-size: 13.5px; margin: 0; }
                .hdr p { font-size: 9px; margin: 1px 0; font-weight: bold; }
                .grid2 { display: flex; justify-content: space-between; gap: 6px; }
                .col { width: 49.5%; }
                table { width: 100%; border-collapse: collapse; margin-bottom: 4px; }
                th, td { border: 0.7px solid #000; padding: 2px 3.5px; }
                th { background: #E2E8F0; text-align: left; font-size: 8.2px; }
                td.r, th.r { text-align: right; }
                tr.hi td { background: #FEF08A; font-weight: bold; }
                .sec-title { background: #1B5E20; color: #fff; font-weight: bold; padding: 2px 4px; font-size: 8.5px; border: 0.7px solid #000; }
                .pur-box { border: 0.7px solid #000; border-top: none; padding: 2.5px 4px; margin-bottom: 2px; font-size: 8.3px; }
            </style>
            </head>
            <body>
                <div class="hdr">
                    <h1>THIRUVENI COCONUTS — DAYBOOK REPORT</h1>
                    <p>SHOP NO B98, PERIYAR VEGETABLE MARKET, KOYAMBEDU  |  DATE: $selectedDateStr</p>
                </div>
                <div class="grid2">
                    <div class="col">
                        <table>
                            <tr><th colspan="4">SALES RATE-WISE SUMMARY</th></tr>
                            <tr><th class="r">KG</th><th class="r">Rate</th><th class="r">KG × Rate</th><th class="r">Noted Amt</th></tr>
                            ${buildTableRowsHtml(rateRows, setOf(0, 1, 2, 3), true)}
                        </table>

                        <div class="sec-title">1. PURCHASE DETAILS</div>
                        $purSb

                        <table style="margin-top:4px;">
                            <tr><th colspan="6">2. PARTY OUTSTANDING (SUPPLIER)</th></tr>
                            <tr><th>Name</th><th class="r">Op.Bal</th><th class="r">Pur</th><th class="r">Pay</th><th class="r">Less</th><th class="r">Cl.Bal</th></tr>
                            ${buildTableRowsHtml(supOsRows, setOf(1, 2, 3, 4, 5), true)}
                        </table>

                        <table>
                            <tr><th colspan="3">3. CREDIT BILL RECEIVED</th></tr>
                            <tr><th>Name</th><th class="r">Cash</th><th class="r">GPay / Bank</th></tr>
                            ${buildTableRowsHtml(recRows, setOf(1, 2), true)}
                        </table>
                    </div>

                    <div class="col">
                        <table>
                            <tr><th colspan="2">4. TOTAL SALES &amp; 5. CASH RECEIVED</th></tr>
                            <tr><td>Cash: ${fmtDec(cashSales)} | GPay: ${fmtDec(gpaySales)} | Credit: ${fmtDec(creditSales)}</td><td class="r">${fmtDec(todaySalesTotal)}</td></tr>
                            <tr class="hi"><td>5. Cash Received (Cash Sales + Credit Cash)</td><td class="r">${fmtDec(cashSales + creditRecCash)}</td></tr>
                        </table>

                        <table>
                            <tr><th colspan="2">6. EXPENSES (SUMMARY)</th></tr>
                            <tr><td>Other Expenses</td><td class="r">${fmtDec(otherExp)}</td></tr>
                            <tr><td>Vehicle Expenses</td><td class="r">${fmtDec(vehExp)}</td></tr>
                            <tr><td>Shop / Cash Expenses</td><td class="r">${fmtDec(shopExp)}</td></tr>
                            <tr class="hi"><td>TOTAL EXPENSES</td><td class="r">${fmtDec(totalExpenses)}</td></tr>
                        </table>

                        <table>
                            <tr><th colspan="2">7. COLLECTION &amp; CLOSING CASH</th></tr>
                            <tr><td>Opening Cash Balance</td><td class="r">${fmtDec(openingCash)}</td></tr>
                            <tr><td>(+) Cash Sales</td><td class="r">${fmtDec(cashSales)}</td></tr>
                            <tr><td>(+) Credit Bill Received (Cash)</td><td class="r">${fmtDec(creditRecCash)}</td></tr>
                            $incSb
                            <tr class="hi"><td>Total Collection</td><td class="r">${fmtDec(collectionTotal)}</td></tr>
                            <tr><td>(−) Total Expenses</td><td class="r">${fmtDec(totalExpenses)}</td></tr>
                            <tr class="hi"><td>CLOSING CASH BALANCE</td><td class="r">${fmtDec(closingCash)}</td></tr>
                        </table>

                        <table>
                            <tr><th colspan="2">8. STOCK | 9. INCOME | 10. OUTSTANDING</th></tr>
                            <tr><td>Stock: Op ${fmt(opStk)} + Pur ${fmt(purStk)} = ${fmt(totStk)} − Sal ${fmt(salStk)}</td><td class="r">${fmt(clStk)}</td></tr>
                            <tr><td>9. Total Income (Cash+GPay+Credit Rec)</td><td class="r">${fmtDec(incTot)}</td></tr>
                            <tr class="hi"><td>10. O/S: Op ${fmtDec(opOs)} + Sal ${fmtDec(todaySalesTotal)} − Inc ${fmtDec(incTot)}</td><td class="r">${fmtDec(clOs)}</td></tr>
                        </table>

                        <table>
                            <tr><th colspan="2">11. PROFIT &amp; LOSS</th></tr>
                            <tr><td>Least Pur: ${fmtDec(leastPurRate)} + Veh/KG: ${fmtDec(perKgVehExp)} = Eff.</td><td class="r">${fmtDec(effRate)}</td></tr>
                            <tr><td>Purchase: ${fmt(soldKg)} × ${fmtDec(effRate)}</td><td class="r">${fmtDec(grossPurPl)}</td></tr>
                            <tr><td>Less 3%: ${fmt(kudumiKg)} × ${fmtDec(effRate)}</td><td class="r">-${fmtDec(kudumiAmt)}</td></tr>
                            <tr><td>Net Purchase</td><td class="r">${fmtDec(netPurPl)}</td></tr>
                            <tr><td>Sales: ${fmt(soldKg)} × Avg ${fmtDec(avgSalRate)}</td><td class="r">${fmtDec(todaySalesTotal)}</td></tr>
                            <tr><td>Gross Profit</td><td class="r">${fmtDec(grossProfit)}</td></tr>
                            <tr><td>Less: Shop Expenses</td><td class="r">-${fmtDec(shopExp)}</td></tr>
                            <tr class="hi"><td>NET PROFIT / LOSS</td><td class="r">${fmtDec(netProfit)}</td></tr>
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
