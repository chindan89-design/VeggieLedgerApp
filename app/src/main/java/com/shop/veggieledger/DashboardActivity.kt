package com.shop.veggieledger

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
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
import kotlin.math.abs

class DashboardActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var etDashDate: EditText
    private lateinit var tvStatsSummary: TextView

    private var selectedDateStr: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            supportActionBar?.title = "Thiruveni Coconuts - Menu"
            buildUi()

            val cal = Calendar.getInstance()
            val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
            selectedDateStr = sdf.format(cal.time)
            etDashDate.setText(selectedDateStr)

            etDashDate.setOnClickListener {
                DatePickerDialog(
                    this,
                    { _, y, m, d ->
                        cal.set(y, m, d)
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
            Toast.makeText(this, "Error opening Dashboard: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun fmt(v: Double): String {
        return if (abs(v) < 0.005) "0.00" else String.format(Locale.getDefault(), "%.2f", v)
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
        return if (p0 > 1000) (p0 * 10000) + (p1 * 100) + p2
        else ((if (p2 < 100) 2000 + p2 else p2) * 10000) + (p1 * 100) + p0
    }

    private fun makeMainSectionHeader(title: String, bgHex: String, bodyLayout: LinearLayout): TextView {
        return TextView(this).apply {
            text = "▼  $title"
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor(bgHex))
            setPadding(16, 14, 16, 14)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 12, 0, 0)
            layoutParams = lp
            setOnClickListener {
                if (bodyLayout.visibility == View.VISIBLE) {
                    bodyLayout.visibility = View.GONE
                    text = "▶  $title"
                } else {
                    bodyLayout.visibility = View.VISIBLE
                    text = "▼  $title"
                }
            }
        }
    }

    private fun makeSubReportHeader(title: String, subBody: LinearLayout): TextView {
        return TextView(this).apply {
            text = "▼  $title"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D47A1"))
            setBackgroundColor(Color.parseColor("#E3F2FD"))
            setPadding(16, 12, 16, 12)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 10, 0, 2)
            layoutParams = lp
            setOnClickListener {
                if (subBody.visibility == View.VISIBLE) {
                    subBody.visibility = View.GONE
                    text = "▶  $title"
                } else {
                    subBody.visibility = View.VISIBLE
                    text = "▼  $title"
                }
            }
        }
    }

    private fun makeMenuItemButton(
        label: String,
        targetClass: Class<*>,
        reportType: String? = null,
        indented: Boolean = false
    ): Button {
        return Button(this).apply {
            text = label
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            setTextColor(Color.parseColor("#1E293B"))
            setTypeface(null, Typeface.BOLD)
            textSize = 13f
            setPadding(if (indented) 36 else 22, 12, 16, 12)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(if (indented) 14 else 0, 6, 0, 0)
            layoutParams = lp
            setOnClickListener {
                val intent = Intent(this@DashboardActivity, targetClass)
                if (reportType != null) {
                    intent.putExtra("REPORT_TYPE", reportType)
                    intent.putExtra("REPORT_TITLE", label)
                    intent.putExtra("SELECTED_DATE", selectedDateStr)
                }
                startActivity(intent)
            }
        }
    }

    private fun buildUi() {
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.parseColor("#ECEFF1"))
        scroll.setPadding(14, 14, 14, 24)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        scroll.addView(root)

        // Top Summary Card
        val headerCard = LinearLayout(this)
        headerCard.orientation = LinearLayout.VERTICAL
        headerCard.setBackgroundColor(Color.WHITE)
        headerCard.setPadding(16, 14, 16, 14)
        val hdrLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        hdrLp.setMargins(0, 0, 0, 6)
        headerCard.layoutParams = hdrLp

        val tvShop = TextView(this).apply {
            text = "THIRUVENI COCONUTS"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1B5E20"))
            gravity = Gravity.CENTER
        }
        headerCard.addView(tvShop)

        val dateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 8, 0, 0)
            layoutParams = lp
        }

        etDashDate = EditText(this).apply {
            isFocusable = false
            isClickable = true
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setBackgroundResource(android.R.drawable.edit_text)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val btnRefresh = Button(this).apply {
            text = "REFRESH"
            setBackgroundColor(Color.parseColor("#1B5E20"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 12f
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(8, 0, 0, 0)
            layoutParams = lp
            setOnClickListener { loadDashboardSummary() }
        }

        dateRow.addView(etDashDate)
        dateRow.addView(btnRefresh)
        headerCard.addView(dateRow)

        tvStatsSummary = TextView(this).apply {
            text = "Loading summary..."
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D47A1"))
            setBackgroundColor(Color.parseColor("#E3F2FD"))
            setPadding(12, 10, 12, 10)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 8, 0, 0)
            layoutParams = lp
        }
        headerCard.addView(tvStatsSummary)
        root.addView(headerCard)

        // ==========================================
        // 1. MASTERS
        // ==========================================
        val mastersBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(12, 8, 12, 12)
        }
        root.addView(makeMainSectionHeader("MASTERS", "#1B5E20", mastersBody))
        mastersBody.addView(makeMenuItemButton("SUPPLIER", SupplierMasterActivity::class.java))
        mastersBody.addView(makeMenuItemButton("CUSTOMER", CustomerMasterActivity::class.java))
        mastersBody.addView(makeMenuItemButton("ITEMS", ItemMasterActivity::class.java))
        root.addView(mastersBody)

        // ==========================================
        // 2. ENTRIES
        // ==========================================
        val entriesBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(12, 8, 12, 12)
        }
        root.addView(makeMainSectionHeader("ENTRIES", "#0D47A1", entriesBody))
        entriesBody.addView(makeMenuItemButton("PURCHASE", PurchaseActivity::class.java))
        entriesBody.addView(makeMenuItemButton("SALES", SalesActivity::class.java))
        entriesBody.addView(makeMenuItemButton("PAYMENT", PurchasePaymentActivity::class.java))
        entriesBody.addView(makeMenuItemButton("RECEIPT", SalesReceiptActivity::class.java))
        entriesBody.addView(makeMenuItemButton("INCOME AND EXPENSES", ExpenseIncomeActivity::class.java))
        root.addView(entriesBody)

        // ==========================================
        // 3. REPORT
        // ==========================================
        val reportBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(12, 8, 12, 14)
        }
        root.addView(makeMainSectionHeader("REPORT", "#B71C1C", reportBody))

        // 3A. PURCHASE REPORT
        val purchaseRepBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        reportBody.addView(makeSubReportHeader("PURCHASE REPORT", purchaseRepBody))
        purchaseRepBody.addView(
            makeMenuItemButton("DATEWISE REPORT", ReportsHubActivity::class.java, "PURCHASE_DATEWISE", true)
        )
        purchaseRepBody.addView(
            makeMenuItemButton("SUPPLIERWISE REPORT", ReportsHubActivity::class.java, "PURCHASE_SUPPLIERWISE", true)
        )
        purchaseRepBody.addView(
            makeMenuItemButton("SUPPLIER STATEMENT", ReportsHubActivity::class.java, "SUPPLIER_STATEMENT", true)
        )
        purchaseRepBody.addView(
            makeMenuItemButton("SUPPLIER OUTSTANDING", SupplierOutstandingActivity::class.java, null, true)
        )
        reportBody.addView(purchaseRepBody)

        // 3B. SALES REPORT
        val salesRepBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        reportBody.addView(makeSubReportHeader("SALES REPORT", salesRepBody))
        salesRepBody.addView(
            makeMenuItemButton("DAYSALES REPORT", ReportsHubActivity::class.java, "DAY_SALES", true)
        )
        salesRepBody.addView(
            makeMenuItemButton("SUPPLIER WISE SALES REPORT", ReportsHubActivity::class.java, "SUPPLIER_WISE_SALES", true)
        )
        salesRepBody.addView(
            makeMenuItemButton("CUSTOMER STATEMENT", ReportsHubActivity::class.java, "CUSTOMER_STATEMENT", true)
        )
        salesRepBody.addView(
            makeMenuItemButton("CUSTOMER OUTSTANDING", CustomerOutstandingActivity::class.java, null, true)
        )
        reportBody.addView(salesRepBody)

        // 3C. OTHER REPORT
        val otherRepBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        reportBody.addView(makeSubReportHeader("OTHER REPORT", otherRepBody))
        otherRepBody.addView(
            makeMenuItemButton("COCONUT DAY BOOK", CoconutDayBookActivity::class.java, null, true)
        )
        otherRepBody.addView(
            makeMenuItemButton("PROFIT AND LOSS", ProfitLossActivity::class.java, null, true)
        )
        otherRepBody.addView(
            makeMenuItemButton("DAYBOOK REPORTS", DailyClosingActivity::class.java, null, true)
        )
        reportBody.addView(otherRepBody)

        root.addView(reportBody)
        setContentView(scroll)
    }

    private fun loadDashboardSummary() {
        val targetYmd = dateToYmd(selectedDateStr)
        tvStatsSummary.text = "Loading summary for $selectedDateStr..."

        var daySales = 0.0
        var dayPurchases = 0.0
        var dayReceipts = 0.0
        var dayPayments = 0.0
        var dayExpenses = 0.0

        db.collection("sales").get().addOnSuccessListener { salSnap ->
            for (d in salSnap.documents) {
                if (dateToYmd(safeString(d, "date")) == targetYmd) {
                    daySales += safeDouble(d, "grandTotal").let { if (it > 0.0) it else safeDouble(d, "amount") }
                }
            }
            db.collection("purchases").get().addOnSuccessListener { purSnap ->
                for (d in purSnap.documents) {
                    if (dateToYmd(safeString(d, "date")) == targetYmd) {
                        dayPurchases += safeDouble(d, "grandTotal").let { if (it > 0.0) it else safeDouble(d, "amount") }
                    }
                }
                db.collection("receipts").get().addOnSuccessListener { recSnap ->
                    for (d in recSnap.documents) {
                        if (dateToYmd(safeString(d, "date")) == targetYmd) {
                            dayReceipts += safeDouble(d, "amount")
                        }
                    }
                    db.collection("payments").get().addOnSuccessListener { paySnap ->
                        for (d in paySnap.documents) {
                            if (dateToYmd(safeString(d, "date")) == targetYmd) {
                                dayPayments += safeDouble(d, "amount")
                            }
                        }
                        db.collection("expenses").get().addOnSuccessListener { expSnap ->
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
                            tvStatsSummary.text =
                                "Sales: Rs. ${fmt(daySales)}  |  Purchase: Rs. ${fmt(dayPurchases)}\n" +
                                "Receipt: Rs. ${fmt(dayReceipts)}  |  Payment: Rs. ${fmt(dayPayments)}  |  Exp: Rs. ${fmt(dayExpenses)}"
                        }
                    }
                }
            }
        }.addOnFailureListener { e ->
            tvStatsSummary.text = "Summary error: ${e.message}"
        }
    }
}
