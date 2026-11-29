package com.shop.veggieledger

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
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
            supportActionBar?.title = "Dashboard"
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

    private fun makeNavButton(label: String, bgHex: String, targetClass: Class<*>): Button {
        return Button(this).apply {
            text = label
            setBackgroundColor(Color.parseColor(bgHex))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 13f
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 8, 0, 0)
            layoutParams = lp
            setOnClickListener {
                startActivity(Intent(this@DashboardActivity, targetClass))
            }
        }
    }

    private fun buildUi() {
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.parseColor("#ECEFF1"))
        scroll.setPadding(16, 16, 16, 16)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        scroll.addView(root)

        val headerCard = LinearLayout(this)
        headerCard.orientation = LinearLayout.VERTICAL
        headerCard.setBackgroundColor(Color.WHITE)
        headerCard.setPadding(18, 16, 18, 16)
        val hdrLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        hdrLp.setMargins(0, 0, 0, 12)
        headerCard.layoutParams = hdrLp

        val tvTitle = TextView(this).apply {
            text = "THIRUVENI COCONUTS - DASHBOARD"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1B5E20"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 10)
        }
        headerCard.addView(tvTitle)

        val tvDateLbl = TextView(this).apply {
            text = "Select Date"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1B5E20"))
        }
        headerCard.addView(tvDateLbl)

        etDashDate = EditText(this).apply {
            isFocusable = false
            isClickable = true
            setBackgroundResource(android.R.drawable.edit_text)
        }
        headerCard.addView(etDashDate)

        val btnRefresh = Button(this).apply {
            text = "REFRESH SUMMARY"
            setBackgroundColor(Color.parseColor("#1B5E20"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 12.5f
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 8, 0, 0)
            layoutParams = lp
            setOnClickListener { loadDashboardSummary() }
        }
        headerCard.addView(btnRefresh)

        tvStatsSummary = TextView(this).apply {
            text = "Loading summary..."
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D47A1"))
            setBackgroundColor(Color.parseColor("#E3F2FD"))
            setPadding(14, 12, 14, 12)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 12, 0, 0)
            layoutParams = lp
        }
        headerCard.addView(tvStatsSummary)

        root.addView(headerCard)

        val navCard = LinearLayout(this)
        navCard.orientation = LinearLayout.VERTICAL
        navCard.setBackgroundColor(Color.WHITE)
        navCard.setPadding(18, 16, 18, 18)
        root.addView(navCard)

        val tvNavTitle = TextView(this).apply {
            text = "REPORTS & LEDGER MODULES"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#37474F"))
            setPadding(0, 0, 0, 6)
        }
        navCard.addView(tvNavTitle)

        navCard.addView(makeNavButton("COCONUT DAY BOOK", "#1B5E20", CoconutDayBookActivity::class.java))
        navCard.addView(makeNavButton("CUSTOMER MASTER", "#1565C0", CustomerMasterActivity::class.java))
        navCard.addView(makeNavButton("CUSTOMER CREATION", "#00838F", CustomerCreationActivity::class.java))
        navCard.addView(makeNavButton("CUSTOMER OUTSTANDING", "#2E7D32", CustomerOutstandingActivity::class.java))
        navCard.addView(makeNavButton("EXPENSES & INCOME", "#C62828", ExpenseIncomeActivity::class.java))
        navCard.addView(makeNavButton("SALES ENTRY", "#4527A0", SalesActivity::class.java))
        navCard.addView(makeNavButton("PURCHASE ENTRY", "#EF6C00", PurchaseActivity::class.java))
        navCard.addView(makeNavButton("REPORTS HUB", "#37474F", ReportsHubActivity::class.java))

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
        var customerCount = 0
        var supplierCount = 0
        var batchCount = 0

        db.collection("sales").get().addOnSuccessListener { salSnap ->
            for (d in salSnap.documents) {
                if (dateToYmd(safeString(d, "date")) == targetYmd) {
                    daySales += safeDouble(d, "grandTotal").let {
                        if (it > 0.0) it else safeDouble(d, "amount")
                    }
                }
            }

            db.collection("purchases").get().addOnSuccessListener { purSnap ->
                for (d in purSnap.documents) {
                    if (dateToYmd(safeString(d, "date")) == targetYmd) {
                        dayPurchases += safeDouble(d, "grandTotal").let {
                            if (it > 0.0) it else safeDouble(d, "amount")
                        }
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

                            db.collection("customers").get().addOnSuccessListener { custSnap ->
                                customerCount = custSnap.size()

                                db.collection("suppliers").get().addOnSuccessListener { supSnap ->
                                    supplierCount = supSnap.size()

                                    db.collection("stock_batches").get().addOnSuccessListener { batchSnap ->
                                        batchCount = batchSnap.size()

                                        tvStatsSummary.text = """
                                            Date: $selectedDateStr
                                            Sales: Rs. ${fmt(daySales)}  |  Purchases: Rs. ${fmt(dayPurchases)}
                                            Receipts: Rs. ${fmt(dayReceipts)}  |  Payments: Rs. ${fmt(dayPayments)}
                                            Expenses: Rs. ${fmt(dayExpenses)}
                                            Customers: $customerCount  |  Suppliers: $supplierCount  |  Batches: $batchCount
                                        """.trimIndent()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }.addOnFailureListener { e ->
            tvStatsSummary.text = "Summary load error: ${e.message}"
        }
    }
}
