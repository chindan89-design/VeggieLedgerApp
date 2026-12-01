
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
    private lateinit var tvStatsSummary: TextView

    private var selectedDateStr = ""

    private val darkGreen = Color.rgb(0, 83, 47)
    private val green = Color.rgb(0, 145, 70)
    private val blue = Color.rgb(0, 91, 190)
    private val red = Color.rgb(190, 25, 40)
    private val purple = Color.rgb(112, 45, 170)
    private val textDark = Color.rgb(25, 35, 65)
    private val pageBg = Color.rgb(244, 247, 250)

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
            buildUi()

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

    private fun roundedBg(
        color: Int,
        radius: Int = 14,
        strokeColor: Int = Color.TRANSPARENT
    ): GradientDrawable {

        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()

            if (strokeColor != Color.TRANSPARENT) {
                setStroke(dp(1), strokeColor)
            }
        }
    }

    private fun gradientBg(
        color1: Int,
        color2: Int
    ): GradientDrawable {

        return GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(color1, color2)
        ).apply {
            cornerRadius = dp(18).toFloat()
        }
    }

    private fun makeText(
        value: String,
        size: Float,
        color: Int,
        bold: Boolean = false
    ): TextView {

        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)

            if (bold) {
                setTypeface(null, Typeface.BOLD)
            }

            gravity = Gravity.CENTER_VERTICAL
        }
    }

    private fun addSpace(
        parent: LinearLayout,
        height: Int
    ) {
        parent.addView(
            View(this),
            LinearLayout.LayoutParams(
                1,
                dp(height)
            )
        )
    }

    private fun buildUi() {

        val scroll = ScrollView(this).apply {
            setBackgroundColor(pageBg)
            isFillViewport = true
            clipToPadding = false
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(25))
        }

        scroll.addView(root)

        // SHOP HEADER

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = gradientBg(darkGreen, green)
            setPadding(dp(16), dp(20), dp(16), dp(20))
        }

        val shopIcon = makeText(
            "🥥",
            38f,
            Color.WHITE,
            true
        )

        shopIcon.gravity = Gravity.CENTER

        header.addView(shopIcon)

        val shopName = makeText(
            "THIRUVENI COCONUTS",
            21f,
            Color.WHITE,
            true
        )

        shopName.gravity = Gravity.CENTER
        header.addView(shopName)

        val subTitle = makeText(
            "WHOLESALE MERCHANT",
            11f,
            Color.rgb(220, 255, 225),
            true
        )

        subTitle.gravity = Gravity.CENTER
        header.addView(subTitle)

        root.addView(
            header,
            LinearLayout.LayoutParams(
                -1,
                dp(115)
            )
        )

        addSpace(root, 12)

        // DATE AND REFRESH

        val dateCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(Color.WHITE, 15)
            setPadding(dp(12), dp(10), dp(10), dp(10))
            elevation = dp(3).toFloat()
        }

        val dateIcon = makeText(
            "📅",
            23f,
            textDark
        )

        dateCard.addView(
            dateIcon,
            LinearLayout.LayoutParams(
                dp(38),
                dp(48)
            )
        )

        etDashDate = EditText(this).apply {
            isFocusable = false
            isClickable = true
            isCursorVisible = false
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textDark)
            setPadding(dp(5), 0, dp(5), 0)
            background = null
            hint = "Select Date"
            layoutParams = LinearLayout.LayoutParams(
                0,
                dp(48),
                1f
            )
        }

        dateCard.addView(etDashDate)

        val refresh = TextView(this).apply {
            text = "⟳  Refresh"
            textSize = 13f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = roundedBg(green, 12)
            setPadding(dp(12), dp(14), dp(12), dp(14))
            setOnClickListener {
                loadDashboardSummary()
            }
        }

        dateCard.addView(
            refresh,
            LinearLayout.LayoutParams(
                dp(112),
                dp(48)
            )
        )

        root.addView(dateCard)

        addSpace(root, 10)

        // DAILY SUMMARY

        tvStatsSummary = TextView(this).apply {
            text = "Loading summary..."
            textSize = 13f
            setTextColor(Color.rgb(0, 65, 130))
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(15), dp(16), dp(15), dp(16))
            background = roundedBg(
                Color.rgb(225, 242, 252),
                15
            )
            elevation = dp(2).toFloat()
        }

        root.addView(
            tvStatsSummary,
            LinearLayout.LayoutParams(-1, -2)
        )

        addSpace(root, 12)

        // MASTERS

        val masters = listOf(
            MenuItem(
                "SUPPLIER",
                "🏭",
                SupplierMasterActivity::class.java
            ),
            MenuItem(
                "CUSTOMER",
                "👥",
                CustomerMasterActivity::class.java
            ),
            MenuItem(
                "ITEMS",
                "📦",
                ItemMasterActivity::class.java
            )
        )

        addMainSection(
            root,
            "MASTERS",
            "👤",
            darkGreen,
            masters
        )

        // ENTRIES

        val entries = listOf(
            MenuItem(
                "PURCHASE",
                "🛒",
                PurchaseActivity::class.java
            ),
            MenuItem(
                "SALES",
                "💰",
                SalesActivity::class.java
            ),
            MenuItem(
                "PAYMENT",
                "💳",
                PurchasePaymentActivity::class.java
            ),
            MenuItem(
                "RECEIPT",
                "🧾",
                SalesReceiptActivity::class.java
            ),
            MenuItem(
                "INCOME AND EXPENSES",
                "📊",
                ExpenseIncomeActivity::class.java
            )
        )

        addMainSection(
            root,
            "ENTRIES",
            "✏️",
            blue,
            entries
        )

        // REPORT MAIN SECTION

        val reportBody = createBody()

        val reportHeader = makeSectionHeader(
            "REPORT",
            "📈",
            red,
            reportBody
        )

        root.addView(reportHeader)
        root.addView(reportBody)

        // PURCHASE REPORT

        val purchaseReports = listOf(
            MenuItem(
                "DATEWISE REPORT",
                "📅",
                ReportsHubActivity::class.java,
                "PURCHASE_DATEWISE"
            ),
            MenuItem(
                "SUPPLIERWISE REPORT",
                "👥",
                ReportsHubActivity::class.java,
                "PURCHASE_SUPPLIERWISE"
            ),
            MenuItem(
                "SUPPLIER STATEMENT",
                "📄",
                ReportsHubActivity::class.java,
                "SUPPLIER_STATEMENT"
            ),
            MenuItem(
                "SUPPLIER OUTSTANDING",
                "🏆",
                SupplierOutstandingActivity::class.java
            )
        )

        addSubSection(
            reportBody,
            "PURCHASE REPORT",
            "🛒",
            blue,
            purchaseReports
        )

        // SALES REPORT

        val salesReports = listOf(
            MenuItem(
                "DAYSALES REPORT",
                "📅",
                ReportsHubActivity::class.java,
                "DAY_SALES"
            ),
            MenuItem(
                "SUPPLIER WISE SALES REPORT",
                "📑",
                ReportsHubActivity::class.java,
                "SUPPLIER_WISE_SALES"
            ),
            MenuItem(
                "CUSTOMER STATEMENT",
                "👤",
                ReportsHubActivity::class.java,
                "CUSTOMER_STATEMENT"
            ),
            MenuItem(
                "CUSTOMER OUTSTANDING",
                "👥",
                CustomerOutstandingActivity::class.java
            )
        )

        addSubSection(
            reportBody,
            "SALES REPORT",
            blue,
            Color.rgb(225, 240, 255),
            salesReports
        )

        // OTHER REPORT

        val otherReports = listOf(
            MenuItem(
                "COCONUT DAY BOOK",
                "🥥",
                CoconutDayBookActivity::class.java
            ),
            MenuItem(
                "PROFIT AND LOSS",
                "📈",
                ProfitLossActivity::class.java
            ),
            MenuItem(
                "DAYBOOK REPORTS",
                "📋",
                DailyClosingActivity::class.java
            )
        )

        addSubSection(
            reportBody,
            "OTHER REPORT",
            purple,
            Color.rgb(242, 230, 255),
            otherReports
        )

        // FOOTER

        addSpace(root, 20)

        val footer = TextView(this).apply {
            text = "🥥  THIRUVENI COCONUTS  🥥\nGrow Together • Prosper Together"
            textSize = 13f
            setTextColor(darkGreen)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(18), dp(10), dp(18))
            background = roundedBg(Color.WHITE, 15)
        }

        root.addView(footer)

        setContentView(scroll)
    }

    // MAIN SECTION

    private fun createBody(): LinearLayout {

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(Color.WHITE, 15)
            setPadding(dp(8), dp(8), dp(8), dp(10))
        }
    }

    private fun addMainSection(
        root: LinearLayout,
        title: String,
        icon: String,
        color: Int,
        items: List<MenuItem>
    ) {

        val body = createBody()

        root.addView(
            makeSectionHeader(
                title,
                icon,
                color,
                body
            )
        )

        root.addView(body)

        addGridItems(body, items)

    }

    // SECTION HEADER

    private fun makeSectionHeader(
        title: String,
        icon: String,
        color: Int,
        body: LinearLayout
    ): TextView {

        return TextView(this).apply {

            text = "$icon    $title                         ⌃"
            textSize = 16f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(17), dp(17), dp(12), dp(17))
            background = roundedBg(color, 13)

            val lp = LinearLayout.LayoutParams(
                -1,
                dp(54)
            )

            lp.setMargins(0, dp(13), 0, dp(5))
            layoutParams = lp

            setOnClickListener {

                if (body.visibility == View.VISIBLE) {

                    body.visibility = View.GONE
                    text = "$icon    $title                         ⌄"

                } else {

                    body.visibility = View.VISIBLE
                    text = "$icon    $title                         ⌃"

                }
            }
        }
    }

    // SUB REPORT SECTION

    private fun addSubSection(
        parent: LinearLayout,
        title: String,
        icon: String,
        color: Int,
        lightColor: Int,
        items: List<MenuItem>
    ) {

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(Color.WHITE, 12)
            setPadding(dp(3), dp(5), dp(3), dp(8))
        }

        val header = TextView(this).apply {

            text = "$icon    $title                         ⌃"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textDark)
            setPadding(dp(13), dp(13), dp(10), dp(13))
            background = roundedBg(lightColor, 10)

            val lp = LinearLayout.LayoutParams(-1, -2)
            lp.setMargins(0, dp(9), 0, dp(4))
            layoutParams = lp

            setOnClickListener {

                if (body.visibility == View.VISIBLE) {
                    body.visibility = View.GONE
                    text = "$icon    $title                         ⌄"
                } else {
                    body.visibility = View.VISIBLE
                    text = "$icon    $title                         ⌃"
                }
            }
        }

        parent.addView(header)
        parent.addView(body)

        addGridItems(body, items)
    }

    private fun addSubSection(
        parent: LinearLayout,
        title: String,
        color: Int,
        lightColor: Int,
        items: List<MenuItem>
    ) {
        addSubSection(
            parent,
            title,
            "📊",
            color,
            lightColor,
            items
        )
    }

    // TWO COLUMN MENU GRID

    private fun addGridItems(
        parent: LinearLayout,
        items: List<MenuItem>
    ) {

        val rows = items.chunked(2)

        for (rowItems in rows) {

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            for (item in rowItems) {

                val card = createMenuCard(item)

                val lp = LinearLayout.LayoutParams(
                    0,
                    dp(76),
                    1f
                )

                lp.setMargins(
                    dp(4),
                    dp(4),
                    dp(4),
                    dp(4)
                )

                row.addView(card, lp)
            }

            if (rowItems.size == 1) {

                row.addView(
                    View(this),
                    LinearLayout.LayoutParams(
                        0,
                        dp(76),
                        1f
                    )
                )
            }

            parent.addView(
                row,
                LinearLayout.LayoutParams(
                    -1,
                    -2
                )
            )
        }
    }

    // INDIVIDUAL MENU CARD

    private fun createMenuCard(
        item: MenuItem
    ): LinearLayout {

        val card = LinearLayout(this).apply {

            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(
                Color.rgb(250, 251, 253),
                14,
                Color.rgb(225, 230, 235)
            )

            setPadding(
                dp(10),
                dp(8),
                dp(7),
                dp(8)
            )

            elevation = dp(2).toFloat()

            isClickable = true
            isFocusable = true

            setOnClickListener {
                openMenu(item)
            }
        }

        val icon = TextView(this).apply {
            text = item.icon
            textSize = 25f
            gravity = Gravity.CENTER
        }

        card.addView(
            icon,
            LinearLayout.LayoutParams(
                dp(40),
                -1
            )
        )

        val title = TextView(this).apply {
            text = item.title
            textSize = 11.5f
            setTextColor(textDark)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 2
        }

        card.addView(
            title,
            LinearLayout.LayoutParams(
                0,
                -1,
                1f
            )
        )

        val arrow = TextView(this).apply {
            text = "›"
            textSize = 26f
            setTextColor(blue)
            gravity = Gravity.CENTER
        }

        card.addView(
            arrow,
            LinearLayout.LayoutParams(
                dp(20),
                -1
            )
        )

        return card
    }

    // NAVIGATION

    private fun openMenu(item: MenuItem) {

        try {

            val intent = Intent(
                this,
                item.target
            )

            if (item.reportType != null) {

                intent.putExtra(
                    "REPORT_TYPE",
                    item.reportType
                )

                intent.putExtra(
                    "REPORT_TITLE",
                    item.title
                )

                intent.putExtra(
                    "SELECTED_DATE",
                    selectedDateStr
                )
            }

            startActivity(intent)

        } catch (e: Exception) {

            Toast.makeText(
                this,
                "Unable to open: ${item.title}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // NUMBER FORMAT

    private fun fmt(v: Double): String {

        return if (abs(v) < 0.005) {
            "0.00"
        } else {
            String.format(
                Locale.getDefault(),
                "%.2f",
                v
            )
        }
    }

    private fun safeDouble(
        doc: DocumentSnapshot,
        field: String
    ): Double {

        val raw = doc.get(field) ?: return 0.0

        return when (raw) {

            is Number -> raw.toDouble()

            is String -> raw.trim()
                .replace(",", "")
                .toDoubleOrNull() ?: 0.0

            else -> 0.0
        }
    }

    private fun safeString(
        doc: DocumentSnapshot,
        field: String
    ): String {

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

            ((if (p2 < 100) 2000 + p2 else p2) * 10000) +
                    (p1 * 100) + p0
        }
    }

    // FIREBASE DASHBOARD SUMMARY
    // Existing collection and field logic retained.

    private fun loadDashboardSummary() {

        val targetYmd = dateToYmd(selectedDateStr)

        tvStatsSummary.text =
            "Loading summary for $selectedDateStr..."

        var daySales = 0.0
        var dayPurchases = 0.0
        var dayReceipts = 0.0
        var dayPayments = 0.0
        var dayExpenses = 0.0

        db.collection("sales").get()
            .addOnSuccessListener { salSnap ->

                for (d in salSnap.documents) {

                    if (dateToYmd(safeString(d, "date")) == targetYmd) {

                        daySales += safeDouble(d, "grandTotal")
                            .let {
                                if (it > 0.0) it
                                else safeDouble(d, "amount")
                            }
                    }
                }

                db.collection("purchases").get()
                    .addOnSuccessListener { purSnap ->

                        for (d in purSnap.documents) {

                            if (dateToYmd(safeString(d, "date")) == targetYmd) {

                                dayPurchases += safeDouble(d, "grandTotal")
                                    .let {
                                        if (it > 0.0) it
                                        else safeDouble(d, "amount")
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

                                                            dayExpenses += safeDouble(d, "amount")
                                                                .let {
                                                                    if (it > 0.0) it
                                                                    else safeDouble(d, "expenseAmount")
                                                                }
                                                        }
                                                    }
                                                }

                                                tvStatsSummary.text =
                                                    "📈  Sales: Rs. ${fmt(daySales)}\n" +
                                                    "🛒  Purchase: Rs. ${fmt(dayPurchases)}\n" +
                                                    "🧾  Receipt: Rs. ${fmt(dayReceipts)}\n" +
                                                    "💳  Payment: Rs. ${fmt(dayPayments)}\n" +
                                                    "📊  Expenses: Rs. ${fmt(dayExpenses)}"
                                            }
                                    }
                            }
                    }
            }
            .addOnFailureListener { e ->

                tvStatsSummary.text =
                    "Summary error: ${e.message}"
            }
    }
}
