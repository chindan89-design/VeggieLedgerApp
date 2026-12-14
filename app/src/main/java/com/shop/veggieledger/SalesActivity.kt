package com.shop.veggieledger

import android.app.AlertDialog
import android.app.DatePickerDialog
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
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Spinner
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
    private lateinit var llEditBillView: LinearLayout

    // Row 1: Date | Bill No
    private lateinit var etSalesDate: EditText
    private lateinit var etBillNo: EditText

    // Row 2: Select Item | Customer Name (+ AutoComplete Unique Cash Person Name)
    private lateinit var spItem: Spinner
    private lateinit var actvCustomer: AutoCompleteTextView
    private lateinit var tvCustomerOutstanding: TextView
    private lateinit var llCashPersonBox: LinearLayout
    private lateinit var actvCashPersonName: AutoCompleteTextView

    // Row 3: Stock ID (Hidden for COCONUT; Shown for Onion & others)
    private lateinit var tvStockSectionTitle: TextView
    private lateinit var spStockBatch: Spinner
    private lateinit var tvStockInfoBanner: TextView

    // Row 4A: Onion / Non-Coconut Side-by-Side (Bags | KGs | Rate | Amount)
    private lateinit var llOnionSideRow: LinearLayout
    private lateinit var etOnionBags: EditText
    private lateinit var etOnionKgs: EditText
    private lateinit var etOnionRate: EditText
    private lateinit var etOnionAmount: EditText

    // Row 4B: Coconut Side-by-Side (KGs | Rate | Amount) + Coconut Type RadioGroup (Tamil UI -> English Save)
    private lateinit var llCoconutSideRow: LinearLayout
    private lateinit var etCocoKgs: EditText
    private lateinit var etCocoRate: EditText
    private lateinit var etCocoAmount: EditText
    private lateinit var rgCoconutType: RadioGroup

    // Row 5: Round Off + Total Amount
    private lateinit var etRoundOff: EditText
    private lateinit var etItemTotalWithRoundOff: EditText

    // Sales Summary
    private lateinit var tvSummaryItems: TextView
    private lateinit var tvSummaryQty: TextView
    private lateinit var tvSummaryRoundOff: TextView
    private lateinit var tvGrandTotal: TextView

    // Payment Mode Below Sales Summary (Cash/GPay/Split Radio + Cash | GPay | Credit)
    private lateinit var llCashPaymentRadioRow: LinearLayout
    private lateinit var rgCashPayType: RadioGroup
    private lateinit var rbPayCash: RadioButton
    private lateinit var rbPayGpay: RadioButton
    private lateinit var rbPaySplit: RadioButton
    private lateinit var etCashAmt: EditText
    private lateinit var etGpayAmt: EditText
    private lateinit var llCreditBox: LinearLayout
    private lateinit var etCreditAmt: EditText

    // Edit Bill Tab (Stock ID Descending + Saved Sale Record Descending + Delete Option)
    private lateinit var spEditStockId: Spinner
    private lateinit var tvEditStockInfo: TextView
    private lateinit var spSavedSales: Spinner
    private lateinit var etEditCustomer: EditText
    private lateinit var etEditItem: EditText
    private lateinit var rgEditCoconutType: RadioGroup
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

    // Unique previously saved cashPersonName values (never added to customer ledger)
    private val uniqueCashPersonNames = ArrayList<String>()

    private val itemOptions = listOf("COCONUT", "Onion", "Tomato", "Potato")

    // Tamil display -> English saved value
    private val coconutTypeMap = listOf(
        Pair("பிக்", "Big"),
        Pair("பொடி", "Podi"),
        Pair("கொண்டக்கருப்பு", "Konda Karuppu"),
        Pair("டேமேஜ்", "Damage"),
        Pair("அழுகல்", "Azhugal")
    )

    private val bagChargeRate = 10.0

    private var selectedDateStr = ""
    private var isUpdatingPayment = false
    private var isSyncingInputs = false

    private val headerBlue = Color.parseColor("#1E40AF")
    private val headerDarkBlue = Color.parseColor("#172554")
    private val pageBg = Color.parseColor("#F1F5F9")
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
        buildUi()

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
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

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
            "grossKgs",
            "grossKg",
            "availableKgs",
            "balanceKgs",
            "netKgs",
            "netKg",
            "totalKgs",
            "totalKg",
            "kgs",
            "kg",
            "qtyKgs"
        )
        for (k in currentKeys) {
            if (!doc.contains(k)) continue
            val raw = doc.get(k) ?: continue
            val parsed = when (raw) {
                is Number -> raw.toDouble()
                is String -> raw.trim().replace("₹", "").replace(",", "").toDoubleOrNull()
                else -> null
            }
            if (parsed != null) {
                return parsed.coerceAtLeast(0.0)
            }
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

    private fun getSelectedCoconutEnglishType(rg: RadioGroup): String {
        val checkedId = rg.checkedRadioButtonId
        for (i in 0 until rg.childCount) {
            val child = rg.getChildAt(i)
            if (child is RadioButton && child.id == checkedId) {
                val tagEng = child.tag?.toString()
                if (!tagEng.isNullOrBlank()) return tagEng
            }
        }
        return "Big"
    }

    private fun setCoconutRadioByEnglish(rg: RadioGroup, englishType: String) {
        for (i in 0 until rg.childCount) {
            val child = rg.getChildAt(i)
            if (child is RadioButton) {
                val tagEng = child.tag?.toString() ?: ""
                if (tagEng.equals(englishType, ignoreCase = true)) {
                    rg.check(child.id)
                    return
                }
            }
        }
        if (rg.childCount > 0) {
            val firstBtn = rg.getChildAt(0) as? RadioButton
            if (firstBtn != null) rg.check(firstBtn.id)
        }
    }

    private fun buildCoconutTypeRadioGroup(defaultEnglish: String = "Big"): RadioGroup {
        val rg = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        var defaultCheckId = View.NO_ID
        for ((idx, pair) in coconutTypeMap.withIndex()) {
            val (tamilLabel, englishValue) = pair
            val btnId = View.generateViewId()
            val rb = RadioButton(this).apply {
                id = btnId
                text = tamilLabel
                tag = englishValue
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(inkDark)
                setPadding(dp(4), dp(4), dp(8), dp(4))
            }
            if (idx == 0 || englishValue.equals(defaultEnglish, ignoreCase = true)) {
                defaultCheckId = btnId
            }
            rg.addView(rb)
        }
        if (defaultCheckId != View.NO_ID) {
            rg.check(defaultCheckId)
        }
        return rg
    }

    private fun wrapRadioGroupInScroll(rg: RadioGroup): HorizontalScrollView {
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            background = roundBg(fieldTint, 9, borderBlue, 1)
            setPadding(dp(6), dp(4), dp(6), dp(4))
            addView(rg)
        }
    }

    private fun roundBg(
        fillColor: Int,
        radiusDp: Int = 12,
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

    private fun makeCompactEdit(
        hintText: String,
        flags: Int,
        tinted: Boolean = false,
        readOnly: Boolean = false
    ): EditText {
        return EditText(this).apply {
            hint = hintText
            inputType = flags
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = roundBg(if (tinted) fieldTint else cardWhite, 9, if (tinted) borderBlue else borderGray, 1)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            minHeight = dp(40)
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
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = roundBg(if (tinted) fieldTint else cardWhite, 10, if (tinted) borderBlue else borderGray, 1)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            minHeight = dp(44)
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
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkMuted)
            setPadding(2, 0, 0, dp(4))
        })
    }

    private fun wrapLabeledCell(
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
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(inkMuted)
                setPadding(2, 0, 0, dp(3))
            })
            fieldView.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            addView(fieldView)
        }
    }

    private fun makeSectionCard(
        titleText: String,
        bodyView: View,
        customHeaderTv: TextView? = null
    ): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 14, borderBlue, 1)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            elevation = dp(2).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(9)
            }
            val hdr = customHeaderTv ?: TextView(this@SalesActivity).apply {
                text = titleText
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(headerDarkBlue)
                setPadding(2, 0, 0, dp(6))
            }
            addView(hdr)
            addView(bodyView)
        }
    }

    private fun twoSideBySide(left: LinearLayout, right: LinearLayout): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(9)
            }
            left.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(5)
            }
            right.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(5)
            }
            addView(left)
            addView(right)
        }
    }

    private fun buildUi() {
        val rootContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pageBg)
        }

        val topHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(headerDarkBlue, headerBlue)
            )
            setPadding(dp(14), dp(13), dp(14), dp(13))
            elevation = dp(4).toFloat()
        }
        topHeader.addView(TextView(this).apply {
            text = "🛒"
            textSize = 24f
            setTextColor(Color.WHITE)
            setPadding(0, 0, dp(10), 0)
        })
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(this).apply {
            text = "Sales Entry"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        titleCol.addView(TextView(this).apply {
            text = "Wholesale Trading"
            textSize = 12f
            setTextColor(Color.parseColor("#DBEAFE"))
        })
        topHeader.addView(titleCol)

        topHeader.addView(TextView(this).apply {
            text = "🏠"
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundBg(Color.parseColor("#2563EB"), 10, Color.parseColor("#93C5FD"), 1)
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                marginEnd = dp(6)
            }
            setOnClickListener {
                startActivity(Intent(this@SalesActivity, DashboardActivity::class.java))
                finish()
            }
        })
        topHeader.addView(TextView(this).apply {
            text = "⋮"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(36))
        })
        rootContainer.addView(topHeader)

        val scroll = ScrollView(this).apply {
            clipToPadding = false
            setPadding(dp(10), dp(10), dp(10), dp(14))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val pageBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(pageBody)
        rootContainer.addView(scroll)

        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundBg(cardWhite, 14, borderBlue, 1)
            setPadding(dp(4), dp(4), dp(4), dp(4))
            elevation = dp(2).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }
        btnTabNewBill = TextView(this).apply {
            text = "+  New Bill"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = roundBg(headerBlue, 11)
            setPadding(dp(8), dp(10), dp(8), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(3)
            }
            setOnClickListener { switchBillMode(false) }
        }
        btnTabEditBill = TextView(this).apply {
            text = "✎  Edit Bill"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(inkDark)
            background = roundBg(Color.TRANSPARENT, 11)
            setPadding(dp(8), dp(10), dp(8), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(3)
            }
            setOnClickListener { switchBillMode(true) }
        }
        tabBar.addView(btnTabNewBill)
        tabBar.addView(btnTabEditBill)
        pageBody.addView(tabBar)

        llNewBillView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        pageBody.addView(llNewBillView)

        // 1. SIDE BY SIDE: SELECT DATE | BILL NO
        val dateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        etSalesDate = makeCompactEdit("dd-MM-yyyy", InputType.TYPE_CLASS_TEXT, readOnly = true).apply {
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val calBtn = TextView(this).apply {
            text = "📅"
            textSize = 16f
            gravity = Gravity.CENTER
            background = roundBg(fieldTint, 9, borderBlue, 1)
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                marginStart = dp(6)
            }
            setOnClickListener { etSalesDate.performClick() }
        }
        dateRow.addView(etSalesDate)
        dateRow.addView(calBtn)

        etBillNo = makeCompactEdit("SAL-229", InputType.TYPE_CLASS_TEXT, tinted = true).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        llNewBillView.addView(
            twoSideBySide(
                makeSectionCard("📅  Select Date *", dateRow),
                makeSectionCard("🧾  Bill No", etBillNo)
            )
        )

        // 2. SIDE BY SIDE: SELECT ITEM | CUSTOMER NAME
        spItem = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SalesActivity,
                android.R.layout.simple_spinner_dropdown_item,
                itemOptions
            )
            setSelection(0)
            background = roundBg(fieldTint, 9, borderBlue, 1)
            minimumHeight = dp(40)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    updateItemModeRows()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }

        val custColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val custInputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        actvCustomer = AutoCompleteTextView(this).apply {
            hint = "Cash / Search Customer"
            threshold = 1
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = roundBg(cardWhite, 9, borderGray, 1)
            setPadding(dp(9), dp(8), dp(9), dp(8))
            minHeight = dp(40)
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
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(headerBlue)
            gravity = Gravity.CENTER
            background = roundBg(fieldTint, 8, borderBlue, 1)
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(36)).apply {
                marginStart = dp(4)
            }
            setOnClickListener { showCustomerPopupDialog() }
        }
        custInputRow.addView(actvCustomer)
        custInputRow.addView(custPopupBtn)

        tvCustomerOutstanding = TextView(this).apply {
            text = "✓ Out: Rs. 0.00"
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#166534"))
            background = roundBg(Color.parseColor("#DCFCE7"), 7, Color.parseColor("#86EFAC"), 1)
            setPadding(dp(7), dp(4), dp(7), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(5)
            }
        }

        llCashPersonBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(fieldTint, 9, borderBlue, 1)
            setPadding(dp(7), dp(7), dp(7), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(6)
            }
        }
        llCashPersonBox.addView(TextView(this).apply {
            text = "நபர் பெயர் (Cash Person Name)"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(headerDarkBlue)
            setPadding(0, 0, 0, dp(3))
        })

        actvCashPersonName = AutoCompleteTextView(this).apply {
            hint = "தமிழ் பெயர் டைப் / தேர்வு செய்க"
            threshold = 1
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = roundBg(cardWhite, 8, borderGray, 1)
            setPadding(dp(8), dp(7), dp(8), dp(7))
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
            }
        }
        llCashPersonBox.addView(actvCashPersonName)

        custColumn.addView(custInputRow)
        custColumn.addView(tvCustomerOutstanding)
        custColumn.addView(llCashPersonBox)

        llNewBillView.addView(
            twoSideBySide(
                makeSectionCard("📦  Select Item *", spItem),
                makeSectionCard("👤  Customer Name *", custColumn)
            )
        )

        // 3. STOCK SECTION:
        //    - COCONUT: No Stock ID selector; shows only Total Coconut Stock banner
        //    - Onion / Others: Shows Stock ID selector + batch stock info
        tvStockSectionTitle = TextView(this).apply {
            text = "🏷️  Total Coconut Stock"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(headerDarkBlue)
            setPadding(2, 0, 0, dp(6))
        }

        val stockFullBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        spStockBatch = Spinner(this).apply {
            background = roundBg(fieldTint, 9, borderBlue, 1)
            minimumHeight = dp(42)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(6)
            }
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    updateStockInfo(position)
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        tvStockInfoBanner = TextView(this).apply {
            text = "Total Coconut Stock: Loading..."
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#166534"))
            background = roundBg(Color.parseColor("#DCFCE7"), 8, Color.parseColor("#86EFAC"), 1)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        stockFullBody.addView(spStockBatch)
        stockFullBody.addView(tvStockInfoBanner)
        llNewBillView.addView(makeSectionCard("🏷️  Stock", stockFullBody, customHeaderTv = tvStockSectionTitle))

        // 4A. ONION / NON-COCONUT SIDE BY SIDE: BAGS | KGS | RATE | AMOUNT
        llOnionSideRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }

        val onionFieldsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        etOnionBags = makeCompactEdit("0", InputType.TYPE_CLASS_NUMBER, tinted = true).apply {
            setText("0")
        }
        etOnionKgs = makeCompactEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        etOnionRate = makeCompactEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        etOnionAmount = makeCompactEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tinted = true, readOnly = true).apply {
            setText("0.00")
        }

        onionFieldsRow.addView(wrapLabeledCell("Bags (x₹10)", etOnionBags, 0.85f, endMarginDp = 4))
        onionFieldsRow.addView(wrapLabeledCell("KGs", etOnionKgs, 1f, endMarginDp = 4))
        onionFieldsRow.addView(wrapLabeledCell("Rate", etOnionRate, 1f, endMarginDp = 4))
        onionFieldsRow.addView(wrapLabeledCell("Amount", etOnionAmount, 1.15f))

        llOnionSideRow.addView(onionFieldsRow)
        llNewBillView.addView(makeSectionCard("🧅  Onion / Bag Entry (Side by Side)", llOnionSideRow))

        // 4B. COCONUT SIDE BY SIDE: KGS | RATE | AMOUNT + COCONUT TYPE RADIOBUTTONS (TAMIL -> ENGLISH)
        llCoconutSideRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val cocoFieldsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        etCocoKgs = makeCompactEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        etCocoRate = makeCompactEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        etCocoAmount = makeCompactEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tinted = true, readOnly = true).apply {
            setText("0.00")
        }

        cocoFieldsRow.addView(wrapLabeledCell("KGs", etCocoKgs, 1f, endMarginDp = 5))
        cocoFieldsRow.addView(wrapLabeledCell("Rate", etCocoRate, 1f, endMarginDp = 5))
        cocoFieldsRow.addView(wrapLabeledCell("Amount", etCocoAmount, 1.15f))

        val cocoTypeHeader = TextView(this).apply {
            text = "Coconut Type (Tamil Display → English Save):"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkMuted)
            setPadding(2, dp(8), 0, dp(4))
        }

        rgCoconutType = buildCoconutTypeRadioGroup("Big")
        val rgScroll = wrapRadioGroupInScroll(rgCoconutType)

        llCoconutSideRow.addView(cocoFieldsRow)
        llCoconutSideRow.addView(cocoTypeHeader)
        llCoconutSideRow.addView(rgScroll)
        llNewBillView.addView(makeSectionCard("🥥  Coconut Entry (Side by Side)", llCoconutSideRow))

        // 5. ROUND OFF + TOTAL AMOUNT
        val roundOffRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        etRoundOff = makeCompactEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED).apply {
            setText("0.00")
        }
        etItemTotalWithRoundOff = makeCompactEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tinted = true, readOnly = true).apply {
            setText("0.00")
        }
        roundOffRow.addView(wrapLabeledCell("Round Off (+/-)", etRoundOff, 1f, endMarginDp = 6))
        roundOffRow.addView(wrapLabeledCell("Total Amount", etItemTotalWithRoundOff, 1.15f))
        llNewBillView.addView(makeSectionCard("🔢  Round Off & Total Amount", roundOffRow))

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

        // SALES SUMMARY CARD
        val summaryCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 14, borderBlue, 1)
            setPadding(0, 0, 0, dp(10))
            elevation = dp(2).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(9)
            }
        }
        summaryCard.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(headerDarkBlue)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            addView(TextView(this@SalesActivity).apply {
                text = "📊  Sales Summary"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
        })

        val sumSplit = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(4))
        }
        val leftSum = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f)
        }
        tvSummaryItems = TextView(this).apply {
            text = "Item Selected   :  COCONUT"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(0, dp(2), 0, dp(2))
        }
        tvSummaryQty = TextView(this).apply {
            text = "Total Qty (Kgs) :  0.00 Kgs"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(0, dp(2), 0, dp(2))
        }
        tvSummaryRoundOff = TextView(this).apply {
            text = "Round Off Total :  ₹0.00"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(0, dp(2), 0, dp(2))
        }
        leftSum.addView(tvSummaryItems)
        leftSum.addView(tvSummaryQty)
        leftSum.addView(tvSummaryRoundOff)

        val splitDivider = View(this).apply {
            setBackgroundColor(borderGray)
            layoutParams = LinearLayout.LayoutParams(dp(1), dp(70)).apply {
                marginStart = dp(8)
                marginEnd = dp(8)
            }
        }

        val rightTotalBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = roundBg(Color.parseColor("#DCFCE7"), 12, Color.parseColor("#86EFAC"), 1)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.95f)
        }
        rightTotalBox.addView(TextView(this).apply {
            text = "Total Amount"
            textSize = 13f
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
            setPadding(0, dp(4), 0, 0)
        }
        rightTotalBox.addView(tvGrandTotal)

        sumSplit.addView(leftSum)
        sumSplit.addView(splitDivider)
        sumSplit.addView(rightTotalBox)
        summaryCard.addView(sumSplit)
        llNewBillView.addView(summaryCard)

        // PAYMENT MODE BELOW SALES SUMMARY
        val paymentSectionWrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        llCashPaymentRadioRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
        }

        rgCashPayType = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            background = roundBg(fieldTint, 9, borderBlue, 1)
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }

        rbPayCash = RadioButton(this).apply {
            id = View.generateViewId()
            text = "Cash"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(dp(4), dp(4), dp(10), dp(4))
        }
        rbPayGpay = RadioButton(this).apply {
            id = View.generateViewId()
            text = "GPay"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(dp(4), dp(4), dp(10), dp(4))
        }
        rbPaySplit = RadioButton(this).apply {
            id = View.generateViewId()
            text = "Split Payment"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(dp(4), dp(4), dp(6), dp(4))
        }

        rgCashPayType.addView(rbPayCash)
        rgCashPayType.addView(rbPayGpay)
        rgCashPayType.addView(rbPaySplit)
        rgCashPayType.check(rbPayCash.id)

        rgCashPayType.setOnCheckedChangeListener { _, checkedId ->
            if (isUpdatingPayment) return@setOnCheckedChangeListener
            applyCashCustomerPaymentMode(checkedId)
        }

        llCashPaymentRadioRow.addView(rgCashPayType)
        paymentSectionWrapper.addView(llCashPaymentRadioRow)

        val paymentBelowBody = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        etCashAmt = makeCompactEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tinted = true).apply {
            setText("0.00")
        }
        etGpayAmt = makeCompactEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tinted = true).apply {
            setText("0.00")
        }
        etCreditAmt = makeCompactEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tinted = true).apply {
            setText("0.00")
        }

        val cashCell = wrapLabeledCell("Cash ₹", etCashAmt, 1f, endMarginDp = 4)
        val gpayCell = wrapLabeledCell("GPay ₹", etGpayAmt, 1f, endMarginDp = 4)
        llCreditBox = wrapLabeledCell("Credit ₹ (Auto)", etCreditAmt, 1f)

        paymentBelowBody.addView(cashCell)
        paymentBelowBody.addView(gpayCell)
        paymentBelowBody.addView(llCreditBox)
        paymentSectionWrapper.addView(paymentBelowBody)

        llNewBillView.addView(makeSectionCard("💳  Payment Mode", paymentSectionWrapper))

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
        llEditBillView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = roundBg(cardWhite, 14, borderBlue, 1)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            elevation = dp(2).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

        addEditLabel(llEditBillView, "Stock ID (Descending Order)")
        spEditStockId = Spinner(this).apply {
            background = roundBg(fieldTint, 10, borderBlue, 1)
            minimumHeight = dp(42)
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
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(headerDarkBlue)
            background = roundBg(fieldTint, 8, borderBlue, 1)
            setPadding(dp(10), dp(7), dp(10), dp(7))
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
            minimumHeight = dp(44)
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

        addEditLabel(llEditBillView, "Coconut Type (Tamil Display → English Save)")
        rgEditCoconutType = buildCoconutTypeRadioGroup("Big")
        val rgEditScroll = wrapRadioGroupInScroll(rgEditCoconutType).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }
        llEditBillView.addView(rgEditScroll)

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
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBg(headerBlue, 10)
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply {
                marginEnd = dp(5)
            }
            setOnClickListener { updateSavedSaleRecord() }
        })
        editBtnPair.addView(Button(this).apply {
            text = "🗑 DELETE"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBg(redBtn, 10)
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f).apply {
                marginStart = dp(5)
            }
            setOnClickListener { confirmDeleteSavedSale() }
        })
        llEditBillView.addView(editBtnPair)

        pageBody.addView(llEditBillView)

        // BOTTOM ACTION BAR
        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(pageBg)
            setPadding(dp(8), dp(6), dp(8), dp(10))
        }

        btnPrintBill = Button(this).apply {
            text = "🖨\nPrint Bill"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundBg(purpleBtn, 12)
            minHeight = dp(52)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f).apply {
                marginEnd = dp(5)
            }
            setOnClickListener { previewAndShareBill(forceShare = false) }
        }

        btnSaveSales = Button(this).apply {
            text = "✓  Save Sales &\nUpdate Stock"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundBg(greenBtn, 12)
            minHeight = dp(52)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.35f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            }
            setOnClickListener { confirmAndSaveSale() }
        }

        btnClear = Button(this).apply {
            text = "🗑\nClear"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundBg(orangeBtn, 12)
            minHeight = dp(52)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f).apply {
                marginStart = dp(5)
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
        val qualityEnglish: String

        if (isCoco) {
            kgs = etCocoKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
            rate = etCocoRate.text.toString().trim().toDoubleOrNull() ?: 0.0
            bags = 0
            bagCharges = 0.0
            baseAmt = kgs * rate
            qualityEnglish = getSelectedCoconutEnglishType(rgCoconutType)
        } else {
            kgs = etOnionKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
            rate = etOnionRate.text.toString().trim().toDoubleOrNull() ?: 0.0
            bags = etOnionBags.text.toString().trim().toIntOrNull() ?: 0
            bagCharges = bags * bagChargeRate
            baseAmt = (kgs * rate) + bagCharges
            qualityEnglish = "Standard"
        }

        val roundVal = etRoundOff.text.toString().trim().toDoubleOrNull() ?: 0.0
        val finalAmt = (baseAmt + roundVal).coerceAtLeast(0.0)

        if (kgs <= 0.0 || rate <= 0.0 || finalAmt <= 0.0) return null

        // For COCONUT, no individual Stock ID is selected; for Onion/others, selected batch ID is used
        val selectedBatchId = if (isCoco) {
            ""
        } else {
            filteredBatches.getOrNull(spStockBatch.selectedItemPosition)?.id ?: ""
        }

        return DirectSaleItem(
            itemName = itemName,
            qualityCategory = qualityEnglish,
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
        val roundVal = etRoundOff.text.toString().trim().toDoubleOrNull() ?: 0.0
        val totalAmt = currentBillTotal()

        tvSummaryItems.text = "Item Selected   :  $itemName"
        tvSummaryQty.text = "Total Qty (Kgs) :  ${fmtKgs(kgs)} Kgs"
        tvSummaryRoundOff.text = "Round Off Total :  ₹${fmtPlain(roundVal)}"
        tvGrandTotal.text = "₹${fmtMoney(totalAmt)}"
    }

    private fun updateItemModeRows() {
        if (!::llCoconutSideRow.isInitialized || !::llOnionSideRow.isInitialized) return
        if (isCoconutItem()) {
            llCoconutSideRow.visibility = View.VISIBLE
            llOnionSideRow.visibility = View.GONE
            etOnionBags.setText("0")

            // COCONUT: Hide Stock ID selector, show only Total Stock banner
            if (::tvStockSectionTitle.isInitialized) {
                tvStockSectionTitle.text = "🏷️  Total Coconut Stock Available"
            }
            if (::spStockBatch.isInitialized) {
                spStockBatch.visibility = View.GONE
            }
        } else {
            llCoconutSideRow.visibility = View.GONE
            llOnionSideRow.visibility = View.VISIBLE

            // ONION & OTHERS: Show Stock ID selector
            if (::tvStockSectionTitle.isInitialized) {
                tvStockSectionTitle.text = "🏷️  Select Stock ID (Full Row)"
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
            llCashPersonBox.visibility = View.VISIBLE
        } else {
            llCashPersonBox.visibility = View.GONE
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
            }
            .show()
    }

    private fun switchBillMode(editMode: Boolean) {
        if (editMode) {
            llNewBillView.visibility = View.GONE
            llEditBillView.visibility = View.VISIBLE
            btnTabEditBill.setTextColor(Color.WHITE)
            btnTabEditBill.background = roundBg(headerBlue, 11)
            btnTabNewBill.setTextColor(inkDark)
            btnTabNewBill.background = roundBg(Color.TRANSPARENT, 11)
            setupEditStockDropdownDesc()
            loadSavedSalesForEdit()
        } else {
            llNewBillView.visibility = View.VISIBLE
            llEditBillView.visibility = View.GONE
            btnTabNewBill.setTextColor(Color.WHITE)
            btnTabNewBill.background = roundBg(headerBlue, 11)
            btnTabEditBill.setTextColor(inkDark)
            btnTabEditBill.background = roundBg(Color.TRANSPARENT, 11)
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
        var totalItemBags = 0

        for (b in allBatches) {
            if (b.grossKgs <= 0.005) continue
            if (!b.itemName.equals(selected, true)) continue

            filteredBatches.add(b)
            totalItemKgs += b.grossKgs
            totalItemBags += b.bags

            if (!isCoco) {
                labels.add("${b.code} — Stock: ${b.bags} Bags | ${fmtKgs(b.grossKgs)} KGs")
            }
        }

        if (isCoco) {
            // COCONUT: No Stock ID dropdown; show only Total Coconut Stock banner
            spStockBatch.visibility = View.GONE
            tvStockInfoBanner.setTextColor(Color.parseColor("#166534"))
            tvStockInfoBanner.background = roundBg(Color.parseColor("#DCFCE7"), 8, Color.parseColor("#86EFAC"), 1)
            tvStockInfoBanner.text = "Total Coconut Stock Available: ${fmtKgs(totalItemKgs)} KGs"
        } else {
            // ONION & OTHERS: Show Stock ID dropdown
            spStockBatch.visibility = View.VISIBLE
            tvStockInfoBanner.setTextColor(headerDarkBlue)
            tvStockInfoBanner.background = roundBg(fieldTint, 8, borderBlue, 1)
            spStockBatch.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
            if (filteredBatches.isEmpty()) {
                tvStockInfoBanner.text = "Stock Available: 0 Bags | 0.00 KGs (No Stock)"
            } else {
                updateStockInfo(0)
            }
        }
    }

    private fun updateStockInfo(pos: Int) {
        if (isCoconutItem()) return
        if (pos !in filteredBatches.indices) return
        val b = filteredBatches[pos]
        tvStockInfoBanner.text = "Stock Available (${b.code}): ${b.bags} Bags | ${fmtKgs(b.grossKgs)} KGs"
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
            Toast.makeText(this, "Enter valid KGs and Rate", Toast.LENGTH_SHORT).show()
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
            "qualityCategory" to line.qualityCategory,
            "coconutType" to line.qualityCategory,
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
            // COCONUT: Automatically deduct sold KGs across available coconut stock batches (FIFO)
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
            // ONION & OTHERS: Deduct from selected Stock ID batch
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
            Toast.makeText(this, "Enter KGs and Rate first to generate bill", Toast.LENGTH_SHORT).show()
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
                "${line.itemName} - ${line.qualityCategory}"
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
                    val qual = doc.getString("qualityCategory") ?: doc.getString("coconutType") ?: "Big"
                    val sId = doc.getString("stockId") ?: ""
                    val bags = safeNum(doc, "bags").toInt()
                    val kgs = safeNum(doc, "qtyKgs", "netKgs")
                    val rate = safeNum(doc, "rate")
                    val amt = safeNum(doc, "grandTotal", "amount")
                    val cash = safeNum(doc, "cash")
                    val gpay = safeNum(doc, "gpay")
                    val credit = safeNum(doc, "credit")
                    val lbl = "$bNo | $cust | $item ($qual) | ₹${fmtPlain(amt)}"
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
        setCoconutRadioByEnglish(rgEditCoconutType, s.qualityCategory)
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
        val qualEnglish = getSelectedCoconutEnglishType(rgEditCoconutType)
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
                    "qualityCategory" to qualEnglish,
                    "coconutType" to qualEnglish,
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
        setCoconutRadioByEnglish(rgCoconutType, "Big")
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
    }
}
