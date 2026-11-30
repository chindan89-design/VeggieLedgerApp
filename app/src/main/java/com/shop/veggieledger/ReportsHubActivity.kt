package com.shop.veggieledger

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale
import kotlin.math.abs

class ReportsHubActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var tvReportTitle: TextView
    private lateinit var tvPartyLabel: TextView
    private lateinit var spParty: Spinner
    private lateinit var tvStatementBody: TextView

    private var activeReportType: String = "CUSTOMER_STATEMENT"
    private val partyNames = ArrayList<String>()
    private val partyOpeningBal = HashMap<String, Double>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val rawType = (intent.getStringExtra("REPORT_TYPE") ?: "").trim().uppercase(Locale.getDefault())
        val rawTitle = (intent.getStringExtra("REPORT_TITLE") ?: "").trim().uppercase(Locale.getDefault())

        activeReportType = when {
            rawType == "CUSTOMER_STATEMENT" || rawTitle.contains("CUSTOMER STATEMENT") -> "CUSTOMER_STATEMENT"
            rawType == "SUPPLIER_STATEMENT" || rawTitle.contains("SUPPLIER STATEMENT") -> "SUPPLIER_STATEMENT"
            rawType.isNotEmpty() -> rawType
            else -> "CUSTOMER_STATEMENT"
        }

        val displayHeading = when (activeReportType) {
            "CUSTOMER_STATEMENT" -> "CUSTOMER STATEMENT"
            "SUPPLIER_STATEMENT" -> "SUPPLIER STATEMENT"
            rawTitle.ifEmpty { activeReportType } -> rawTitle.ifEmpty { activeReportType }
            else -> activeReportType
        }

        supportActionBar?.title = displayHeading
        buildUi(displayHeading)
        loadReportData()
    }

    private fun fmt(v: Double): String {
        return if (abs(v) < 0.005) "0.00" else String.format(Locale.getDefault(), "%.2f", v)
    }

    private fun safeDouble(doc: DocumentSnapshot, vararg fields: String): Double {
        for (f in fields) {
            val raw = doc.get(f) ?: continue
            when (raw) {
                is Number -> return raw.toDouble()
                is String -> {
                    val d = raw.trim().replace(",", "").toDoubleOrNull()
                    if (d != null) return d
                }
            }
        }
        return 0.0
    }

    private fun safeString(doc: DocumentSnapshot, vararg fields: String): String {
        for (f in fields) {
            val s = doc.get(f)?.toString()?.trim()
            if (!s.isNullOrEmpty()) return s
        }
        return ""
    }

    private fun buildUi(displayHeading: String) {
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.parseColor("#ECEFF1"))
        scroll.setPadding(16, 16, 16, 24)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        scroll.addView(root)

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setBackgroundColor(Color.WHITE)
        card.setPadding(18, 18, 18, 18)
        root.addView(card)

        tvReportTitle = TextView(this).apply {
            text = displayHeading
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(
                if (activeReportType == "SUPPLIER_STATEMENT") Color.parseColor("#B71C1C")
                else Color.parseColor("#0D47A1")
            )
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 12)
        }
        card.addView(tvReportTitle)

        tvPartyLabel = TextView(this).apply {
            text = if (activeReportType == "SUPPLIER_STATEMENT") "Select Supplier" else "Select Customer"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E293B"))
            setPadding(0, 4, 0, 4)
        }
        card.addView(tvPartyLabel)

        spParty = Spinner(this).apply {
            setBackgroundResource(android.R.drawable.edit_text)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    val selectedParty = partyNames.getOrNull(position) ?: ""
                    if (selectedParty.isNotEmpty()) {
                        renderPartyStatement(selectedParty)
                    }
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        card.addView(spParty)

        val btnReload = Button(this).apply {
            text = "REFRESH STATEMENT"
            setBackgroundColor(Color.parseColor("#1B5E20"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 10, 0, 10)
            layoutParams = lp
            setOnClickListener { loadReportData() }
        }
        card.addView(btnReload)

        tvStatementBody = TextView(this).apply {
            text = "Loading..."
            textSize = 13f
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            setPadding(14, 14, 14, 14)
        }
        card.addView(tvStatementBody)

        setContentView(scroll)
    }

    private fun loadReportData() {
        tvStatementBody.text = "Loading $activeReportType..."
        partyNames.clear()
        partyOpeningBal.clear()

        if (activeReportType == "SUPPLIER_STATEMENT") {
            // Strictly SUPPLIER collection
            db.collection("suppliers").get().addOnSuccessListener { snap ->
                for (doc in snap.documents) {
                    val nm = safeString(doc, "name", "supplierName", "partyName")
                    if (nm.isNotEmpty()) {
                        if (!partyNames.any { it.equals(nm, true) }) {
                            partyNames.add(nm)
                        }
                        val opBal = safeDouble(doc, "openingBalance", "opBal", "balance")
                        partyOpeningBal[nm.lowercase(Locale.getDefault())] = opBal
                    }
                }
                partyNames.sortBy { it.lowercase(Locale.getDefault()) }
                spParty.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, partyNames)
                if (partyNames.isNotEmpty()) {
                    renderPartyStatement(partyNames[0])
                } else {
                    tvStatementBody.text = "No suppliers found."
                }
            }
        } else {
            // Strictly CUSTOMER collection (default for CUSTOMER_STATEMENT)
            db.collection("customers").get().addOnSuccessListener { snap ->
                for (doc in snap.documents) {
                    val nm = safeString(doc, "name", "customerName", "partyName")
                    if (nm.isNotEmpty()) {
                        if (!partyNames.any { it.equals(nm, true) }) {
                            partyNames.add(nm)
                        }
                        val opBal = safeDouble(doc, "openingBalance", "opBal", "balance")
                        partyOpeningBal[nm.lowercase(Locale.getDefault())] = opBal
                    }
                }
                partyNames.sortBy { it.lowercase(Locale.getDefault()) }
                spParty.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, partyNames)
                if (partyNames.isNotEmpty()) {
                    renderPartyStatement(partyNames[0])
                } else {
                    tvStatementBody.text = "No customers found."
                }
            }
        }
    }

    private fun renderPartyStatement(partyName: String) {
        val key = partyName.lowercase(Locale.getDefault())
        val opBal = partyOpeningBal[key] ?: 0.0

        if (activeReportType == "SUPPLIER_STATEMENT") {
            db.collection("purchases").get().addOnSuccessListener { purSnap ->
                var totalPurchase = 0.0
                val lines = ArrayList<String>()

                for (d in purSnap.documents) {
                    val sup = safeString(d, "supplierName", "name", "partyName")
                    if (sup.equals(partyName, ignoreCase = true)) {
                        val dt = safeString(d, "date")
                        val bill = safeString(d, "billNo")
                        val amt = safeDouble(d, "grandTotal", "amount")
                        totalPurchase += amt
                        lines.add("• $dt | $bill | Purchase: Rs. ${fmt(amt)}")
                    }
                }

                db.collection("payments").get().addOnSuccessListener { paySnap ->
                    var totalPaid = 0.0
                    for (d in paySnap.documents) {
                        val sup = safeString(d, "supplierName", "partyName", "name")
                        if (sup.equals(partyName, ignoreCase = true)) {
                            val dt = safeString(d, "date")
                            val amt = safeDouble(d, "amount")
                            totalPaid += amt
                            lines.add("• $dt | Payment Paid: Rs. ${fmt(amt)}")
                        }
                    }

                    val closingBal = opBal + totalPurchase - totalPaid
                    tvStatementBody.text = buildString {
                        append("TYPE: SUPPLIER STATEMENT\n")
                        append("SUPPLIER: $partyName\n")
                        append("------------------------------------\n")
                        append("Opening Balance : Rs. ${fmt(opBal)}\n")
                        append("Total Purchase  : Rs. ${fmt(totalPurchase)}\n")
                        append("Total Paid      : Rs. ${fmt(totalPaid)}\n")
                        append("Closing Balance : Rs. ${fmt(closingBal)}\n")
                        append("------------------------------------\n")
                        if (lines.isEmpty()) append("No transactions found.")
                        else lines.forEach { append("$it\n") }
                    }
                }
            }
        } else {
            // CUSTOMER STATEMENT: uses ONLY sales & receipts (never supplier/purchases)
            db.collection("sales").get().addOnSuccessListener { salSnap ->
                var totalSales = 0.0
                val lines = ArrayList<String>()

                for (d in salSnap.documents) {
                    val cust = safeString(d, "customerName", "name", "partyName")
                    if (cust.equals(partyName, ignoreCase = true)) {
                        val dt = safeString(d, "date")
                        val bill = safeString(d, "billNo")
                        val amt = safeDouble(d, "grandTotal", "amount")
                        totalSales += amt
                        lines.add("• $dt | $bill | Sale: Rs. ${fmt(amt)}")
                    }
                }

                db.collection("receipts").get().addOnSuccessListener { recSnap ->
                    var totalReceived = 0.0
                    for (d in recSnap.documents) {
                        val cust = safeString(d, "customerName", "partyName", "name")
                        if (cust.equals(partyName, ignoreCase = true)) {
                            val dt = safeString(d, "date")
                            val amt = safeDouble(d, "amount")
                            totalReceived += amt
                            lines.add("• $dt | Receipt: Rs. ${fmt(amt)}")
                        }
                    }

                    val closingBal = opBal + totalSales - totalReceived
                    tvStatementBody.text = buildString {
                        append("TYPE: CUSTOMER STATEMENT\n")
                        append("CUSTOMER: $partyName\n")
                        append("------------------------------------\n")
                        append("Opening Balance : Rs. ${fmt(opBal)}\n")
                        append("Total Sales     : Rs. ${fmt(totalSales)}\n")
                        append("Total Received  : Rs. ${fmt(totalReceived)}\n")
                        append("Closing Balance : Rs. ${fmt(closingBal)}\n")
                        append("------------------------------------\n")
                        if (lines.isEmpty()) append("No transactions found.")
                        else lines.forEach { append("$it\n") }
                    }
                }
            }
        }
    }
}
