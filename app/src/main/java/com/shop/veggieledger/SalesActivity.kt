package com.shop.veggieledger

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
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

    private lateinit var btnTabNewBill: TextView
    private lateinit var btnTabEditBill: TextView
    private lateinit var llNewBillView: LinearLayout
    private lateinit var svEditBillWrapper: ScrollView
    private lateinit var llEditBillView: LinearLayout
    private lateinit var bottomBar: LinearLayout

    // Row 1: Date | Bill No
    private lateinit var etSalesDate: EditText
    private lateinit var etBillNo: EditText

    // Row 2: Item | Stock
    private lateinit var spItem: Spinner
    private lateinit var tvStockSectionTitle: TextView
    private lateinit var spStockBatch: Spinner
    private lateinit var tvStockInfoBanner: TextView

    // Row 3: Customer | Cash Person / Outstanding
    private lateinit var actvCustomer: AutoCompleteTextView
    private lateinit var tvCustomerRightTitle: TextView
    private lateinit var tvCustomerOutstanding: TextView
    private lateinit var llCashPersonBox: LinearLayout
    private lateinit var actvCashPersonName: AutoCompleteTextView

    // Row 4 & 5: Coconut vs Onion 2-Column Rows
    private lateinit var llCoconut2ColSection: LinearLayout
    private lateinit var etCocoKgs: EditText
    private lateinit var etCocoRate: EditText
    private lateinit var spCocoType: Spinner
    private lateinit var spCocoQuality: Spinner

    private lateinit var llOnion2ColSection: LinearLayout
    private lateinit var etOnionKgs: EditText
    private lateinit var etOnionRate: EditText
    private lateinit var etOnionBags: EditText
    private lateinit var etOnionAmount: EditText

    // Row 6: Round Off | Item Amount
    private lateinit var etRoundOff: EditText
    private lateinit var etItemTotalWithRoundOff: EditText

    // Row 7: Payment Mode (Left) | Sales Summary (Right)
    private lateinit var tvSummaryItems: TextView
    private lateinit var tvSummaryQty: TextView
    private lateinit var tvGrandTotal: TextView

    private lateinit var llCashPaymentRadioRow: LinearLayout
    private lateinit var rgCashPayType: RadioGroup
    private lateinit var rbPayCash: RadioButton
    private lateinit var rbPayGpay: RadioButton
    private lateinit var rbPaySplit: RadioButton
    private lateinit var etCashAmt: EditText
    private lateinit var etGpayAmt: EditText
    private lateinit var llCreditBox: LinearLayout
    private lateinit var etCreditAmt: EditText

    // Edit Bill Tab
    private lateinit var spEditStockId: Spinner
    private lateinit var tvEditStockInfo: TextView
    private lateinit var spSavedSales: Spinner
    private lateinit var etEditCustomer: EditText
    private lateinit var etEditItem: EditText
    private lateinit var spEditCocoType: Spinner
    private lateinit var spEditCocoQuality: Spinner
    private lateinit var etEditBags: EditText
    private lateinit var etEditKgs: EditText
    private lateinit var etEditRate: EditText
    private lateinit var etEditAmount: EditText
    private lateinit var etEditCash: EditText
    private lateinit var etEditGpay: EditText
    private lateinit var etEditCredit: EditText

    // Bottom Actions
    private lateinit var btnPrintBill: Button
    private lateinit var btnSaveSales: Button
    private lateinit var btnClear: Button

    data class BatchEntry(
        val id: String,
        val code: String,
        val itemName: String,
        val grossKgs: Double,
        val netKgs: Double,
        val bags: Int,
        val rate: Double,
        val sortTime: Long
    )

    data class DirectSaleItem(
        val itemName: String,
        val coconutType: String,
        val qualityCategory: String,
        val stockId: String,
        val bags: Int,
        val bagCharges: Double,
        val kgs: Double,
        val rate: Double,
        val baseAmount: Double,
        val roundOff: Double,
        val amount: Double,
        val paymentTag: String
    )

    data class SavedSaleRow(
        val docId: String,
        val stockId: String,
        val billNo: String,
        val dateStr: String,
        val billNumberInt: Int,
        val createdAtMs: Long,
        val label: String,
        val customerName: String,
        val itemName: String,
        val coconutType: String,
        val qualityCategory: String,
        val bags: Int,
        val kgs: Double,
        val rate: Double,
        val amount: Double,
        val cash: Double,
        val gpay: Double,
        val credit: Double
    )

    private val allBatches = ArrayList<BatchEntry>()
    private val filteredBatches = ArrayList<BatchEntry>()
    private val descBatchesForEdit = ArrayList<BatchEntry>()
    private val allSavedSales = ArrayList<SavedSaleRow>()
    private val filteredSavedSales = ArrayList<SavedSaleRow>()

    private val customerNames = ArrayList<String>()
    private val customerIdMap = HashMap<String, String>()
    private val customerPhoneMap = HashMap<String, String>()
    private val customerOutstandingMap = HashMap<String, Double>()
    private val uniqueCashPersonNames = ArrayList<String>()

    private val itemOptions = listOf("COCONUT", "Onion", "Tomato", "Potato")
    private val coconutTypeOptions = listOf("BIG", "MEDIUM", "PODI")
    private val coconutQualityOptions = listOf("GOOD", "DAMAGE", "KONDA KARUPPU", "ALUGAL")

    private val bagChargeRate = 10.0

    private var selectedDateStr = ""
    private var isUpdatingPayment = false
    private var isSyncingInputs = false

    private val headerBlue = Color.parseColor("#1D4ED8")
    private val headerDarkBlue = Color.parseColor("#0F172A")
    private val pageBg = Color.parseColor("#EEF2F6")
    private val cardWhite = Color.parseColor("#FFFFFF")
    private val fieldTint = Color.parseColor("#EFF6FF")
    private val borderBlue = Color.parseColor("#BFDBFE")
    private val borderGray = Color.parseColor("#CBD5E1")
    private val inkDark = Color.parseColor("#0F172A")
    private val inkMuted = Color.parseColor("#475569")
    private val greenBtn = Color.parseColor("#15803D")
    private val purpleBtn = Color.parseColor("#6D28D9")
    private val orangeBtn = Color.parseColor("#D97706")
    private val redBtn = Color.parseColor("#DC2626")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        buildOrderedLargeFontTwoColUi()
        setupAutoFocusNavigation()

        val cal = Calendar.getInstance()
        val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
        selectedDateStr = sdf.format(cal.time)
        etSalesDate.setText(selectedDateStr)

        etSalesDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, y, m, d ->
                    cal.set(y, m, d)
                    selectedDateStr = sdf.format(cal.time)
                    etSalesDate.setText(selectedDateStr)
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        loadCustomers()
        loadStockBatches()
        generateNextBillNo()
        updateItemModeRows()
        updateCashPersonVisibility()
        updatePaymentFieldVisibility()
        refreshLiveSummary()
        focusPrimaryQtyField()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun focusFieldWithKeyboard(target: View) {
        target.post {
            target.requestFocus()
            if (target is EditText) {
                target.setSelection(target.text?.length ?: 0)
            }
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(target, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun focusPrimaryQtyField() {
        if (isCoconutItem()) {
            focusFieldWithKeyboard(etCocoKgs)
        } else {
            focusFieldWithKeyboard(etOnionKgs)
        }
    }

    private fun bindNextFocus(current: EditText, nextTargetProvider: () -> View) {
        current.imeOptions = EditorInfo.IME_ACTION_NEXT
        current.setSingleLine(true)
        current.setOnEditorActionListener { _, actionId, event ->
            val isNextOrEnter = actionId == EditorInfo.IME_ACTION_NEXT ||
                actionId == EditorInfo.IME_ACTION_DONE ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            if (isNextOrEnter) {
                val nextView = nextTargetProvider()
                focusFieldWithKeyboard(nextView)
                true
            } else {
                false
            }
        }
    }

    private fun setupAutoFocusNavigation() {
        bindNextFocus(actvCashPersonName) {
            if (isCoconutItem()) etCocoKgs else etOnionKgs
        }
        bindNextFocus(etCocoKgs) { etCocoRate }
        bindNextFocus(etCocoRate) { etRoundOff }

        bindNextFocus(etOnionKgs) { etOnionRate }
        bindNextFocus(etOnionRate) { etOnionBags }
        bindNextFocus(etOnionBags) { etRoundOff }

        bindNextFocus(etRoundOff) {
            if (etCashAmt.isEnabled && etCashAmt.visibility == View.VISIBLE) etCashAmt else etGpayAmt
        }
        bindNextFocus(etCashAmt) { etGpayAmt }
    }

    private fun fmtMoney(v: Double): String {
        return if (abs(v) < 0.005) "0.00" else String.format(Locale.US, "%,.2f", v)
    }

    private fun fmtPlain(v: Double): String {
        return if (abs(v) < 0.005) "0.00" else String.format(Locale.US, "%.2f", v)
    }

    private fun fmtKgs(v: Double): String {
        return String.format(Locale.US, "%.2f", v)
    }

    private fun safeNum(doc: DocumentSnapshot, vararg keys: String): Double {
        for (k in keys) {
            val raw = doc.get(k) ?: continue
            when (raw) {
                is Number -> {
                    val d = raw.toDouble()
                    if (abs(d) > 0.0) return d
                }
                is String -> {
                    val parsed = raw.trim().replace("₹", "").replace(",", "").toDoubleOrNull()
                    if (parsed != null && abs(parsed) > 0.0) return parsed
                }
            }
        }
        return 0.0
    }

    private fun resolveGrossKgs(doc: DocumentSnapshot): Double {
        val currentKeys = listOf(
            "grossKgs", "grossKg", "availableKgs", "balanceKgs",
            "netKgs", "netKg", "totalKgs", "totalKg", "kgs", "kg", "qtyKgs"
        )
        for (k in currentKeys) {
            if (!doc.contains(k)) continue
            val raw = doc.get(k) ?: continue
            val parsed = when (raw) {
                is Number -> raw.toDouble()
                is String -> raw.trim().replace("₹", "").replace(",", "").toDoubleOrNull()
                else -> null
            }
            if (parsed != null) return parsed.coerceAtLeast(0.0)
        }
        return 0.0
    }

    private fun resolveBatchSortTime(doc: DocumentSnapshot): Long {
        val ts = doc.getLong("createdAt") ?: doc.getLong("timestamp")
        if (ts != null && ts > 0L) return ts
        val dStr = (doc.getString("date") ?: doc.getString("purchaseDate") ?: "").trim()
        if (dStr.isNotEmpty()) {
            val patterns = listOf("dd-MM-yyyy", "dd-MM-yy", "dd/MM/yyyy", "dd/MM/yy", "yyyy-MM-dd")
            for (p in patterns) {
                try {
                    val parsed = SimpleDateFormat(p, Locale.getDefault()).parse(dStr)
                    if (parsed != null) return parsed.time
                } catch (_: Exception) {
                }
            }
        }
        return 0L
    }

    private fun isCashCustomer(): Boolean {
        val name = actvCustomer.text.toString().trim()
        return name.isEmpty() || name.equals("Cash", ignoreCase = true)
    }

    private fun isCoconutItem(): Boolean {
        val item = spItem.selectedItem?.toString() ?: "COCONUT"
        return item.equals("COCONUT", ignoreCase = true)
    }

    private fun attachSmartZeroClear(editText: EditText, defaultZeroText: String = "0.00") {
        editText.setOnFocusChangeListener { _, hasFocus ->
            val current = editText.text.toString().trim()
            if (hasFocus) {
                if (current == "0.00" || current == "0.0" || current == "0" || current == "-0.00") {
                    isSyncingInputs = true
                    isUpdatingPayment = true
                    editText.setText("")
                    isSyncingInputs = false
                    isUpdatingPayment = false
                } else {
                    editText.setSelection(editText.text.length)
                }
            } else {
                if (current.isEmpty() || current == "-" || current == ".") {
                    isSyncingInputs = true
                    isUpdatingPayment = true
                    editText.setText(defaultZeroText)
                    isSyncingInputs = false
                    isUpdatingPayment = false
                    recalculateCurrentItemTotals()
                    recalculateCreditForNamedCustomer()
                    refreshLiveSummary()
                }
            }
        }
    }

    private fun setSpinnerSelectionIgnoreCase(spinner: Spinner, options: List<String>, targetValue: String) {
        val idx = options.indexOfFirst { it.equals(targetValue.trim(), ignoreCase = true) }
        spinner.setSelection(if (idx >= 0) idx else 0)
    }

    private fun roundBg(
        fillColor: Int,
        radiusDp: Int = 10,
        strokeColor: Int = Color.TRANSPARENT,
        strokeDp: Int = 1
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeColor != Color.TRANSPARENT) {
                setStroke(dp(strokeDp), strokeColor)
            }
        }
    }

    private fun makeLargeEdit(
        hintText: String,
        flags: Int,
        tinted: Boolean = false,
        readOnly: Boolean = false
    ): EditText {
        return EditText(this).apply {
            hint = hintText
            inputType = flags
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = roundBg(if (tinted) fieldTint else cardWhite, 8, if (tinted) borderBlue else borderGray, 1)
            setPadding(dp(9), dp(6), dp(9), dp(6))
            minHeight = dp(38)
            if (readOnly) {
                isFocusable = false
                isClickable = false
                isCursorVisible = false
            }
        }
    }

    private fun makeVerticalEdit(hintText: String, flags: Int, tinted: Boolean = false): EditText {
        return EditText(this).apply {
            hint = hintText
            inputType = flags
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = roundBg(if (tinted) fieldTint else cardWhite, 10, if (tinted) borderBlue else borderGray, 1)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            minHeight = dp(46)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }
    }

    private fun addEditLabel(parent: LinearLayout, labelText: String) {
        parent.addView(TextView(this).apply {
            text = labelText
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkMuted)
            setPadding(2, 0, 0, dp(4))
        })
    }

    private fun labeledBox(
        labelText: String,
        fieldView: View,
        weightVal: Float = 1f,
        endMarginDp: Int = 0,
        startMarginDp: Int = 0
    ): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weightVal).apply {
                marginEnd = dp(endMarginDp)
                marginStart = dp(startMarginDp)
            }
            addView(TextView(this@SalesActivity).apply {
                text = labelText
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(inkMuted)
                setPadding(1, 0, 0, dp(2))
            })
            fieldView.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            addView(fieldView)
        }
    }

    private fun orderedCard(
        titleText: String,
        bodyView: View,
        customHeaderTv: TextView? = null
    ): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 10, borderBlue, 1)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            elevation = dp(1).toFloat()
            val hdr = customHeaderTv ?: TextView(this@SalesActivity).apply {
                text = titleText
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(headerDarkBlue)
                setPadding(1, 0, 0, dp(3))
            }
            addView(hdr)
            addView(bodyView)
        }
    }

    private fun twoColRow(leftCard: View, rightCard: View, bottomMarginDp: Int = 5): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(bottomMarginDp)
            }
            leftCard.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                marginEnd = dp(3)
            }
            rightCard.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = dp(3)
            }
            addView(leftCard)
            addView(rightCard)
        }
    }

    // =========================================================================
    // ORDERED 2-COLUMN SINGLE-SCREEN UI WITH LARGER READABLE FONTS
    // =========================================================================
    private fun buildOrderedLargeFontTwoColUi() {
        val rootContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pageBg)
        }

        // TOP HEADER BAR
        val topHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(headerDarkBlue, headerBlue)
            )
            setPadding(dp(10), dp(7), dp(10), dp(7))
        }
        topHeader.addView(TextView(this).apply {
            text = "🛒 Sales Entry"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })

        btnTabNewBill = TextView(this).apply {
            text = "+ New Bill"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(headerDarkBlue)
            background = roundBg(Color.WHITE, 8)
            setPadding(dp(11), dp(6), dp(11), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(5)
            }
            setOnClickListener { switchBillMode(false) }
        }
        btnTabEditBill = TextView(this).apply {
            text = "✎ Edit"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = roundBg(Color.parseColor("#2563EB"), 8, Color.parseColor("#93C5FD"), 1)
            setPadding(dp(11), dp(6), dp(11), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { switchBillMode(true) }
        }
        topHeader.addView(btnTabNewBill)
        topHeader.addView(btnTabEditBill)

        topHeader.addView(TextView(this).apply {
            text = "🏠"
            textSize = 17f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundBg(Color.parseColor("#1E3A8A"), 8, Color.parseColor("#93C5FD"), 1)
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            setOnClickListener {
                startActivity(Intent(this@SalesActivity, DashboardActivity::class.java))
                finish()
            }
        })
        rootContainer.addView(topHeader)

        // MAIN 2-COLUMN BODY (Fits on single screen cleanly)
        llNewBillView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        rootContainer.addView(llNewBillView)

        // -----------------------------------------------------------
        // ROW 1 (2 COLUMNS): SELECT DATE  |  BILL NO
        // -----------------------------------------------------------
        val dateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        etSalesDate = makeLargeEdit("dd-MM-yyyy", InputType.TYPE_CLASS_TEXT, readOnly = true).apply {
            isClickable = true
            textSize = 14.5f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val calBtn = TextView(this).apply {
            text = "📅"
            textSize = 16f
            gravity = Gravity.CENTER
            background = roundBg(fieldTint, 7, borderBlue, 1)
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                marginStart = dp(4)
            }
            setOnClickListener { etSalesDate.performClick() }
        }
        dateRow.addView(etSalesDate)
        dateRow.addView(calBtn)

        etBillNo = makeLargeEdit("SAL-229", InputType.TYPE_CLASS_TEXT, tinted = true).apply {
            textSize = 15f
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        llNewBillView.addView(
            twoColRow(
                orderedCard("📅 Date *", dateRow),
                orderedCard("🧾 Bill No", etBillNo)
            )
        )

        // -----------------------------------------------------------
        // ROW 2 (2 COLUMNS): SELECT ITEM  |  TOTAL STOCK / STOCK ID
        // -----------------------------------------------------------
        spItem = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SalesActivity,
                android.R.layout.simple_spinner_dropdown_item,
                itemOptions
            )
            setSelection(0)
            background = roundBg(fieldTint, 8, borderBlue, 1)
            minimumHeight = dp(38)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    updateItemModeRows()
                    focusPrimaryQtyField()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }

        tvStockSectionTitle = TextView(this).apply {
            text = "🏷️ Total Coconut Stock"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(headerDarkBlue)
            setPadding(1, 0, 0, dp(3))
        }
        val stockBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        spStockBatch = Spinner(this).apply {
            background = roundBg(fieldTint, 8, borderBlue, 1)
            minimumHeight = dp(38)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(3)
            }
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    updateStockInfo(position)
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        tvStockInfoBanner = TextView(this).apply {
            text = "Loading..."
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#166534"))
            background = roundBg(Color.parseColor("#DCFCE7"), 8, Color.parseColor("#86EFAC"), 1)
            setPadding(dp(9), dp(7), dp(9), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        stockBody.addView(spStockBatch)
        stockBody.addView(tvStockInfoBanner)

        llNewBillView.addView(
            twoColRow(
                orderedCard("📦 Item *", spItem),
                orderedCard("🏷️ Stock", stockBody, customHeaderTv = tvStockSectionTitle)
            )
        )

        // -----------------------------------------------------------
        // ROW 3 (2 COLUMNS): CUSTOMER NAME  |  CASH PERSON / OUTSTANDING
        // -----------------------------------------------------------
        val custInputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        actvCustomer = AutoCompleteTextView(this).apply {
            hint = "Cash / Search..."
            threshold = 1
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = roundBg(cardWhite, 8, borderGray, 1)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            minHeight = dp(38)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { showDropDown() }
            setOnItemClickListener { parent, _, position, _ ->
                val picked = parent.getItemAtPosition(position)?.toString() ?: ""
                setText(picked)
                setSelection(picked.length)
                updateCustomerOutstanding(picked)
                updateCashPersonVisibility()
                updatePaymentFieldVisibility()
                refreshLiveSummary()
                if (picked.equals("Cash", true)) {
                    focusFieldWithKeyboard(actvCashPersonName)
                } else {
                    focusPrimaryQtyField()
                }
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    updateCustomerOutstanding(s?.toString() ?: "")
                    updateCashPersonVisibility()
                    updatePaymentFieldVisibility()
                    refreshLiveSummary()
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        val custPopupBtn = TextView(this).apply {
            text = "▾"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(headerBlue)
            gravity = Gravity.CENTER
            background = roundBg(fieldTint, 7, borderBlue, 1)
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(36)).apply {
                marginStart = dp(4)
            }
            setOnClickListener { showCustomerPopupDialog() }
        }
        custInputRow.addView(actvCustomer)
        custInputRow.addView(custPopupBtn)

        tvCustomerRightTitle = TextView(this).apply {
            text = "🧑 நபர் பெயர் (Cash)"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(headerDarkBlue)
            setPadding(1, 0, 0, dp(3))
        }
        val custRightBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        llCashPersonBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        actvCashPersonName = AutoCompleteTextView(this).apply {
            hint = "தமிழ் பெயர் டைப் / தேர்வு"
            threshold = 1
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = roundBg(fieldTint, 8, borderBlue, 1)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            minHeight = dp(38)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                if (uniqueCashPersonNames.isNotEmpty()) showDropDown()
            }
            setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus && uniqueCashPersonNames.isNotEmpty()) {
                    showDropDown()
                }
            }
            setOnItemClickListener { parent, _, position, _ ->
                val chosenPerson = parent.getItemAtPosition(position)?.toString() ?: ""
                setText(chosenPerson)
                setSelection(chosenPerson.length)
                focusPrimaryQtyField()
            }
        }
        llCashPersonBox.addView(actvCashPersonName)

        tvCustomerOutstanding = TextView(this).apply {
            text = "✓ Out: Rs. 0.00"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#166534"))
            background = roundBg(Color.parseColor("#DCFCE7"), 8, Color.parseColor("#86EFAC"), 1)
            setPadding(dp(9), dp(7), dp(9), dp(7))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        custRightBody.addView(llCashPersonBox)
        custRightBody.addView(tvCustomerOutstanding)

        llNewBillView.addView(
            twoColRow(
                orderedCard("👤 Customer *", custInputRow),
                orderedCard("🧑 Cash Person", custRightBody, customHeaderTv = tvCustomerRightTitle)
            )
        )

        // -----------------------------------------------------------
        // ROW 4 & 5 (2 COLUMNS): COCONUT ENTRY
        //   Row 4: KGs *  |  Rate / Kg *
        //   Row 5: Coconut Type (BIG/MEDIUM/PODI)  |  Coconut Quality (GOOD/DAMAGE/...)
        // -----------------------------------------------------------
        llCoconut2ColSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        etCocoKgs = makeLargeEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            textSize = 16.5f
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        etCocoRate = makeLargeEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            textSize = 16.5f
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        llCoconut2ColSection.addView(
            twoColRow(
                orderedCard("⚖️ KGs *", etCocoKgs),
                orderedCard("💲 Rate / Kg *", etCocoRate)
            )
        )

        spCocoType = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SalesActivity,
                android.R.layout.simple_spinner_dropdown_item,
                coconutTypeOptions
            )
            setSelection(0)
            background = roundBg(fieldTint, 8, borderBlue, 1)
            minimumHeight = dp(38)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        spCocoQuality = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SalesActivity,
                android.R.layout.simple_spinner_dropdown_item,
                coconutQualityOptions
            )
            setSelection(0)
            background = roundBg(fieldTint, 8, borderBlue, 1)
            minimumHeight = dp(38)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        llCoconut2ColSection.addView(
            twoColRow(
                orderedCard("🥥 Coconut Type", spCocoType),
                orderedCard("⭐ Coconut Quality", spCocoQuality)
            )
        )
        llNewBillView.addView(llCoconut2ColSection)

        // -----------------------------------------------------------
        // ROW 4 & 5 (2 COLUMNS): ONION ENTRY (Shown only when non-Coconut selected)
        //   Row 4: KGs *  |  Rate / Kg *
        //   Row 5: Bags (x₹10)  |  Base Amount
        // -----------------------------------------------------------
        llOnion2ColSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }

        etOnionKgs = makeLargeEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            textSize = 16.5f
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        etOnionRate = makeLargeEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            textSize = 16.5f
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        llOnion2ColSection.addView(
            twoColRow(
                orderedCard("⚖️ KGs *", etOnionKgs),
                orderedCard("💲 Rate / Kg *", etOnionRate)
            )
        )

        etOnionBags = makeLargeEdit("0", InputType.TYPE_CLASS_NUMBER, tinted = true).apply {
            setText("0")
            textSize = 16f
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        etOnionAmount = makeLargeEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tinted = true, readOnly = true).apply {
            setText("0.00")
            textSize = 16f
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        llOnion2ColSection.addView(
            twoColRow(
                orderedCard("🛍️ No. of Bags (x₹10)", etOnionBags),
                orderedCard("🧮 Base Amount", etOnionAmount)
            )
        )
        llNewBillView.addView(llOnion2ColSection)

        // -----------------------------------------------------------
        // ROW 6 (2 COLUMNS): ROUND OFF (+/-)  |  NET AMOUNT
        // -----------------------------------------------------------
        etRoundOff = makeLargeEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED).apply {
            setText("0.00")
            textSize = 16f
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        etCocoAmount = makeLargeEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tinted = true, readOnly = true).apply {
            setText("0.00")
            visibility = View.GONE
        }
        etItemTotalWithRoundOff = makeLargeEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tinted = true, readOnly = true).apply {
            setText("0.00")
            textSize = 16f
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        llNewBillView.addView(etCocoAmount)
        llNewBillView.addView(
            twoColRow(
                orderedCard("🔢 Round Off (+/-)", etRoundOff),
                orderedCard("💵 Net Amount (Rs)", etItemTotalWithRoundOff)
            )
        )

        val calcAllLineWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (isSyncingInputs) return
                recalculateCurrentItemTotals()
            }
            override fun afterTextChanged(s: Editable?) {}
        }
        etCocoKgs.addTextChangedListener(calcAllLineWatcher)
        etCocoRate.addTextChangedListener(calcAllLineWatcher)
        etOnionBags.addTextChangedListener(calcAllLineWatcher)
        etOnionKgs.addTextChangedListener(calcAllLineWatcher)
        etOnionRate.addTextChangedListener(calcAllLineWatcher)
        etRoundOff.addTextChangedListener(calcAllLineWatcher)

        // -----------------------------------------------------------
        // ROW 7 (2 COLUMNS TABLE LAYOUT):
        //   LEFT = PAYMENT MODE  |  RIGHT = SALES SUMMARY
        // -----------------------------------------------------------
        val row7Table = TableLayout(this).apply {
            isStretchAllColumns = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val tableRow = TableRow(this).apply {
            layoutParams = TableLayout.LayoutParams(
                TableLayout.LayoutParams.MATCH_PARENT,
                TableLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val paymentWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        llCashPaymentRadioRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(4)
            }
        }
        rgCashPayType = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            background = roundBg(fieldTint, 7, borderBlue, 1)
            setPadding(dp(3), dp(1), dp(3), dp(1))
        }
        rbPayCash = RadioButton(this).apply {
            id = View.generateViewId()
            text = "Cash"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(dp(1), dp(1), dp(4), dp(1))
        }
        rbPayGpay = RadioButton(this).apply {
            id = View.generateViewId()
            text = "GPay"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(dp(1), dp(1), dp(4), dp(1))
        }
        rbPaySplit = RadioButton(this).apply {
            id = View.generateViewId()
            text = "Split"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(dp(1), dp(1), dp(2), dp(1))
        }
        rgCashPayType.addView(rbPayCash)
        rgCashPayType.addView(rbPayGpay)
        rgCashPayType.addView(rbPaySplit)
        rgCashPayType.check(rbPayCash.id)
        rgCashPayType.setOnCheckedChangeListener { _, checkedId ->
            if (isUpdatingPayment) return@setOnCheckedChangeListener
            applyCashCustomerPaymentMode(checkedId)
            if (checkedId == rbPaySplit.id) {
                focusFieldWithKeyboard(etCashAmt)
            }
        }
        llCashPaymentRadioRow.addView(rgCashPayType)
        paymentWrap.addView(llCashPaymentRadioRow)

        etCashAmt = makeLargeEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tinted = true).apply {
            setText("0.00")
            textSize = 15f
        }
        etGpayAmt = makeLargeEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tinted = true).apply {
            setText("0.00")
            textSize = 15f
        }
        etCreditAmt = makeLargeEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tinted = true).apply {
            setText("0.00")
            textSize = 15f
        }

        val cashGpayRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(4)
            }
            addView(labeledBox("Cash ₹", etCashAmt, 1f, endMarginDp = 3))
            addView(labeledBox("GPay ₹", etGpayAmt, 1f, startMarginDp = 3))
        }
        paymentWrap.addView(cashGpayRow)

        llCreditBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            addView(TextView(this@SalesActivity).apply {
                text = "Credit ₹: "
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(inkMuted)
            })
            etCreditAmt.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(etCreditAmt)
        }
        paymentWrap.addView(llCreditBox)

        val leftPaymentCard = orderedCard("💳 Payment Mode", paymentWrap).apply {
            layoutParams = TableRow.LayoutParams(
                0,
                TableRow.LayoutParams.MATCH_PARENT,
                1f
            ).apply {
                marginEnd = dp(3)
            }
        }

        // Right Cell: Sales Summary
        val rightSumCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 10, borderBlue, 1)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            elevation = dp(1).toFloat()
            layoutParams = TableRow.LayoutParams(
                0,
                TableRow.LayoutParams.MATCH_PARENT,
                1f
            ).apply {
                marginStart = dp(3)
            }
        }
        rightSumCard.addView(TextView(this).apply {
            text = "📊 Sales Summary"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(headerDarkBlue)
            setPadding(1, 0, 0, dp(3))
        })

        tvSummaryItems = TextView(this).apply {
            text = "Item: COCONUT"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
        }
        tvSummaryQty = TextView(this).apply {
            text = "Qty : 0.00 Kgs"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(0, 0, 0, dp(5))
        }
        rightSumCard.addView(tvSummaryItems)
        rightSumCard.addView(tvSummaryQty)

        val totalGreenBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = roundBg(Color.parseColor("#DCFCE7"), 8, Color.parseColor("#86EFAC"), 1)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        totalGreenBox.addView(TextView(this).apply {
            text = "TOTAL AMOUNT"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            gravity = Gravity.CENTER
        })
        tvGrandTotal = TextView(this).apply {
            text = "₹0.00"
            textSize = 21f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#14532D"))
            gravity = Gravity.CENTER
        }
        totalGreenBox.addView(tvGrandTotal)
        rightSumCard.addView(totalGreenBox)

        tableRow.addView(leftPaymentCard)
        tableRow.addView(rightSumCard)
        row7Table.addView(tableRow)
        llNewBillView.addView(row7Table)

        val payWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (isUpdatingPayment) return
                recalculateCreditForNamedCustomer()
            }
            override fun afterTextChanged(s: Editable?) {}
        }
        etCashAmt.addTextChangedListener(payWatcher)
        etGpayAmt.addTextChangedListener(payWatcher)

        attachSmartZeroClear(etRoundOff, "0.00")
        attachSmartZeroClear(etOnionBags, "0")
        attachSmartZeroClear(etCocoKgs, "")
        attachSmartZeroClear(etCocoRate, "")
        attachSmartZeroClear(etOnionKgs, "")
        attachSmartZeroClear(etOnionRate, "")
        attachSmartZeroClear(etCashAmt, "0.00")
        attachSmartZeroClear(etGpayAmt, "0.00")

        // EDIT BILL VIEW
        svEditBillWrapper = ScrollView(this).apply {
            visibility = View.GONE
            setPadding(dp(10), dp(10), dp(10), dp(16))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        llEditBillView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 14, borderBlue, 1)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        svEditBillWrapper.addView(llEditBillView)
        rootContainer.addView(svEditBillWrapper)

        addEditLabel(llEditBillView, "Stock ID (Descending Order)")
        spEditStockId = Spinner(this).apply {
            background = roundBg(fieldTint, 10, borderBlue, 1)
            minimumHeight = dp(44)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(6)
            }
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    filterSavedSalesBySelectedStock(position)
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        llEditBillView.addView(spEditStockId)

        tvEditStockInfo = TextView(this).apply {
            text = "Stock Info: -"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(headerDarkBlue)
            background = roundBg(fieldTint, 8, borderBlue, 1)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }
        llEditBillView.addView(tvEditStockInfo)

        addEditLabel(llEditBillView, "Select Saved Sale Record (Descending Order)")
        spSavedSales = Spinner(this).apply {
            background = roundBg(fieldTint, 10, borderBlue, 1)
            minimumHeight = dp(46)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(12)
            }
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    populateEditSale(position)
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        llEditBillView.addView(spSavedSales)

        addEditLabel(llEditBillView, "Customer Name")
        etEditCustomer = makeVerticalEdit("Customer Name", InputType.TYPE_CLASS_TEXT)
        llEditBillView.addView(etEditCustomer)

        addEditLabel(llEditBillView, "Item Name")
        etEditItem = makeVerticalEdit("Item", InputType.TYPE_CLASS_TEXT)
        llEditBillView.addView(etEditItem)

        val editCocoDropdownRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }
        spEditCocoType = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SalesActivity,
                android.R.layout.simple_spinner_dropdown_item,
                coconutTypeOptions
            )
            background = roundBg(fieldTint, 10, borderBlue, 1)
            minimumHeight = dp(44)
        }
        spEditCocoQuality = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SalesActivity,
                android.R.layout.simple_spinner_dropdown_item,
                coconutQualityOptions
            )
            background = roundBg(fieldTint, 10, borderBlue, 1)
            minimumHeight = dp(44)
        }
        editCocoDropdownRow.addView(labeledBox("Coconut Type", spEditCocoType, 1f, endMarginDp = 4))
        editCocoDropdownRow.addView(labeledBox("Coconut Quality", spEditCocoQuality, 1f, startMarginDp = 4))
        llEditBillView.addView(editCocoDropdownRow)

        addEditLabel(llEditBillView, "Bags")
        etEditBags = makeVerticalEdit("Bags", InputType.TYPE_CLASS_NUMBER)
        llEditBillView.addView(etEditBags)

        addEditLabel(llEditBillView, "Quantity (Kgs)")
        etEditKgs = makeVerticalEdit("Kgs", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        llEditBillView.addView(etEditKgs)

        addEditLabel(llEditBillView, "Rate / Kg")
        etEditRate = makeVerticalEdit("Rate", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        llEditBillView.addView(etEditRate)

        addEditLabel(llEditBillView, "Amount")
        etEditAmount = makeVerticalEdit("Amount", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tinted = true)
        llEditBillView.addView(etEditAmount)

        addEditLabel(llEditBillView, "Cash")
        etEditCash = makeVerticalEdit("Cash", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        llEditBillView.addView(etEditCash)

        addEditLabel(llEditBillView, "GPay")
        etEditGpay = makeVerticalEdit("GPay", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        llEditBillView.addView(etEditGpay)

        addEditLabel(llEditBillView, "Credit")
        etEditCredit = makeVerticalEdit("Credit", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        llEditBillView.addView(etEditCredit)

        val editBtnPair = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
        }
        editBtnPair.addView(Button(this).apply {
            text = "UPDATE SAVED SALE"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBg(headerBlue, 10)
            minHeight = dp(50)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply {
                marginEnd = dp(5)
            }
            setOnClickListener { updateSavedSaleRecord() }
        })
        editBtnPair.addView(Button(this).apply {
            text = "🗑 DELETE"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBg(redBtn, 10)
            minHeight = dp(50)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f).apply {
                marginStart = dp(5)
            }
            setOnClickListener { confirmDeleteSavedSale() }
        })
        llEditBillView.addView(editBtnPair)

        // BOTTOM ACTION BAR
        bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(pageBg)
            setPadding(dp(8), dp(4), dp(8), dp(8))
        }

        btnPrintBill = Button(this).apply {
            text = "🖨 Print"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundBg(purpleBtn, 10)
            minHeight = dp(46)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f).apply {
                marginEnd = dp(4)
            }
            setOnClickListener { previewAndShareBill(forceShare = false) }
        }

        btnSaveSales = Button(this).apply {
            text = "✓ Save & Update Stock"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundBg(greenBtn, 10)
            minHeight = dp(46)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.45f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            }
            setOnClickListener { confirmAndSaveSale() }
        }

        btnClear = Button(this).apply {
            text = "🗑 Clear"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundBg(orangeBtn, 10)
            minHeight = dp(46)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f).apply {
                marginStart = dp(4)
            }
            setOnClickListener { resetPage() }
        }

        bottomBar.addView(btnPrintBill)
        bottomBar.addView(btnSaveSales)
        bottomBar.addView(btnClear)
        rootContainer.addView(bottomBar)

        setContentView(rootContainer)
    }

    private fun buildCurrentSaleItem(): DirectSaleItem? {
        val itemName = spItem.selectedItem?.toString() ?: "COCONUT"
        val isCoco = itemName.equals("COCONUT", true)

        val kgs: Double
        val rate: Double
        val bags: Int
        val bagCharges: Double
        val baseAmt: Double
        val cocoTypeVal: String
        val qualityVal: String

        if (isCoco) {
            kgs = etCocoKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
            rate = etCocoRate.text.toString().trim().toDoubleOrNull() ?: 0.0
            bags = 0
            bagCharges = 0.0
            baseAmt = kgs * rate
            cocoTypeVal = spCocoType.selectedItem?.toString() ?: "BIG"
            qualityVal = spCocoQuality.selectedItem?.toString() ?: "GOOD"
        } else {
            kgs = etOnionKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
            rate = etOnionRate.text.toString().trim().toDoubleOrNull() ?: 0.0
            bags = etOnionBags.text.toString().trim().toIntOrNull() ?: 0
            bagCharges = bags * bagChargeRate
            baseAmt = (kgs * rate) + bagCharges
            cocoTypeVal = "STANDARD"
            qualityVal = "GOOD"
        }

        val roundVal = etRoundOff.text.toString().trim().toDoubleOrNull() ?: 0.0
        val finalAmt = (baseAmt + roundVal).coerceAtLeast(0.0)

        if (kgs <= 0.0 || rate < 0.0) return null

        val selectedBatchId = if (isCoco) {
            ""
        } else {
            filteredBatches.getOrNull(spStockBatch.selectedItemPosition)?.id ?: ""
        }

        return DirectSaleItem(
            itemName = itemName,
            coconutType = cocoTypeVal,
            qualityCategory = qualityVal,
            stockId = selectedBatchId,
            bags = bags,
            bagCharges = bagCharges,
            kgs = kgs,
            rate = rate,
            baseAmount = baseAmt,
            roundOff = roundVal,
            amount = finalAmt,
            paymentTag = paymentTag()
        )
    }

    private fun currentBillTotal(): Double {
        return etItemTotalWithRoundOff.text.toString().trim().toDoubleOrNull() ?: 0.0
    }

    private fun recalculateCurrentItemTotals() {
        if (!::etItemTotalWithRoundOff.isInitialized) return
        val baseAmt = if (isCoconutItem()) {
            val k = etCocoKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
            val r = etCocoRate.text.toString().trim().toDoubleOrNull() ?: 0.0
            val bAmt = k * r
            etCocoAmount.setText(fmtPlain(bAmt))
            bAmt
        } else {
            val bags = etOnionBags.text.toString().trim().toIntOrNull() ?: 0
            val k = etOnionKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
            val r = etOnionRate.text.toString().trim().toDoubleOrNull() ?: 0.0
            val bAmt = (k * r) + (bags * bagChargeRate)
            etOnionAmount.setText(fmtPlain(bAmt))
            bAmt
        }

        val roundVal = etRoundOff.text.toString().trim().toDoubleOrNull() ?: 0.0
        val finalAmt = (baseAmt + roundVal).coerceAtLeast(0.0)
        etItemTotalWithRoundOff.setText(fmtPlain(finalAmt))

        refreshLiveSummary()
        updatePaymentFieldVisibility()
    }

    private fun refreshLiveSummary() {
        if (!::tvGrandTotal.isInitialized) return
        val itemName = spItem.selectedItem?.toString() ?: "COCONUT"
        val kgs = if (isCoconutItem()) {
            etCocoKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        } else {
            etOnionKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        }
        val totalAmt = currentBillTotal()

        tvSummaryItems.text = "Item: $itemName"
        tvSummaryQty.text = "Qty : ${fmtKgs(kgs)} Kgs"
        tvGrandTotal.text = "₹${fmtMoney(totalAmt)}"
    }

    private fun updateItemModeRows() {
        if (!::llCoconut2ColSection.isInitialized || !::llOnion2ColSection.isInitialized) return
        if (isCoconutItem()) {
            llCoconut2ColSection.visibility = View.VISIBLE
            llOnion2ColSection.visibility = View.GONE
            etOnionBags.setText("0")

            if (::tvStockSectionTitle.isInitialized) {
                tvStockSectionTitle.text = "🏷️ Total Coconut Stock"
            }
            if (::spStockBatch.isInitialized) {
                spStockBatch.visibility = View.GONE
            }
        } else {
            llCoconut2ColSection.visibility = View.GONE
            llOnion2ColSection.visibility = View.VISIBLE

            if (::tvStockSectionTitle.isInitialized) {
                tvStockSectionTitle.text = "🏷️ Select Stock ID"
            }
            if (::spStockBatch.isInitialized) {
                spStockBatch.visibility = View.VISIBLE
            }
        }
        recalculateCurrentItemTotals()
        filterBatches()
    }

    private fun updateCashPersonVisibility() {
        if (!::llCashPersonBox.isInitialized) return
        if (isCashCustomer()) {
            tvCustomerRightTitle.text = "🧑 நபர் பெயர் (Cash)"
            llCashPersonBox.visibility = View.VISIBLE
            tvCustomerOutstanding.visibility = View.GONE
        } else {
            tvCustomerRightTitle.text = "💰 Customer Balance"
            llCashPersonBox.visibility = View.GONE
            tvCustomerOutstanding.visibility = View.VISIBLE
            actvCashPersonName.setText("")
        }
    }

    private fun refreshCashPersonAdapter() {
        if (!::actvCashPersonName.isInitialized) return
        val sortedPersons = uniqueCashPersonNames.sortedWith(String.CASE_INSENSITIVE_ORDER)
        actvCashPersonName.setAdapter(
            ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, sortedPersons)
        )
    }

    private fun showCustomerPopupDialog() {
        val options = if (customerNames.isEmpty()) arrayOf("Cash") else customerNames.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Select Customer")
            .setItems(options) { _, which ->
                val chosen = options[which]
                actvCustomer.setText(chosen)
                actvCustomer.setSelection(chosen.length)
                updateCustomerOutstanding(chosen)
                updateCashPersonVisibility()
                updatePaymentFieldVisibility()
                refreshLiveSummary()
                if (chosen.equals("Cash", true)) {
                    focusFieldWithKeyboard(actvCashPersonName)
                } else {
                    focusPrimaryQtyField()
                }
            }
            .show()
    }

    private fun switchBillMode(editMode: Boolean) {
        if (editMode) {
            llNewBillView.visibility = View.GONE
            bottomBar.visibility = View.GONE
            svEditBillWrapper.visibility = View.VISIBLE
            btnTabEditBill.setTextColor(headerDarkBlue)
            btnTabEditBill.background = roundBg(Color.WHITE, 8)
            btnTabNewBill.setTextColor(Color.WHITE)
            btnTabNewBill.background = roundBg(Color.parseColor("#2563EB"), 8, Color.parseColor("#93C5FD"), 1)
            setupEditStockDropdownDesc()
            loadSavedSalesForEdit()
        } else {
            llNewBillView.visibility = View.VISIBLE
            bottomBar.visibility = View.VISIBLE
            svEditBillWrapper.visibility = View.GONE
            btnTabNewBill.setTextColor(headerDarkBlue)
            btnTabNewBill.background = roundBg(Color.WHITE, 8)
            btnTabEditBill.setTextColor(Color.WHITE)
            btnTabEditBill.background = roundBg(Color.parseColor("#2563EB"), 8, Color.parseColor("#93C5FD"), 1)
            focusPrimaryQtyField()
        }
    }

    private fun updateCustomerOutstanding(nameRaw: String) {
        val key = nameRaw.trim().replace("\\s+".toRegex(), " ").lowercase(Locale.getDefault())
        val outAmt = customerOutstandingMap[key] ?: 0.0
        tvCustomerOutstanding.text = "✓ Out: Rs. ${fmtMoney(outAmt)}"
    }

    private fun applyCashCustomerPaymentMode(checkedId: Int) {
        if (!isCashCustomer()) return
        val total = currentBillTotal()
        isUpdatingPayment = true
        when (checkedId) {
            rbPayCash.id -> {
                etCashAmt.setText(fmtPlain(total))
                etGpayAmt.setText("0.00")
                etCreditAmt.setText("0.00")
            }
            rbPayGpay.id -> {
                etCashAmt.setText("0.00")
                etGpayAmt.setText(fmtPlain(total))
                etCreditAmt.setText("0.00")
            }
            rbPaySplit.id -> {
                if (!etCashAmt.hasFocus() && !etGpayAmt.hasFocus()) {
                    etCashAmt.setText("")
                    etGpayAmt.setText("")
                    etCreditAmt.setText("0.00")
                }
            }
        }
        isUpdatingPayment = false
    }

    private fun updatePaymentFieldVisibility() {
        if (!::llCreditBox.isInitialized) return
        if (isCashCustomer()) {
            llCreditBox.visibility = View.GONE
            if (::llCashPaymentRadioRow.isInitialized) {
                llCashPaymentRadioRow.visibility = View.VISIBLE
                applyCashCustomerPaymentMode(rgCashPayType.checkedRadioButtonId)
            }
        } else {
            if (::llCashPaymentRadioRow.isInitialized) {
                llCashPaymentRadioRow.visibility = View.GONE
            }
            llCreditBox.visibility = View.VISIBLE
            recalculateCreditForNamedCustomer()
        }
    }

    private fun recalculateCreditForNamedCustomer() {
        if (isCashCustomer()) return
        val total = currentBillTotal()
        val cashVal = etCashAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        val gpayVal = etGpayAmt.text.toString().trim().toDoubleOrNull() ?: 0.0

        val creditVal = if (abs(cashVal) < 0.005 && abs(gpayVal) < 0.005) {
            total
        } else {
            (total - (cashVal + gpayVal)).coerceAtLeast(0.0)
        }

        isUpdatingPayment = true
        etCreditAmt.setText(fmtPlain(creditVal))
        isUpdatingPayment = false
    }

    private fun paymentTag(): String {
        val cash = etCashAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        val gpay = etGpayAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        val credit = if (isCashCustomer()) 0.0 else (etCreditAmt.text.toString().trim().toDoubleOrNull() ?: 0.0)

        val active = ArrayList<String>()
        if (cash > 0.0) active.add("CASH")
        if (gpay > 0.0) active.add("GPAY")
        if (credit > 0.0) active.add("CREDIT")

        return when {
            active.size > 1 -> active.joinToString("+")
            active.size == 1 -> active[0]
            isCashCustomer() && ::rgCashPayType.isInitialized && rgCashPayType.checkedRadioButtonId == rbPayGpay.id -> "GPAY"
            isCashCustomer() -> "CASH"
            else -> "CREDIT"
        }
    }

    private fun loadCustomers() {
        db.collection("customers").get().addOnSuccessListener { custSnap ->
            db.collection("sales").get().addOnSuccessListener { salesSnap ->
                db.collection("receipts").get().addOnSuccessListener { recSnap ->
                    customerNames.clear()
                    customerIdMap.clear()
                    customerPhoneMap.clear()
                    customerOutstandingMap.clear()
                    customerNames.add("Cash")

                    val seenPersonKeys = HashSet<String>()
                    uniqueCashPersonNames.clear()

                    fun addUniquePerson(rawPerson: String) {
                        val cleaned = rawPerson.trim().replace("\\s+".toRegex(), " ")
                        if (cleaned.isEmpty() || cleaned.equals("null", true) || cleaned == "-" || cleaned.equals("Cash", true)) return
                        val pKey = cleaned.lowercase(Locale.getDefault())
                        if (seenPersonKeys.add(pKey)) {
                            uniqueCashPersonNames.add(cleaned)
                        }
                    }

                    val idToNameKey = HashMap<String, String>()
                    val opBalMap = HashMap<String, Double>()
                    val salesTotalMap = HashMap<String, Double>()
                    val incomeTotalMap = HashMap<String, Double>()
                    val discTotalMap = HashMap<String, Double>()
                    val receiptLinkedRefs = HashSet<String>()

                    fun normKey(raw: String): String =
                        raw.trim().replace("\\s+".toRegex(), " ").lowercase(Locale.getDefault())

                    for (doc in custSnap.documents) {
                        val name = (doc.getString("name") ?: doc.getString("customerName") ?: "").trim()
                        if (name.isEmpty()) continue
                        val key = normKey(name)
                        if (!customerNames.contains(name)) customerNames.add(name)
                        customerIdMap[key] = doc.id
                        idToNameKey[doc.id] = key

                        val phone = (
                            doc.getString("contact")
                                ?: doc.getString("phone")
                                ?: doc.getString("mobile")
                                ?: doc.getString("phoneNumber")
                                ?: ""
                            ).trim()
                        if (phone.isNotEmpty() && phone != "0" && phone != "-") {
                            customerPhoneMap[key] = phone
                        }

                        opBalMap[key] = safeNum(doc, "opbal", "openingBalance", "opBal")
                    }

                    for (doc in recSnap.documents) {
                        addUniquePerson(doc.getString("cashPersonName") ?: doc.getString("personName") ?: "")

                        val linkedBill = (doc.getString("billNo") ?: doc.getString("saleId") ?: "").trim().lowercase(Locale.getDefault())
                        if (linkedBill.isNotEmpty()) receiptLinkedRefs.add(linkedBill)

                        val rawAllocs = doc.get("billAllocations") as? List<*>
                        if (rawAllocs != null) {
                            for (a in rawAllocs) {
                                val m = a as? Map<*, *> ?: continue
                                val bId = m["billDocId"]?.toString()?.trim()?.lowercase(Locale.getDefault()) ?: ""
                                val bNo = m["billNo"]?.toString()?.trim()?.lowercase(Locale.getDefault()) ?: ""
                                if (bId.isNotEmpty()) receiptLinkedRefs.add(bId)
                                if (bNo.isNotEmpty()) receiptLinkedRefs.add(bNo)
                            }
                        }

                        val cId = (doc.getString("customerId") ?: "").trim()
                        val rawName = (doc.getString("customerName") ?: doc.getString("name") ?: doc.getString("partyName") ?: "").trim()
                        val key = idToNameKey[cId] ?: normKey(rawName)
                        if (key.isEmpty() || key == "cash") continue

                        val amt = safeNum(doc, "amount", "paidAmount")
                        val disc = safeNum(doc, "discount")
                        incomeTotalMap[key] = (incomeTotalMap[key] ?: 0.0) + amt
                        discTotalMap[key] = (discTotalMap[key] ?: 0.0) + disc
                    }

                    for (doc in salesSnap.documents) {
                        addUniquePerson(doc.getString("cashPersonName") ?: doc.getString("personName") ?: "")

                        val cId = (doc.getString("customerId") ?: "").trim()
                        val rawName = (doc.getString("customerName") ?: doc.getString("name") ?: doc.getString("partyName") ?: "").trim()
                        val key = idToNameKey[cId] ?: normKey(rawName)
                        if (key.isEmpty() || key == "cash") continue

                        if (rawName.isNotEmpty() && !customerNames.any { it.equals(rawName, ignoreCase = true) }) {
                            customerNames.add(rawName)
                        }

                        val tot = safeNum(doc, "grandTotal", "amount", "totalAmount")
                        val billNo = (doc.getString("billNo") ?: "").trim().lowercase(Locale.getDefault())
                        val alreadyInReceipts = (billNo.isNotEmpty() && receiptLinkedRefs.contains(billNo)) ||
                            receiptLinkedRefs.contains(doc.id.lowercase(Locale.getDefault()))

                        val explicitCash = safeNum(doc, "cash", "cashAmt", "cashAmount")
                        val explicitGpay = safeNum(doc, "gpay", "gpayAmt", "upi", "upiAmount")
                        val explicitCredit = safeNum(doc, "credit", "creditAmt", "creditAmount", "balanceAmount")
                        val pMode = (doc.getString("paymentMode") ?: doc.getString("payMode") ?: doc.getString("paymentTag") ?: "").trim()

                        val unlinkedPaid = when {
                            alreadyInReceipts -> 0.0
                            explicitCash > 0.0 || explicitGpay > 0.0 -> explicitCash + explicitGpay
                            explicitCredit > 0.0 -> (tot - explicitCredit).coerceAtLeast(0.0)
                            pMode.equals("Credit", ignoreCase = true) -> 0.0
                            else -> tot
                        }

                        salesTotalMap[key] = (salesTotalMap[key] ?: 0.0) + tot
                        if (unlinkedPaid > 0.0) {
                            incomeTotalMap[key] = (incomeTotalMap[key] ?: 0.0) + unlinkedPaid
                        }
                    }

                    val allKeys = (opBalMap.keys + salesTotalMap.keys + incomeTotalMap.keys).toSet()
                    for (k in allKeys) {
                        val op = opBalMap[k] ?: 0.0
                        val sal = salesTotalMap[k] ?: 0.0
                        val inc = incomeTotalMap[k] ?: 0.0
                        val disc = discTotalMap[k] ?: 0.0
                        val liveOut = (op + sal - inc - disc).coerceAtLeast(0.0)
                        customerOutstandingMap[k] = liveOut
                    }

                    customerNames.sortWith { a, b ->
                        when {
                            a.equals("Cash", true) -> -1
                            b.equals("Cash", true) -> 1
                            else -> a.compareTo(b, ignoreCase = true)
                        }
                    }

                    actvCustomer.setAdapter(
                        ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, customerNames)
                    )
                    refreshCashPersonAdapter()
                    updateCustomerOutstanding(actvCustomer.text.toString())
                }
            }
        }
    }

    private fun loadStockBatches() {
        db.collection("stock_batches")
            .get()
            .addOnSuccessListener { snap ->
                allBatches.clear()
                for (doc in snap.documents) {
                    val gross = resolveGrossKgs(doc)
                    if (gross <= 0.005) continue

                    val item = (doc.getString("itemName") ?: doc.getString("name") ?: "COCONUT").trim()
                    val net = safeNum(doc, "netKgs", "netKg", "availableKgs", "balanceKgs", "qtyKgs")
                    val bags = safeNum(doc, "availableBags", "balanceBags", "bags", "bagCount").toInt()
                    val rate = safeNum(doc, "rate", "purchaseRate", "price")
                    val code = (
                        doc.getString("stockCode")
                            ?: doc.getString("batchNo")
                            ?: doc.getString("lotNo")
                            ?: doc.getString("date")
                            ?: "BATCH"
                        ).trim()

                    allBatches.add(
                        BatchEntry(
                            id = doc.id,
                            code = code,
                            itemName = item,
                            grossKgs = gross,
                            netKgs = net,
                            bags = bags,
                            rate = rate,
                            sortTime = resolveBatchSortTime(doc)
                        )
                    )
                }

                allBatches.sortBy { it.sortTime }
                filterBatches()
                if (::spEditStockId.isInitialized) {
                    setupEditStockDropdownDesc()
                }
            }
    }

    private fun filterBatches() {
        if (!::spItem.isInitialized) return
        val selected = spItem.selectedItem?.toString() ?: "COCONUT"
        val isCoco = selected.equals("COCONUT", true)
        filteredBatches.clear()
        val labels = ArrayList<String>()

        var totalItemKgs = 0.0

        for (b in allBatches) {
            if (b.grossKgs <= 0.005) continue
            if (!b.itemName.equals(selected, true)) continue

            filteredBatches.add(b)
            totalItemKgs += b.grossKgs

            if (!isCoco) {
                labels.add("${b.code} (${b.bags}b | ${fmtKgs(b.grossKgs)}kg)")
            }
        }

        if (isCoco) {
            spStockBatch.visibility = View.GONE
            tvStockInfoBanner.setTextColor(Color.parseColor("#166534"))
            tvStockInfoBanner.background = roundBg(Color.parseColor("#DCFCE7"), 8, Color.parseColor("#86EFAC"), 1)
            tvStockInfoBanner.text = "${fmtKgs(totalItemKgs)} KGs"
        } else {
            spStockBatch.visibility = View.VISIBLE
            tvStockInfoBanner.setTextColor(headerDarkBlue)
            tvStockInfoBanner.background = roundBg(fieldTint, 8, borderBlue, 1)
            spStockBatch.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
            if (filteredBatches.isEmpty()) {
                tvStockInfoBanner.text = "0 Bags | 0.00 KGs"
            } else {
                updateStockInfo(0)
            }
        }
    }

    private fun updateStockInfo(pos: Int) {
        if (isCoconutItem()) return
        if (pos !in filteredBatches.indices) return
        val b = filteredBatches[pos]
        tvStockInfoBanner.text = "${b.bags} Bags | ${fmtKgs(b.grossKgs)} KGs"
        if (b.rate > 0.0 && etOnionRate.text.toString().isBlank()) {
            etOnionRate.setText(fmtPlain(b.rate))
        }
    }

    private fun generateNextBillNo() {
        db.collection("sales")
            .get()
            .addOnSuccessListener { snap ->
                var maxNum = 228
                for (doc in snap.documents) {
                    val num = (doc.getString("billNo") ?: "").filter { it.isDigit() }.toIntOrNull()
                    if (num != null && num > maxNum) maxNum = num
                }
                etBillNo.setText("SAL-${maxNum + 1}")
            }
    }

    private fun appendAutoReceiptsToBatch(
        batch: WriteBatch,
        dateStr: String,
        billNo: String,
        customerName: String,
        cashPerson: String,
        cashAmt: Double,
        gpayAmt: Double
    ) {
        val custId = customerIdMap[customerName.trim().lowercase(Locale.getDefault())] ?: ""
        val remarkNote = buildString {
            append("Auto Receipt ($billNo)")
            if (cashPerson.isNotEmpty()) append(" - $cashPerson")
        }

        if (cashAmt > 0.005) {
            val cashRecRef = db.collection("receipts").document()
            val cashRecData = hashMapOf<String, Any>(
                "id" to cashRecRef.id,
                "receiptNo" to "AUTO-$billNo-C",
                "billNo" to billNo,
                "date" to dateStr,
                "customerId" to custId,
                "customerName" to customerName,
                "name" to customerName,
                "cashPersonName" to cashPerson,
                "amount" to cashAmt,
                "discount" to 0.0,
                "totalSettled" to cashAmt,
                "payMode" to "Cash",
                "paymentMode" to "Cash",
                "remarks" to remarkNote,
                "isAutoCashSaleReceipt" to true,
                "timestamp" to System.currentTimeMillis()
            )
            batch.set(cashRecRef, cashRecData)
        }

        if (gpayAmt > 0.005) {
            val gpayRecRef = db.collection("receipts").document()
            val gpayRecData = hashMapOf<String, Any>(
                "id" to gpayRecRef.id,
                "receiptNo" to "AUTO-$billNo-G",
                "billNo" to billNo,
                "date" to dateStr,
                "customerId" to custId,
                "customerName" to customerName,
                "name" to customerName,
                "cashPersonName" to cashPerson,
                "amount" to gpayAmt,
                "discount" to 0.0,
                "totalSettled" to gpayAmt,
                "payMode" to "GPay / UPI",
                "paymentMode" to "GPay / UPI",
                "remarks" to remarkNote,
                "isAutoCashSaleReceipt" to true,
                "timestamp" to (System.currentTimeMillis() + 1)
            )
            batch.set(gpayRecRef, gpayRecData)
        }
    }

    private fun confirmAndSaveSale() {
        val line = buildCurrentSaleItem()
        if (line == null) {
            Toast.makeText(this, "Enter valid KGs", Toast.LENGTH_SHORT).show()
            focusPrimaryQtyField()
            return
        }

        val customer = actvCustomer.text.toString().trim().ifEmpty { "Cash" }
        val total = line.amount
        val cashInput = etCashAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        val gpayInput = etGpayAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        val creditInput = if (customer.equals("Cash", true)) {
            0.0
        } else {
            etCreditAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        }

        val effectiveCash = if (customer.equals("Cash", true) && abs(cashInput) < 0.005 && abs(gpayInput) < 0.005) {
            if (::rgCashPayType.isInitialized && rgCashPayType.checkedRadioButtonId == rbPayGpay.id) 0.0 else total
        } else {
            cashInput
        }

        val effectiveGpay = if (customer.equals("Cash", true) && abs(cashInput) < 0.005 && abs(gpayInput) < 0.005 &&
            ::rgCashPayType.isInitialized && rgCashPayType.checkedRadioButtonId == rbPayGpay.id
        ) {
            total
        } else {
            gpayInput
        }

        val billNo = etBillNo.text.toString().trim()
        val cashPerson = if (customer.equals("Cash", true)) {
            actvCashPersonName.text.toString().trim().replace("\\s+".toRegex(), " ")
        } else {
            ""
        }

        if (cashPerson.isNotEmpty() &&
            !uniqueCashPersonNames.any { it.equals(cashPerson, ignoreCase = true) }
        ) {
            uniqueCashPersonNames.add(cashPerson)
            refreshCashPersonAdapter()
        }

        val batch: WriteBatch = db.batch()
        val docRef = db.collection("sales").document()

        val record = hashMapOf<String, Any>(
            "date" to selectedDateStr,
            "billNo" to billNo,
            "lineIndex" to 1,
            "customerName" to customer,
            "name" to customer,
            "cashPersonName" to cashPerson,
            "personName" to cashPerson,
            "itemName" to line.itemName,
            "coconutType" to line.coconutType,
            "qualityCategory" to line.qualityCategory,
            "stockId" to line.stockId.ifEmpty { "TOTAL_STOCK" },
            "bags" to line.bags,
            "bagCharges" to line.bagCharges,
            "qtyKgs" to line.kgs,
            "netKgs" to line.kgs,
            "rate" to line.rate,
            "baseAmount" to line.baseAmount,
            "roundOff" to line.roundOff,
            "amount" to line.amount,
            "grandTotal" to line.amount,
            "cash" to effectiveCash,
            "gpay" to effectiveGpay,
            "credit" to creditInput,
            "paymentMode" to line.paymentTag,
            "createdAt" to System.currentTimeMillis()
        )
        batch.set(docRef, record)

        appendAutoReceiptsToBatch(
            batch = batch,
            dateStr = selectedDateStr,
            billNo = billNo,
            customerName = customer,
            cashPerson = cashPerson,
            cashAmt = effectiveCash,
            gpayAmt = effectiveGpay
        )

        if (line.itemName.equals("COCONUT", true)) {
            var remainingToDeduct = line.kgs
            val cocoBatches = allBatches.filter { it.itemName.equals("COCONUT", true) && it.grossKgs > 0.005 }
            for (bObj in cocoBatches) {
                if (remainingToDeduct <= 0.005) break
                val deductHere = minOf(bObj.grossKgs, remainingToDeduct)
                remainingToDeduct -= deductHere

                val updatedGross = (bObj.grossKgs - deductHere).coerceAtLeast(0.0)
                val updatedNet = (bObj.netKgs - deductHere).coerceAtLeast(0.0)
                val batchRef = db.collection("stock_batches").document(bObj.id)
                batch.update(
                    batchRef,
                    mapOf(
                        "grossKgs" to updatedGross,
                        "availableKgs" to updatedGross,
                        "balanceKgs" to updatedGross,
                        "totalKgs" to updatedGross,
                        "kgs" to updatedGross,
                        "netKgs" to updatedNet,
                        "status" to if (updatedGross <= 0.005) "SOLD_OUT" else "ACTIVE"
                    )
                )
            }
        } else if (line.stockId.isNotEmpty()) {
            val batchObj = allBatches.firstOrNull { it.id == line.stockId }
            if (batchObj != null) {
                val updatedGross = (batchObj.grossKgs - line.kgs).coerceAtLeast(0.0)
                val updatedNet = (batchObj.netKgs - line.kgs).coerceAtLeast(0.0)
                val updatedBags = (batchObj.bags - line.bags).coerceAtLeast(0)
                val batchRef = db.collection("stock_batches").document(line.stockId)
                batch.update(
                    batchRef,
                    mapOf(
                        "grossKgs" to updatedGross,
                        "availableKgs" to updatedGross,
                        "balanceKgs" to updatedGross,
                        "totalKgs" to updatedGross,
                        "kgs" to updatedGross,
                        "netKgs" to updatedNet,
                        "availableBags" to updatedBags,
                        "balanceBags" to updatedBags,
                        "bags" to updatedBags,
                        "status" to if (updatedGross <= 0.005) "SOLD_OUT" else "ACTIVE"
                    )
                )
            }
        }

        btnSaveSales.isEnabled = false

        batch.commit()
            .addOnSuccessListener {
                btnSaveSales.isEnabled = true
                Toast.makeText(this, "Saved sale & updated stock for $customer", Toast.LENGTH_SHORT).show()
                showWhatsAppDialog(billNo, customer, cashPerson, listOf(line), total, effectiveCash, effectiveGpay, creditInput)
            }
            .addOnFailureListener { e ->
                btnSaveSales.isEnabled = true
                Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun showWhatsAppDialog(
        billNo: String,
        customer: String,
        cashPerson: String,
        items: List<DirectSaleItem>,
        total: Double,
        cash: Double,
        gpay: Double,
        credit: Double
    ) {
        AlertDialog.Builder(this)
            .setTitle("WhatsApp Bill")
            .setMessage("இதை WhatsApp-ல் அனுப்பணுமா?")
            .setCancelable(false)
            .setPositiveButton("அனுப்பணும்") { _, _ ->
                shareBillJpgToWhatsApp(billNo, customer, cashPerson, items, total, cash, gpay, credit)
                resetPage()
            }
            .setNegativeButton("வேணாம்") { dialog, _ ->
                dialog.dismiss()
                resetPage()
            }
            .show()
    }

    private fun previewAndShareBill(forceShare: Boolean) {
        val line = buildCurrentSaleItem()
        if (line == null) {
            Toast.makeText(this, "Enter valid KGs first to generate bill", Toast.LENGTH_SHORT).show()
            return
        }
        val customer = actvCustomer.text.toString().trim().ifEmpty { "Cash" }
        val total = line.amount
        val cash = etCashAmt.text.toString().trim().toDoubleOrNull() ?: if (customer.equals("Cash", true)) total else 0.0
        val gpay = etGpayAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        val credit = if (customer.equals("Cash", true)) 0.0 else (etCreditAmt.text.toString().trim().toDoubleOrNull() ?: 0.0)
        val billNo = etBillNo.text.toString().trim().ifEmpty { "SAL-NEW" }
        val cashPerson = actvCashPersonName.text.toString().trim()

        if (forceShare) {
            shareBillJpgToWhatsApp(billNo, customer, cashPerson, listOf(line), total, cash, gpay, credit)
        } else {
            val jpg = generateBillJpg(billNo, customer, cashPerson, listOf(line), total, cash, gpay, credit)
            Toast.makeText(this, "Bill JPG created: ${jpg.name}", Toast.LENGTH_SHORT).show()
            shareBillJpgToWhatsApp(billNo, customer, cashPerson, listOf(line), total, cash, gpay, credit)
        }
    }

    private fun generateBillJpg(
        billNo: String,
        customer: String,
        cashPerson: String,
        items: List<DirectSaleItem>,
        total: Double,
        cash: Double,
        gpay: Double,
        credit: Double
    ): File {
        val width = 800
        val height = 560 + (items.size * 52)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val pHead = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = headerDarkBlue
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
        canvas.drawText("THIRUVENI COCONUTS", width / 2f, y, pHead)
        y += 28f
        canvas.drawText("SHOP NO B98, PERIYAR VEGETABLE MARKET, KOYAMBEDU", width / 2f, y, pSub)
        y += 24f
        canvas.drawLine(30f, y, 770f, y, pLine)

        y += 34f
        canvas.drawText("Bill No: $billNo", 40f, y, pBold)
        canvas.drawText("Date: $selectedDateStr", 540f, y, pBold)

        y += 32f
        val custLine = if (customer.equals("Cash", true) && cashPerson.isNotEmpty()) {
            "Customer: Cash ($cashPerson)"
        } else {
            "Customer: $customer"
        }
        canvas.drawText(custLine, 40f, y, pBold)

        y += 22f
        canvas.drawLine(30f, y, 770f, y, pLine)

        y += 32f
        canvas.drawText("Item / Type", 40f, y, pBold)
        canvas.drawText("KGs", 430f, y, pBold)
        canvas.drawText("Rate", 535f, y, pBold)
        canvas.drawText("Amount", 655f, y, pBold)

        y += 14f
        canvas.drawLine(30f, y, 770f, y, pLine)

        for (line in items) {
            y += 38f
            val desc = if (line.itemName.equals("COCONUT", true)) {
                "${line.itemName} - ${line.coconutType} (${line.qualityCategory})"
            } else if (line.bags > 0) {
                "${line.itemName} (${line.bags} Bags)"
            } else {
                line.itemName
            }
            canvas.drawText(desc, 40f, y, pText)
            canvas.drawText(fmtKgs(line.kgs), 430f, y, pText)
            canvas.drawText(fmtPlain(line.rate), 535f, y, pText)
            canvas.drawText(fmtPlain(line.amount), 655f, y, pText)
        }

        y += 24f
        canvas.drawLine(30f, y, 770f, y, pLine)

        y += 38f
        canvas.drawText("TOTAL AMOUNT: Rs. ${fmtPlain(total)}", 40f, y, pBold)

        y += 34f
        canvas.drawText("Cash: Rs. ${fmtPlain(cash)}   |   GPay: Rs. ${fmtPlain(gpay)}", 40f, y, pText)
        if (!customer.equals("Cash", true)) {
            y += 32f
            canvas.drawText("Credit Balance: Rs. ${fmtPlain(credit)}", 40f, y, pBold)
        }

        val dir = File(cacheDir, "bills")
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, "${billNo.replace("/", "_")}_bill.jpg")
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        bmp.recycle()
        return file
    }

    private fun shareBillJpgToWhatsApp(
        billNo: String,
        customer: String,
        cashPerson: String,
        items: List<DirectSaleItem>,
        total: Double,
        cash: Double,
        gpay: Double,
        credit: Double
    ) {
        try {
            val file = generateBillJpg(billNo, customer, cashPerson, items, total, cash, gpay, credit)
            val uri: Uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)

            val rawPhone = customerPhoneMap[customer.lowercase(Locale.getDefault())] ?: ""
            val digits = rawPhone.filter { it.isDigit() }
            val jid = when {
                digits.length == 10 -> "91$digits"
                digits.length > 10 -> digits
                else -> ""
            }

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(
                    Intent.EXTRA_TEXT,
                    "THIRUVENI COCONUTS\nBill: $billNo\nDate: $selectedDateStr\nTotal: Rs. ${fmtPlain(total)}"
                )
                if (jid.isNotEmpty()) {
                    putExtra("jid", "$jid@s.whatsapp.net")
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                setPackage("com.whatsapp")
            }

            try {
                startActivity(intent)
            } catch (_: Exception) {
                intent.setPackage(null)
                startActivity(Intent.createChooser(intent, "Send Bill via WhatsApp"))
            }
        } catch (e: Exception) {
            Toast.makeText(this, "WhatsApp share error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun setupEditStockDropdownDesc() {
        descBatchesForEdit.clear()
        descBatchesForEdit.addAll(allBatches.sortedByDescending { it.sortTime })

        val labels = ArrayList<String>()
        labels.add("All Stock IDs (Descending)")
        for (b in descBatchesForEdit) {
            labels.add("${b.code} — Stock: ${fmtKgs(b.grossKgs)} KGs")
        }
        spEditStockId.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        if (descBatchesForEdit.isNotEmpty()) {
            val top = descBatchesForEdit.first()
            tvEditStockInfo.text = "Latest Stock (${top.code}): ${fmtKgs(top.grossKgs)} KGs"
        } else {
            tvEditStockInfo.text = "No Stock Batches"
        }
    }

    private fun sortSavedSalesDescending(rows: MutableList<SavedSaleRow>) {
        rows.sortWith(
            compareByDescending<SavedSaleRow> { it.billNumberInt }
                .thenByDescending { it.createdAtMs }
                .thenByDescending { it.billNo }
        )
    }

    private fun loadSavedSalesForEdit() {
        db.collection("sales")
            .get()
            .addOnSuccessListener { snap ->
                allSavedSales.clear()
                for (doc in snap.documents) {
                    val bNo = (doc.getString("billNo") ?: "").trim()
                    val dtStr = (doc.getString("date") ?: selectedDateStr).trim()
                    val bNum = bNo.filter { it.isDigit() }.toIntOrNull() ?: 0
                    val createdMs = doc.getLong("createdAt") ?: 0L
                    val cust = doc.getString("customerName") ?: doc.getString("name") ?: ""
                    val item = doc.getString("itemName") ?: "COCONUT"
                    val cType = doc.getString("coconutType") ?: "BIG"
                    val qual = doc.getString("qualityCategory") ?: "GOOD"
                    val sId = doc.getString("stockId") ?: ""
                    val bags = safeNum(doc, "bags").toInt()
                    val kgs = safeNum(doc, "qtyKgs", "netKgs")
                    val rate = safeNum(doc, "rate")
                    val amt = safeNum(doc, "grandTotal", "amount")
                    val cash = safeNum(doc, "cash")
                    val gpay = safeNum(doc, "gpay")
                    val credit = safeNum(doc, "credit")
                    val lbl = "$bNo | $cust | $item ($cType/$qual) | ₹${fmtPlain(amt)}"
                    allSavedSales.add(
                        SavedSaleRow(
                            docId = doc.id,
                            stockId = sId,
                            billNo = bNo,
                            dateStr = dtStr,
                            billNumberInt = bNum,
                            createdAtMs = createdMs,
                            label = lbl,
                            customerName = cust,
                            itemName = item,
                            coconutType = cType,
                            qualityCategory = qual,
                            bags = bags,
                            kgs = kgs,
                            rate = rate,
                            amount = amt,
                            cash = cash,
                            gpay = gpay,
                            credit = credit
                        )
                    )
                }
                sortSavedSalesDescending(allSavedSales)
                filterSavedSalesBySelectedStock(spEditStockId.selectedItemPosition)
            }
    }

    private fun filterSavedSalesBySelectedStock(stockSpinnerPos: Int) {
        filteredSavedSales.clear()
        if (stockSpinnerPos <= 0 || (stockSpinnerPos - 1) !in descBatchesForEdit.indices) {
            filteredSavedSales.addAll(allSavedSales)
            if (descBatchesForEdit.isNotEmpty()) {
                val top = descBatchesForEdit.first()
                tvEditStockInfo.text = "Latest Stock (${top.code}): ${fmtKgs(top.grossKgs)} KGs"
            }
        } else {
            val chosenBatch = descBatchesForEdit[stockSpinnerPos - 1]
            tvEditStockInfo.text = "Stock (${chosenBatch.code}): ${fmtKgs(chosenBatch.grossKgs)} KGs | ${chosenBatch.bags} Bags"
            filteredSavedSales.addAll(allSavedSales.filter { it.stockId == chosenBatch.id })
            if (filteredSavedSales.isEmpty()) {
                filteredSavedSales.addAll(allSavedSales)
            }
        }

        sortSavedSalesDescending(filteredSavedSales)
        val labels = filteredSavedSales.map { it.label }
        spSavedSales.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        if (filteredSavedSales.isNotEmpty()) {
            populateEditSale(0)
        }
    }

    private fun populateEditSale(pos: Int) {
        if (pos !in filteredSavedSales.indices) return
        val s = filteredSavedSales[pos]
        etEditCustomer.setText(s.customerName)
        etEditItem.setText(s.itemName)
        setSpinnerSelectionIgnoreCase(spEditCocoType, coconutTypeOptions, s.coconutType)
        setSpinnerSelectionIgnoreCase(spEditCocoQuality, coconutQualityOptions, s.qualityCategory)
        etEditBags.setText(s.bags.toString())
        etEditKgs.setText(fmtPlain(s.kgs))
        etEditRate.setText(fmtPlain(s.rate))
        etEditAmount.setText(fmtPlain(s.amount))
        etEditCash.setText(fmtPlain(s.cash))
        etEditGpay.setText(fmtPlain(s.gpay))
        etEditCredit.setText(fmtPlain(s.credit))
    }

    private fun syncAutoReceiptsForEditedSale(
        billNo: String,
        dateStr: String,
        customerName: String,
        newCash: Double,
        newGpay: Double,
        deleteOnly: Boolean
    ) {
        if (billNo.isEmpty()) return
        db.collection("receipts")
            .whereEqualTo("billNo", billNo)
            .get()
            .addOnSuccessListener { snap ->
                val batch = db.batch()
                for (doc in snap.documents) {
                    if (doc.getBoolean("isAutoCashSaleReceipt") == true) {
                        batch.delete(doc.reference)
                    }
                }
                if (!deleteOnly) {
                    appendAutoReceiptsToBatch(
                        batch = batch,
                        dateStr = dateStr,
                        billNo = billNo,
                        customerName = customerName,
                        cashPerson = "",
                        cashAmt = newCash,
                        gpayAmt = newGpay
                    )
                }
                batch.commit()
            }
    }

    private fun updateSavedSaleRecord() {
        val pos = spSavedSales.selectedItemPosition
        if (pos !in filteredSavedSales.indices) return
        val target = filteredSavedSales[pos]
        val cust = etEditCustomer.text.toString().trim()
        val item = etEditItem.text.toString().trim().ifEmpty { "COCONUT" }
        val isCoco = item.equals("COCONUT", true)
        val cTypeVal = if (isCoco) (spEditCocoType.selectedItem?.toString() ?: "BIG") else "STANDARD"
        val qualVal = if (isCoco) (spEditCocoQuality.selectedItem?.toString() ?: "GOOD") else "GOOD"
        val bags = if (isCoco) 0 else (etEditBags.text.toString().trim().toIntOrNull() ?: 0)
        val bagCharges = if (isCoco) 0.0 else (bags * bagChargeRate)
        val kgs = etEditKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val rate = etEditRate.text.toString().trim().toDoubleOrNull() ?: 0.0
        val amt = etEditAmount.text.toString().trim().toDoubleOrNull() ?: ((kgs * rate) + bagCharges)
        val cash = etEditCash.text.toString().trim().toDoubleOrNull() ?: 0.0
        val gpay = etEditGpay.text.toString().trim().toDoubleOrNull() ?: 0.0
        val credit = etEditCredit.text.toString().trim().toDoubleOrNull() ?: 0.0

        val active = ArrayList<String>()
        if (cash > 0.0) active.add("CASH")
        if (gpay > 0.0) active.add("GPAY")
        if (credit > 0.0) active.add("CREDIT")
        val updatedTag = if (active.isEmpty()) "CASH" else active.joinToString("+")

        db.collection("sales").document(target.docId)
            .update(
                mapOf(
                    "customerName" to cust,
                    "name" to cust,
                    "itemName" to item,
                    "coconutType" to cTypeVal,
                    "qualityCategory" to qualVal,
                    "bags" to bags,
                    "bagCharges" to bagCharges,
                    "qtyKgs" to kgs,
                    "netKgs" to kgs,
                    "rate" to rate,
                    "amount" to amt,
                    "grandTotal" to amt,
                    "cash" to cash,
                    "gpay" to gpay,
                    "credit" to credit,
                    "paymentMode" to updatedTag
                )
            )
            .addOnSuccessListener {
                syncAutoReceiptsForEditedSale(
                    billNo = target.billNo,
                    dateStr = target.dateStr,
                    customerName = cust,
                    newCash = cash,
                    newGpay = gpay,
                    deleteOnly = false
                )
                Toast.makeText(this, "Updated ${target.label}", Toast.LENGTH_SHORT).show()
                loadSavedSalesForEdit()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Update failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun confirmDeleteSavedSale() {
        val pos = spSavedSales.selectedItemPosition
        if (pos !in filteredSavedSales.indices) return
        val target = filteredSavedSales[pos]

        AlertDialog.Builder(this)
            .setTitle("Delete Sale Record")
            .setMessage("Delete this record?\n${target.label}")
            .setPositiveButton("Delete") { _, _ ->
                db.collection("sales").document(target.docId)
                    .delete()
                    .addOnSuccessListener {
                        syncAutoReceiptsForEditedSale(
                            billNo = target.billNo,
                            dateStr = target.dateStr,
                            customerName = target.customerName,
                            newCash = 0.0,
                            newGpay = 0.0,
                            deleteOnly = true
                        )
                        Toast.makeText(this, "Deleted sale record", Toast.LENGTH_SHORT).show()
                        loadSavedSalesForEdit()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(this, "Delete failed: ${e.message}", Toast.LENGTH_LONG).show()
                    }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun resetPage() {
        actvCustomer.setText("")
        tvCustomerOutstanding.text = "✓ Out: Rs. 0.00"
        actvCashPersonName.setText("")

        isSyncingInputs = true
        etCocoKgs.setText("")
        etCocoRate.setText("")
        etCocoAmount.setText("0.00")
        etOnionBags.setText("0")
        etOnionKgs.setText("")
        etOnionRate.setText("")
        etOnionAmount.setText("0.00")
        etRoundOff.setText("0.00")
        etItemTotalWithRoundOff.setText("0.00")
        spCocoType.setSelection(0)
        spCocoQuality.setSelection(0)
        isSyncingInputs = false

        isUpdatingPayment = true
        if (::rgCashPayType.isInitialized && ::rbPayCash.isInitialized) {
            rgCashPayType.check(rbPayCash.id)
        }
        etCashAmt.setText("0.00")
        etGpayAmt.setText("0.00")
        etCreditAmt.setText("0.00")
        isUpdatingPayment = false

        spItem.setSelection(0)
        updateItemModeRows()
        updateCashPersonVisibility()
        updatePaymentFieldVisibility()
        refreshLiveSummary()
        generateNextBillNo()
        loadStockBatches()
        loadCustomers()
        focusPrimaryQtyField()
    }
}
