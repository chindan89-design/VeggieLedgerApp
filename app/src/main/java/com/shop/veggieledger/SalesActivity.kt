package com.shop.veggieledger

import android.app.DatePickerDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

class SalesActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var etDate: EditText
    private lateinit var etBillNo: EditText
    private lateinit var actvCustomer: AutoCompleteTextView
    private lateinit var spBatch: Spinner
    private lateinit var tvStockTotalKgs: TextView
    private lateinit var etQtyKgs: EditText
    private lateinit var etRate: EditText
    private lateinit var tvAmount: TextView
    private lateinit var etCash: EditText
    private lateinit var etGpay: EditText
    private lateinit var etCredit: EditText
    private lateinit var btnSave: Button

    data class BatchEntry(
        val id: String,
        val label: String,
        val itemName: String,
        val totalKgs: Double,
        val netKgs: Double,
        val defaultRate: Double
    )

    private val customerNames = ArrayList<String>()
    private val batchList = ArrayList<BatchEntry>()
    private var selectedDateStr: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = "Sales Entry"
        buildUi()

        val cal = Calendar.getInstance()
        val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
        selectedDateStr = sdf.format(cal.time)
        etDate.setText(selectedDateStr)

        etDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, y, m, d ->
                    cal.set(y, m, d)
                    selectedDateStr = sdf.format(cal.time)
                    etDate.setText(selectedDateStr)
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        loadCustomers()
        loadStockBatches()
        generateNextBillNo()
    }

    private fun fmt(v: Double): String {
        return if (abs(v) < 0.005) "0.00" else String.format(Locale.getDefault(), "%.2f", v)
    }

    private fun fmtKgs(v: Double): String {
        return if (abs(v % 1.0) < 0.005) v.toLong().toString() else String.format(Locale.getDefault(), "%.2f", v)
    }

    private fun safeNum(doc: DocumentSnapshot, vararg keys: String): Double {
        for (k in keys) {
            val v = doc.get(k) ?: continue
            when (v) {
                is Number -> {
                    val d = v.toDouble()
                    if (abs(d) > 0.0) return d
                }
                is String -> {
                    val parsed = v.trim().replace(",", "").toDoubleOrNull()
                    if (parsed != null && abs(parsed) > 0.0) return parsed
                }
            }
        }
        return 0.0
    }

    private fun resolveBatchTotalKgs(doc: DocumentSnapshot): Double {
        val directTotal = safeNum(
            doc,
            "totalKgs",
            "totalKg",
            "grossKgs",
            "grossKg",
            "initialKgs",
            "originalKgs",
            "totalWeightKgs",
            "kgs",
            "kg"
        )
        if (directTotal > 0.0) return directTotal

        val netKgs = safeNum(doc, "netKgs", "netKg", "availableKgs", "balanceKgs", "qtyKgs")
        val tareOrBagKgs = safeNum(doc, "tareKgs", "bagWeightKgs", "bagKgs", "deductionKgs")
        return netKgs + tareOrBagKgs
    }

    private fun makeLabel(text: String): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1B5E20"))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 10, 0, 4)
            layoutParams = lp
        }
    }

    private fun makeEdit(hintText: String, inputFlags: Int): EditText {
        return EditText(this).apply {
            hint = hintText
            inputType = inputFlags
            textSize = 14f
            setTextColor(Color.BLACK)
            setBackgroundResource(android.R.drawable.edit_text)
        }
    }

    private fun buildUi() {
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.parseColor("#ECEFF1"))
        scroll.setPadding(16, 16, 16, 20)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        scroll.addView(root)

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setBackgroundColor(Color.WHITE)
        card.setPadding(18, 18, 18, 18)
        root.addView(card)

        val title = TextView(this).apply {
            text = "SALES ENTRY"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1B5E20"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 10)
        }
        card.addView(title)

        card.addView(makeLabel("Date"))
        etDate = makeEdit("dd-MM-yyyy", InputType.TYPE_CLASS_TEXT).apply {
            isFocusable = false
            isClickable = true
        }
        card.addView(etDate)

        card.addView(makeLabel("Bill No"))
        etBillNo = makeEdit("SAL-229", InputType.TYPE_CLASS_TEXT)
        card.addView(etBillNo)

        card.addView(makeLabel("Customer"))
        actvCustomer = AutoCompleteTextView(this).apply {
            hint = "Type customer name..."
            threshold = 1
            textSize = 14f
            setTextColor(Color.BLACK)
            setBackgroundResource(android.R.drawable.edit_text)
            setOnClickListener { showDropDown() }
            setOnItemClickListener { parent, _, position, _ ->
                val picked = parent.getItemAtPosition(position)?.toString() ?: ""
                setText(picked)
                setSelection(picked.length)
            }
        }
        card.addView(actvCustomer)

        card.addView(makeLabel("Stock Batch"))
        spBatch = Spinner(this).apply {
            setBackgroundResource(android.R.drawable.edit_text)
        }
        card.addView(spBatch)

        tvStockTotalKgs = TextView(this).apply {
            text = "Total Stock KGs: 0"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D47A1"))
            setBackgroundColor(Color.parseColor("#E3F2FD"))
            setPadding(12, 10, 12, 10)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 8, 0, 4)
            layoutParams = lp
        }
        card.addView(tvStockTotalKgs)

        card.addView(makeLabel("Quantity (KGs)"))
        etQtyKgs = makeEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        card.addView(etQtyKgs)

        card.addView(makeLabel("Rate (Rs. / KG)"))
        etRate = makeEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        card.addView(etRate)

        tvAmount = TextView(this).apply {
            text = "Amount: Rs. 0.00"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1B5E20"))
            setPadding(4, 10, 4, 4)
        }
        card.addView(tvAmount)

        card.addView(makeLabel("Cash (Rs.)"))
        etCash = makeEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        card.addView(etCash)

        card.addView(makeLabel("GPay / UPI (Rs.)"))
        etGpay = makeEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        card.addView(etGpay)

        card.addView(makeLabel("Credit (Rs.)"))
        etCredit = makeEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        card.addView(etCredit)

        val calcWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                recalculateAmount()
            }
            override fun afterTextChanged(s: Editable?) {}
        }
        etQtyKgs.addTextChangedListener(calcWatcher)
        etRate.addTextChangedListener(calcWatcher)

        spBatch.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                updateSelectedBatchTotalKgs(position)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        btnSave = Button(this).apply {
            text = "SAVE SALE"
            setBackgroundColor(Color.parseColor("#1B5E20"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 14f
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 16, 0, 0)
            layoutParams = lp
            setOnClickListener { saveSale() }
        }
        card.addView(btnSave)

        setContentView(scroll)
    }

    private fun updateSelectedBatchTotalKgs(position: Int) {
        if (position in batchList.indices) {
            val batch = batchList[position]
            tvStockTotalKgs.text = "Total Stock KGs: ${fmtKgs(batch.totalKgs)} KGs"
            if (batch.defaultRate > 0.0 && etRate.text.toString().trim().isEmpty()) {
                etRate.setText(fmt(batch.defaultRate))
            }
        } else {
            tvStockTotalKgs.text = "Total Stock KGs: 0 KGs"
        }
    }

    private fun recalculateAmount() {
        val qty = etQtyKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val rate = etRate.text.toString().trim().toDoubleOrNull() ?: 0.0
        val amount = qty * rate
        tvAmount.text = "Amount: Rs. ${fmt(amount)}"
    }

    private fun loadCustomers() {
        db.collection("customers").get().addOnSuccessListener { snap ->
            customerNames.clear()
            for (doc in snap.documents) {
                val nm = (doc.getString("name") ?: doc.getString("customerName") ?: "").trim()
                if (nm.isNotEmpty() && !customerNames.contains(nm)) {
                    customerNames.add(nm)
                }
            }
            customerNames.sortBy { it.lowercase(Locale.getDefault()) }
            actvCustomer.setAdapter(
                ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, customerNames)
            )
        }
    }

    private fun loadStockBatches() {
        db.collection("stock_batches").get().addOnSuccessListener { snap ->
            batchList.clear()
            val labels = ArrayList<String>()
            for (doc in snap.documents) {
                val totalKgs = resolveBatchTotalKgs(doc)
                if (totalKgs <= 0.0) continue

                val itemName = (doc.getString("itemName") ?: doc.getString("name") ?: "COCONUT").trim()
                    .ifEmpty { "COCONUT" }
                val netKgs = safeNum(doc, "netKgs", "netKg", "availableKgs", "balanceKgs", "qtyKgs")
                val rate = safeNum(doc, "rate", "purchaseRate", "price")
                val batchTag = (
                    doc.getString("batchNo")
                        ?: doc.getString("lotNo")
                        ?: doc.getString("supplierName")
                        ?: doc.getString("date")
                        ?: ""
                    ).trim()
                val label = if (batchTag.isNotEmpty()) {
                    "$itemName ($batchTag) - Total: ${fmtKgs(totalKgs)} KGs"
                } else {
                    "$itemName - Total: ${fmtKgs(totalKgs)} KGs"
                }
                batchList.add(BatchEntry(doc.id, label, itemName, totalKgs, netKgs, rate))
                labels.add(label)
            }
            spBatch.adapter = ArrayAdapter(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                labels
            )
            if (batchList.isNotEmpty()) {
                updateSelectedBatchTotalKgs(0)
            } else {
                tvStockTotalKgs.text = "Total Stock KGs: 0 KGs (No Stock Available)"
            }
        }
    }

    private fun generateNextBillNo() {
        db.collection("sales").get().addOnSuccessListener { snap ->
            var maxNum = 228
            for (doc in snap.documents) {
                val bNo = doc.getString("billNo") ?: ""
                val digits = bNo.filter { it.isDigit() }.toIntOrNull()
                if (digits != null && digits > maxNum) {
                    maxNum = digits
                }
            }
            etBillNo.setText("SAL-${maxNum + 1}")
        }
    }

    private fun saveSale() {
        val customer = actvCustomer.text.toString().trim()
        if (customer.isEmpty()) {
            Toast.makeText(this, "Please select or type a customer", Toast.LENGTH_SHORT).show()
            return
        }

        val qtyKgs = etQtyKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val rate = etRate.text.toString().trim().toDoubleOrNull() ?: 0.0
        if (qtyKgs <= 0.0 || rate <= 0.0) {
            Toast.makeText(this, "Enter valid quantity and rate", Toast.LENGTH_SHORT).show()
            return
        }

        val selectedBatch = if (spBatch.selectedItemPosition in batchList.indices) {
            batchList[spBatch.selectedItemPosition]
        } else null

        val amount = qtyKgs * rate
        val cash = etCash.text.toString().trim().toDoubleOrNull() ?: 0.0
        val gpay = etGpay.text.toString().trim().toDoubleOrNull() ?: 0.0
        val credit = etCredit.text.toString().trim().toDoubleOrNull() ?: 0.0

        val paymentMode = when {
            credit > 0.0 && cash == 0.0 && gpay == 0.0 -> "credit"
            gpay > 0.0 && cash == 0.0 -> "Gpay / UPI"
            else -> "CASH"
        }

        val saleMap = hashMapOf<String, Any>(
            "date" to selectedDateStr,
            "billNo" to etBillNo.text.toString().trim(),
            "customerName" to customer,
            "name" to customer,
            "itemName" to (selectedBatch?.itemName ?: "COCONUT"),
            "stockId" to (selectedBatch?.id ?: "sto-25-0"),
            "bags" to 0,
            "bagCharges" to 0.0,
            "qtyKgs" to qtyKgs,
            "netKgs" to qtyKgs,
            "rate" to rate,
            "amount" to amount,
            "grandTotal" to amount,
            "cash" to cash,
            "gpay" to gpay,
            "credit" to credit,
            "paymentMode" to paymentMode,
            "createdAt" to System.currentTimeMillis()
        )

        db.collection("sales").add(saleMap).addOnSuccessListener {
            if (selectedBatch != null) {
                val newTotal = (selectedBatch.totalKgs - qtyKgs).coerceAtLeast(0.0)
                val newNet = (selectedBatch.netKgs - qtyKgs).coerceAtLeast(0.0)
                db.collection("stock_batches").document(selectedBatch.id).update(
                    mapOf(
                        "totalKgs" to newTotal,
                        "kgs" to newTotal,
                        "netKgs" to newNet
                    )
                ).addOnCompleteListener {
                    loadStockBatches()
                }
            }

            Toast.makeText(this, "Sale saved for $customer", Toast.LENGTH_SHORT).show()
            actvCustomer.setText("")
            etQtyKgs.setText("")
            etRate.setText("")
            etCash.setText("")
            etGpay.setText("")
            etCredit.setText("")
            tvAmount.text = "Amount: Rs. 0.00"
            generateNextBillNo()
        }.addOnFailureListener { e ->
            Toast.makeText(this, "Error saving sale: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
