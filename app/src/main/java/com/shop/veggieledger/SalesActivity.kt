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
import android.widget.HorizontalScrollView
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

    // Tab switching
    private lateinit var btnTabNewItem: Button
    private lateinit var btnTabEditItem: Button
    private lateinit var llNewItemTab: LinearLayout
    private lateinit var llEditItemTab: LinearLayout

    // NEW ITEM views
    private lateinit var etDate: EditText
    private lateinit var spItem: Spinner
    private lateinit var etBillNo: EditText
    private lateinit var actvCustomer: AutoCompleteTextView
    private lateinit var spStockId: Spinner
    private lateinit var tvStockTotalInfo: TextView
    private lateinit var etKgs: EditText
    private lateinit var etRate: EditText
    private lateinit var etAmount: EditText
    private lateinit var spPaymentMode: Spinner
    private lateinit var llCashPersonBox: LinearLayout
    private lateinit var etCashPersonName: EditText
    private lateinit var etCashAmt: EditText
    private lateinit var etGpayAmt: EditText
    private lateinit var etCreditAmt: EditText
    private lateinit var llGridViewRows: LinearLayout
    private lateinit var tvGrandTotal: TextView

    // EDIT ITEM views
    private lateinit var spSavedSales: Spinner
    private lateinit var etEditBillNo: EditText
    private lateinit var etEditCustomer: EditText
    private lateinit var etEditItem: EditText
    private lateinit var etEditKgs: EditText
    private lateinit var etEditRate: EditText
    private lateinit var etEditAmount: EditText
    private lateinit var spEditPaymentMode: Spinner
    private lateinit var etEditCashPerson: EditText
    private lateinit var etEditCash: EditText
    private lateinit var etEditGpay: EditText
    private lateinit var etEditCredit: EditText

    data class BatchEntry(
        val id: String,
        val label: String,
        val itemName: String,
        val totalKgs: Double,
        val netKgs: Double,
        val defaultRate: Double
    )

    data class GridSaleItem(
        var itemName: String,
        var stockId: String,
        var kgs: Double,
        var rate: Double,
        var amount: Double,
        var paymentMode: String,
        var cashPersonName: String,
        var cash: Double,
        var gpay: Double,
        var credit: Double
    )

    data class SavedSaleDoc(
        val docId: String,
        val label: String,
        val billNo: String,
        val customerName: String,
        val itemName: String,
        val kgs: Double,
        val rate: Double,
        val amount: Double,
        val paymentMode: String,
        val cashPersonName: String,
        val cash: Double,
        val gpay: Double,
        val credit: Double
    )

    private val customerNames = ArrayList<String>()
    private val batchList = ArrayList<BatchEntry>()
    private val gridItems = ArrayList<GridSaleItem>()
    private val savedSalesList = ArrayList<SavedSaleDoc>()

    private val itemOptions = listOf("COCONUT", "Onion", "Potato", "Tomato")
    private val paymentModes = listOf("CASH", "Gpay / UPI", "Credit")

    private var selectedDateStr: String = ""
    private var editingGridIndex: Int = -1
    private var isAutoFillingAmounts: Boolean = false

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

        switchTab(isNewItem = true)
        loadCustomers()
        loadStockBatches()
        generateNextBillNo()
        refreshGridView()
        loadSavedSalesForEdit()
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

    private fun switchTab(isNewItem: Boolean) {
        if (isNewItem) {
            llNewItemTab.visibility = View.VISIBLE
            llEditItemTab.visibility = View.GONE
            btnTabNewItem.setBackgroundColor(Color.parseColor("#0D47A1"))
            btnTabNewItem.setTextColor(Color.WHITE)
            btnTabEditItem.setBackgroundColor(Color.parseColor("#CFD8DC"))
            btnTabEditItem.setTextColor(Color.parseColor("#263238"))
        } else {
            llNewItemTab.visibility = View.GONE
            llEditItemTab.visibility = View.VISIBLE
            btnTabEditItem.setBackgroundColor(Color.parseColor("#0D47A1"))
            btnTabEditItem.setTextColor(Color.WHITE)
            btnTabNewItem.setBackgroundColor(Color.parseColor("#CFD8DC"))
            btnTabNewItem.setTextColor(Color.parseColor("#263238"))
            loadSavedSalesForEdit()
        }
    }

    private fun makeLabel(text: String): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E293B"))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 8, 0, 3)
            layoutParams = lp
        }
    }

    private fun makeInput(hintText: String, inputFlags: Int): EditText {
        return EditText(this).apply {
            hint = hintText
            inputType = inputFlags
            textSize = 13.5f
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.WHITE)
            setPadding(12, 9, 12, 9)
        }
    }

    private fun buildUi() {
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.parseColor("#ECEFF1"))
        scroll.setPadding(12, 12, 12, 24)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        scroll.addView(root)

        // 2 Tabs Header: NEW ITEM | EDIT ITEM
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 2f
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 0, 0, 10)
            layoutParams = lp
        }

        btnTabNewItem = Button(this).apply {
            text = "NEW ITEM"
            setTypeface(null, Typeface.BOLD)
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, 4, 0)
            }
            setOnClickListener { switchTab(true) }
        }

        btnTabEditItem = Button(this).apply {
            text = "EDIT ITEM"
            setTypeface(null, Typeface.BOLD)
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(4, 0, 0, 0)
            }
            setOnClickListener { switchTab(false) }
        }

        tabBar.addView(btnTabNewItem)
        tabBar.addView(btnTabEditItem)
        root.addView(tabBar)

        // ============================================================
        // TAB 1: NEW ITEM
        // ============================================================
        llNewItemTab = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(14, 14, 14, 18)
        }
        root.addView(llNewItemTab)

        llNewItemTab.addView(makeLabel("Date"))
        etDate = makeInput("dd-MM-yyyy", InputType.TYPE_CLASS_TEXT).apply {
            isFocusable = false
            isClickable = true
        }
        llNewItemTab.addView(etDate)

        llNewItemTab.addView(makeLabel("Select Item"))
        spItem = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SalesActivity,
                android.R.layout.simple_spinner_dropdown_item,
                itemOptions
            )
            setBackgroundColor(Color.parseColor("#F8FAFC"))
        }
        llNewItemTab.addView(spItem)

        llNewItemTab.addView(makeLabel("Bill No"))
        etBillNo = makeInput("SAL-229", InputType.TYPE_CLASS_TEXT)
        llNewItemTab.addView(etBillNo)

        llNewItemTab.addView(makeLabel("Customer Name (Type to Pop-up)"))
        actvCustomer = AutoCompleteTextView(this).apply {
            hint = "Type customer name..."
            threshold = 1
            textSize = 13.5f
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.WHITE)
            setPadding(12, 9, 12, 9)
            setOnClickListener { showDropDown() }
            setOnItemClickListener { parent, _, position, _ ->
                val picked = parent.getItemAtPosition(position)?.toString() ?: ""
                setText(picked)
                setSelection(picked.length)
            }
        }
        llNewItemTab.addView(actvCustomer)

        llNewItemTab.addView(makeLabel("Select Stock ID"))
        spStockId = Spinner(this).apply {
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    updateStockInfo(position)
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        llNewItemTab.addView(spStockId)

        tvStockTotalInfo = TextView(this).apply {
            text = "Total Stock: 0 KGs"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D47A1"))
            setBackgroundColor(Color.parseColor("#E3F2FD"))
            setPadding(10, 7, 10, 7)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 6, 0, 2)
            layoutParams = lp
        }
        llNewItemTab.addView(tvStockTotalInfo)

        llNewItemTab.addView(makeLabel("Type KGs"))
        etKgs = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        llNewItemTab.addView(etKgs)

        llNewItemTab.addView(makeLabel("Type Rate"))
        etRate = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        llNewItemTab.addView(etRate)

        llNewItemTab.addView(makeLabel("Amount"))
        etAmount = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            setText("0.00")
        }
        llNewItemTab.addView(etAmount)

        llNewItemTab.addView(makeLabel("Payment Mode"))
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
                        etCashPersonName.setText("")
                    }
                    syncPaymentBoxesWithMode()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        llNewItemTab.addView(spPaymentMode)

        // Cash Person Name box (saved ONLY in cashPersonName field, NEVER in customerName)
        llCashPersonBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#FFF8E1"))
            setPadding(10, 8, 10, 10)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 6, 0, 2)
            layoutParams = lp
        }
        llCashPersonBox.addView(makeLabel("Cash Person Name (Saved in separate field)"))
        etCashPersonName = makeInput("Enter person name", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        llCashPersonBox.addView(etCashPersonName)
        llNewItemTab.addView(llCashPersonBox)

        // Cash, GPay, Credit fields (each goes to its own exact field: cash -> cash, gpay -> gpay, credit -> credit)
        llNewItemTab.addView(makeLabel("Cash"))
        etCashAmt = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            setText("0.00")
        }
        llNewItemTab.addView(etCashAmt)

        llNewItemTab.addView(makeLabel("GPay"))
        etGpayAmt = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            setText("0.00")
        }
        llNewItemTab.addView(etGpayAmt)

        llNewItemTab.addView(makeLabel("Credit"))
        etCreditAmt = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            setText("0.00")
        }
        llNewItemTab.addView(etCreditAmt)

        val kgsRateWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val kgs = etKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
                val rate = etRate.text.toString().trim().toDoubleOrNull() ?: 0.0
                val amt = kgs * rate
                isAutoFillingAmounts = true
                etAmount.setText(fmt(amt))
                applyModeAllocation(amt)
                isAutoFillingAmounts = false
            }
            override fun afterTextChanged(s: Editable?) {}
        }
        etKgs.addTextChangedListener(kgsRateWatcher)
        etRate.addTextChangedListener(kgsRateWatcher)

        etAmount.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (isAutoFillingAmounts) return
                val amt = etAmount.text.toString().trim().toDoubleOrNull() ?: 0.0
                isAutoFillingAmounts = true
                applyModeAllocation(amt)
                isAutoFillingAmounts = false
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        val btnAddToGrid = Button(this).apply {
            text = "ADD ITEM TO GRIDVIEW"
            setBackgroundColor(Color.parseColor("#1565C0"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 13f
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 12, 0, 8)
            layoutParams = lp
            setOnClickListener { addOrUpdateGridItem() }
        }
        llNewItemTab.addView(btnAddToGrid)

        // GRIDVIEW section
        val tvGridHeading = TextView(this).apply {
            text = "GRIDVIEW"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D47A1"))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 8, 0, 4)
            layoutParams = lp
        }
        llNewItemTab.addView(tvGridHeading)

        val hScroll = HorizontalScrollView(this)
        val gridContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            setPadding(6, 6, 6, 6)
        }

        val gridHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#0D47A1"))
            setPadding(8, 8, 8, 8)
        }
        val headers = listOf("Item", "KGs", "Rate", "Amt", "Cash", "GPay", "Credit", "Edit", "Del")
        for (h in headers) {
            gridHeader.addView(TextView(this).apply {
                text = h
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setPadding(6, 0, 6, 0)
                minWidth = if (h == "Item") 110 else 72
            })
        }
        gridContainer.addView(gridHeader)

        llGridViewRows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        gridContainer.addView(llGridViewRows)
        hScroll.addView(gridContainer)
        llNewItemTab.addView(hScroll)

        tvGrandTotal = TextView(this).apply {
            text = "Grand Total: Rs. 0.00"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1B5E20"))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 10, 0, 10)
            layoutParams = lp
        }
        llNewItemTab.addView(tvGrandTotal)

        val btnSubmitSale = Button(this).apply {
            text = "SUBMIT SALE"
            setBackgroundColor(Color.parseColor("#1B5E20"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 14f
            setPadding(0, 12, 0, 12)
            setOnClickListener { submitSale() }
        }
        llNewItemTab.addView(btnSubmitSale)

        // ============================================================
        // TAB 2: EDIT ITEM
        // ============================================================
        llEditItemTab = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor(Color.WHITE)
            setPadding(14, 14, 14, 18)
        }
        root.addView(llEditItemTab)

        llEditItemTab.addView(makeLabel("Select Saved Sale Bill"))
        spSavedSales = Spinner(this).apply {
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    populateEditSaleFields(position)
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        llEditItemTab.addView(spSavedSales)

        llEditItemTab.addView(makeLabel("Bill No"))
        etEditBillNo = makeInput("Bill No", InputType.TYPE_CLASS_TEXT)
        llEditItemTab.addView(etEditBillNo)

        llEditItemTab.addView(makeLabel("Customer Name"))
        etEditCustomer = makeInput("Customer Name", InputType.TYPE_CLASS_TEXT)
        llEditItemTab.addView(etEditCustomer)

        llEditItemTab.addView(makeLabel("Item Name"))
        etEditItem = makeInput("Item Name", InputType.TYPE_CLASS_TEXT)
        llEditItemTab.addView(etEditItem)

        llEditItemTab.addView(makeLabel("KGs"))
        etEditKgs = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        llEditItemTab.addView(etEditKgs)

        llEditItemTab.addView(makeLabel("Rate"))
        etEditRate = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        llEditItemTab.addView(etEditRate)

        llEditItemTab.addView(makeLabel("Amount"))
        etEditAmount = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        llEditItemTab.addView(etEditAmount)

        llEditItemTab.addView(makeLabel("Payment Mode"))
        spEditPaymentMode = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SalesActivity,
                android.R.layout.simple_spinner_dropdown_item,
                paymentModes
            )
            setBackgroundColor(Color.parseColor("#F8FAFC"))
        }
        llEditItemTab.addView(spEditPaymentMode)

        llEditItemTab.addView(makeLabel("Cash Person Name"))
        etEditCashPerson = makeInput("Cash Person Name", InputType.TYPE_CLASS_TEXT)
        llEditItemTab.addView(etEditCashPerson)

        llEditItemTab.addView(makeLabel("Cash"))
        etEditCash = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        llEditItemTab.addView(etEditCash)

        llEditItemTab.addView(makeLabel("GPay"))
        etEditGpay = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        llEditItemTab.addView(etEditGpay)

        llEditItemTab.addView(makeLabel("Credit"))
        etEditCredit = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        llEditItemTab.addView(etEditCredit)

        val btnUpdateSavedSale = Button(this).apply {
            text = "UPDATE SAVED SALE"
            setBackgroundColor(Color.parseColor("#0D47A1"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 13.5f
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 14, 0, 0)
            layoutParams = lp
            setOnClickListener { updateSavedSaleInFirestore() }
        }
        llEditItemTab.addView(btnUpdateSavedSale)

        setContentView(scroll)
    }

    private fun syncPaymentBoxesWithMode() {
        val amt = etAmount.text.toString().trim().toDoubleOrNull() ?: 0.0
        isAutoFillingAmounts = true
        applyModeAllocation(amt)
        isAutoFillingAmounts = false
    }

    // Ensures Cash goes strictly to cash, GPay strictly to gpay, Credit strictly to credit
    private fun applyModeAllocation(amt: Double) {
        val mode = spPaymentMode.selectedItem?.toString() ?: "CASH"
        when {
            mode.equals("CASH", ignoreCase = true) -> {
                etCashAmt.setText(fmt(amt))
                etGpayAmt.setText("0.00")
                etCreditAmt.setText("0.00")
            }
            mode.contains("Gpay", ignoreCase = true) -> {
                etGpayAmt.setText(fmt(amt))
                etCashAmt.setText("0.00")
                etCreditAmt.setText("0.00")
            }
            else -> {
                etCreditAmt.setText(fmt(amt))
                etCashAmt.setText("0.00")
                etGpayAmt.setText("0.00")
            }
        }
    }

    private fun updateStockInfo(position: Int) {
        if (position in batchList.indices) {
            val b = batchList[position]
            tvStockTotalInfo.text = "Total Stock: ${fmtKgs(b.totalKgs)} KGs"
            if (b.defaultRate > 0.0 && etRate.text.toString().trim().isEmpty()) {
                etRate.setText(fmt(b.defaultRate))
            }
        } else {
            tvStockTotalInfo.text = "Total Stock: 0 KGs"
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
            spStockId.adapter = ArrayAdapter(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                labels
            )
            if (batchList.isNotEmpty()) {
                updateStockInfo(0)
            } else {
                tvStockTotalInfo.text = "Total Stock: 0 KGs (No Stock Available)"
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

    private fun addOrUpdateGridItem() {
        val kgs = etKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val rate = etRate.text.toString().trim().toDoubleOrNull() ?: 0.0
        val enteredAmt = etAmount.text.toString().trim().toDoubleOrNull() ?: 0.0
        val amount = if (enteredAmt > 0.0) enteredAmt else (kgs * rate)

        if (kgs <= 0.0 || amount <= 0.0) {
            Toast.makeText(this, "Enter valid KGs, Rate / Amount", Toast.LENGTH_SHORT).show()
            return
        }

        val selectedBatch = if (spStockId.selectedItemPosition in batchList.indices) {
            batchList[spStockId.selectedItemPosition]
        } else null

        val itemName = selectedBatch?.itemName ?: (spItem.selectedItem?.toString() ?: "COCONUT")
        val paymentMode = spPaymentMode.selectedItem?.toString() ?: "CASH"
        val cashPerson = if (paymentMode.equals("CASH", ignoreCase = true)) {
            etCashPersonName.text.toString().trim()
        } else {
            ""
        }

        // Preserve exact independent values entered in Cash, GPay, Credit boxes
        val cashVal = etCashAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        val gpayVal = etGpayAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        val creditVal = etCreditAmt.text.toString().trim().toDoubleOrNull() ?: 0.0

        val itemObj = GridSaleItem(
            itemName = itemName,
            stockId = selectedBatch?.id ?: "",
            kgs = kgs,
            rate = rate,
            amount = amount,
            paymentMode = paymentMode,
            cashPersonName = cashPerson,
            cash = cashVal,
            gpay = gpayVal,
            credit = creditVal
        )

        if (editingGridIndex in gridItems.indices) {
            gridItems[editingGridIndex] = itemObj
            editingGridIndex = -1
        } else {
            gridItems.add(itemObj)
        }

        etKgs.setText("")
        etRate.setText("")
        etAmount.setText("0.00")
        etCashAmt.setText("0.00")
        etGpayAmt.setText("0.00")
        etCreditAmt.setText("0.00")
        refreshGridView()
    }

    private fun refreshGridView() {
        llGridViewRows.removeAllViews()
        var grandTotal = 0.0

        if (gridItems.isEmpty()) {
            llGridViewRows.addView(TextView(this).apply {
                text = "No items in GRIDVIEW yet."
                textSize = 12f
                setTextColor(Color.GRAY)
                setPadding(6, 8, 6, 8)
            })
        } else {
            gridItems.forEachIndexed { idx, rowItem ->
                grandTotal += rowItem.amount
                val rowLayout = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundColor(if (idx % 2 == 0) Color.WHITE else Color.parseColor("#F1F5F9"))
                    setPadding(6, 6, 6, 6)
                }

                fun cell(text: String, bold: Boolean = false, colorHex: String = "#000000", w: Int = 72): TextView {
                    return TextView(this).apply {
                        this.text = text
                        textSize = 11.5f
                        if (bold) setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor(colorHex))
                        setPadding(6, 0, 6, 0)
                        minWidth = w
                    }
                }

                rowLayout.addView(cell(rowItem.itemName, true, "#0D47A1", 110))
                rowLayout.addView(cell(fmtKgs(rowItem.kgs)))
                rowLayout.addView(cell(fmt(rowItem.rate)))
                rowLayout.addView(cell(fmt(rowItem.amount), true, "#1B5E20"))
                rowLayout.addView(cell(fmt(rowItem.cash)))
                rowLayout.addView(cell(fmt(rowItem.gpay)))
                rowLayout.addView(cell(fmt(rowItem.credit)))

                val btnEdit = Button(this).apply {
                    text = "EDIT"
                    textSize = 10.5f
                    setBackgroundColor(Color.parseColor("#1976D2"))
                    setTextColor(Color.WHITE)
                    setOnClickListener {
                        editingGridIndex = idx
                        etKgs.setText(fmtKgs(rowItem.kgs))
                        etRate.setText(fmt(rowItem.rate))
                        etAmount.setText(fmt(rowItem.amount))
                        etCashPersonName.setText(rowItem.cashPersonName)
                        etCashAmt.setText(fmt(rowItem.cash))
                        etGpayAmt.setText(fmt(rowItem.gpay))
                        etCreditAmt.setText(fmt(rowItem.credit))
                        val modeIdx = paymentModes.indexOfFirst { it.equals(rowItem.paymentMode, true) }
                        if (modeIdx >= 0) spPaymentMode.setSelection(modeIdx)
                        Toast.makeText(this@SalesActivity, "Loaded row ${idx + 1} for edit", Toast.LENGTH_SHORT).show()
                    }
                }

                val btnDel = Button(this).apply {
                    text = "DEL"
                    textSize = 10.5f
                    setBackgroundColor(Color.parseColor("#C62828"))
                    setTextColor(Color.WHITE)
                    setOnClickListener {
                        gridItems.removeAt(idx)
                        if (editingGridIndex == idx) editingGridIndex = -1
                        refreshGridView()
                    }
                }

                rowLayout.addView(btnEdit)
                rowLayout.addView(btnDel)
                llGridViewRows.addView(rowLayout)
            }
        }

        tvGrandTotal.text = "Grand Total: Rs. ${fmt(grandTotal)}"
    }

    private fun submitSale() {
        val customer = actvCustomer.text.toString().trim()
        if (customer.isEmpty()) {
            Toast.makeText(this, "Please enter Customer Name", Toast.LENGTH_SHORT).show()
            return
        }

        if (gridItems.isEmpty()) {
            addOrUpdateGridItem()
        }
        if (gridItems.isEmpty()) {
            Toast.makeText(this, "Please add at least one item to GRIDVIEW", Toast.LENGTH_SHORT).show()
            return
        }

        val totalKgs = gridItems.sumOf { it.kgs }
        val grandTotal = gridItems.sumOf { it.amount }
        val avgRate = if (totalKgs > 0.0) grandTotal / totalKgs else 0.0

        val totalCash = gridItems.sumOf { it.cash }
        val totalGpay = gridItems.sumOf { it.gpay }
        val totalCredit = gridItems.sumOf { it.credit }

        val firstItem = gridItems.first()
        val cashPersonFinal = gridItems.firstOrNull { it.cashPersonName.isNotEmpty() }?.cashPersonName
            ?: etCashPersonName.text.toString().trim()

        val saleDoc = hashMapOf<String, Any>(
            "date" to selectedDateStr,
            "billNo" to etBillNo.text.toString().trim(),
            "customerName" to customer,
            "name" to customer,
            "cashPersonName" to cashPersonFinal,
            "personName" to cashPersonFinal,
            "itemName" to firstItem.itemName,
            "stockId" to (firstItem.stockId.ifEmpty { "sto-25-0" }),
            "bags" to 0,
            "bagCharges" to 0.0,
            "qtyKgs" to totalKgs,
            "netKgs" to totalKgs,
            "rate" to avgRate,
            "amount" to grandTotal,
            "grandTotal" to grandTotal,
            "cash" to totalCash,
            "gpay" to totalGpay,
            "credit" to totalCredit,
            "paymentMode" to firstItem.paymentMode,
            "createdAt" to System.currentTimeMillis()
        )

        db.collection("sales").add(saleDoc).addOnSuccessListener {
            for (line in gridItems) {
                if (line.stockId.isNotEmpty()) {
                    val matchedBatch = batchList.firstOrNull { it.id == line.stockId }
                    if (matchedBatch != null) {
                        val newTotal = (matchedBatch.totalKgs - line.kgs).coerceAtLeast(0.0)
                        val newNet = (matchedBatch.netKgs - line.kgs).coerceAtLeast(0.0)
                        db.collection("stock_batches").document(line.stockId).update(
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
            gridItems.clear()
            editingGridIndex = -1
            actvCustomer.setText("")
            etCashPersonName.setText("")
            refreshGridView()
            generateNextBillNo()
            loadStockBatches()
            loadSavedSalesForEdit()
        }.addOnFailureListener { e ->
            Toast.makeText(this, "Error saving sale: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun loadSavedSalesForEdit() {
        db.collection("sales").get().addOnSuccessListener { snap ->
            savedSalesList.clear()
            val labels = ArrayList<String>()
            for (doc in snap.documents) {
                val bNo = doc.getString("billNo") ?: ""
                val cust = doc.getString("customerName") ?: doc.getString("name") ?: ""
                val item = doc.getString("itemName") ?: "COCONUT"
                val kgs = safeNum(doc, "qtyKgs", "netKgs")
                val rate = safeNum(doc, "rate")
                val amt = safeNum(doc, "grandTotal", "amount")
                val mode = doc.getString("paymentMode") ?: "CASH"
                val cPerson = doc.getString("cashPersonName") ?: doc.getString("personName") ?: ""
                val cash = safeNum(doc, "cash")
                val gpay = safeNum(doc, "gpay")
                val credit = safeNum(doc, "credit")

                val lbl = "$bNo | $cust | $item (${fmt(amt)})"
                savedSalesList.add(
                    SavedSaleDoc(
                        docId = doc.id,
                        label = lbl,
                        billNo = bNo,
                        customerName = cust,
                        itemName = item,
                        kgs = kgs,
                        rate = rate,
                        amount = amt,
                        paymentMode = mode,
                        cashPersonName = cPerson,
                        cash = cash,
                        gpay = gpay,
                        credit = credit
                    )
                )
                labels.add(lbl)
            }
            spSavedSales.adapter = ArrayAdapter(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                labels
            )
            if (savedSalesList.isNotEmpty()) {
                populateEditSaleFields(0)
            }
        }
    }

    private fun populateEditSaleFields(position: Int) {
        if (position !in savedSalesList.indices) return
        val s = savedSalesList[position]
        etEditBillNo.setText(s.billNo)
        etEditCustomer.setText(s.customerName)
        etEditItem.setText(s.itemName)
        etEditKgs.setText(fmtKgs(s.kgs))
        etEditRate.setText(fmt(s.rate))
        etEditAmount.setText(fmt(s.amount))
        etEditCashPerson.setText(s.cashPersonName)
        etEditCash.setText(fmt(s.cash))
        etEditGpay.setText(fmt(s.gpay))
        etEditCredit.setText(fmt(s.credit))
        val modeIdx = paymentModes.indexOfFirst { it.equals(s.paymentMode, true) }
        if (modeIdx >= 0) spEditPaymentMode.setSelection(modeIdx)
    }

    private fun updateSavedSaleInFirestore() {
        val pos = spSavedSales.selectedItemPosition
        if (pos !in savedSalesList.indices) {
            Toast.makeText(this, "No sale selected to update", Toast.LENGTH_SHORT).show()
            return
        }
        val target = savedSalesList[pos]
        val cust = etEditCustomer.text.toString().trim()
        val item = etEditItem.text.toString().trim().ifEmpty { "COCONUT" }
        val kgs = etEditKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val rate = etEditRate.text.toString().trim().toDoubleOrNull() ?: 0.0
        val amt = etEditAmount.text.toString().trim().toDoubleOrNull() ?: (kgs * rate)
        val mode = spEditPaymentMode.selectedItem?.toString() ?: "CASH"
        val cashPerson = etEditCashPerson.text.toString().trim()
        val cash = etEditCash.text.toString().trim().toDoubleOrNull() ?: 0.0
        val gpay = etEditGpay.text.toString().trim().toDoubleOrNull() ?: 0.0
        val credit = etEditCredit.text.toString().trim().toDoubleOrNull() ?: 0.0

        val updates = mapOf<String, Any>(
            "billNo" to etEditBillNo.text.toString().trim(),
            "customerName" to cust,
            "name" to cust,
            "itemName" to item,
            "qtyKgs" to kgs,
            "netKgs" to kgs,
            "rate" to rate,
            "amount" to amt,
            "grandTotal" to amt,
            "paymentMode" to mode,
            "cashPersonName" to cashPerson,
            "personName" to cashPerson,
            "cash" to cash,
            "gpay" to gpay,
            "credit" to credit
        )

        db.collection("sales").document(target.docId).update(updates).addOnSuccessListener {
            Toast.makeText(this, "Updated sale bill ${target.billNo}", Toast.LENGTH_SHORT).show()
            loadSavedSalesForEdit()
        }.addOnFailureListener { e ->
            Toast.makeText(this, "Update failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
