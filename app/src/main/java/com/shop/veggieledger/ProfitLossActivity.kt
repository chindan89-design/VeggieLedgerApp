package com.shop.veggieledger

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.shop.veggieledger.databinding.ActivityReportSheetBinding
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class ProfitLossActivity : AppCompatActivity() {

    private lateinit var binding: ActivityReportSheetBinding
    private val db = FirebaseFirestore.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityReportSheetBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val cal = Calendar.getInstance()
        val monthTitle = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
        val currentYear = cal.get(Calendar.YEAR)
        val currentMonth = cal.get(Calendar.MONTH) + 1 // 1..12

        supportActionBar?.title = "Profit & Loss ($monthTitle)"
        binding.tvReportTitle.text = "PROFIT & LOSS - ${monthTitle.uppercase(Locale.getDefault())}"
        binding.tvReportBody.text = "Calculating Current Month Profit & Loss..."

        loadCurrentMonthProfitAndLoss(monthTitle, currentYear, currentMonth)

        binding.btnShareReport.setOnClickListener {
            val shareText = "${binding.tvReportTitle.text}\n\n${binding.tvReportBody.text}"
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            startActivity(Intent.createChooser(sendIntent, "Share P&L Report"))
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

    private fun isInCurrentMonth(doc: DocumentSnapshot, targetYear: Int, targetMonth: Int): Boolean {
        val rawDate = doc.get("date") ?: doc.get("salesDate") ?: doc.get("purchaseDate") ?: doc.get("billDate")
        if (rawDate is Number) {
            return numericDateMatchesMonth(rawDate.toLong(), targetYear, targetMonth)
        }
        val str = safeString(doc, "date", "salesDate", "purchaseDate", "billDate")
        if (str.isEmpty()) return false
        val asLong = str.toLongOrNull()
        if (asLong != null) return numericDateMatchesMonth(asLong, targetYear, targetMonth)

        val clean = str.trim().substringBefore(" ")
        val parts = clean.split("-", "/", ".")
        if (parts.size != 3) return false
        val p0 = parts[0].trim().toIntOrNull() ?: return false
        val p1 = parts[1].trim().toIntOrNull() ?: return false
        val p2 = parts[2].trim().toIntOrNull() ?: return false

        val y: Int
        val m: Int
        if (p0 > 1000) {
            y = p0
            m = p1
        } else {
            m = p1
            y = if (p2 < 100) 2000 + p2 else p2
        }
        return y == targetYear && m == targetMonth
    }

    private fun numericDateMatchesMonth(num: Long, targetYear: Int, targetMonth: Int): Boolean {
        val c = Calendar.getInstance()
        if (num in 30000..70000) {
            c.clear()
            c.set(1899, Calendar.DECEMBER, 30, 12, 0, 0)
            c.add(Calendar.DAY_OF_YEAR, num.toInt())
        } else {
            val ms = when {
                num > 100000000000L -> num
                num > 1000000000L -> num * 1000L
                else -> return false
            }
            c.timeInMillis = ms
        }
        return c.get(Calendar.YEAR) == targetYear && (c.get(Calendar.MONTH) + 1) == targetMonth
    }

    private fun loadCurrentMonthProfitAndLoss(monthTitle: String, targetYear: Int, targetMonth: Int) {
        var totalPurchase = 0.0
        var totalSales = 0.0

        var otherExpenses = 0.0
        var shopExpenses = 0.0
        var vehicleExpenses = 0.0
        var otherIncomes = 0.0

        // 1. Fetch Current Month Purchases
        db.collection("purchases").get().addOnSuccessListener { purSnap ->
            for (doc in purSnap) {
                if (!isInCurrentMonth(doc, targetYear, targetMonth)) continue
                totalPurchase += safeDouble(doc, "grandTotal", "amount", "totalAmount")
            }

            // 2. Fetch Current Month Sales
            db.collection("sales").get().addOnSuccessListener { salesSnap ->
                for (doc in salesSnap) {
                    if (!isInCurrentMonth(doc, targetYear, targetMonth)) continue
                    totalSales += safeDouble(doc, "grandTotal", "amount", "totalAmount")
                }

                // 3. Fetch Current Month Expenses & Other Incomes
                fun processExpenseDocs(docs: List<DocumentSnapshot>) {
                    for (doc in docs) {
                        if (!isInCurrentMonth(doc, targetYear, targetMonth)) continue
                        val type = safeString(doc, "type", "entryType").ifEmpty { "Expense" }
                        val category = safeString(doc, "category").ifEmpty { "Other Expenses" }
                        val amt = safeDouble(doc, "amount", "expenseAmount")

                        if (type.equals("Income", ignoreCase = true)) {
                            otherIncomes += amt
                        } else {
                            when {
                                category.contains("Shop", ignoreCase = true) -> shopExpenses += amt
                                category.contains("Vehicle", ignoreCase = true) -> vehicleExpenses += amt
                                else -> otherExpenses += amt
                            }
                        }
                    }

                    // Format matching requested P&L structure
                    val grossProfitLoss = totalPurchase - totalSales
                    val totalIncomes = grossProfitLoss + otherIncomes
                    val totalExpenses = otherExpenses + shopExpenses + vehicleExpenses
                    val netProfitLoss = totalIncomes - totalExpenses

                    binding.tvReportSummary.text = String.format(
                        Locale.getDefault(),
                        "NET PROFIT / LOSS: Rs. %.2f",
                        netProfitLoss
                    )

                    val report = String.format(
                        Locale.getDefault(),
                        """
                        Month : %s

                          Total Purchase       : Rs. %.2f
                        - Total Sales          : Rs. %.2f
                        ------------------------------------
                          Gross Profit / Loss  : Rs. %.2f
                        + Other Incomes        : Rs. %.2f
                        ------------------------------------
                          Total Incomes        : Rs. %.2f

                        Expenses:
                          Other Expenses       : Rs. %.2f
                          Shop Expenses        : Rs. %.2f
                          Vehicle Expenses     : Rs. %.2f
                        ------------------------------------
                          Total Expenses       : Rs. %.2f

                        ====================================
                        Total Incomes - Total Expenses
                        NET PROFIT / LOSS      : Rs. %.2f
                        ====================================
                        """.trimIndent(),
                        monthTitle,
                        totalPurchase,
                        totalSales,
                        grossProfitLoss,
                        otherIncomes,
                        totalIncomes,
                        otherExpenses,
                        shopExpenses,
                        vehicleExpenses,
                        totalExpenses,
                        netProfitLoss
                    )

                    binding.tvReportBody.text = report
                }

                db.collection("expenses_income").get().addOnSuccessListener { expIncSnap ->
                    if (!expIncSnap.isEmpty) {
                        processExpenseDocs(expIncSnap.documents)
                    } else {
                        db.collection("expenses").get().addOnSuccessListener { expSnap ->
                            processExpenseDocs(expSnap.documents)
                        }
                    }
                }.addOnFailureListener {
                    db.collection("expenses").get().addOnSuccessListener { expSnap ->
                        processExpenseDocs(expSnap.documents)
                    }
                }
            }
        }
    }
}
