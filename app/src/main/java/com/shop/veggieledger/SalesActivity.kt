package com.shop.veggieledger

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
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
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.WriteBatch
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

class SalesActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    // Tabs
    private lateinit var btnTabNewEntry: Button
    private lateinit var btnTabEdit: Button
    private lateinit var llNewEntryTab: LinearLayout
    private lateinit var llEditTab: LinearLayout

    // NEW ENTRY Views (TableLayout)
    private lateinit var etDate: EditText
    private lateinit var spItem: Spinner
    private lateinit var etBillNo: EditText
    private lateinit var actvCustomer: AutoCompleteTextView
    private lateinit var spStockId: Spinner
    private lateinit var tvStockAvailableInfo: TextView
    private lateinit var rowCoconutQuality: TableRow
    private lateinit var spCoconutQuality: Spinner
    private lateinit var tvQualityRangeHint: TextView
    private lateinit var etKgs: EditText
    private lateinit var etRate: EditText
    private lateinit var etAmount: EditText
    private lateinit var btnAddToGrid: Button

    // GridView & Total
    private lateinit var llGridViewRows: LinearLayout
    private lateinit var tvGridSummaryCount: TextView
    private lateinit var tvGridTotalAmount: TextView

    // Payment Mode & Split Payment Section (After Grid Total)
    private lateinit var spPaymentMode: Spinner
    private lateinit var llCashPersonContainer: LinearLayout
    private lateinit var etCashPersonName: EditText
    private lateinit var llCashInputBox: LinearLayout
    private lateinit var llGpayInputBox: LinearLayout
    private lateinit var llCreditInputBox: LinearLayout
    private lateinit var etCashAmt: EditText
    private lateinit var etGpayAmt: EditText
    private lateinit var etCreditAmt: EditText

    // EDIT Tab Views
    private lateinit var etEditSearchFilter: EditText
    private lateinit var spSavedSales: Spinner
    private lateinit var etEditDate: EditText
    private lateinit var etEditBillNo: EditText
    private lateinit var etEditCustomer: EditText
    private lateinit var etEditItem: EditText
    private lateinit var etEditQuality: EditText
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
        val displayCode: String,
        val itemName: String,
        val grossKgs: Double,
        val netKgs: Double,
        val availableBags: Int,
        val defaultRate: Double,
        val sortTime: Long
    )

    data class GridSaleItem(
        var itemName: String,
        var qualityCategory: String,
        var stockId: String,
        var kgs: Double,
        var rate: Double,
        var amount: Double,
        var confirmedType: String
    )

    data class SavedSaleDoc(
        val docId: String,
        val label: String,
        val dateStr: String,
        val dateSortMillis: Long,
        val billNo: String,
        val billNumSort: Int,
        val customerName: String,
        val itemName: String,
        val qualityCategory: String,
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
    private val customerPhoneMap = HashMap<String, String>()
    private val allBatches = ArrayList<BatchEntry>()
    private val filteredBatches = ArrayList<BatchEntry>()
    private val gridItems = ArrayList<GridSaleItem>()
    private val allSavedSalesList = ArrayList<SavedSaleDoc>()
    private val filteredSavedSalesList = ArrayList<SavedSaleDoc>()

    private val itemOptions = listOf("COCONUT", "Onion", "Potato", "Tomato")
    private val paymentModes = listOf("CASH", "Gpay / UPI", "Credit", "Multiple / Split")

    // Coconut Quality / Category Options (கொண்டை கருப்பு as a single combined category)
    private val coconutQualities = listOf(
        "Big Size",
        "Medium Size",
        "Podi",
        "Best Quality",
        "கொண்டை கருப்பு",
        "Damage",
        "Azhugal"
    )

    private var selectedDateStr: String = ""
    private var editingGridIndex: Int = -1
    private var isUpdatingPaymentFields: Boolean = false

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

        switchTab(isNewEntry = true)
        loadCustomers()
        loadStockBatches()
        generateNextBillNo()
        updatePaymentVisibilityAndBalances()
        refreshGridView()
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

    private fun resolveGrossKgs(doc: DocumentSnapshot): Double {
        val directGross = safeNum(
            doc,
            "grossKgs",
            "grossKg",
            "totalKgs",
            "totalKg",
            "initialKgs",
            "originalKgs",
            "kgs",
            "kg"
        )
        if (directGross > 0.0) return directGross

        val netKgs = safeNum(doc, "netKgs", "netKg", "availableKgs", "balanceKgs", "qtyKgs")
        val tareKgs = safeNum(doc, "tareKgs", "bagWeightKgs", "bagKgs", "deductionKgs")
        return netKgs + tareKgs
    }

    private fun parseDateToMillis(dateRaw: Any?): Pair<String, Long> {
        val sdfOut = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
        when (dateRaw) {
            is Number -> {
                val serial = dateRaw.toDouble()
                // Excel serial date support (e.g., 46351 -> dd-MM-yyyy)
                if (serial in 30000.0..70000.0) {
                    val millis = ((serial - 25569.0) * 86400.0 * 1000.0).toLong()
                    return Pair(sdfOut.format(millis), millis)
                } else if (serial > 100000000000L) {
                    val millis = serial.toLong()
                    return Pair(sdfOut.format(millis), millis)
                }
            }
            is String -> {
                val s = dateRaw.trim()
                val patterns = listOf("dd-MM-yyyy", "dd-MM-yy", "dd/MM/yyyy", "dd/MM/yy", "yyyy-MM-dd")
                for (p in patterns) {
                    try {
                        val parser = SimpleDateFormat(p, Locale.getDefault())
                        parser.isLenient = false
                        val d = parser.parse(s)
                        if (d != null) return Pair(sdfOut.format(d), d.time)
                    } catch (_: Exception) {
                    }
                }
                if (s.isNotEmpty()) return Pair(s, 0L)
            }
        }
        return Pair("", 0L)
    }

    private fun resolveBatchSortTime(doc: DocumentSnapshot): Long {
        val ts = doc.getLong("createdAt") ?: doc.getLong("timestamp")
        if (ts != null && ts > 0L) return ts
        val (_, parsedMillis) = parseDateToMillis(doc.get("date") ?: doc.get("purchaseDate"))
        return parsedMillis
    }

    private fun isCashCustomer(): Boolean {
        val name = actvCustomer.text.toString().trim()
        return name.isEmpty() || name.equals("Cash", ignoreCase = true)
    }

    private fun switchTab(isNewEntry: Boolean) {
        if (isNewEntry) {
            llNewEntryTab.visibility = View.VISIBLE
            llEditTab.visibility = View.GONE
            btnTabNewEntry.setBackgroundColor(Color.parseColor("#0D47A1"))
            btnTabNewEntry.setTextColor(Color.WHITE)
            btnTabEdit.setBackgroundColor(Color.parseColor("#CFD8DC"))
            btnTabEdit.setTextColor(Color.parseColor("#263238"))
        } else {
            llNewEntryTab.visibility = View.GONE
            llEditTab.visibility = View.VISIBLE
            btnTabEdit.setBackgroundColor(Color.parseColor("#0D47A1"))
            btnTabEdit.setTextColor(Color.WHITE)
            btnTabNewEntry.setBackgroundColor(Color.parseColor("#CFD8DC"))
            btnTabNewEntry.setTextColor(Color.parseColor("#263238"))
            loadSavedSalesForEdit()
        }
    }

    private fun makeLabel(text: String): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E293B"))
            setPadding(4, 8, 8, 8)
        }
    }

    private fun makeInput(hintText: String, inputFlags: Int): EditText {
        return EditText(this).apply {
            hint = hintText
            inputType = inputFlags
            textSize = 13.5f
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            setPadding(12, 9, 12, 9)
        }
    }

    private fun addTableFieldRow(table: TableLayout, labelText: String, fieldView: View): TableRow {
        val tr = TableRow(this).apply {
            setPadding(0, 4, 0, 4)
            gravity = Gravity.CENTER_VERTICAL
        }
        val lbl = makeLabel(labelText).apply {
            layoutParams = TableRow.LayoutParams(0, TableRow.LayoutParams.WRAP_CONTENT, 0.38f)
        }
        fieldView.layoutParams = TableRow.LayoutParams(0, TableRow.LayoutParams.WRAP_CONTENT, 0.62f)
        tr.addView(lbl)
        tr.addView(fieldView)
        table.addView(tr)
        return tr
    }

    private fun buildUi() {
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.parseColor("#ECEFF1"))
        scroll.setPadding(10, 10, 10, 24)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        scroll.addView(root)

        // 2 Tabs: New Entry | Edit
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 2f
        }
        btnTabNewEntry = Button(this).apply {
            text = "New Entry"
            setTypeface(null, Typeface.BOLD)
            textSize = 13.5f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, 4, 0)
            }
            setOnClickListener { switchTab(true) }
        }
        btnTabEdit = Button(this).apply {
            text = "Edit"
            setTypeface(null, Typeface.BOLD)
            textSize = 13.5f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(4, 0, 0, 0)
            }
            setOnClickListener { switchTab(false) }
        }
        tabBar.addView(btnTabNewEntry)
        tabBar.addView(btnTabEdit)
        root.addView(tabBar)

        // ============================================================
        // TAB 1: NEW ENTRY (TableLayout)
        // ============================================================
        llNewEntryTab = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(12, 12, 12, 18)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 8, 0, 0)
            layoutParams = lp
        }
        root.addView(llNewEntryTab)

        val entryTable = TableLayout(this).apply {
            isStretchAllColumns = true
        }
        llNewEntryTab.addView(entryTable)

        // 1. First Date
        etDate = makeInput("dd-MM-yyyy", InputType.TYPE_CLASS_TEXT).apply {
            isFocusable = false
            isClickable = true
        }
        addTableFieldRow(entryTable, "Date", etDate)

        // 2. Item (Default: COCONUT in drop-down list box)
        spItem = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SalesActivity,
                android.R.layout.simple_spinner_dropdown_item,
                itemOptions
            )
            setSelection(0)
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    val item = itemOptions[position]
                    rowCoconutQuality.visibility =
                        if (item.equals("COCONUT", ignoreCase = true)) View.VISIBLE else View.GONE
                    filterBatchesForSelectedItem()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        addTableFieldRow(entryTable, "Item", spItem)

        // 3. Bill No
        etBillNo = makeInput("SAL-229", InputType.TYPE_CLASS_TEXT)
        addTableFieldRow(entryTable, "Bill No", etBillNo)

        // 4. Customer Name (Type to Pop-up, default Cash behavior)
        actvCustomer = AutoCompleteTextView(this).apply {
            hint = "Type Customer Name or Cash..."
            threshold = 1
            textSize = 13.5f
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            setPadding(12, 9, 12, 9)
            setOnClickListener { showDropDown() }
            setOnItemClickListener { parent, _, position, _ ->
                val picked = parent.getItemAtPosition(position)?.toString() ?: ""
                setText(picked)
                setSelection(picked.length)
                updatePaymentVisibilityAndBalances()
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    updatePaymentVisibilityAndBalances()
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        addTableFieldRow(entryTable, "Customer Name", actvCustomer)

        // 5. Stock ID (Oldest to Newest, Available Stock Number, Gross KGs, Hide Empty)
        spStockId = Spinner(this).apply {
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    updateStockInfoDisplay(position)
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        addTableFieldRow(entryTable, "Stock ID", spStockId)

        // Available Stock Banner (COCONUT -> KGs only; Others -> Bag + Gross KGs)
        tvStockAvailableInfo = TextView(this).apply {
            text = "Available Stock: Loading..."
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D47A1"))
            setBackgroundColor(Color.parseColor("#E3F2FD"))
            setPadding(10, 7, 10, 7)
            val lp = TableLayout.LayoutParams(
                TableLayout.LayoutParams.MATCH_PARENT,
                TableLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 4, 0, 4)
            layoutParams = lp
        }
        entryTable.addView(tvStockAvailableInfo)

        // 6. Coconut Quality / Category Range
        spCoconutQuality = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SalesActivity,
                android.R.layout.simple_spinner_dropdown_item,
                coconutQualities
            )
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    applyQualityRangeHint(coconutQualities[position])
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        rowCoconutQuality = addTableFieldRow(entryTable, "Coconut Quality", spCoconutQuality)

        tvQualityRangeHint = TextView(this).apply {
            text = "Quality Range: Big Size"
            textSize = 12f
            setTypeface(null, Typeface.ITALIC)
            setTextColor(Color.parseColor("#37474F"))
            setPadding(6, 2, 6, 6)
        }
        entryTable.addView(tvQualityRangeHint)

        // 7. Type KGs
        etKgs = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        addTableFieldRow(entryTable, "KGs", etKgs)

        // 8. Type Rate
        etRate = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        addTableFieldRow(entryTable, "Rate", etRate)

        // 9. Amount
        etAmount = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            setText("0.00")
        }
        addTableFieldRow(entryTable, "Amount", etAmount)

        val kgsRateWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val kgs = etKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
                val rate = etRate.text.toString().trim().toDoubleOrNull() ?: 0.0
                etAmount.setText(fmt(kgs * rate))
            }
            override fun afterTextChanged(s: Editable?) {}
        }
        etKgs.addTextChangedListener(kgsRateWatcher)
        etRate.addTextChangedListener(kgsRateWatcher)

        // 10. ADD ITEM TO GRID Button
        btnAddToGrid = Button(this).apply {
            text = "ADD ITEM TO GRID"
            setBackgroundColor(Color.parseColor("#1565C0"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 13f
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 10, 0, 8)
            layoutParams = lp
            setOnClickListener { addOrUpdateGridItem() }
        }
        llNewEntryTab.addView(btnAddToGrid)

        // 11. GRIDVIEW (Multiple Coconut Qualities + Confirmation + Edit/Del)
        val gridTitleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 6, 0, 4)
            layoutParams = lp
        }
        val tvGridHeading = TextView(this).apply {
            text = "GRIDVIEW (Customer Items)"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D47A1"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        tvGridSummaryCount = TextView(this).apply {
            text = "Items: 0"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#37474F"))
        }
        gridTitleRow.addView(tvGridHeading)
        gridTitleRow.addView(tvGridSummaryCount)
        llNewEntryTab.addView(gridTitleRow)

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
        val headers = listOf("Item / Quality", "KGs", "Rate", "Amount", "Mode Confirm", "Edit", "Del")
        for (h in headers) {
            gridHeader.addView(TextView(this).apply {
                text = h
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setPadding(6, 0, 6, 0)
                minWidth = when (h) {
                    "Item / Quality" -> 130
                    "Mode Confirm" -> 95
                    else -> 68
                }
            })
        }
        gridContainer.addView(gridHeader)

        llGridViewRows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        gridContainer.addView(llGridViewRows)
        hScroll.addView(gridContainer)
        llNewEntryTab.addView(hScroll)

        // Grid Total Amount Banner
        tvGridTotalAmount = TextView(this).apply {
            text = "Total Amount: Rs. 0.00"
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1B5E20"))
            setBackgroundColor(Color.parseColor("#E8F5E9"))
            setPadding(12, 10, 12, 10)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 8, 0, 10)
            layoutParams = lp
        }
        llNewEntryTab.addView(tvGridTotalAmount)

        // 12. PAYMENT MODE SECTION (Appears AFTER Grid Total)
        val paymentTable = TableLayout(this).apply {
            isStretchAllColumns = true
        }
        llNewEntryTab.addView(paymentTable)

        spPaymentMode = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SalesActivity,
                android.R.layout.simple_spinner_dropdown_item,
                paymentModes
            )
            setSelection(0)
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    updatePaymentVisibilityAndBalances()
                    refreshGridView()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        addTableFieldRow(paymentTable, "Payment Mode", spPaymentMode)

        // Cash Person Name (Saved ONLY in cashPersonName, NOT customerName)
        llCashPersonContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#FFF8E1"))
            setPadding(10, 8, 10, 10)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 6, 0, 6)
            layoutParams = lp
        }
        llCashPersonContainer.addView(makeLabel("Cash Person Name (Saved separately)"))
        etCashPersonName = makeInput("Enter person name", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS).apply {
            setBackgroundColor(Color.WHITE)
        }
        llCashPersonContainer.addView(etCashPersonName)
        llNewEntryTab.addView(llCashPersonContainer)

        // Split Payment Row: Cash | GPay | Credit (Credit hidden when Customer == Cash)
        val splitRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 6, 0, 10)
            layoutParams = lp
        }

        etCashAmt = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply { setText("0.00") }
        etGpayAmt = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply { setText("0.00") }
        etCreditAmt = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply { setText("0.00") }

        llCashInputBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, 4, 0)
            }
            addView(makeLabel("Cash"))
            addView(etCashAmt)
        }
        llGpayInputBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(2, 0, 2, 0)
            }
            addView(makeLabel("GPay"))
            addView(etGpayAmt)
        }
        llCreditInputBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(4, 0, 0, 0)
            }
            addView(makeLabel("Credit"))
            addView(etCreditAmt)
        }

        splitRow.addView(llCashInputBox)
        splitRow.addView(llGpayInputBox)
        splitRow.addView(llCreditInputBox)
        llNewEntryTab.addView(splitRow)

        val cashGpayWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (isUpdatingPaymentFields) return
                recalculateCreditForNamedCustomer()
                refreshGridView()
            }
            override fun afterTextChanged(s: Editable?) {}
        }
        etCashAmt.addTextChangedListener(cashGpayWatcher)
        etGpayAmt.addTextChangedListener(cashGpayWatcher)

        val btnSaveSale = Button(this).apply {
            text = "SAVE SALE"
            setBackgroundColor(Color.parseColor("#1B5E20"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 14f
            setPadding(0, 12, 0, 12)
            setOnClickListener { confirmAndSaveSale() }
        }
        llNewEntryTab.addView(btnSaveSale)

        // ============================================================
        // TAB 2: EDIT (Sorted Newest -> Oldest by Date & Sales No, filtered by Sales No / Name / Amount / Date)
        // ============================================================
        llEditTab = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor(Color.WHITE)
            setPadding(12, 12, 12, 18)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 8, 0, 0)
            layoutParams = lp
        }
        root.addView(llEditTab)

        val editHeaderBanner = TextView(this).apply {
            text = "Edit Sales (Newest to Oldest | Filter by Sales No, Name, Amount, Date)"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D47A1"))
            setBackgroundColor(Color.parseColor("#E3F2FD"))
            setPadding(10, 8, 10, 8)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 0, 0, 8)
            layoutParams = lp
        }
        llEditTab.addView(editHeaderBanner)

        val editTable = TableLayout(this).apply {
            isStretchAllColumns = true
        }
        llEditTab.addView(editTable)

        etEditSearchFilter = makeInput("Search Sales No / Name / Amount / Date...", InputType.TYPE_CLASS_TEXT).apply {
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    applyEditSalesFilter(s?.toString() ?: "")
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        addTableFieldRow(editTable, "Search Filter", etEditSearchFilter)

        spSavedSales = Spinner(this).apply {
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    populateEditSaleFields(position)
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        addTableFieldRow(editTable, "Select Entry", spSavedSales)

        etEditDate = makeInput("dd-MM-yyyy", InputType.TYPE_CLASS_TEXT)
        addTableFieldRow(editTable, "Date", etEditDate)

        etEditBillNo = makeInput("Sales No", InputType.TYPE_CLASS_TEXT)
        addTableFieldRow(editTable, "Sales No", etEditBillNo)

        etEditCustomer = makeInput("Name", InputType.TYPE_CLASS_TEXT)
        addTableFieldRow(editTable, "Name", etEditCustomer)

        etEditItem = makeInput("Item", InputType.TYPE_CLASS_TEXT)
        addTableFieldRow(editTable, "Item", etEditItem)

        etEditQuality = makeInput("Quality", InputType.TYPE_CLASS_TEXT)
        addTableFieldRow(editTable, "Quality", etEditQuality)

        etEditKgs = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        addTableFieldRow(editTable, "KGs", etEditKgs)

        etEditRate = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        addTableFieldRow(editTable, "Rate", etEditRate)

        etEditAmount = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        addTableFieldRow(editTable, "Amount", etEditAmount)

        spEditPaymentMode = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SalesActivity,
                android.R.layout.simple_spinner_dropdown_item,
                paymentModes
            )
            setBackgroundColor(Color.parseColor("#F8FAFC"))
        }
        addTableFieldRow(editTable, "Payment Mode", spEditPaymentMode)

        etEditCashPerson = makeInput("Cash Person Name", InputType.TYPE_CLASS_TEXT)
        addTableFieldRow(editTable, "Cash Person", etEditCashPerson)

        etEditCash = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        addTableFieldRow(editTable, "Cash", etEditCash)

        etEditGpay = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        addTableFieldRow(editTable, "GPay", etEditGpay)

        etEditCredit = makeInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        addTableFieldRow(editTable, "Credit", etEditCredit)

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
            lp.setMargins(0, 12, 0, 0)
            layoutParams = lp
            setOnClickListener { updateSavedSaleInFirestore() }
        }
        llEditTab.addView(btnUpdateSavedSale)

        setContentView(scroll)
    }

    private fun applyQualityRangeHint(quality: String) {
        val baseRate = if (spStockId.selectedItemPosition in filteredBatches.indices) {
            filteredBatches[spStockId.selectedItemPosition].defaultRate
        } else 0.0

        val factor = when (quality) {
            "Big Size" -> 1.10
            "Best Quality" -> 1.05
            "Medium Size" -> 1.00
            "Podi" -> 0.85
            "கொண்டை கருப்பு" -> 0.75
            "Damage" -> 0.60
            "Azhugal" -> 0.40
            else -> 1.00
        }

        if (baseRate > 0.0) {
            val suggested = baseRate * factor
            tvQualityRangeHint.text = "Quality: $quality | Suggested Rate: Rs. ${fmt(suggested)}"
            if (etRate.text.toString().trim().isEmpty()) {
                etRate.setText(fmt(suggested))
            }
        } else {
            tvQualityRangeHint.text = "Quality Selected: $quality"
        }
    }

    private fun getGridGrandTotal(): Double {
        return if (gridItems.isNotEmpty()) {
            gridItems.sumOf { it.amount }
        } else {
            etAmount.text.toString().trim().toDoubleOrNull() ?: 0.0
        }
    }

    private fun updatePaymentVisibilityAndBalances() {
        val cashCust = isCashCustomer()
        val mode = spPaymentMode.selectedItem?.toString() ?: "CASH"

        if (cashCust) {
            llCashInputBox.visibility = View.VISIBLE
            llGpayInputBox.visibility = View.VISIBLE
            llCreditInputBox.visibility = View.GONE
            llCashPersonContainer.visibility = View.VISIBLE
            isUpdatingPaymentFields = true
            etCreditAmt.setText("0.00")
            isUpdatingPaymentFields = false
        } else {
            llCashInputBox.visibility = View.VISIBLE
            llGpayInputBox.visibility = View.VISIBLE
            llCreditInputBox.visibility = View.VISIBLE
            llCashPersonContainer.visibility =
                if (mode.equals("CASH", ignoreCase = true) || mode.contains("Split", ignoreCase = true)) {
                    View.VISIBLE
                } else {
                    View.GONE
                }
            recalculateCreditForNamedCustomer()
        }
    }

    private fun recalculateCreditForNamedCustomer() {
        if (isCashCustomer()) return
        val total = getGridGrandTotal()
        val cashVal = etCashAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        val gpayVal = etGpayAmt.text.toString().trim().toDoubleOrNull() ?: 0.0

        val remainingCredit = if (abs(cashVal) < 0.005 && abs(gpayVal) < 0.005) {
            total
        } else {
            (total - (cashVal + gpayVal)).coerceAtLeast(0.0)
        }

        isUpdatingPaymentFields = true
        etCreditAmt.setText(fmt(remainingCredit))
        isUpdatingPaymentFields = false
    }

    private fun getCurrentPaymentConfirmationTag(): String {
        val cashVal = etCashAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        val gpayVal = etGpayAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        val creditVal = if (isCashCustomer()) 0.0 else (etCreditAmt.text.toString().trim().toDoubleOrNull() ?: 0.0)

        val activeModes = ArrayList<String>()
        if (cashVal > 0.0) activeModes.add("CASH")
        if (gpayVal > 0.0) activeModes.add("GPAY")
        if (creditVal > 0.0) activeModes.add("CREDIT")

        return when {
            activeModes.size > 1 -> activeModes.joinToString("+")
            activeModes.size == 1 -> activeModes[0]
            else -> if (isCashCustomer()) "CASH" else "CREDIT"
        }
    }

    private fun loadCustomers() {
        db.collection("customers").get().addOnSuccessListener { snap ->
            customerNames.clear()
            customerPhoneMap.clear()
            customerNames.add("Cash")
            for (doc in snap.documents) {
                val nm = (doc.getString("name") ?: doc.getString("customerName") ?: "").trim()
                val ph = (doc.getString("contact")
                    ?: doc.getString("phone")
                    ?: doc.getString("mobile")
                    ?: doc.getString("phoneNumber")
                    ?: "").trim()
                if (nm.isNotEmpty()) {
                    if (!customerNames.contains(nm)) customerNames.add(nm)
                    if (ph.isNotEmpty()) customerPhoneMap[nm.lowercase(Locale.getDefault())] = ph
                }
            }
            customerNames.sortWith { a, b ->
                if (a.equals("Cash", true)) -1
                else if (b.equals("Cash", true)) 1
                else a.lowercase(Locale.getDefault()).compareTo(b.lowercase(Locale.getDefault()))
            }
            actvCustomer.setAdapter(
                ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, customerNames)
            )
        }
    }

    private fun loadStockBatches() {
        db.collection("stock_batches").get().addOnSuccessListener { snap ->
            allBatches.clear()
            for (doc in snap.documents) {
                val grossKgs = resolveGrossKgs(doc)
                if (grossKgs <= 0.0) continue

                val itemName = (doc.getString("itemName") ?: doc.getString("name") ?: "COCONUT").trim()
                    .ifEmpty { "COCONUT" }
                val netKgs = safeNum(doc, "netKgs", "netKg", "availableKgs", "balanceKgs", "qtyKgs")
                val bags = safeNum(doc, "availableBags", "balanceBags", "bags", "bagCount").toInt()
                val rate = safeNum(doc, "rate", "purchaseRate", "price")
                val code = (
                    doc.getString("stockCode")
                        ?: doc.getString("batchNo")
                        ?: doc.getString("lotNo")
                        ?: doc.getString("date")
                        ?: "BATCH"
                    ).trim()
                val sortTs = resolveBatchSortTime(doc)

                allBatches.add(
                    BatchEntry(
                        id = doc.id,
                        displayCode = code,
                        itemName = itemName,
                        grossKgs = grossKgs,
                        netKgs = netKgs,
                        availableBags = bags,
                        defaultRate = rate,
                        sortTime = sortTs
                    )
                )
            }
            allBatches.sortBy { it.sortTime }
            filterBatchesForSelectedItem()
        }
    }

    private fun filterBatchesForSelectedItem() {
        val selectedItem = spItem.selectedItem?.toString() ?: "COCONUT"
        filteredBatches.clear()
        val labels = ArrayList<String>()

        for (b in allBatches) {
            if (b.grossKgs <= 0.0) continue
            if (!b.itemName.equals(selectedItem, ignoreCase = true)) continue

            filteredBatches.add(b)
            val label = if (selectedItem.equals("COCONUT", ignoreCase = true)) {
                "${b.displayCode} | Avail: ${fmtKgs(b.grossKgs)} KGs"
            } else {
                "${b.displayCode} | Bags: ${b.availableBags} | Gross: ${fmtKgs(b.grossKgs)} KGs"
            }
            labels.add(label)
        }

        spStockId.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            labels
        )

        if (filteredBatches.isNotEmpty()) {
            updateStockInfoDisplay(0)
        } else {
            tvStockAvailableInfo.text = if (selectedItem.equals("COCONUT", true)) {
                "Available Stock: 0 KGs (No Stock)"
            } else {
                "Available Stock: 0 Bags | 0 KGs (No Stock)"
            }
        }
    }

    private fun updateStockInfoDisplay(position: Int) {
        val selectedItem = spItem.selectedItem?.toString() ?: "COCONUT"
        if (position in filteredBatches.indices) {
            val b = filteredBatches[position]
            tvStockAvailableInfo.text = if (selectedItem.equals("COCONUT", ignoreCase = true)) {
                "Available Stock (${b.displayCode}): ${fmtKgs(b.grossKgs)} KGs"
            } else {
                "Available Stock (${b.displayCode}): ${b.availableBags} Bags | ${fmtKgs(b.grossKgs)} KGs"
            }
            if (selectedItem.equals("COCONUT", ignoreCase = true)) {
                applyQualityRangeHint(spCoconutQuality.selectedItem?.toString() ?: "Big Size")
            } else if (b.defaultRate > 0.0 && etRate.text.toString().trim().isEmpty()) {
                etRate.setText(fmt(b.defaultRate))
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
            Toast.makeText(this, "Enter valid KGs and Rate", Toast.LENGTH_SHORT).show()
            return
        }

        val selectedItem = spItem.selectedItem?.toString() ?: "COCONUT"
        val quality = if (selectedItem.equals("COCONUT", ignoreCase = true)) {
            spCoconutQuality.selectedItem?.toString() ?: "Big Size"
        } else {
            "Standard"
        }

        val selectedBatch = if (spStockId.selectedItemPosition in filteredBatches.indices) {
            filteredBatches[spStockId.selectedItemPosition]
        } else null

        val rowObj = GridSaleItem(
            itemName = selectedItem,
            qualityCategory = quality,
            stockId = selectedBatch?.id ?: "",
            kgs = kgs,
            rate = rate,
            amount = amount,
            confirmedType = getCurrentPaymentConfirmationTag()
        )

        if (editingGridIndex in gridItems.indices) {
            gridItems[editingGridIndex] = rowObj
            editingGridIndex = -1
            btnAddToGrid.text = "ADD ITEM TO GRID"
        } else {
            gridItems.add(rowObj)
        }

        etKgs.setText("")
        etRate.setText("")
        etAmount.setText("0.00")

        refreshGridView()
        updatePaymentVisibilityAndBalances()
    }

    private fun refreshGridView() {
        llGridViewRows.removeAllViews()
        var grandTotal = 0.0
        val currentTag = getCurrentPaymentConfirmationTag()

        if (gridItems.isEmpty()) {
            llGridViewRows.addView(TextView(this).apply {
                text = "No items added to GridView yet."
                textSize = 12f
                setTextColor(Color.GRAY)
                setPadding(8, 10, 8, 10)
            })
        } else {
            gridItems.forEachIndexed { idx, rowItem ->
                rowItem.confirmedType = currentTag
                grandTotal += rowItem.amount

                val rowLayout = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundColor(if (idx % 2 == 0) Color.WHITE else Color.parseColor("#F1F5F9"))
                    setPadding(6, 6, 6, 6)
                }

                fun cell(text: String, bold: Boolean = false, colorHex: String = "#000000", w: Int = 68): TextView {
                    return TextView(this).apply {
                        this.text = text
                        textSize = 11.5f
                        if (bold) setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor(colorHex))
                        setPadding(6, 0, 6, 0)
                        minWidth = w
                    }
                }

                val itemLabel = if (rowItem.itemName.equals("COCONUT", true)) {
                    "${rowItem.itemName} (${rowItem.qualityCategory})"
                } else {
                    rowItem.itemName
                }

                val modeColor = when {
                    rowItem.confirmedType.contains("CASH") && !rowItem.confirmedType.contains("CREDIT") -> "#1B5E20"
                    rowItem.confirmedType == "CREDIT" -> "#B71C1C"
                    else -> "#E65100"
                }

                rowLayout.addView(cell(itemLabel, true, "#0D47A1", 130))
                rowLayout.addView(cell(fmtKgs(rowItem.kgs)))
                rowLayout.addView(cell(fmt(rowItem.rate)))
                rowLayout.addView(cell(fmt(rowItem.amount), true, "#1B5E20"))
                rowLayout.addView(cell(rowItem.confirmedType, true, modeColor, 95))

                val btnEdit = Button(this).apply {
                    text = "EDIT"
                    textSize = 10.5f
                    setBackgroundColor(Color.parseColor("#1976D2"))
                    setTextColor(Color.WHITE)
                    setOnClickListener {
                        editingGridIndex = idx
                        btnAddToGrid.text = "UPDATE GRID ITEM"
                        etKgs.setText(fmtKgs(rowItem.kgs))
                        etRate.setText(fmt(rowItem.rate))
                        etAmount.setText(fmt(rowItem.amount))
                        val qIdx = coconutQualities.indexOf(rowItem.qualityCategory)
                        if (qIdx >= 0) spCoconutQuality.setSelection(qIdx)
                    }
                }

                val btnDel = Button(this).apply {
                    text = "DEL"
                    textSize = 10.5f
                    setBackgroundColor(Color.parseColor("#C62828"))
                    setTextColor(Color.WHITE)
                    setOnClickListener {
                        gridItems.removeAt(idx)
                        if (editingGridIndex == idx) {
                            editingGridIndex = -1
                            btnAddToGrid.text = "ADD ITEM TO GRID"
                        }
                        refreshGridView()
                        updatePaymentVisibilityAndBalances()
                    }
                }

                rowLayout.addView(btnEdit)
                rowLayout.addView(btnDel)
                llGridViewRows.addView(rowLayout)
            }
        }

        tvGridSummaryCount.text = "Items: ${gridItems.size}"
        tvGridTotalAmount.text = "Total Amount: Rs. ${fmt(grandTotal)}"
    }

    private fun confirmAndSaveSale() {
        val rawCustomer = actvCustomer.text.toString().trim()
        val finalCustomerName = if (rawCustomer.isEmpty()) "Cash" else rawCustomer

        if (gridItems.isEmpty()) {
            addOrUpdateGridItem()
        }
        if (gridItems.isEmpty()) {
            Toast.makeText(this, "Please add at least one item to GridView", Toast.LENGTH_SHORT).show()
            return
        }

        val totalBillAmt = gridItems.sumOf { it.amount }
        val cashPaid = etCashAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        val gpayPaid = etGpayAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        val creditBal = if (finalCustomerName.equals("Cash", true)) {
            0.0
        } else {
            etCreditAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        }

        val effectiveCash = if (finalCustomerName.equals("Cash", true) && abs(cashPaid) < 0.005 && abs(gpayPaid) < 0.005) {
            totalBillAmt
        } else {
            cashPaid
        }

        val cashPerson = etCashPersonName.text.toString().trim()
        val billNo = etBillNo.text.toString().trim()
        val confirmedMode = getCurrentPaymentConfirmationTag()
        val itemsSnapshot = gridItems.map { it.copy(confirmedType = confirmedMode) }

        val batch: WriteBatch = db.batch()
        val salesCol = db.collection("sales")

        itemsSnapshot.forEachIndexed { index, line ->
            val ratio = if (totalBillAmt > 0.0) (line.amount / totalBillAmt) else (1.0 / itemsSnapshot.size)
            val lineCash = effectiveCash * ratio
            val lineGpay = gpayPaid * ratio
            val lineCredit = creditBal * ratio

            val docRef = salesCol.document()
            val record = hashMapOf<String, Any>(
                "date" to selectedDateStr,
                "billNo" to billNo,
                "lineIndex" to (index + 1),
                "customerName" to finalCustomerName,
                "name" to finalCustomerName,
                "cashPersonName" to cashPerson,
                "personName" to cashPerson,
                "itemName" to line.itemName,
                "qualityCategory" to line.qualityCategory,
                "stockId" to (line.stockId.ifEmpty { "sto-25-0" }),
                "bags" to 0,
                "bagCharges" to 0.0,
                "qtyKgs" to line.kgs,
                "netKgs" to line.kgs,
                "rate" to line.rate,
                "amount" to line.amount,
                "grandTotal" to line.amount,
                "cash" to lineCash,
                "gpay" to lineGpay,
                "credit" to lineCredit,
                "paymentMode" to line.confirmedType,
                "createdAt" to (System.currentTimeMillis() + index)
            )
            batch.set(docRef, record)
        }

        val kgsByBatch = itemsSnapshot.filter { it.stockId.isNotEmpty() }.groupBy { it.stockId }
        for ((bId, lines) in kgsByBatch) {
            val soldKgs = lines.sumOf { it.kgs }
            val batchObj = allBatches.firstOrNull { it.id == bId }
            if (batchObj != null) {
                val updatedGross = (batchObj.grossKgs - soldKgs).coerceAtLeast(0.0)
                val updatedNet = (batchObj.netKgs - soldKgs).coerceAtLeast(0.0)
                val batchDoc = db.collection("stock_batches").document(bId)
                batch.update(
                    batchDoc,
                    mapOf(
                        "grossKgs" to updatedGross,
                        "totalKgs" to updatedGross,
                        "kgs" to updatedGross,
                        "netKgs" to updatedNet
                    )
                )
            }
        }

        batch.commit().addOnSuccessListener {
            Toast.makeText(this, "Saved ${itemsSnapshot.size} item record(s) for $finalCustomerName", Toast.LENGTH_SHORT).show()
            showWhatsAppConfirmationDialog(
                billNo = billNo,
                dateStr = selectedDateStr,
                customerName = finalCustomerName,
                cashPerson = cashPerson,
                items = itemsSnapshot,
                totalAmount = totalBillAmt,
                cashAmt = effectiveCash,
                gpayAmt = gpayPaid,
                creditAmt = creditBal
            )
        }.addOnFailureListener { e ->
            Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun showWhatsAppConfirmationDialog(
        billNo: String,
        dateStr: String,
        customerName: String,
        cashPerson: String,
        items: List<GridSaleItem>,
        totalAmount: Double,
        cashAmt: Double,
        gpayAmt: Double,
        creditAmt: Double
    ) {
        AlertDialog.Builder(this)
            .setTitle("WhatsApp Bill")
            .setMessage("இதை WhatsApp-ல் அனுப்பணுமா?")
            .setCancelable(false)
            .setPositiveButton("அனுப்பணும்") { _, _ ->
                sendBillJpgToWhatsApp(
                    billNo = billNo,
                    dateStr = dateStr,
                    customerName = customerName,
                    cashPerson = cashPerson,
                    items = items,
                    totalAmount = totalAmount,
                    cashAmt = cashAmt,
                    gpayAmt = gpayAmt,
                    creditAmt = creditAmt
                )
                resetPageForNewEntry()
            }
            .setNegativeButton("வேணாம்") { dialog, _ ->
                dialog.dismiss()
                resetPageForNewEntry()
            }
            .show()
    }

    private fun resetPageForNewEntry() {
        gridItems.clear()
        editingGridIndex = -1
        btnAddToGrid.text = "ADD ITEM TO GRID"
        actvCustomer.setText("")
        etCashPersonName.setText("")
        etKgs.setText("")
        etRate.setText("")
        etAmount.setText("0.00")

        isUpdatingPaymentFields = true
        etCashAmt.setText("0.00")
        etGpayAmt.setText("0.00")
        etCreditAmt.setText("0.00")
        isUpdatingPaymentFields = false

        spItem.setSelection(0)
        spPaymentMode.setSelection(0)
        refreshGridView()
        updatePaymentVisibilityAndBalances()
        generateNextBillNo()
        loadStockBatches()
    }

    private fun generateBillJpgFile(
        billNo: String,
        dateStr: String,
        customerName: String,
        cashPerson: String,
        items: List<GridSaleItem>,
        totalAmount: Double,
        cashAmt: Double,
        gpayAmt: Double,
        creditAmt: Double
    ): File {
        val width = 800
        val height = 560 + (items.size * 52)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val pHeader = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D47A1")
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val pSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 18f
            textAlign = Paint.Align.CENTER
        }
        val pBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val pText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 19f
        }
        val pLine = Paint().apply {
            color = Color.GRAY
            strokeWidth = 2f
        }

        var y = 55f
        canvas.drawText("THIRUVENI COCONUTS", width / 2f, y, pHeader)
        y += 28f
        canvas.drawText("SHOP NO B98, PERIYAR VEGETABLE MARKET, KOYAMBEDU", width / 2f, y, pSub)
        y += 24f
        canvas.drawLine(30f, y, width - 30f, y, pLine)

        y += 34f
        canvas.drawText("Bill No: $billNo", 40f, y, pBold)
        canvas.drawText("Date: $dateStr", 540f, y, pBold)

        y += 32f
        val custLine = if (cashPerson.isNotEmpty() && customerName.equals("Cash", true)) {
            "Customer: $customerName ($cashPerson)"
        } else {
            "Customer: $customerName"
        }
        canvas.drawText(custLine, 40f, y, pBold)

        y += 22f
        canvas.drawLine(30f, y, width - 30f, y, pLine)

        y += 32f
        canvas.drawText("Item / Quality", 40f, y, pBold)
        canvas.drawText("KGs", 430f, y, pBold)
        canvas.drawText("Rate", 535f, y, pBold)
        canvas.drawText("Amount", 655f, y, pBold)

        y += 14f
        canvas.drawLine(30f, y, width - 30f, y, pLine)

        for (line in items) {
            y += 38f
            val desc = if (line.itemName.equals("COCONUT", true)) {
                "${line.itemName} - ${line.qualityCategory}"
            } else {
                line.itemName
            }
            canvas.drawText(desc, 40f, y, pText)
            canvas.drawText(fmtKgs(line.kgs), 430f, y, pText)
            canvas.drawText(fmt(line.rate), 535f, y, pText)
            canvas.drawText(fmt(line.amount), 655f, y, pText)
        }

        y += 24f
        canvas.drawLine(30f, y, width - 30f, y, pLine)

        y += 38f
        canvas.drawText("TOTAL AMOUNT: Rs. ${fmt(totalAmount)}", 40f, y, pBold)

        y += 34f
        canvas.drawText("Cash: Rs. ${fmt(cashAmt)}   |   GPay: Rs. ${fmt(gpayAmt)}", 40f, y, pText)
        if (!customerName.equals("Cash", true)) {
            y += 32f
            canvas.drawText("Credit Balance: Rs. ${fmt(creditAmt)}", 40f, y, pBold)
        }

        val outDir = File(cacheDir, "bills")
        if (!outDir.exists()) outDir.mkdirs()
        val jpgFile = File(outDir, "${billNo.replace("/", "_")}_bill.jpg")
        FileOutputStream(jpgFile).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        return jpgFile
    }

    private fun sendBillJpgToWhatsApp(
        billNo: String,
        dateStr: String,
        customerName: String,
        cashPerson: String,
        items: List<GridSaleItem>,
        totalAmount: Double,
        cashAmt: Double,
        gpayAmt: Double,
        creditAmt: Double
    ) {
        try {
            val jpgFile = generateBillJpgFile(
                billNo, dateStr, customerName, cashPerson,
                items, totalAmount, cashAmt, gpayAmt, creditAmt
            )
            val uri: Uri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                jpgFile
            )

            val rawPhone = customerPhoneMap[customerName.lowercase(Locale.getDefault())] ?: ""
            val cleanDigits = rawPhone.filter { it.isDigit() }
            val jidPhone = when {
                cleanDigits.length == 10 -> "91$cleanDigits"
                cleanDigits.length > 10 -> cleanDigits
                else -> ""
            }

            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(
                    Intent.EXTRA_TEXT,
                    "THIRUVENI COCONUTS - Bill $billNo ($dateStr) | Total: Rs. ${fmt(totalAmount)}"
                )
                if (jidPhone.isNotEmpty()) {
                    putExtra("jid", "$jidPhone@s.whatsapp.net")
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                setPackage("com.whatsapp")
            }

            try {
                startActivity(sendIntent)
            } catch (_: Exception) {
                sendIntent.setPackage(null)
                startActivity(Intent.createChooser(sendIntent, "Send Bill JPG via WhatsApp"))
            }
        } catch (e: Exception) {
            Toast.makeText(this, "WhatsApp share error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // ============================================================
    // EDIT TAB: Sorted Newest -> Oldest by Date & Sales No
    // Display & Filter by Date | Sales No | Name | Amount
    // ============================================================
    private fun loadSavedSalesForEdit() {
        db.collection("sales").get().addOnSuccessListener { snap ->
            allSavedSalesList.clear()
            for (doc in snap.documents) {
                val (parsedDateStr, parsedDateMillis) = parseDateToMillis(doc.get("date"))
                val createdTs = doc.getLong("createdAt") ?: 0L
                val sortDateMillis = if (parsedDateMillis > 0L) parsedDateMillis else createdTs

                val bNo = (doc.getString("billNo") ?: "").trim()
                val billDigits = bNo.filter { it.isDigit() }.toIntOrNull() ?: 0
                val cust = (doc.getString("customerName") ?: doc.getString("name") ?: "").trim()
                val item = (doc.getString("itemName") ?: "COCONUT").trim()
                val qual = (doc.getString("qualityCategory") ?: "Big Size").trim()
                val kgs = safeNum(doc, "qtyKgs", "netKgs")
                val rate = safeNum(doc, "rate")
                val amt = safeNum(doc, "grandTotal", "amount")
                val mode = (doc.getString("paymentMode") ?: "CASH").trim()
                val cPerson = (doc.getString("cashPersonName") ?: doc.getString("personName") ?: "").trim()
                val cash = safeNum(doc, "cash")
                val gpay = safeNum(doc, "gpay")
                val credit = safeNum(doc, "credit")

                val dateLabel = parsedDateStr.ifEmpty { "No-Date" }
                val lbl = "$dateLabel | $bNo | $cust | Rs.${fmt(amt)}"

                allSavedSalesList.add(
                    SavedSaleDoc(
                        docId = doc.id,
                        label = lbl,
                        dateStr = parsedDateStr,
                        dateSortMillis = sortDateMillis,
                        billNo = bNo,
                        billNumSort = billDigits,
                        customerName = cust,
                        itemName = item,
                        qualityCategory = qual,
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
            }

            // Sort Newest to Oldest: first by Date descending, then by Sales No descending
            allSavedSalesList.sortWith(
                compareByDescending<SavedSaleDoc> { it.dateSortMillis }
                    .thenByDescending { it.billNumSort }
                    .thenByDescending { it.billNo }
            )

            applyEditSalesFilter(etEditSearchFilter.text.toString())
        }
    }

    private fun applyEditSalesFilter(queryRaw: String) {
        val q = queryRaw.trim().lowercase(Locale.getDefault())
        filteredSavedSalesList.clear()
        val labels = ArrayList<String>()

        for (item in allSavedSalesList) {
            val matches = q.isEmpty() ||
                item.billNo.lowercase(Locale.getDefault()).contains(q) ||
                item.customerName.lowercase(Locale.getDefault()).contains(q) ||
                fmt(item.amount).contains(q) ||
                item.amount.toLong().toString().contains(q) ||
                item.dateStr.lowercase(Locale.getDefault()).contains(q)

            if (matches) {
                filteredSavedSalesList.add(item)
                labels.add(item.label)
            }
        }

        spSavedSales.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            labels
        )

        if (filteredSavedSalesList.isNotEmpty()) {
            populateEditSaleFields(0)
        } else {
            etEditDate.setText("")
            etEditBillNo.setText("")
            etEditCustomer.setText("")
            etEditItem.setText("")
            etEditQuality.setText("")
            etEditKgs.setText("")
            etEditRate.setText("")
            etEditAmount.setText("")
            etEditCashPerson.setText("")
            etEditCash.setText("")
            etEditGpay.setText("")
            etEditCredit.setText("")
        }
    }

    private fun populateEditSaleFields(position: Int) {
        if (position !in filteredSavedSalesList.indices) return
        val s = filteredSavedSalesList[position]
        etEditDate.setText(s.dateStr)
        etEditBillNo.setText(s.billNo)
        etEditCustomer.setText(s.customerName)
        etEditItem.setText(s.itemName)
        etEditQuality.setText(s.qualityCategory)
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
        if (pos !in filteredSavedSalesList.indices) {
            Toast.makeText(this, "No sale selected to update", Toast.LENGTH_SHORT).show()
            return
        }
        val target = filteredSavedSalesList[pos]
        val dateVal = etEditDate.text.toString().trim()
        val cust = etEditCustomer.text.toString().trim()
        val item = etEditItem.text.toString().trim().ifEmpty { "COCONUT" }
        val qual = etEditQuality.text.toString().trim().ifEmpty { "Big Size" }
        val kgs = etEditKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val rate = etEditRate.text.toString().trim().toDoubleOrNull() ?: 0.0
        val amt = etEditAmount.text.toString().trim().toDoubleOrNull() ?: (kgs * rate)
        val mode = spEditPaymentMode.selectedItem?.toString() ?: "CASH"
        val cashPerson = etEditCashPerson.text.toString().trim()
        val cash = etEditCash.text.toString().trim().toDoubleOrNull() ?: 0.0
        val gpay = etEditGpay.text.toString().trim().toDoubleOrNull() ?: 0.0
        val credit = etEditCredit.text.toString().trim().toDoubleOrNull() ?: 0.0

        val updates = mapOf<String, Any>(
            "date" to dateVal,
            "billNo" to etEditBillNo.text.toString().trim(),
            "customerName" to cust,
            "name" to cust,
            "itemName" to item,
            "qualityCategory" to qual,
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
