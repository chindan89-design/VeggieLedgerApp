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

    private lateinit var etSalesDate: EditText
    private lateinit var etBillNo: EditText
    private lateinit var actvCustomer: AutoCompleteTextView
    private lateinit var tvCustomerOutstanding: TextView

    private lateinit var cardPayCash: LinearLayout
    private lateinit var cardPayGpay: LinearLayout
    private lateinit var cardPayCredit: LinearLayout
    private lateinit var etCashAmt: EditText
    private lateinit var etCashPersonName: EditText
    private lateinit var etGpayAmt: EditText
    private lateinit var etGpayRef: EditText
    private lateinit var etCreditAmt: EditText
    private lateinit var etCreditRef: EditText

    private lateinit var spItem: Spinner
    private lateinit var spStockBatch: Spinner
    private lateinit var tvStockInfoBanner: TextView
    private lateinit var llQualityRow: LinearLayout
    private lateinit var spCoconutQuality: Spinner
    private lateinit var tvQualityHint: TextView

    // Bags section shown ONLY for non-COCONUT items (e.g., Onion, Tomato, Potato)
    private lateinit var llBagsCardRow: LinearLayout
    private lateinit var etQtyBags: EditText
    private lateinit var tvBagChargeHint: TextView

    private lateinit var etRatePerKg: EditText
    private lateinit var etQtyKgs: EditText
    private lateinit var etLineAmount: EditText
    private lateinit var btnAddItemToBill: Button

    private lateinit var llAddedItemsRows: LinearLayout
    private lateinit var tvSummaryItems: TextView
    private lateinit var tvSummaryQty: TextView
    private lateinit var tvSummaryAmount: TextView
    private lateinit var tvGrandTotal: TextView

    private lateinit var spSavedSales: Spinner
    private lateinit var etEditCustomer: EditText
    private lateinit var etEditItem: EditText
    private lateinit var etEditQuality: EditText
    private lateinit var etEditBags: EditText
    private lateinit var etEditKgs: EditText
    private lateinit var etEditRate: EditText
    private lateinit var etEditAmount: EditText
    private lateinit var etEditCash: EditText
    private lateinit var etEditGpay: EditText
    private lateinit var etEditCredit: EditText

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

    data class GridSaleItem(
        var itemName: String,
        var qualityCategory: String,
        var stockId: String,
        var bags: Int,
        var bagCharges: Double,
        var kgs: Double,
        var rate: Double,
        var amount: Double,
        var paymentTag: String
    )

    data class SavedSaleRow(
        val docId: String,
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
    private val gridItems = ArrayList<GridSaleItem>()
    private val savedSales = ArrayList<SavedSaleRow>()

    private val customerNames = ArrayList<String>()
    private val customerPhoneMap = HashMap<String, String>()
    private val customerOutstandingMap = HashMap<String, Double>()

    private val itemOptions = listOf("COCONUT", "Onion", "Tomato", "Potato")
    private val coconutQualities = listOf(
        "Big Size",
        "Medium Size",
        "Podi",
        "Best Quality",
        "கொண்டை கருப்பு",
        "Damage",
        "Azhugal"
    )

    private val bagRatePerBag = 10.0

    private var selectedDateStr = ""
    private var editingGridIndex = -1
    private var isUpdatingPayment = false
    private var activePaymentCardMode = "CASH"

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
        selectPaymentCard("CASH")
        updateItemTypeVisibility()
        updatePaymentFieldVisibility()
        refreshGrid()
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

    private fun isCoconutSelected(): Boolean {
        val selected = spItem.selectedItem?.toString() ?: "COCONUT"
        return selected.equals("COCONUT", ignoreCase = true)
    }

    private fun computeLineAmount(): Double {
        val kgs = etQtyKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val rate = etRatePerKg.text.toString().trim().toDoubleOrNull() ?: 0.0
        val baseItemAmt = kgs * rate
        if (isCoconutSelected()) {
            return baseItemAmt
        }
        val bags = etQtyBags.text.toString().trim().toIntOrNull() ?: 0
        val bagAmt = bags * bagRatePerBag
        return baseItemAmt + bagAmt
    }

    private fun recalculateLineAmountField() {
        if (!::etLineAmount.isInitialized) return
        etLineAmount.setText(fmtPlain(computeLineAmount()))
    }

    private fun updateItemTypeVisibility() {
        if (!::llQualityRow.isInitialized || !::llBagsCardRow.isInitialized) return
        if (isCoconutSelected()) {
            llQualityRow.visibility = View.VISIBLE
            llBagsCardRow.visibility = View.GONE
            etQtyBags.setText("0")
        } else {
            llQualityRow.visibility = View.GONE
            llBagsCardRow.visibility = View.VISIBLE
        }
        recalculateLineAmountField()
        filterBatches()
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

    private fun makeSmallEdit(hintText: String, flags: Int, tinted: Boolean = false): EditText {
        return EditText(this).apply {
            hint = hintText
            inputType = flags
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = roundBg(if (tinted) fieldTint else cardWhite, 9, if (tinted) borderBlue else borderGray, 1)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            minHeight = dp(40)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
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

    private fun makeFieldCard(
        label: String,
        required: Boolean,
        mainView: View,
        belowView: View? = null
    ): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 14, borderBlue, 1)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            elevation = dp(2).toFloat()

            val topRow = LinearLayout(this@SalesActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(6)
                }
            }
            topRow.addView(TextView(this@SalesActivity).apply {
                text = "●"
                textSize = 10f
                setTextColor(headerBlue)
                gravity = Gravity.CENTER
                background = roundBg(fieldTint, 99, borderBlue, 1)
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply {
                    marginEnd = dp(6)
                }
            })
            topRow.addView(TextView(this@SalesActivity).apply {
                text = if (required) "$label *" else label
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(inkDark)
            })
            addView(topRow)
            addView(mainView)
            if (belowView != null) addView(belowView)
        }
    }

    private fun twoColRow(leftView: View, rightView: View): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(9)
            }
            (leftView.layoutParams as? LinearLayout.LayoutParams)?.let {
                it.width = 0
                it.weight = 1f
                it.marginEnd = dp(5)
            } ?: run {
                leftView.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(5)
                }
            }
            (rightView.layoutParams as? LinearLayout.LayoutParams)?.let {
                it.width = 0
                it.weight = 1f
                it.marginStart = dp(5)
            } ?: run {
                rightView.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(5)
                }
            }
            addView(leftView)
            addView(rightView)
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

        val dateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        etSalesDate = makeSmallEdit("dd-MM-yyyy", InputType.TYPE_CLASS_TEXT).apply {
            isFocusable = false
            isClickable = true
        }
        val calIcon = TextView(this).apply {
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
        dateRow.addView(calIcon)

        etBillNo = makeSmallEdit("SAL-229", InputType.TYPE_CLASS_TEXT, tinted = true)
        val billRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etBillNo)
        }

        llNewBillView.addView(
            twoColRow(
                makeFieldCard("Sales Date", true, dateRow),
                makeFieldCard("Bill No", false, billRow)
            )
        )

        val custRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        actvCustomer = AutoCompleteTextView(this).apply {
            hint = "Search Customer / Cash..."
            threshold = 1
            textSize = 13f
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = roundBg(cardWhite, 9, borderGray, 1)
            setPadding(dp(9), dp(7), dp(9), dp(7))
            minHeight = dp(38)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { showDropDown() }
            setOnItemClickListener { parent, _, position, _ ->
                val picked = parent.getItemAtPosition(position)?.toString() ?: ""
                setText(picked)
                setSelection(picked.length)
                updateCustomerOutstanding(picked)
                updatePaymentFieldVisibility()
                refreshGrid()
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    updateCustomerOutstanding(s?.toString() ?: "")
                    updatePaymentFieldVisibility()
                    refreshGrid()
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        val searchBtn = TextView(this).apply {
            text = "🔍"
            textSize = 14f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(34))
            setOnClickListener { actvCustomer.showDropDown() }
        }
        custRow.addView(actvCustomer)
        custRow.addView(searchBtn)

        tvCustomerOutstanding = TextView(this).apply {
            text = "✓  Outstanding : Rs. 0.00"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#166534"))
            background = roundBg(Color.parseColor("#DCFCE7"), 8, Color.parseColor("#86EFAC"), 1)
            setPadding(dp(7), dp(5), dp(7), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(6)
            }
        }
        val customerCard = makeFieldCard("Customer", true, custRow, tvCustomerOutstanding)

        val payCardsStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }

        etCashAmt = EditText(this).apply {
            hint = "Cash ₹"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setText("0.00")
            gravity = Gravity.CENTER
            background = roundBg(fieldTint, 7, borderBlue, 1)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        etCashPersonName = EditText(this).apply {
            hint = "Person Name"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            textSize = 10.5f
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            gravity = Gravity.CENTER
            background = roundBg(cardWhite, 7, borderGray, 1)
            setPadding(dp(4), dp(5), dp(4), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
            }
        }
        cardPayCash = makeMiniPaymentCard("Cash", "💵", etCashAmt, etCashPersonName) {
            selectPaymentCard("CASH")
        }

        etGpayAmt = EditText(this).apply {
            hint = "GPay ₹"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setText("0.00")
            gravity = Gravity.CENTER
            background = roundBg(fieldTint, 7, borderBlue, 1)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        etGpayRef = EditText(this).apply {
            hint = "GPay Ref No"
            inputType = InputType.TYPE_CLASS_TEXT
            textSize = 10.5f
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            gravity = Gravity.CENTER
            background = roundBg(cardWhite, 7, borderGray, 1)
            setPadding(dp(4), dp(5), dp(4), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
            }
        }
        cardPayGpay = makeMiniPaymentCard("GPay", "📱", etGpayAmt, etGpayRef) {
            selectPaymentCard("GPAY")
        }

        etCreditAmt = EditText(this).apply {
            hint = "Credit ₹"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setText("0.00")
            gravity = Gravity.CENTER
            background = roundBg(fieldTint, 7, borderBlue, 1)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        etCreditRef = EditText(this).apply {
            hint = "Credit Ref No"
            inputType = InputType.TYPE_CLASS_TEXT
            textSize = 10.5f
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            gravity = Gravity.CENTER
            background = roundBg(cardWhite, 7, borderGray, 1)
            setPadding(dp(4), dp(5), dp(4), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
            }
        }
        cardPayCredit = makeMiniPaymentCard("Credit", "🤝", etCreditAmt, etCreditRef) {
            selectPaymentCard("CREDIT")
        }

        payCardsStrip.addView(cardPayCash)
        payCardsStrip.addView(cardPayGpay)
        payCardsStrip.addView(cardPayCredit)

        llNewBillView.addView(twoColRow(customerCard, payCardsStrip))

        // Row 3: Item * (Default COCONUT) | Rate / Kg *
        spItem = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SalesActivity,
                android.R.layout.simple_spinner_dropdown_item,
                itemOptions
            )
            setSelection(0)
            background = roundBg(cardWhite, 9, borderGray, 1)
            minimumHeight = dp(38)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    updateItemTypeVisibility()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        val itemWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(spItem)
        }

        etRatePerKg = makeSmallEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        val rateWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etRatePerKg)
        }

        llNewBillView.addView(
            twoColRow(
                makeFieldCard("Item", true, itemWrap),
                makeFieldCard("Rate / Kg", true, rateWrap)
            )
        )

        // Row 4: Stock Batch | Coconut Quality (for COCONUT) OR Bags (for Onion / Potato / Tomato)
        spStockBatch = Spinner(this).apply {
            background = roundBg(fieldTint, 9, borderBlue, 1)
            minimumHeight = dp(38)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    updateStockInfo(position)
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        val stockWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(spStockBatch)
        }

        llQualityRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        spCoconutQuality = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SalesActivity,
                android.R.layout.simple_spinner_dropdown_item,
                coconutQualities
            )
            background = roundBg(cardWhite, 9, borderGray, 1)
            minimumHeight = dp(38)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    applyQualityHint()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        tvQualityHint = TextView(this).apply {
            text = "Quality: Big Size (KGs x Rate only)"
            textSize = 10.5f
            setTextColor(inkMuted)
            setPadding(2, dp(3), 0, 0)
        }
        llQualityRow.addView(spCoconutQuality)
        llQualityRow.addView(tvQualityHint)

        // Bags input for Onion / Tomato / Potato (Bags x 10 added to total)
        llBagsCardRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        etQtyBags = EditText(this).apply {
            hint = "No. of Bags"
            inputType = InputType.TYPE_CLASS_NUMBER
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            setText("0")
            background = roundBg(fieldTint, 9, borderBlue, 1)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            minHeight = dp(38)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        tvBagChargeHint = TextView(this).apply {
            text = "Bag Charge: 1 Bag x ₹10 = ₹10"
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#166534"))
            setPadding(2, dp(3), 0, 0)
        }
        llBagsCardRow.addView(etQtyBags)
        llBagsCardRow.addView(tvBagChargeHint)

        val rightDynamicCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 14, borderBlue, 1)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            elevation = dp(2).toFloat()

            val topRow = LinearLayout(this@SalesActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(6)
                }
            }
            topRow.addView(TextView(this@SalesActivity).apply {
                text = "●"
                textSize = 10f
                setTextColor(headerBlue)
                gravity = Gravity.CENTER
                background = roundBg(fieldTint, 99, borderBlue, 1)
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply {
                    marginEnd = dp(6)
                }
            })
            topRow.addView(TextView(this@SalesActivity).apply {
                text = "Quality / Bags (x₹10)"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(inkDark)
            })
            addView(topRow)
            addView(llQualityRow)
            addView(llBagsCardRow)
        }

        llNewBillView.addView(
            twoColRow(
                makeFieldCard("Stock Batch", false, stockWrap),
                rightDynamicCard
            )
        )

        tvStockInfoBanner = TextView(this).apply {
            text = "Available Stock: Loading..."
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(headerDarkBlue)
            background = roundBg(fieldTint, 10, borderBlue, 1)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(9)
            }
        }
        llNewBillView.addView(tvStockInfoBanner)

        // Row 5: Qty (Kgs) * | Amount
        etQtyKgs = makeSmallEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        val qtyWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etQtyKgs)
        }

        etLineAmount = makeSmallEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tinted = true).apply {
            isFocusable = false
            setText("0.00")
        }
        val amtWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etLineAmount)
        }

        llNewBillView.addView(
            twoColRow(
                makeFieldCard("Qty (Kgs)", true, qtyWrap),
                makeFieldCard("Amount", false, amtWrap)
            )
        )

        val lineCalcWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                recalculateLineAmountField()
            }
            override fun afterTextChanged(s: Editable?) {}
        }
        etQtyKgs.addTextChangedListener(lineCalcWatcher)
        etRatePerKg.addTextChangedListener(lineCalcWatcher)
        etQtyBags.addTextChangedListener(lineCalcWatcher)

        btnAddItemToBill = Button(this).apply {
            text = "⊕   Add Item to Sales Bill"
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBg(greenBtn, 12)
            minHeight = dp(48)
            elevation = dp(2).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(2)
                bottomMargin = dp(10)
            }
            setOnClickListener { addOrUpdateGridItem() }
        }
        llNewBillView.addView(btnAddItemToBill)

        // ADDED ITEMS CARD
        val addedCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 14, borderBlue, 1)
            setPadding(0, 0, 0, dp(8))
            elevation = dp(2).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }
        addedCard.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(headerDarkBlue)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            addView(TextView(this@SalesActivity).apply {
                text = "📋  Added Items"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
        })

        val hScroll = HorizontalScrollView(this).apply {
            setPadding(dp(6), dp(6), dp(6), dp(2))
        }
        val gridTable = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val tableHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundBg(fieldTint, 8, borderBlue, 1)
            setPadding(dp(6), dp(8), dp(6), dp(8))
        }
        val cols = listOf("#", "Item", "Qty (Kgs)", "Rate", "Amount", "Action")
        for (c in cols) {
            tableHeader.addView(TextView(this).apply {
                text = c
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(inkDark)
                gravity = if (c == "#" || c == "Item") Gravity.START else Gravity.CENTER
                minimumWidth = when (c) {
                    "#" -> dp(30)
                    "Item" -> dp(105)
                    "Qty (Kgs)" -> dp(88)
                    "Rate" -> dp(72)
                    "Amount" -> dp(86)
                    else -> dp(86)
                }
            })
        }
        gridTable.addView(tableHeader)

        llAddedItemsRows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        gridTable.addView(llAddedItemsRows)
        hScroll.addView(gridTable)
        addedCard.addView(hScroll)
        llNewBillView.addView(addedCard)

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
                bottomMargin = dp(8)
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
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f)
        }
        tvSummaryItems = TextView(this).apply {
            text = "Total Items   :  0"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(0, dp(3), 0, dp(3))
        }
        tvSummaryQty = TextView(this).apply {
            text = "Total Qty (Kgs) :  0.00 Kgs"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(0, dp(3), 0, dp(3))
        }
        tvSummaryAmount = TextView(this).apply {
            text = "Total Amount  :  ₹0.00"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(0, dp(3), 0, dp(3))
        }
        leftSum.addView(tvSummaryItems)
        leftSum.addView(tvSummaryQty)
        leftSum.addView(tvSummaryAmount)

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
            text = "Grand Total"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            gravity = Gravity.CENTER
        })
        tvGrandTotal = TextView(this).apply {
            text = "₹0.00"
            textSize = 22f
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

        val payWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (isUpdatingPayment) return
                recalculateCreditForNamedCustomer()
                refreshGrid()
            }
            override fun afterTextChanged(s: Editable?) {}
        }
        etCashAmt.addTextChangedListener(payWatcher)
        etGpayAmt.addTextChangedListener(payWatcher)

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
        llEditBillView.addView(TextView(this).apply {
            text = "Select Saved Sale Record"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(0, 0, 0, dp(6))
        })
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

        addEditLabel(llEditBillView, "Coconut Quality")
        etEditQuality = makeVerticalEdit("Quality", InputType.TYPE_CLASS_TEXT)
        llEditBillView.addView(etEditQuality)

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

        llEditBillView.addView(Button(this).apply {
            text = "UPDATE SAVED SALE"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBg(headerBlue, 10)
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
            setOnClickListener { updateSavedSaleRecord() }
        })
        pageBody.addView(llEditBillView)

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

    private fun makeMiniPaymentCard(
        title: String,
        emoji: String,
        amtInput: EditText,
        refInput: EditText,
        onSelect: () -> Unit
    ): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = roundBg(cardWhite, 12, borderBlue, 1)
            setPadding(dp(4), dp(4), dp(4), dp(6))
            elevation = dp(1).toFloat()
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            }
            setOnClickListener { onSelect() }

            addView(TextView(this@SalesActivity).apply {
                text = title
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = roundBg(headerDarkBlue, 7)
                setPadding(dp(2), dp(3), dp(2), dp(3))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            })

            addView(TextView(this@SalesActivity).apply {
                text = emoji
                textSize = 20f
                gravity = Gravity.CENTER
                setPadding(0, dp(3), 0, dp(3))
            })

            val amtLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            amtInput.layoutParams = amtLp
            addView(amtInput)
            addView(refInput)
        }
    }

    private fun selectPaymentCard(mode: String) {
        activePaymentCardMode = mode
        cardPayCash.background = roundBg(
            if (mode == "CASH") fieldTint else cardWhite,
            12,
            if (mode == "CASH") headerBlue else borderBlue,
            if (mode == "CASH") 2 else 1
        )
        cardPayGpay.background = roundBg(
            if (mode == "GPAY") fieldTint else cardWhite,
            12,
            if (mode == "GPAY") headerBlue else borderBlue,
            if (mode == "GPAY") 2 else 1
        )
        cardPayCredit.background = roundBg(
            if (mode == "CREDIT") fieldTint else cardWhite,
            12,
            if (mode == "CREDIT") headerBlue else borderBlue,
            if (mode == "CREDIT") 2 else 1
        )
    }

    private fun switchBillMode(editMode: Boolean) {
        if (editMode) {
            llNewBillView.visibility = View.GONE
            llEditBillView.visibility = View.VISIBLE
            btnTabEditBill.setTextColor(Color.WHITE)
            btnTabEditBill.background = roundBg(headerBlue, 11)
            btnTabNewBill.setTextColor(inkDark)
            btnTabNewBill.background = roundBg(Color.TRANSPARENT, 11)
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
        val outAmt = customerOutstandingMap[nameRaw.trim().lowercase(Locale.getDefault())] ?: 0.0
        tvCustomerOutstanding.text = "✓  Outstanding : Rs. ${fmtMoney(outAmt)}"
    }

    private fun updatePaymentFieldVisibility() {
        if (!::cardPayCredit.isInitialized) return
        val cashCust = isCashCustomer()
        if (cashCust) {
            cardPayCredit.visibility = View.GONE
            etCashPersonName.visibility = View.VISIBLE
            isUpdatingPayment = true
            etCreditAmt.setText("0.00")
            isUpdatingPayment = false
        } else {
            cardPayCredit.visibility = View.VISIBLE
            etCashPersonName.visibility = View.VISIBLE
            recalculateCreditForNamedCustomer()
        }
    }

    private fun recalculateCreditForNamedCustomer() {
        if (isCashCustomer()) return
        val total = grandTotal()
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
            isCashCustomer() -> "CASH"
            else -> "CREDIT"
        }
    }

    private fun loadCustomers() {
        db.collection("customers")
            .get()
            .addOnSuccessListener { snap ->
                customerNames.clear()
                customerPhoneMap.clear()
                customerOutstandingMap.clear()
                customerNames.add("Cash")

                for (doc in snap.documents) {
                    val name = (doc.getString("name") ?: doc.getString("customerName") ?: "").trim()
                    if (name.isEmpty()) continue
                    if (!customerNames.contains(name)) customerNames.add(name)

                    val phone = (
                        doc.getString("contact")
                            ?: doc.getString("phone")
                            ?: doc.getString("mobile")
                            ?: doc.getString("phoneNumber")
                            ?: ""
                        ).trim()
                    if (phone.isNotEmpty()) {
                        customerPhoneMap[name.lowercase(Locale.getDefault())] = phone
                    }

                    val outVal = safeNum(doc, "outstanding", "balance", "closingBalance", "openingBalance")
                    customerOutstandingMap[name.lowercase(Locale.getDefault())] = outVal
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
            }
    }

    private fun loadStockBatches() {
        db.collection("stock_batches")
            .get()
            .addOnSuccessListener { snap ->
                allBatches.clear()
                for (doc in snap.documents) {
                    val gross = resolveGrossKgs(doc)
                    if (gross <= 0.0) continue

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
            }
    }

    private fun filterBatches() {
        if (!::spItem.isInitialized) return
        val selected = spItem.selectedItem?.toString() ?: "COCONUT"
        filteredBatches.clear()
        val labels = ArrayList<String>()

        for (b in allBatches) {
            if (b.grossKgs <= 0.0) continue
            if (!b.itemName.equals(selected, true)) continue

            filteredBatches.add(b)
            labels.add(
                if (selected.equals("COCONUT", true)) {
                    "${b.code} | ${fmtKgs(b.grossKgs)} KGs"
                } else {
                    "${b.code} | ${b.bags} Bags | ${fmtKgs(b.grossKgs)} KGs"
                }
            )
        }

        spStockBatch.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        if (filteredBatches.isEmpty()) {
            tvStockInfoBanner.text = "Available Stock: 0 (No Stock)"
        } else {
            updateStockInfo(0)
        }
    }

    private fun updateStockInfo(pos: Int) {
        if (pos !in filteredBatches.indices) return
        val b = filteredBatches[pos]
        tvStockInfoBanner.text = if (b.itemName.equals("COCONUT", true)) {
            "Available Stock (${b.code}): ${fmtKgs(b.grossKgs)} KGs"
        } else {
            "Available Stock (${b.code}): ${b.bags} Bags | ${fmtKgs(b.grossKgs)} KGs"
        }
        if (b.rate > 0.0 && etRatePerKg.text.toString().isBlank()) {
            etRatePerKg.setText(fmtPlain(b.rate))
        }
        if (b.itemName.equals("COCONUT", true)) {
            applyQualityHint()
        }
    }

    private fun applyQualityHint() {
        val q = spCoconutQuality.selectedItem?.toString() ?: "Big Size"
        val baseRate = filteredBatches.getOrNull(spStockBatch.selectedItemPosition)?.rate ?: 0.0
        val factor = when (q) {
            "Big Size" -> 1.10
            "Best Quality" -> 1.05
            "Medium Size" -> 1.00
            "Podi" -> 0.85
            "கொண்டை கருப்பு" -> 0.75
            "Damage" -> 0.60
            "Azhugal" -> 0.40
            else -> 1.00
        }
        tvQualityHint.text = if (baseRate > 0.0) {
            "Quality: $q • Suggested ₹${fmtPlain(baseRate * factor)}"
        } else {
            "Quality: $q"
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

    private fun addOrUpdateGridItem() {
        val kgs = etQtyKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val rate = etRatePerKg.text.toString().trim().toDoubleOrNull() ?: 0.0
        val itemName = spItem.selectedItem?.toString() ?: "COCONUT"
        val isCoco = itemName.equals("COCONUT", true)

        val bags = if (isCoco) 0 else (etQtyBags.text.toString().trim().toIntOrNull() ?: 0)
        val bagCharges = if (isCoco) 0.0 else (bags * bagRatePerBag)
        val amt = (kgs * rate) + bagCharges

        if (kgs <= 0.0 || rate <= 0.0 || amt <= 0.0) {
            Toast.makeText(this, "Enter valid Qty (Kgs) and Rate / Kg", Toast.LENGTH_SHORT).show()
            return
        }

        val quality = if (isCoco) {
            spCoconutQuality.selectedItem?.toString() ?: "Big Size"
        } else {
            "Standard"
        }
        val batch = filteredBatches.getOrNull(spStockBatch.selectedItemPosition)

        val rowObj = GridSaleItem(
            itemName = itemName,
            qualityCategory = quality,
            stockId = batch?.id ?: "",
            bags = bags,
            bagCharges = bagCharges,
            kgs = kgs,
            rate = rate,
            amount = amt,
            paymentTag = paymentTag()
        )

        if (editingGridIndex in gridItems.indices) {
            gridItems[editingGridIndex] = rowObj
            editingGridIndex = -1
            btnAddItemToBill.text = "⊕   Add Item to Sales Bill"
        } else {
            gridItems.add(rowObj)
        }

        etQtyBags.setText("0")
        etQtyKgs.setText("")
        etRatePerKg.setText("")
        etLineAmount.setText("0.00")

        refreshGrid()
        updatePaymentFieldVisibility()
    }

    private fun grandTotal(): Double = gridItems.sumOf { it.amount }

    private fun refreshGrid() {
        if (!::llAddedItemsRows.isInitialized) return
        llAddedItemsRows.removeAllViews()

        val tag = paymentTag()
        var totalKgs = 0.0
        var totalAmt = 0.0

        if (gridItems.isEmpty()) {
            llAddedItemsRows.addView(TextView(this).apply {
                text = "No items added to bill yet."
                textSize = 12f
                setTextColor(inkMuted)
                setPadding(dp(8), dp(10), dp(8), dp(10))
            })
        } else {
            gridItems.forEachIndexed { idx, rowItem ->
                rowItem.paymentTag = tag
                totalKgs += rowItem.kgs
                totalAmt += rowItem.amount

                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundColor(if (idx % 2 == 0) cardWhite else Color.parseColor("#F8FAFC"))
                    setPadding(dp(6), dp(8), dp(6), dp(8))
                }

                fun cell(txt: String, wDp: Int, bold: Boolean = false, color: Int = inkDark, align: Int = Gravity.CENTER): TextView {
                    return TextView(this).apply {
                        text = txt
                        textSize = 11.5f
                        if (bold) setTypeface(null, Typeface.BOLD)
                        setTextColor(color)
                        gravity = align
                        minimumWidth = dp(wDp)
                    }
                }

                val itemLabel = if (rowItem.itemName.equals("COCONUT", true)) {
                    "COCONUT\n${rowItem.qualityCategory} [${rowItem.paymentTag}]"
                } else {
                    "${rowItem.itemName}\n[${rowItem.paymentTag}]"
                }

                val qtyCellText = if (!rowItem.itemName.equals("COCONUT", true) && rowItem.bags > 0) {
                    "${rowItem.bags} Bags\n(${fmtKgs(rowItem.kgs)} Kg)"
                } else {
                    fmtKgs(rowItem.kgs)
                }

                row.addView(cell((idx + 1).toString(), 30, true, inkDark, Gravity.START))
                row.addView(cell(itemLabel, 105, true, headerDarkBlue, Gravity.START))
                row.addView(cell(qtyCellText, 88))
                row.addView(cell("₹${fmtPlain(rowItem.rate)}", 72))
                row.addView(cell("₹${fmtMoney(rowItem.amount)}", 86, true, Color.parseColor("#14532D")))

                val actBox = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    minimumWidth = dp(86)
                }

                val btnEdit = TextView(this).apply {
                    text = "✎"
                    textSize = 14f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    background = roundBg(headerBlue, 7)
                    layoutParams = LinearLayout.LayoutParams(dp(32), dp(30)).apply {
                        marginEnd = dp(4)
                    }
                    setOnClickListener {
                        editingGridIndex = idx
                        btnAddItemToBill.text = "✓   Update Item in Sales Bill"
                        val iIdx = itemOptions.indexOfFirst { it.equals(rowItem.itemName, true) }
                        if (iIdx >= 0) spItem.setSelection(iIdx)
                        updateItemTypeVisibility()
                        if (rowItem.itemName.equals("COCONUT", true)) {
                            val qIdx = coconutQualities.indexOf(rowItem.qualityCategory)
                            if (qIdx >= 0) spCoconutQuality.setSelection(qIdx)
                        } else {
                            etQtyBags.setText(rowItem.bags.toString())
                        }
                        etQtyKgs.setText(fmtKgs(rowItem.kgs))
                        etRatePerKg.setText(fmtPlain(rowItem.rate))
                        etLineAmount.setText(fmtPlain(rowItem.amount))
                    }
                }

                val btnDel = TextView(this).apply {
                    text = "🗑"
                    textSize = 14f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    background = roundBg(Color.parseColor("#DC2626"), 7)
                    layoutParams = LinearLayout.LayoutParams(dp(32), dp(30))
                    setOnClickListener {
                        gridItems.removeAt(idx)
                        if (editingGridIndex == idx) {
                            editingGridIndex = -1
                            btnAddItemToBill.text = "⊕   Add Item to Sales Bill"
                        }
                        refreshGrid()
                        updatePaymentFieldVisibility()
                    }
                }

                actBox.addView(btnEdit)
                actBox.addView(btnDel)
                row.addView(actBox)
                llAddedItemsRows.addView(row)
            }
        }

        tvSummaryItems.text = "Total Items   :  ${gridItems.size}"
        tvSummaryQty.text = "Total Qty (Kgs) :  ${fmtKgs(totalKgs)} Kgs"
        tvSummaryAmount.text = "Total Amount  :  ₹${fmtMoney(totalAmt)}"
        tvGrandTotal.text = "₹${fmtMoney(totalAmt)}"

        if (!isCashCustomer() && ::etCashAmt.isInitialized) {
            recalculateCreditForNamedCustomer()
        }
    }

    private fun confirmAndSaveSale() {
        if (gridItems.isEmpty()) {
            val kgs = etQtyKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
            val rate = etRatePerKg.text.toString().trim().toDoubleOrNull() ?: 0.0
            if (kgs > 0.0 && rate > 0.0) addOrUpdateGridItem()
        }

        if (gridItems.isEmpty()) {
            Toast.makeText(this, "Please add items to sales bill", Toast.LENGTH_SHORT).show()
            return
        }

        val customer = actvCustomer.text.toString().trim().ifEmpty { "Cash" }
        val total = grandTotal()
        val cashInput = etCashAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        val gpayInput = etGpayAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        val creditInput = if (customer.equals("Cash", true)) {
            0.0
        } else {
            etCreditAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        }

        val effectiveCash = if (customer.equals("Cash", true) && abs(cashInput) < 0.005 && abs(gpayInput) < 0.005) {
            total
        } else {
            cashInput
        }

        val billNo = etBillNo.text.toString().trim()
        val cashPerson = etCashPersonName.text.toString().trim()
        val gpayRef = etGpayRef.text.toString().trim()
        val creditRef = etCreditRef.text.toString().trim()
        val tag = paymentTag()
        val snapshot = gridItems.map { it.copy(paymentTag = tag) }

        val batch: WriteBatch = db.batch()
        val salesCol = db.collection("sales")

        snapshot.forEachIndexed { idx, line ->
            val ratio = if (total > 0.0) (line.amount / total) else (1.0 / snapshot.size)
            val docRef = salesCol.document()
            val record = hashMapOf<String, Any>(
                "date" to selectedDateStr,
                "billNo" to billNo,
                "lineIndex" to (idx + 1),
                "customerName" to customer,
                "name" to customer,
                "cashPersonName" to cashPerson,
                "personName" to cashPerson,
                "gpayRefNo" to gpayRef,
                "creditRefNo" to creditRef,
                "itemName" to line.itemName,
                "qualityCategory" to line.qualityCategory,
                "stockId" to line.stockId.ifEmpty { "sto-25-0" },
                "bags" to line.bags,
                "bagCharges" to line.bagCharges,
                "qtyKgs" to line.kgs,
                "netKgs" to line.kgs,
                "rate" to line.rate,
                "amount" to line.amount,
                "grandTotal" to line.amount,
                "cash" to effectiveCash * ratio,
                "gpay" to gpayInput * ratio,
                "credit" to creditInput * ratio,
                "paymentMode" to line.paymentTag,
                "createdAt" to (System.currentTimeMillis() + idx)
            )
            batch.set(docRef, record)
        }

        val groupedByBatch = snapshot.filter { it.stockId.isNotEmpty() }.groupBy { it.stockId }
        for ((bId, lines) in groupedByBatch) {
            val batchObj = allBatches.firstOrNull { it.id == bId } ?: continue
            val soldKgs = lines.sumOf { it.kgs }
            val soldBags = lines.sumOf { it.bags }
            val updatedGross = (batchObj.grossKgs - soldKgs).coerceAtLeast(0.0)
            val updatedNet = (batchObj.netKgs - soldKgs).coerceAtLeast(0.0)
            val updatedBags = (batchObj.bags - soldBags).coerceAtLeast(0)
            val batchRef = db.collection("stock_batches").document(bId)
            batch.update(
                batchRef,
                mapOf(
                    "grossKgs" to updatedGross,
                    "totalKgs" to updatedGross,
                    "kgs" to updatedGross,
                    "netKgs" to updatedNet,
                    "availableBags" to updatedBags,
                    "bags" to updatedBags
                )
            )
        }

        btnSaveSales.isEnabled = false

        batch.commit()
            .addOnSuccessListener {
                btnSaveSales.isEnabled = true
                Toast.makeText(this, "Saved ${snapshot.size} sale item(s) for $customer", Toast.LENGTH_SHORT).show()
                showWhatsAppDialog(billNo, customer, cashPerson, snapshot, total, effectiveCash, gpayInput, creditInput)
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
        items: List<GridSaleItem>,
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
        if (gridItems.isEmpty()) {
            Toast.makeText(this, "Add items first to generate bill", Toast.LENGTH_SHORT).show()
            return
        }
        val customer = actvCustomer.text.toString().trim().ifEmpty { "Cash" }
        val total = grandTotal()
        val cash = etCashAmt.text.toString().trim().toDoubleOrNull() ?: if (customer.equals("Cash", true)) total else 0.0
        val gpay = etGpayAmt.text.toString().trim().toDoubleOrNull() ?: 0.0
        val credit = if (customer.equals("Cash", true)) 0.0 else (etCreditAmt.text.toString().trim().toDoubleOrNull() ?: 0.0)
        val billNo = etBillNo.text.toString().trim().ifEmpty { "SAL-NEW" }
        val cashPerson = etCashPersonName.text.toString().trim()

        if (forceShare) {
            shareBillJpgToWhatsApp(billNo, customer, cashPerson, gridItems, total, cash, gpay, credit)
        } else {
            val jpg = generateBillJpg(billNo, customer, cashPerson, gridItems, total, cash, gpay, credit)
            Toast.makeText(this, "Bill JPG created: ${jpg.name}", Toast.LENGTH_SHORT).show()
            shareBillJpgToWhatsApp(billNo, customer, cashPerson, gridItems, total, cash, gpay, credit)
        }
    }

    private fun generateBillJpg(
        billNo: String,
        customer: String,
        cashPerson: String,
        items: List<GridSaleItem>,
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
        canvas.drawText("Item / Quality", 40f, y, pBold)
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
        items: List<GridSaleItem>,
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

    private fun loadSavedSalesForEdit() {
        db.collection("sales")
            .get()
            .addOnSuccessListener { snap ->
                savedSales.clear()
                val labels = ArrayList<String>()
                for (doc in snap.documents) {
                    val bNo = doc.getString("billNo") ?: ""
                    val cust = doc.getString("customerName") ?: doc.getString("name") ?: ""
                    val item = doc.getString("itemName") ?: "COCONUT"
                    val qual = doc.getString("qualityCategory") ?: "Big Size"
                    val bags = safeNum(doc, "bags").toInt()
                    val kgs = safeNum(doc, "qtyKgs", "netKgs")
                    val rate = safeNum(doc, "rate")
                    val amt = safeNum(doc, "grandTotal", "amount")
                    val cash = safeNum(doc, "cash")
                    val gpay = safeNum(doc, "gpay")
                    val credit = safeNum(doc, "credit")
                    val lbl = "$bNo | $cust | $item ($qual) | ₹${fmtPlain(amt)}"
                    savedSales.add(
                        SavedSaleRow(
                            docId = doc.id,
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
                    labels.add(lbl)
                }
                spSavedSales.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
                if (savedSales.isNotEmpty()) populateEditSale(0)
            }
    }

    private fun populateEditSale(pos: Int) {
        if (pos !in savedSales.indices) return
        val s = savedSales[pos]
        etEditCustomer.setText(s.customerName)
        etEditItem.setText(s.itemName)
        etEditQuality.setText(s.qualityCategory)
        etEditBags.setText(s.bags.toString())
        etEditKgs.setText(fmtPlain(s.kgs))
        etEditRate.setText(fmtPlain(s.rate))
        etEditAmount.setText(fmtPlain(s.amount))
        etEditCash.setText(fmtPlain(s.cash))
        etEditGpay.setText(fmtPlain(s.gpay))
        etEditCredit.setText(fmtPlain(s.credit))
    }

    private fun updateSavedSaleRecord() {
        val pos = spSavedSales.selectedItemPosition
        if (pos !in savedSales.indices) return
        val target = savedSales[pos]
        val cust = etEditCustomer.text.toString().trim()
        val item = etEditItem.text.toString().trim().ifEmpty { "COCONUT" }
        val isCoco = item.equals("COCONUT", true)
        val qual = etEditQuality.text.toString().trim().ifEmpty { "Big Size" }
        val bags = if (isCoco) 0 else (etEditBags.text.toString().trim().toIntOrNull() ?: 0)
        val bagCharges = if (isCoco) 0.0 else (bags * bagRatePerBag)
        val kgs = etEditKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val rate = etEditRate.text.toString().trim().toDoubleOrNull() ?: 0.0
        val amt = etEditAmount.text.toString().trim().toDoubleOrNull() ?: ((kgs * rate) + bagCharges)
        val cash = etEditCash.text.toString().trim().toDoubleOrNull() ?: 0.0
        val gpay = etEditGpay.text.toString().trim().toDoubleOrNull() ?: 0.0
        val credit = etEditCredit.text.toString().trim().toDoubleOrNull() ?: 0.0

        db.collection("sales").document(target.docId)
            .update(
                mapOf(
                    "customerName" to cust,
                    "name" to cust,
                    "itemName" to item,
                    "qualityCategory" to qual,
                    "bags" to bags,
                    "bagCharges" to bagCharges,
                    "qtyKgs" to kgs,
                    "netKgs" to kgs,
                    "rate" to rate,
                    "amount" to amt,
                    "grandTotal" to amt,
                    "cash" to cash,
                    "gpay" to gpay,
                    "credit" to credit
                )
            )
            .addOnSuccessListener {
                Toast.makeText(this, "Updated ${target.label}", Toast.LENGTH_SHORT).show()
                loadSavedSalesForEdit()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Update failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun resetPage() {
        gridItems.clear()
        editingGridIndex = -1
        btnAddItemToBill.text = "⊕   Add Item to Sales Bill"
        actvCustomer.setText("")
        tvCustomerOutstanding.text = "✓  Outstanding : Rs. 0.00"
        etCashPersonName.setText("")
        etGpayRef.setText("")
        etCreditRef.setText("")
        etQtyBags.setText("0")
        etQtyKgs.setText("")
        etRatePerKg.setText("")
        etLineAmount.setText("0.00")

        isUpdatingPayment = true
        etCashAmt.setText("0.00")
        etGpayAmt.setText("0.00")
        etCreditAmt.setText("0.00")
        isUpdatingPayment = false

        spItem.setSelection(0)
        selectPaymentCard("CASH")
        updateItemTypeVisibility()
        updatePaymentFieldVisibility()
        refreshGrid()
        generateNextBillNo()
        loadStockBatches()
    }
}
