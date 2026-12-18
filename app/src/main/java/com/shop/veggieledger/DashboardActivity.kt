package com.shop.veggieledger

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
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
import kotlin.math.abs

class DashboardActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var etDashDate: EditText
    private lateinit var tvSalesVal: TextView
    private lateinit var tvPurchaseVal: TextView
    private lateinit var tvReceiptVal: TextView
    private lateinit var tvPaymentVal: TextView
    private lateinit var tvExpenseVal: TextView
    private lateinit var tvNetFlowVal: TextView

    private var selectedDateStr = ""

    private val bgSlate = Color.parseColor("#F1F5F9")
    private val cardWhite = Color.parseColor("#FFFFFF")
    private val borderLight = Color.parseColor("#E2E8F0")
    private val inkDark = Color.parseColor("#0F172A")
    private val inkMuted = Color.parseColor("#475569")

    private val emerald = Color.parseColor("#047857")
    private val emeraldSoft = Color.parseColor("#ECFDF5")

    private val ocean = Color.parseColor("#1D4ED8")
    private val oceanSoft = Color.parseColor("#EFF6FF")

    private val teal = Color.parseColor("#0F766E")
    private val tealSoft = Color.parseColor("#F0FDFA")

    private val amber = Color.parseColor("#B45309")
    private val amberSoft = Color.parseColor("#FFFBEB")

    private val crimson = Color.parseColor("#B91C1C")
    private val crimsonSoft = Color.parseColor("#FEF2F2")

    private val violet = Color.parseColor("#6D28D9")
    private val violetSoft = Color.parseColor("#F5F3FF")

    data class MenuItem(
        val title: String,
        val icon: String,
        val target: Class<*>,
        val reportType: String? = null
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            supportActionBar?.hide()
            buildNewUi()

            val cal = Calendar.getInstance()
            val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())

            selectedDateStr = sdf.format(cal.time)
            etDashDate.setText(selectedDateStr)

            etDashDate.setOnClickListener {
                DatePickerDialog(
                    this,
                    { _, year, month, day ->
                        cal.set(year, month, day)
                        selectedDateStr = sdf.format(cal.time)
                        etDashDate.setText(selectedDateStr)
                        loadDashboardSummary()
                    },
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH),
                    cal.get(Calendar.DAY_OF_MONTH)
                ).show()
            }

            loadDashboardSummary()
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Dashboard Error: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun boxBg(
        fillColor: Int,
        radiusDp: Int = 14,
        strokeColor: Int = borderLight,
        strokeWidthDp: Int = 1
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeWidthDp > 0) {
                setStroke(dp(strokeWidthDp), strokeColor)
            }
        }
    }

    private fun buildNewUi() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(bgSlate)
            isFillViewport = true
            clipToPadding = false
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(28))
        }
        scroll.addView(root)

        // 1. TOP SHOP CARD
        val topCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = boxBg(cardWhite, 18, borderLight, 1)
            setPadding(dp(16), dp(16), dp(16), dp(16))
            elevation = dp(2).toFloat()
        }

        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val badge = TextView(this).apply {
            text = "🥥"
            textSize = 26f
            gravity = Gravity.CENTER
            background = boxBg(emeraldSoft, 12, Color.parseColor("#A7F3D0"), 1)
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
        }
        brandRow.addView(badge)

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(12)
            }
        }
        titleCol.addView(TextView(this).apply {
            text = "THIRUVENI COCONUTS"
            textSize = 18f
            setTextColor(inkDark)
            setTypeface(null, Typeface.BOLD)
        })
        titleCol.addView(TextView(this).apply {
            text = "Wholesale Ledger & Accounts"
            textSize = 12f
            setTextColor(inkMuted)
        })
        brandRow.addView(titleCol)

        val btnRefresh = TextView(this).apply {
            text = "⟳ Refresh"
            textSize = 12f
            setTextColor(emerald)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = boxBg(emeraldSoft, 10, Color.parseColor("#6EE7B7"), 1)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnClickListener { loadDashboardSummary() }
        }
        brandRow.addView(btnRefresh)

        topCard.addView(brandRow)

        // Date Picker Strip inside Top Card
        val dateStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = boxBg(bgSlate, 12, borderLight, 1)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
            }
        }
        dateStrip.addView(TextView(this).apply {
            text = "📅  Date:"
            textSize = 13f
            setTextColor(inkMuted)
            setTypeface(null, Typeface.BOLD)
        })

        etDashDate = EditText(this).apply {
            isFocusable = false
            isClickable = true
            isCursorVisible = false
            background = null
            textSize = 15f
            setTextColor(inkDark)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(10), dp(6), dp(6), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        dateStrip.addView(etDashDate)

        dateStrip.addView(TextView(this).apply {
            text = "Change ▾"
            textSize = 12f
            setTextColor(ocean)
            setTypeface(null, Typeface.BOLD)
        })

        topCard.addView(dateStrip)
        root.addView(topCard)

        // 2. DAILY KPI STATS GRID
        val kpiCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = boxBg(cardWhite, 18, borderLight, 1)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            elevation = dp(2).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
            }
        }

        kpiCard.addView(TextView(this).apply {
            text = "TODAY'S OVERVIEW"
            textSize = 12f
            setTextColor(inkMuted)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(2), 0, 0, dp(10))
        })

        val kpi1 = createKpiCard("📈 SALES", "Rs. 0.00", emerald, emeraldSoft)
        val kpi2 = createKpiCard("🛒 PURCHASE", "Rs. 0.00", ocean, oceanSoft)
        tvSalesVal = kpi1.second
        tvPurchaseVal = kpi2.second
        kpiCard.addView(twoColRow(kpi1.first, kpi2.first))

        val kpi3 = createKpiCard("🧾 RECEIPT", "Rs. 0.00", teal, tealSoft)
        val kpi4 = createKpiCard("💳 PAYMENT", "Rs. 0.00", amber, amberSoft)
        tvReceiptVal = kpi3.second
        tvPaymentVal = kpi4.second
        val row2 = twoColRow(kpi3.first, kpi4.first)
        (row2.layoutParams as LinearLayout.LayoutParams).topMargin = dp(8)
        kpiCard.addView(row2)

        val kpi5 = createKpiCard("📊 EXPENSES", "Rs. 0.00", crimson, crimsonSoft)
        val kpi6 = createKpiCard("⚖️ NET FLOW (R - P)", "Rs. 0.00", violet, violetSoft)
        tvExpenseVal = kpi5.second
        tvNetFlowVal = kpi6.second
        val row3 = twoColRow(kpi5.first, kpi6.first)
        (row3.layoutParams as LinearLayout.LayoutParams).topMargin = dp(8)
        kpiCard.addView(row3)

        root.addView(kpiCard)

        // 3. ONION SECTION (TOP — Collapsible)
        val onionItems = listOf(
            MenuItem("ONION STOCK INWARD", "🧅", OnionStockInwardActivity::class.java),
            MenuItem("ONION PURCHASE", "🧾", OnionPurchaseActivity::class.java)
        )
        addSectionBlock(root, "ONION", "🧅", amber, amberSoft, onionItems)

        // 4. COCONUT SECTION (Collapsible wrapper containing Masters, Entries & Reports)
        val coconutBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(6))
        }
        val coconutHeader = makeCollapsibleBar(
            title = "COCONUT",
            icon = "🥥",
            accentColor = emerald,
            softBg = emeraldSoft,
            targetBody = coconutBody,
            isSub = false
        )
        root.addView(coconutHeader)
        root.addView(coconutBody)

        // 4A. MASTERS inside Coconut
        val masters = listOf(
            MenuItem("SUPPLIER", "🏭", SupplierMasterActivity::class.java),
            MenuItem("CUSTOMER", "👥", CustomerMasterActivity::class.java),
            MenuItem("ITEMS", "📦", ItemMasterActivity::class.java)
        )
        addSubReportGroup(coconutBody, "MASTERS", "👤", emerald, emeraldSoft, masters)

        // 4B. ENTRIES inside Coconut
        val entries = listOf(
            MenuItem("PURCHASE", "🛒", PurchaseActivity::class.java),
            MenuItem("SALES", "💰", SalesActivity::class.java),
            MenuItem("PAYMENT", "💳", PurchasePaymentActivity::class.java),
            MenuItem("RECEIPT", "🧾", SalesReceiptActivity::class.java),
            MenuItem("INCOME AND EXPENSES", "📊", ExpenseIncomeActivity::class.java)
        )
        addSubReportGroup(coconutBody, "ENTRIES", "✏️", ocean, oceanSoft, entries)

        // 4C. REPORTS inside Coconut
        val reportSectionBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = boxBg(cardWhite, 16, borderLight, 1)
            setPadding(dp(10), dp(10), dp(10), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
            }
        }
        val reportHeader = makeCollapsibleBar(
            title = "REPORTS",
            icon = "📈",
            accentColor = crimson,
            softBg = crimsonSoft,
            targetBody = reportSectionBody,
            isSub = true
        )
        coconutBody.addView(reportHeader)
        coconutBody.addView(reportSectionBody)

        val purchaseReports = listOf(
            MenuItem("DATEWISE REPORT", "📅", ReportsHubActivity::class.java, "PURCHASE_DATEWISE"),
            MenuItem("SUPPLIERWISE REPORT", "👥", ReportsHubActivity::class.java, "PURCHASE_SUPPLIERWISE"),
            MenuItem("SUPPLIER STATEMENT", "📄", SupplierStatementActivity::class.java),
            MenuItem("SUPPLIER OUTSTANDING", "🏆", SupplierOutstandingActivity::class.java)
        )
        addSubReportGroup(reportSectionBody, "PURCHASE REPORT", "🛒", ocean, oceanSoft, purchaseReports)

        val salesReports = listOf(
            MenuItem("DAYSALES REPORT", "📅", DailySalesEditActivity::class.java),
            MenuItem("SUPPLIER WISE SALES REPORT", "📑", ReportsHubActivity::class.java, "SUPPLIER_WISE_SALES"),
            MenuItem("CUSTOMER STATEMENT", "👤", CustomerLedgerStatementActivity::class.java),
            MenuItem("CUSTOMER OUTSTANDING", "👥", CustomerOutstandingActivity::class.java),
            MenuItem("WHATSAPP BILL", "📲", CustomerBillShareActivity::class.java)
        )
        addSubReportGroup(reportSectionBody, "SALES REPORT", "💰", teal, tealSoft, salesReports)

        val otherReports = listOf(
            MenuItem("COCONUT DAY BOOK", "🥥", CoconutDayBookActivity::class.java),
            MenuItem("PROFIT AND LOSS", "📈", ProfitLossActivity::class.java),
            MenuItem("DAYBOOK REPORTS", "📋", DailyClosingActivity::class.java),
            MenuItem("MONTHLY REPORT", "🗓️", ReportsHubActivity::class.java, "MONTHLY_REPORT")
        )
        addSubReportGroup(reportSectionBody, "OTHER REPORT", "📊", violet, violetSoft, otherReports)

        // FOOTER
        root.addView(TextView(this).apply {
            text = "🥥  THIRUVENI COCONUTS  🥥"
            textSize = 12f
            setTextColor(inkMuted)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(18), dp(10), dp(8))
        })

        setContentView(scroll)
    }

    private fun twoColRow(leftView: View, rightView: View): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            (leftView.layoutParams as? LinearLayout.LayoutParams)?.let {
                it.width = 0
                it.weight = 1f
                it.marginEnd = dp(4)
            }
            (rightView.layoutParams as? LinearLayout.LayoutParams)?.let {
                it.width = 0
                it.weight = 1f
                it.marginStart = dp(4)
            }
            addView(leftView)
            addView(rightView)
        }
    }

    private fun createKpiCard(
        label: String,
        initialValue: String,
        accent: Int,
        softFill: Int
    ): Pair<LinearLayout, TextView> {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = boxBg(softFill, 12, accent, 1)
            setPadding(dp(11), dp(10), dp(11), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        card.addView(TextView(this).apply {
            text = label
            textSize = 11f
            setTextColor(accent)
            setTypeface(null, Typeface.BOLD)
        })
        val valueTv = TextView(this).apply {
            text = initialValue
            textSize = 15f
            setTextColor(inkDark)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(4), 0, 0)
        }
        card.addView(valueTv)
        return Pair(card, valueTv)
    }

    private fun addSectionBlock(
        root: LinearLayout,
        title: String,
        icon: String,
        accentColor: Int,
        softBg: Int,
        items: List<MenuItem>
    ) {
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = boxBg(cardWhite, 16, borderLight, 1)
            setPadding(dp(10), dp(10), dp(10), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
            }
        }

        val header = makeCollapsibleBar(
            title = title,
            icon = icon,
            accentColor = accentColor,
            softBg = softBg,
            targetBody = body,
            isSub = false
        )

        root.addView(header)
        root.addView(body)
        addMenuGrid(body, items)
    }

    private fun addSubReportGroup(
        parent: LinearLayout,
        title: String,
        icon: String,
        accentColor: Int,
        softBg: Int,
        items: List<MenuItem>
    ) {
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(6), dp(2), dp(6))
        }

        val header = makeCollapsibleBar(
            title = title,
            icon = icon,
            accentColor = accentColor,
            softBg = softBg,
            targetBody = body,
            isSub = true
        )

        parent.addView(header)
        parent.addView(body)
        addMenuGrid(body, items)
    }

    private fun makeCollapsibleBar(
        title: String,
        icon: String,
        accentColor: Int,
        softBg: Int,
        targetBody: LinearLayout,
        isSub: Boolean
    ): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = boxBg(if (isSub) softBg else cardWhite, if (isSub) 11 else 14, accentColor, 1)
            setPadding(dp(14), dp(if (isSub) 11 else 13), dp(14), dp(if (isSub) 11 else 13))
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(if (isSub) 8 else 12)
                bottomMargin = dp(4)
            }
        }

        bar.addView(TextView(this).apply {
            text = icon
            textSize = if (isSub) 16f else 18f
        })

        val titleTv = TextView(this).apply {
            text = title
            textSize = if (isSub) 13f else 15f
            setTextColor(if (isSub) inkDark else accentColor)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(10)
            }
        }
        bar.addView(titleTv)

        val chevron = TextView(this).apply {
            text = "⌃"
            textSize = 16f
            setTextColor(accentColor)
            setTypeface(null, Typeface.BOLD)
        }
        bar.addView(chevron)

        bar.setOnClickListener {
            if (targetBody.visibility == View.VISIBLE) {
                targetBody.visibility = View.GONE
                chevron.text = "⌄"
            } else {
                targetBody.visibility = View.VISIBLE
                chevron.text = "⌃"
            }
        }

        return bar
    }

    private fun addMenuGrid(parent: LinearLayout, items: List<MenuItem>) {
        val rows = items.chunked(2)
        for (rowItems in rows) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(4)
                    bottomMargin = dp(4)
                }
            }

            for ((idx, item) in rowItems.withIndex()) {
                val card = createMenuTile(item)
                val lp = LinearLayout.LayoutParams(0, dp(68), 1f).apply {
                    if (idx == 0) marginEnd = dp(4) else marginStart = dp(4)
                }
                row.addView(card, lp)
            }

            if (rowItems.size == 1) {
                row.addView(View(this), LinearLayout.LayoutParams(0, dp(68), 1f).apply {
                    marginStart = dp(4)
                })
            }

            parent.addView(row)
        }
    }

    private fun createMenuTile(item: MenuItem): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = boxBg(Color.parseColor("#F8FAFC"), 12, borderLight, 1)
            setPadding(dp(10), dp(8), dp(8), dp(8))
            isClickable = true
            isFocusable = true
            setOnClickListener { openMenu(item) }

            addView(TextView(this@DashboardActivity).apply {
                text = item.icon
                textSize = 20f
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(32), LinearLayout.LayoutParams.MATCH_PARENT)
            })

            addView(TextView(this@DashboardActivity).apply {
                text = item.title
                textSize = 11f
                setTextColor(inkDark)
                setTypeface(null, Typeface.BOLD)
                maxLines = 2
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(6)
                }
            })

            addView(TextView(this@DashboardActivity).apply {
                text = "›"
                textSize = 20f
                setTextColor(ocean)
                setTypeface(null, Typeface.BOLD)
            })
        }
    }

    private fun openMenu(item: MenuItem) {
        try {
            val intent = Intent(this, item.target)
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (item.reportType != null) {
                intent.putExtra("REPORT_TYPE", item.reportType)
                intent.putExtra("REPORT_TITLE", item.title)
                intent.putExtra("SELECTED_DATE", selectedDateStr)
            }
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Error (${item.title}): ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun fmt(v: Double): String {
        return if (abs(v) < 0.005) {
            "0.00"
        } else {
            String.format(Locale.getDefault(), "%.2f", v)
        }
    }

    private fun safeDouble(doc: DocumentSnapshot, field: String): Double {
        val raw = doc.get(field) ?: return 0.0
        return when (raw) {
            is Number -> raw.toDouble()
            is String -> raw.trim().replace(",", "").toDoubleOrNull() ?: 0.0
            else -> 0.0
        }
    }

    private fun safeString(doc: DocumentSnapshot, field: String): String {
        return doc.get(field)?.toString()?.trim() ?: ""
    }

    private fun dateToYmd(dateStr: String): Int {
        val clean = dateStr.trim().substringBefore(" ")
        val parts = clean.split("-", "/", ".")
        if (parts.size != 3) return -1

        val p0 = parts[0].trim().toIntOrNull() ?: return -1
        val p1 = parts[1].trim().toIntOrNull() ?: return -1
        val p2 = parts[2].trim().toIntOrNull() ?: return -1

        return if (p0 > 1000) {
            (p0 * 10000) + (p1 * 100) + p2
        } else {
            ((if (p2 < 100) 2000 + p2 else p2) * 10000) + (p1 * 100) + p0
        }
    }

    private fun loadDashboardSummary() {
        val targetYmd = dateToYmd(selectedDateStr)

        tvSalesVal.text = "Loading..."
        tvPurchaseVal.text = "Loading..."
        tvReceiptVal.text = "Loading..."
        tvPaymentVal.text = "Loading..."
        tvExpenseVal.text = "Loading..."
        tvNetFlowVal.text = "Loading..."

        var daySales = 0.0
        var dayPurchases = 0.0
        var dayReceipts = 0.0
        var dayPayments = 0.0
        var dayExpenses = 0.0

        db.collection("sales").get()
            .addOnSuccessListener { salSnap ->
                for (d in salSnap.documents) {
                    if (dateToYmd(safeString(d, "date")) == targetYmd) {
                        daySales += safeDouble(d, "grandTotal").let {
                            if (it > 0.0) it else safeDouble(d, "amount")
                        }
                    }
                }

                db.collection("purchases").get()
                    .addOnSuccessListener { purSnap ->
                        for (d in purSnap.documents) {
                            if (dateToYmd(safeString(d, "date")) == targetYmd) {
                                dayPurchases += safeDouble(d, "grandTotal").let {
                                    if (it > 0.0) it else safeDouble(d, "amount")
                                }
                            }
                        }

                        db.collection("receipts").get()
                            .addOnSuccessListener { recSnap ->
                                for (d in recSnap.documents) {
                                    if (dateToYmd(safeString(d, "date")) == targetYmd) {
                                        dayReceipts += safeDouble(d, "amount")
                                    }
                                }

                                db.collection("payments").get()
                                    .addOnSuccessListener { paySnap ->
                                        for (d in paySnap.documents) {
                                            if (dateToYmd(safeString(d, "date")) == targetYmd) {
                                                dayPayments += safeDouble(d, "amount")
                                            }
                                        }

                                        db.collection("expenses").get()
                                            .addOnSuccessListener { expSnap ->
                                                for (d in expSnap.documents) {
                                                    if (dateToYmd(safeString(d, "date")) == targetYmd) {
                                                        val t = safeString(d, "type")
                                                        if (!t.equals("Income", ignoreCase = true)) {
                                                            dayExpenses += safeDouble(d, "amount").let {
                                                                if (it > 0.0) it else safeDouble(d, "expenseAmount")
                                                            }
                                                        }
                                                    }
                                                }

                                                val netFlow = dayReceipts - dayPayments - dayExpenses

                                                tvSalesVal.text = "Rs. ${fmt(daySales)}"
                                                tvPurchaseVal.text = "Rs. ${fmt(dayPurchases)}"
                                                tvReceiptVal.text = "Rs. ${fmt(dayReceipts)}"
                                                tvPaymentVal.text = "Rs. ${fmt(dayPayments)}"
                                                tvExpenseVal.text = "Rs. ${fmt(dayExpenses)}"
                                                tvNetFlowVal.text = "Rs. ${fmt(netFlow)}"
                                            }
                                    }
                            }
                    }
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Summary error: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }
}
