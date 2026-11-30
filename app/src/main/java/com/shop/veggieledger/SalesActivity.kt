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

    private lateinit var etSaleDate: EditText
    private lateinit var spItem: Spinner
    private lateinit var actvCustomer: AutoCompleteTextView
    private lateinit var spPaymentMode: Spinner
    private lateinit var llCashPersonBox: LinearLayout
    private lateinit var etCashPerson: EditText
    private lateinit var etBillNo: EditText
    private lateinit var spStockBatch: Spinner
    private lateinit var tvTotalStockKgs: TextView
    private lateinit var etBags: EditText
    private lateinit var etBagCharge: EditText
    private lateinit var etSaleKgs: EditText
    private lateinit var etRatePerKg: EditText
    private lateinit var llGridRows: LinearLayout
    private lateinit var tvGrandTotal: TextView

    data class BatchEntry(
        val id: String,
        val label: String,
        val itemName: String,
        val totalKgs: Double,
        val netKgs: Double,
        val defaultRate: Double
    )

    data class SaleLineItem(
        val itemName: String,
        val batchId: String,
        val bags: Int,
        val bagCharge: Double,
        val kgs: Double,
        val rate: Double,
        val amount: Double
    )

    private val customerNames = ArrayList<String>()
    private val batchList = ArrayList<BatchEntry>()
    private val cartItems = ArrayList<SaleLineItem>()
    private val itemOptions = listOf("COCONUT", "Onion", "Potato", "Tomato")
    private val paymentModes = listOf("Credit", "CASH", "Gpay / UPI")

    private var selectedDateStr: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = "Sales Entry"
        buildUi()

        val cal = Calendar.getInstance()
        val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
        selectedDateStr = sdf.format(cal.time)
        etSaleDate.setText(selectedDateStr)

        etSaleDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, y, m, d ->
                    cal.set(y, m, d)
                    selectedDateStr = sdf.format(cal.time)
                    etSaleDate.setText(selectedDateStr)
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        loadCustomers()
        loadStockBatches()
        generateNextBillNo()
        refreshGrid()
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

    private fun makeFieldLabel(text: String): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E293B"))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 0, 0, 4)
            layoutParams = lp
        }
    }

    private fun makeBoxEdit(hintText: String, inputFlags: Int): EditText {
        return EditText(this).apply {
            hint = hintText
            inputType = inputFlags
            textSize = 13.5f
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.WHITE)
            setPadding(12, 10, 12, 10)
        }
    }

    private fun makeTwoColRow(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 2f
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 10, 0, 0)
            layoutParams = lp
        }
    }

    private fun makeColBox(isRight: Boolean): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (isRight) setMargins(6, 0, 0, 0) else setMargins(0, 0, 6, 0)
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

        val mainCard = LinearLayout(this)
        mainCard.orientation = LinearLayout.VERTICAL
        mainCard.setBackgroundColor(Color.WHITE)
        mainCard.setPadding(16, 16, 16, 18)
        root.addView(mainCard)

        val tvHeader = TextView(this).apply {
            text = "SALES BILL ENTRY FORM"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D47A1"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 12)
        }
        mainCard.addView(tvHeader)

        // Top action row (+ NEW BILL / CLEAR BILL)
        val topBtnRow = makeTwoColRow()
        val btnNewBill = Button(this).apply {
            text = "+ NEW BILL"
            setBackgroundColor(Color.parseColor("#1565C0"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, 6, 0)
            }
            setOnClickListener { resetFormForNewBill() }
        }
        val btnClearItems = Button(this).apply {
            text = "CLEAR ITEMS"
            setBackgroundColor(Color.parseColor("#607D8B"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(6, 0, 0, 0)
            }
            setOnClickListener {
                cartItems.clear()
                refreshGrid()
            }
        }
        topBtnRow.addView(btnNewBill)
        topBtnRow.addView(btnClearItems)
        mainCard.addView(topBtnRow)

        // Row 1: 1. Sale Date | 2. Select Item
        val row1 = makeTwoColRow()
        val col1Left = makeColBox(false)
        col1Left.addView(makeFieldLabel("1. Sale Date *"))
        etSaleDate = makeBoxEdit("dd-MM-yyyy", InputType.TYPE_CLASS_TEXT).apply {
            isFocusable = false
            isClickable = true
        }
        col1Left.addView(etSaleDate)

        val col1Right = makeColBox(true)
        col1Right.addView(makeFieldLabel("2. Select Item *"))
        spItem = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SalesActivity,
                android.R.layout.simple_spinner_dropdown_item,
                itemOptions
            )
            setBackgroundColor(Color.parseColor("#F8FAFC"))
        }
        col1Right.addView(spItem)
        row1.addView(col1Left)
        row1.addView(col1Right)
        mainCard.addView(row1)

        // Row 2: 3. Customer (Typeahead pop-up) | 4. Payment Mode
        val row2 = makeTwoColRow()
        val col2Left = makeColBox(false)
        col2Left.addView(makeFieldLabel("3. Customer Name *"))
        actvCustomer = AutoCompleteTextView(this).apply {
            hint = "Type customer..."
            threshold = 1
            textSize = 13.5f
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.WHITE)
            setPadding(12, 10, 12, 10)
            setOnClickListener { showDropDown() }
            setOnItemClickListener { parent, _, position, _ ->
                val picked = parent.getItemAtPosition(position)?.toString() ?: ""
                setText(picked)
                setSelection(picked.length)
            }
        }
        col2Left.addView(actvCustomer)

        val col2Right = makeColBox(true)
        col2Right.addView(makeFieldLabel("4. Payment Mode *"))
        spPaymentMode = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SalesActivity,
                android.R.layout.simple_spinner_dropdown_item,
                paymentModes
            )
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    val mode = paymentModes[position]
                    if (mode.equals("CASH", ignoreCase = true)) {
                        llCashPersonBox.visibility = View.VISIBLE
                    } else {
                        llCashPersonBox.visibility = View.GONE
                        etCashPerson.setText("")
                    }
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        col2Right.addView(spPaymentMode)
        row2.addView(col2Left)
        row2.addView(col2Right)
        mainCard.addView(row2)

        // Cash Person Name Box (shown only when Payment Mode == CASH; saved ONLY in cashPersonName)
        llCashPersonBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor(Color.parseColor("#FFF8E1"))
            setPadding(12, 10, 12, 10)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 8, 0, 0)
            layoutParams = lp
        }
        llCashPersonBox.addView(makeFieldLabel("Cash Person Name (Saved separately, not in Customer Name)"))
        etCashPerson = makeBoxEdit("Enter cash person name", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        llCashPersonBox.addView(etCashPerson)
        mainCard.addView(llCashPersonBox)

        // Row 3: Bill No | Stock Batch
        val row3 = makeTwoColRow()
        val col3Left = makeColBox(false)
        col3Left.addView(makeFieldLabel("Bill No"))
        etBillNo = makeBoxEdit("SAL-229", InputType.TYPE_CLASS_TEXT)
        col3Left.addView(etBillNo)

        val col3Right = makeColBox(true)
        col3Right.addView(makeFieldLabel("Stock Batch"))
        spStockBatch = Spinner(this).apply {
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    updateBatchInfo(position)
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        col3Right.addView(spStockBatch)
        row3.addView(col3Left)
        row3.addView(col3Right)
        mainCard.addView(row3)

        tvTotalStockKgs = TextView(this).apply {
            text = "Total Stock KGs: 0"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D47A1"))
            setBackgroundColor(Color.parseColor("#E3F2FD"))
            setPadding(12, 8, 12, 8)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 8, 0, 0)
            layoutParams = lp
        }
        mainCard.addView(tvTotalStockKgs)

        // Item Entry Box
        val itemBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F1F5F9"))
            setPadding(12, 12, 12, 12)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 12, 0, 0)
            layoutParams = lp
        }

        val bagRow = makeTwoColRow().apply { topMargin = 0 }
        val bagLeft = makeColBox(false)
        bagLeft.addView(makeFieldLabel("No. of Bags"))
        etBags = makeBoxEdit("0", InputType.TYPE_CLASS_NUMBER).apply { setText("0") }
        bagLeft.addView(etBags)

        val bagRight = makeColBox(true)
        bagRight.addView(makeFieldLabel("Bag Charge / Bag (Rs)"))
        etBagCharge = makeBoxEdit("0", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply { setText("0") }
        bagRight.addView(etBagCharge)
        bagRow.addView(bagLeft)
        bagRow.addView(bagRight)
        itemBox.addView(bagRow)

        val qtyRow = makeTwoColRow()
        val qtyLeft = makeColBox(false)
        qtyLeft.addView(makeFieldLabel("Sale Kgs *"))
        etSaleKgs = makeBoxEdit("0.0 Kgs", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        qtyLeft.addView(etSaleKgs)

        val qtyRight = makeColBox(true)
        qtyRight.addView(makeFieldLabel("Rate / Kg (Rs) *"))
        etRatePerKg = makeBoxEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        qtyRight.addView(etRatePerKg)
        qtyRow.addView(qtyLeft)
        qtyRow.addView(qtyRight)
        itemBox.addView(qtyRow)

        val btnAddItem = Button(this).apply {
            text = "+ ADD ITEM TO SALES BILL"
            setBackgroundColor(Color.parseColor("#1976D2"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 12.5f
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 12, 0, 0)
            layoutParams = lp
            setOnClickListener { addItemToCart() }
        }
        itemBox.addView(btnAddItem)
        mainCard.addView(itemBox)

        // Added Items Grid
        val tvGridTitle = TextView(this).apply {
            text = "ADDED ITEMS GRID"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D47A1"))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 14, 0, 6)
            layoutParams = lp
        }
        mainCard.addView(tvGridTitle)

        val gridHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#0D47A1"))
            setPadding(8, 8, 8, 8)
        }
        for (colTitle in listOf("Item", "Kgs", "Rate", "Amount")) {
            gridHeader.addView(TextView(this).apply {
                text = colTitle
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        }
        mainCard.addView(gridHeader)

        llGridRows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#FAFAFA"))
            setPadding(8, 6, 8, 6)
        }
        mainCard.addView(llGridRows)

        tvGrandTotal = TextView(this).apply {
            text = "Grand Total: Rs. 0.00"
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D47A1"))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 10, 0, 10)
            layoutParams = lp
        }
        mainCard.addView(tvGrandTotal)

        val btnSubmitSale = Button(this).apply {
            text = "SUBMIT SALE"
            setBackgroundColor(Color.parseColor("#0D47A1"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 13.5f
            setPadding(0, 14, 0, 14)
            setOnClickListener { submitSale() }
        }
        mainCard.addView(btnSubmitSale)

        etSaleKgs.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {}
        })

        setContentView(scroll)
    }

    private fun updateBatchInfo(position: Int) {
        if (position in batchList.indices) {
            val b = batchList[position]
            tvTotalStockKgs.text = "Total Stock KGs: ${fmtKgs(b.totalKgs)} KGs"
            if (b.defaultRate > 0.0 && etRatePerKg.text.toString().trim().isEmpty()) {
                etRatePerKg.setText(fmt(b.defaultRate))
            }
        } else {
            tvTotalStockKgs.text = "Total Stock KGs: 0 KGs"
        }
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
            val adapter = ArrayAdapter(
                this,
                android.R.layout.simple_dropdown_item_1line,
                customerNames
            )
            actvCustomer.setAdapter(adapter)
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
            spStockBatch.adapter = ArrayAdapter(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                labels
            )
            if (batchList.isNotEmpty()) {
                updateBatchInfo(0)
            } else {
                tvTotalStockKgs.text = "Total Stock KGs: 0 KGs (No Stock)"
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

    private fun addItemToCart() {
        val kgs = etSaleKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val rate = etRatePerKg.text.toString().trim().toDoubleOrNull() ?: 0.0
        if (kgs <= 0.0 || rate <= 0.0) {
            Toast.makeText(this, "Enter valid Sale Kgs and Rate", Toast.LENGTH_SHORT).show()
            return
        }

        val bags = etBags.text.toString().trim().toIntOrNull() ?: 0
        val bagCharge = etBagCharge.text.toString().trim().toDoubleOrNull() ?: 0.0
        val selectedBatch = if (spStockBatch.selectedItemPosition in batchList.indices) {
            batchList[spStockBatch.selectedItemPosition]
        } else null

        val itemName = selectedBatch?.itemName ?: (spItem.selectedItem?.toString() ?: "COCONUT")
        val amount = (kgs * rate) + (bags * bagCharge)

        cartItems.add(
            SaleLineItem(
                itemName = itemName,
                batchId = selectedBatch?.id ?: "",
                bags = bags,
                bagCharge = bagCharge,
                kgs = kgs,
                rate = rate,
                amount = amount
            )
        )

        etSaleKgs.setText("")
        etBags.setText("0")
        refreshGrid()
    }

    private fun refreshGrid() {
        llGridRows.removeAllViews()
        var grandTotal = 0.0

        if (cartItems.isEmpty()) {
            llGridRows.addView(TextView(this).apply {
                text = "No items added yet."
                textSize = 12.5f
                setTextColor(Color.GRAY)
                setPadding(4, 6, 4, 6)
            })
        } else {
            for (item in cartItems) {
                grandTotal += item.amount
                val r = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(4, 6, 4, 6)
                }
                r.addView(TextView(this).apply {
                    text = item.itemName
                    textSize = 12.5f
                    setTextColor(Color.BLACK)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                r.addView(TextView(this).apply {
                    text = fmtKgs(item.kgs)
                    textSize = 12.5f
                    setTextColor(Color.BLACK)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                r.addView(TextView(this).apply {
                    text = fmt(item.rate)
                    textSize = 12.5f
                    setTextColor(Color.BLACK)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                r.addView(TextView(this).apply {
                    text = fmt(item.amount)
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#1B5E20"))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                llGridRows.addView(r)
            }
        }

        tvGrandTotal.text = "Grand Total: Rs. ${fmt(grandTotal)}"
    }

    private fun submitSale() {
        val customer = actvCustomer.text.toString().trim()
        if (customer.isEmpty()) {
            Toast.makeText(this, "Please type/select customer name", Toast.LENGTH_SHORT).show()
            return
        }

        // If user entered Sale Kgs & Rate directly without clicking "+ ADD ITEM", include it automatically
        if (cartItems.isEmpty()) {
            val kgs = etSaleKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
            val rate = etRatePerKg.text.toString().trim().toDoubleOrNull() ?: 0.0
            if (kgs > 0.0 && rate > 0.0) {
                addItemToCart()
            }
        }

        if (cartItems.isEmpty()) {
            Toast.makeText(this, "Please add at least one item", Toast.LENGTH_SHORT).show()
            return
        }

        val paymentMode = spPaymentMode.selectedItem?.toString() ?: "Credit"
        // Cash person name is stored ONLY in cashPersonName; NEVER mixed into customerName/name
        val cashPerson = if (paymentMode.equals("CASH", ignoreCase = true)) {
            etCashPerson.text.toString().trim()
        } else {
            ""
        }

        val totalKgs = cartItems.sumOf { it.kgs }
        val totalBags = cartItems.sumOf { it.bags }
        val totalBagCharges = cartItems.sumOf { it.bags * it.bagCharge }
        val grandTotal = cartItems.sumOf { it.amount }
        val avgRate = if (totalKgs > 0.0) (grandTotal - totalBagCharges) / totalKgs else 0.0

        val cashAmt = if (paymentMode.equals("CASH", ignoreCase = true)) grandTotal else 0.0
        val gpayAmt = if (paymentMode.contains("Gpay", ignoreCase = true)) grandTotal else 0.0
        val creditAmt = if (paymentMode.equals("Credit", ignoreCase = true)) grandTotal else 0.0

        val firstItem = cartItems.first()
        val saleDoc = hashMapOf<String, Any>(
            "date" to selectedDateStr,
            "billNo" to etBillNo.text.toString().trim(),
            "customerName" to customer,
            "name" to customer,
            "cashPersonName" to cashPerson,
            "personName" to cashPerson,
            "itemName" to firstItem.itemName,
            "stockId" to (firstItem.batchId.ifEmpty { "sto-25-0" }),
            "bags" to totalBags,
            "bagCharges" to totalBagCharges,
            "qtyKgs" to totalKgs,
            "netKgs" to totalKgs,
            "rate" to avgRate,
            "amount" to grandTotal,
            "grandTotal" to grandTotal,
            "cash" to cashAmt,
            "gpay" to gpayAmt,
            "credit" to creditAmt,
            "paymentMode" to paymentMode,
            "createdAt" to System.currentTimeMillis()
        )

        db.collection("sales").add(saleDoc).addOnSuccessListener {
            for (line in cartItems) {
                if (line.batchId.isNotEmpty()) {
                    val matchedBatch = batchList.firstOrNull { it.id == line.batchId }
                    if (matchedBatch != null) {
                        val newTotal = (matchedBatch.totalKgs - line.kgs).coerceAtLeast(0.0)
                        val newNet = (matchedBatch.netKgs - line.kgs).coerceAtLeast(0.0)
                        db.collection("stock_batches").document(line.batchId).update(
                            mapOf(
                                "totalKgs" to newTotal,
                                "kgs" to newTotal,
                                "netKgs" to newNet
                            )
                        )
                    }
                }
            }

            Toast.makeText(this, "Sale submitted for $customer", Toast.LENGTH_SHORT).show()
            resetFormForNewBill()
            loadStockBatches()
        }.addOnFailureListener { e ->
            Toast.makeText(this, "Error saving sale: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun resetFormForNewBill() {
        actvCustomer.setText("")
        etCashPerson.setText("")
        etSaleKgs.setText("")
        etRatePerKg.setText("")
        etBags.setText("0")
        etBagCharge.setText("0")
        cartItems.clear()
        refreshGrid()
        generateNextBillNo()
    }
}
