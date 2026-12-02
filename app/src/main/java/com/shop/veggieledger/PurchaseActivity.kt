package com.shop.veggieledger

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
import com.google.firebase.firestore.WriteBatch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

class PurchaseActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    // Mode Tabs
    private lateinit var btnTabNewBill: TextView
    private lateinit var btnTabEditBill: TextView
    private lateinit var llNewBillContainer: LinearLayout
    private lateinit var llEditBillContainer: LinearLayout

    // New Bill Fields
    private lateinit var etPurchaseDate: EditText
    private lateinit var etBillNo: EditText
    private lateinit var actvSupplier: AutoCompleteTextView
    private lateinit var tvSupplierOutstanding: TextView
    private lateinit var spPaymentMode: Spinner
    private lateinit var spItem: Spinner
    private lateinit var etStockLotId: EditText
    private lateinit var btnRefreshLot: TextView

    // Non-Coconut Bags Row
    private lateinit var llBagsRow: LinearLayout
    private lateinit var etBags: EditText
    private lateinit var etBagCharge: EditText

    // Coconut Keethu (Manual) & Kudumi (3% Auto) Row
    private lateinit var llCoconutDeductionRow: LinearLayout
    private lateinit var etKeethuKgs: EditText
    private lateinit var etKudumiKgs: EditText
    private lateinit var tvCoconutNetPreview: TextView

    // Kgs & Rate Row
    private lateinit var tvPurchaseKgsLabel: TextView
    private lateinit var etPurchaseKgs: EditText
    private lateinit var etRatePerKg: EditText
    private lateinit var btnAddItem: Button

    // Added Items Table & Summary
    private lateinit var llAddedItemsRows: LinearLayout
    private lateinit var tvSummaryBags: TextView
    private lateinit var tvSummaryKgs: TextView
    private lateinit var tvSummaryBagCharges: TextView
    private lateinit var tvGrandTotal: TextView

    // Edit Bill Tab Views
    private lateinit var spSavedPurchases: Spinner
    private lateinit var etEditSupplier: EditText
    private lateinit var etEditItem: EditText
    private lateinit var etEditBags: EditText
    private lateinit var etEditKgs: EditText
    private lateinit var etEditRate: EditText
    private lateinit var etEditAmount: EditText

    // Bottom Actions
    private lateinit var btnSaveDraft: Button
    private lateinit var btnSavePurchase: Button
    private lateinit var btnClear: Button

    data class PurchaseLineItem(
        var itemName: String,
        var lotId: String,
        var bags: Int,
        var bagChargePerBag: Double,
        var grossKgs: Double,
        var keethuKgs: Double,
        var kudumiKgs: Double,
        var kgs: Double, // Net Kgs
        var ratePerKg: Double,
        var amount: Double
    )

    data class SavedPurchaseDoc(
        val docId: String,
        val label: String,
        val supplierName: String,
        val itemName: String,
        val bags: Int,
        val kgs: Double,
        val rate: Double,
        val amount: Double
    )

    private val supplierNames = ArrayList<String>()
    private val supplierOutstandingMap = HashMap<String, Double>()
    private val addedItems = ArrayList<PurchaseLineItem>()
    private val savedPurchases = ArrayList<SavedPurchaseDoc>()

    private val itemOptions = listOf("COCONUT", "Onion", "Tomato", "Potato")
    private val paymentModes = listOf("Credit", "Cash", "GPay / UPI", "Multiple / Split")

    private var selectedDateStr = ""
    private var editingItemIndex = -1
    private var isEditBillMode = false

    private val headerBlue = Color.parseColor("#1D4ED8")
    private val headerDarkBlue = Color.parseColor("#1E3A8A")
    private val pageBg = Color.parseColor("#EFF6FF")
    private val cardWhite = Color.parseColor("#FFFFFF")
    private val fieldBlueTint = Color.parseColor("#E0F2FE")
    private val borderBlue = Color.parseColor("#93C5FD")
    private val borderGray = Color.parseColor("#CBD5E1")
    private val inkDark = Color.parseColor("#0F172A")
    private val inkMuted = Color.parseColor("#475569")
    private val greenBtn = Color.parseColor("#16A34A")
    private val purpleBtn = Color.parseColor("#7E22CE")
    private val orangeBtn = Color.parseColor("#EA580C")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        buildPurchaseUi()

        val cal = Calendar.getInstance()
        val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
        selectedDateStr = sdf.format(cal.time)
        etPurchaseDate.setText(selectedDateStr)

        etPurchaseDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, y, m, d ->
                    cal.set(y, m, d)
                    selectedDateStr = sdf.format(cal.time)
                    etPurchaseDate.setText(selectedDateStr)
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        loadSuppliers()
        generateNextPurchaseBillNo()
        updateItemSpecificMode()
        refreshAddedItemsTable()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun fmtMoney(v: Double): String {
        return if (abs(v) < 0.005) "0.00" else String.format(Locale.US, "%,.2f", v)
    }

    private fun fmtKgs(v: Double): String {
        return String.format(Locale.US, "%.2f", v)
    }

    private fun isCoconutSelected(): Boolean {
        val item = spItem.selectedItem?.toString() ?: "COCONUT"
        return item.equals("COCONUT", ignoreCase = true)
    }

    // 3% Kudumi calculation: < 0.5 same integer, >= 0.5 add +1
    private fun calculateKudumi3Percent(grossKgs: Double): Double {
        if (grossKgs <= 0.0) return 0.0
        val rawKudumi = grossKgs * 0.03
        return floor(rawKudumi + 0.5)
    }

    private fun recalculateCoconutPreview() {
        if (!isCoconutSelected()) return
        val gross = etPurchaseKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val keethu = etKeethuKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val kudumi = calculateKudumi3Percent(gross)
        val netKgs = (gross - keethu - kudumi).coerceAtLeast(0.0)

        etKudumiKgs.setText(kudumi.toLong().toString())
        tvCoconutNetPreview.text =
            "Gross: ${fmtKgs(gross)} kg  |  கீத்து: ${fmtKgs(keethu)}  |  குடுமி (3%): ${kudumi.toLong()}  ➔  Net Kgs: ${fmtKgs(netKgs)}"
    }

    private fun updateItemSpecificMode() {
        if (isCoconutSelected()) {
            llBagsRow.visibility = View.GONE
            llCoconutDeductionRow.visibility = View.VISIBLE
            tvCoconutNetPreview.visibility = View.VISIBLE
            tvPurchaseKgsLabel.text = "Gross Kgs *"
            etBags.setText("0")
            etBagCharge.setText("0")
            recalculateCoconutPreview()
        } else {
            llBagsRow.visibility = View.VISIBLE
            llCoconutDeductionRow.visibility = View.GONE
            tvCoconutNetPreview.visibility = View.GONE
            tvPurchaseKgsLabel.text = "Purchase Kgs *"
            val itemLower = (spItem.selectedItem?.toString() ?: "").lowercase(Locale.getDefault())
            if (itemLower == "onion") {
                etBagCharge.setText("10")
            } else if (etBagCharge.text.toString().trim() == "0") {
                etBagCharge.setText("10")
            }
        }
    }

    private fun safeDouble(doc: DocumentSnapshot, vararg keys: String): Double {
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

    private fun makeMiniBadge(iconText: String, bgHex: Int = fieldBlueTint): TextView {
        return TextView(this).apply {
            text = iconText
            textSize = 16f
            gravity = Gravity.CENTER
            background = roundBg(bgHex, 8, borderBlue, 1)
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                marginEnd = dp(6)
            }
        }
    }

    private fun makeFieldCard(
        titleText: String,
        required: Boolean = false,
        contentView: View,
        footerView: View? = null,
        customTitleView: TextView? = null
    ): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 12, borderBlue, 1)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            elevation = dp(1).toFloat()

            val header = LinearLayout(this@PurchaseActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(6)
                }
            }
            header.addView(makeMiniBadge("▪"))

            val lbl = customTitleView ?: TextView(this@PurchaseActivity).apply {
                text = if (required) "$titleText *" else titleText
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(inkDark)
            }
            header.addView(lbl)
            addView(header)

            addView(contentView)

            if (footerView != null) {
                addView(footerView)
            }
        }
    }

    private fun makeStyledEdit(
        hintText: String,
        inputTypeFlags: Int,
        tintedBg: Boolean = false,
        readOnly: Boolean = false
    ): EditText {
        return EditText(this).apply {
            hint = hintText
            inputType = inputTypeFlags
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = roundBg(if (tintedBg) fieldBlueTint else cardWhite, 8, borderGray, 1)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            minHeight = dp(40)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            if (readOnly) {
                isFocusable = false
                isClickable = false
                isCursorVisible = false
            }
        }
    }

    private fun twoColumnPair(leftCard: View, rightCard: View): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
            (leftCard.layoutParams as? LinearLayout.LayoutParams)?.let {
                it.width = 0
                it.weight = 1f
                it.marginEnd = dp(4)
            } ?: run {
                leftCard.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(4)
                }
            }
            (rightCard.layoutParams as? LinearLayout.LayoutParams)?.let {
                it.width = 0
                it.weight = 1f
                it.marginStart = dp(4)
            } ?: run {
                rightCard.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(4)
                }
            }
            addView(leftCard)
            addView(rightCard)
        }
    }

    private fun buildPurchaseUi() {
        val outerRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pageBg)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(headerBlue)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            elevation = dp(4).toFloat()
        }
        topBar.addView(TextView(this).apply {
            text = "🛒"
            textSize = 24f
            setTextColor(Color.WHITE)
            setPadding(0, 0, dp(10), 0)
        })
        val titleStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleStack.addView(TextView(this).apply {
            text = "Purchase Entry"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        titleStack.addView(TextView(this).apply {
            text = "Wholesale Trading"
            textSize = 12f
            setTextColor(Color.parseColor("#DBEAFE"))
        })
        topBar.addView(titleStack)

        topBar.addView(TextView(this).apply {
            text = "🏠"
            textSize = 20f
            setTextColor(Color.WHITE)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener {
                startActivity(Intent(this@PurchaseActivity, DashboardActivity::class.java))
                finish()
            }
        })
        outerRoot.addView(topBar)

        val scroll = ScrollView(this).apply {
            clipToPadding = false
            setPadding(dp(10), dp(10), dp(10), dp(16))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(body)
        outerRoot.addView(scroll)

        val tabStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundBg(cardWhite, 12, borderBlue, 1)
            setPadding(dp(4), dp(4), dp(4), dp(4))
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
            background = roundBg(headerBlue, 9)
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
            background = roundBg(Color.TRANSPARENT, 9)
            setPadding(dp(8), dp(10), dp(8), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(3)
            }
            setOnClickListener { switchBillMode(true) }
        }
        tabStrip.addView(btnTabNewBill)
        tabStrip.addView(btnTabEditBill)
        body.addView(tabStrip)

        llNewBillContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        body.addView(llNewBillContainer)

        val dateBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        etPurchaseDate = makeStyledEdit("dd-MM-yyyy", InputType.TYPE_CLASS_TEXT).apply {
            isFocusable = false
            isClickable = true
        }
        val calBtn = TextView(this).apply {
            text = "📅"
            textSize = 16f
            gravity = Gravity.CENTER
            background = roundBg(fieldBlueTint, 8, borderBlue, 1)
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                marginStart = dp(6)
            }
            setOnClickListener { etPurchaseDate.performClick() }
        }
        dateBox.addView(etPurchaseDate)
        dateBox.addView(calBtn)

        etBillNo = makeStyledEdit("PUR-010", InputType.TYPE_CLASS_TEXT, tintedBg = true)
        val billBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etBillNo)
        }

        llNewBillContainer.addView(
            twoColumnPair(
                makeFieldCard("Purchase Date", required = true, contentView = dateBox),
                makeFieldCard("Bill No", required = false, contentView = billBox)
            )
        )

        val supplierBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        actvSupplier = AutoCompleteTextView(this).apply {
            hint = "Search Supplier..."
            threshold = 1
            textSize = 13f
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = roundBg(cardWhite, 8, borderGray, 1)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            minHeight = dp(40)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { showDropDown() }
            setOnItemClickListener { parent, _, position, _ ->
                val picked = parent.getItemAtPosition(position)?.toString() ?: ""
                setText(picked)
                setSelection(picked.length)
                updateSupplierOutstandingLabel(picked)
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    updateSupplierOutstandingLabel(s?.toString() ?: "")
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        val searchIcon = TextView(this).apply {
            text = "🔍"
            textSize = 15f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(36))
            setOnClickListener { actvSupplier.showDropDown() }
        }
        supplierBox.addView(actvSupplier)
        supplierBox.addView(searchIcon)

        tvSupplierOutstanding = TextView(this).apply {
            text = "✓  Outstanding: Rs. 0.00"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#166534"))
            background = roundBg(Color.parseColor("#DCFCE7"), 8, Color.parseColor("#86EFAC"), 1)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(6)
            }
        }

        spPaymentMode = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@PurchaseActivity,
                android.R.layout.simple_spinner_dropdown_item,
                paymentModes
            )
            setSelection(0)
            background = roundBg(fieldBlueTint, 8, borderBlue, 1)
            minimumHeight = dp(40)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val modeBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@PurchaseActivity).apply {
                text = "🪙"
                textSize = 16f
                setPadding(0, 0, dp(6), 0)
            })
            addView(spPaymentMode)
        }

        llNewBillContainer.addView(
            twoColumnPair(
                makeFieldCard("Supplier", required = true, contentView = supplierBox, footerView = tvSupplierOutstanding),
                makeFieldCard("Payment Mode", required = true, contentView = modeBox)
            )
        )

        spItem = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@PurchaseActivity,
                android.R.layout.simple_spinner_dropdown_item,
                itemOptions
            )
            background = roundBg(cardWhite, 8, borderGray, 1)
            minimumHeight = dp(40)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    updateItemSpecificMode()
                    refreshLotIdForItem()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        val itemBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(spItem)
        }

        val lotBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        etStockLotId = makeStyledEdit("SUP-010-01", InputType.TYPE_CLASS_TEXT, tintedBg = true)
        btnRefreshLot = TextView(this).apply {
            text = "⟳"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundBg(headerBlue, 8)
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                marginStart = dp(6)
            }
            setOnClickListener { refreshLotIdForItem() }
        }
        lotBox.addView(etStockLotId)
        lotBox.addView(btnRefreshLot)

        llNewBillContainer.addView(
            twoColumnPair(
                makeFieldCard("Item", required = true, contentView = itemBox),
                makeFieldCard("Stock Lot ID", required = false, contentView = lotBox)
            )
        )

        // KGS & RATE ROW
        tvPurchaseKgsLabel = TextView(this).apply {
            text = "Gross Kgs *"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
        }

        etPurchaseKgs = makeStyledEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    recalculateCoconutPreview()
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        val kgsBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etPurchaseKgs)
        }

        etRatePerKg = makeStyledEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        val rateBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etRatePerKg)
        }

        llNewBillContainer.addView(
            twoColumnPair(
                makeFieldCard("Gross Kgs", required = true, contentView = kgsBox, customTitleView = tvPurchaseKgsLabel),
                makeFieldCard("Rate / Kg (Rs)", required = true, contentView = rateBox)
            )
        )

        // COCONUT ONLY: கீத்து (Manual) | குடுமி (Auto 3%)
        etKeethuKgs = makeStyledEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    recalculateCoconutPreview()
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        val keethuBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etKeethuKgs)
        }

        etKudumiKgs = makeStyledEdit("0", InputType.TYPE_CLASS_NUMBER, tintedBg = true, readOnly = true).apply {
            setText("0")
        }
        val kudumiBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etKudumiKgs)
        }

        llCoconutDeductionRow = twoColumnPair(
            makeFieldCard("கீத்து (Manual Kgs)", required = false, contentView = keethuBox),
            makeFieldCard("குடுமி (Auto 3% Kgs)", required = false, contentView = kudumiBox)
        )
        llNewBillContainer.addView(llCoconutDeductionRow)

        tvCoconutNetPreview = TextView(this).apply {
            text = "Gross: 0.00 kg  |  கீத்து: 0.00  |  குடுமி (3%): 0  ➔  Net Kgs: 0.00"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E3A8A"))
            background = roundBg(Color.parseColor("#DBEAFE"), 9, borderBlue, 1)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
        }
        llNewBillContainer.addView(tvCoconutNetPreview)

        // NON-COCONUT ONLY: No. of Bags | Bag Charge
        etBags = makeStyledEdit("0", InputType.TYPE_CLASS_NUMBER).apply {
            setText("0")
        }
        val bagsBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etBags)
        }

        etBagCharge = makeStyledEdit("10", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tintedBg = true).apply {
            setText("10")
        }
        val bagChargeBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etBagCharge)
        }

        llBagsRow = twoColumnPair(
            makeFieldCard("No. of Bags", required = false, contentView = bagsBox),
            makeFieldCard("Bag Charge / Bag (Rs)", required = false, contentView = bagChargeBox)
        )
        llNewBillContainer.addView(llBagsRow)

        btnAddItem = Button(this).apply {
            text = "⊕   Add Item to Purchase Bill"
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBg(greenBtn, 10)
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(2)
                bottomMargin = dp(10)
            }
            setOnClickListener { addOrUpdatePurchaseItem() }
        }
        llNewBillContainer.addView(btnAddItem)

        val addedCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 12, borderBlue, 1)
            setPadding(0, 0, 0, dp(8))
            elevation = dp(2).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

        val addedBanner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(headerDarkBlue)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        addedBanner.addView(TextView(this).apply {
            text = "📋  Added Items"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        addedCard.addView(addedBanner)

        val hScroll = HorizontalScrollView(this).apply {
            setPadding(dp(6), dp(6), dp(6), dp(2))
        }
        val tableBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val colHeaders = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(fieldBlueTint)
            setPadding(dp(6), dp(8), dp(6), dp(8))
        }
        val cols = listOf("#", "Item", "Details / Net Kgs", "Rate", "Amount", "Action")
        for (c in cols) {
            colHeaders.addView(TextView(this).apply {
                text = c
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(inkDark)
                gravity = if (c == "#" || c == "Item") Gravity.START else Gravity.CENTER
                minimumWidth = when (c) {
                    "#" -> dp(32)
                    "Item" -> dp(88)
                    "Details / Net Kgs" -> dp(135)
                    "Rate" -> dp(72)
                    "Amount" -> dp(84)
                    else -> dp(86)
                }
            })
        }
        tableBox.addView(colHeaders)

        llAddedItemsRows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        tableBox.addView(llAddedItemsRows)
        hScroll.addView(tableBox)
        addedCard.addView(hScroll)
        llNewBillContainer.addView(addedCard)

        val summaryBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 12, borderBlue, 1)
            setPadding(0, 0, 0, dp(10))
            elevation = dp(2).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
        }

        val summaryBanner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(headerDarkBlue)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        summaryBanner.addView(TextView(this).apply {
            text = "📊  Purchase Summary"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        summaryBox.addView(summaryBanner)

        val summarySplit = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(4))
        }

        val leftStats = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f)
        }
        tvSummaryBags = TextView(this).apply {
            text = "Total Bags          :  0"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(0, dp(3), 0, dp(3))
        }
        tvSummaryKgs = TextView(this).apply {
            text = "Total Net Kgs      :  0.00 Kgs"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(0, dp(3), 0, dp(3))
        }
        tvSummaryBagCharges = TextView(this).apply {
            text = "Bag Charges       :  ₹0.00"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(0, dp(3), 0, dp(3))
        }
        leftStats.addView(tvSummaryBags)
        leftStats.addView(tvSummaryKgs)
        leftStats.addView(tvSummaryBagCharges)

        val divider = View(this).apply {
            setBackgroundColor(borderGray)
            layoutParams = LinearLayout.LayoutParams(dp(1), dp(72)).apply {
                marginStart = dp(8)
                marginEnd = dp(8)
            }
        }

        val rightGrandTotalBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = roundBg(Color.parseColor("#DCFCE7"), 10, Color.parseColor("#86EFAC"), 1)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.95f)
        }
        rightGrandTotalBox.addView(TextView(this).apply {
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
        rightGrandTotalBox.addView(tvGrandTotal)

        summarySplit.addView(leftStats)
        summarySplit.addView(divider)
        summarySplit.addView(rightGrandTotalBox)
        summaryBox.addView(summarySplit)
        llNewBillContainer.addView(summaryBox)

        llEditBillContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = roundBg(cardWhite, 12, borderBlue, 1)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }
        llEditBillContainer.addView(TextView(this).apply {
            text = "Select Saved Purchase Bill"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(0, 0, 0, dp(6))
        })
        spSavedPurchases = Spinner(this).apply {
            background = roundBg(fieldBlueTint, 8, borderBlue, 1)
            minimumHeight = dp(42)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    populateEditPurchaseForm(position)
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        llEditBillContainer.addView(spSavedPurchases)

        etEditSupplier = makeStyledEdit("Supplier Name", InputType.TYPE_CLASS_TEXT).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        etEditItem = makeStyledEdit("Item", InputType.TYPE_CLASS_TEXT).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        etEditBags = makeStyledEdit("Bags", InputType.TYPE_CLASS_NUMBER).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        etEditKgs = makeStyledEdit("Kgs", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        etEditRate = makeStyledEdit("Rate", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        etEditAmount = makeStyledEdit("Amount", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tintedBg = true).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        val btnUpdateBill = Button(this).apply {
            text = "Update Purchase Bill"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBg(headerBlue, 10)
            setOnClickListener { updateSavedPurchaseBill() }
        }

        llEditBillContainer.addView(etEditSupplier)
        llEditBillContainer.addView(etEditItem)
        llEditBillContainer.addView(etEditBags)
        llEditBillContainer.addView(etEditKgs)
        llEditBillContainer.addView(etEditRate)
        llEditBillContainer.addView(etEditAmount)
        llEditBillContainer.addView(btnUpdateBill)
        body.addView(llEditBillContainer)

        val bottomActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(pageBg)
            setPadding(dp(8), dp(6), dp(8), dp(10))
        }

        btnSaveDraft = Button(this).apply {
            text = "💾\nSave Draft"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundBg(purpleBtn, 10)
            minHeight = dp(52)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f).apply {
                marginEnd = dp(5)
            }
            setOnClickListener { savePurchaseDocument(isDraft = true) }
        }

        btnSavePurchase = Button(this).apply {
            text = "✓  Save Purchase &\nCreate Stock"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundBg(greenBtn, 10)
            minHeight = dp(52)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.35f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            }
            setOnClickListener { savePurchaseDocument(isDraft = false) }
        }

        btnClear = Button(this).apply {
            text = "🗑\nClear"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundBg(orangeBtn, 10)
            minHeight = dp(52)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f).apply {
                marginStart = dp(5)
            }
            setOnClickListener { clearAllFields() }
        }

        bottomActions.addView(btnSaveDraft)
        bottomActions.addView(btnSavePurchase)
        bottomActions.addView(btnClear)
        outerRoot.addView(bottomActions)

        setContentView(outerRoot)
    }

    private fun switchBillMode(editMode: Boolean) {
        isEditBillMode = editMode
        if (editMode) {
            llNewBillContainer.visibility = View.GONE
            llEditBillContainer.visibility = View.VISIBLE
            btnTabEditBill.setTextColor(Color.WHITE)
            btnTabEditBill.background = roundBg(headerBlue, 9)
            btnTabNewBill.setTextColor(inkDark)
            btnTabNewBill.background = roundBg(Color.TRANSPARENT, 9)
            loadSavedPurchasesForEdit()
        } else {
            llNewBillContainer.visibility = View.VISIBLE
            llEditBillContainer.visibility = View.GONE
            btnTabNewBill.setTextColor(Color.WHITE)
            btnTabNewBill.background = roundBg(headerBlue, 9)
            btnTabEditBill.setTextColor(inkDark)
            btnTabEditBill.background = roundBg(Color.TRANSPARENT, 9)
        }
    }

    private fun loadSuppliers() {
        db.collection("suppliers")
            .get()
            .addOnSuccessListener { snap ->
                supplierNames.clear()
                supplierOutstandingMap.clear()

                for (doc in snap.documents) {
                    val name = (doc.getString("name") ?: doc.getString("supplierName") ?: "").trim()
                    if (name.isEmpty()) continue
                    if (!supplierNames.contains(name)) supplierNames.add(name)

                    val outVal = safeDouble(doc, "outstanding", "balance", "closingBalance", "openingBalance")
                    supplierOutstandingMap[name.lowercase(Locale.getDefault())] = outVal
                }

                supplierNames.sortBy { it.lowercase(Locale.getDefault()) }
                actvSupplier.setAdapter(
                    ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, supplierNames)
                )
            }
    }

    private fun updateSupplierOutstandingLabel(nameRaw: String) {
        val outAmt = supplierOutstandingMap[nameRaw.trim().lowercase(Locale.getDefault())] ?: 0.0
        tvSupplierOutstanding.text = "✓  Outstanding: Rs. ${fmtMoney(outAmt)}"
    }

    private fun generateNextPurchaseBillNo() {
        db.collection("purchases")
            .get()
            .addOnSuccessListener { snap ->
                var maxNum = 9
                for (doc in snap.documents) {
                    val bNo = doc.getString("billNo") ?: ""
                    val num = bNo.filter { it.isDigit() }.toIntOrNull()
                    if (num != null && num > maxNum) maxNum = num
                }
                val nextNum = maxNum + 1
                etBillNo.setText(String.format(Locale.US, "PUR-%03d", nextNum))
                refreshLotIdForItem()
            }
    }

    private fun refreshLotIdForItem() {
        val billDigits = etBillNo.text.toString().filter { it.isDigit() }.ifEmpty { "10" }
        val itemSeq = String.format(Locale.US, "%02d", addedItems.size + 1)
        val formattedBill = String.format(Locale.US, "%03d", billDigits.toIntOrNull() ?: 10)
        etStockLotId.setText("SUP-$formattedBill-$itemSeq")
    }

    private fun addOrUpdatePurchaseItem() {
        val itemName = spItem.selectedItem?.toString() ?: "COCONUT"
        val isCoco = itemName.equals("coconut", ignoreCase = true)

        val bags = if (isCoco) 0 else (etBags.text.toString().trim().toIntOrNull() ?: 0)
        val bagCharge = if (isCoco) 0.0 else (etBagCharge.text.toString().trim().toDoubleOrNull() ?: 0.0)
        val grossKgs = etPurchaseKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val rate = etRatePerKg.text.toString().trim().toDoubleOrNull() ?: 0.0

        if (grossKgs <= 0.0 || rate <= 0.0) {
            Toast.makeText(this, "Enter Kgs and Rate / Kg", Toast.LENGTH_SHORT).show()
            return
        }

        val keethuKgs = if (isCoco) (etKeethuKgs.text.toString().trim().toDoubleOrNull() ?: 0.0) else 0.0
        val kudumiKgs = if (isCoco) calculateKudumi3Percent(grossKgs) else 0.0
        val netKgs = if (isCoco) (grossKgs - keethuKgs - kudumiKgs).coerceAtLeast(0.0) else grossKgs

        if (netKgs <= 0.0) {
            Toast.makeText(this, "Net Kgs must be greater than 0", Toast.LENGTH_SHORT).show()
            return
        }

        val baseAmount = netKgs * rate

        val effectiveBagCharge = when (itemName.lowercase(Locale.getDefault())) {
            "onion" -> 10.0
            "coconut" -> 0.0
            else -> bagCharge
        }

        val roundedBaseAmount = floor(baseAmount + 0.5)

        val itemAmt = when (itemName.lowercase(Locale.getDefault())) {
            "onion" -> roundedBaseAmount + (bags * 10.0)
            "coconut" -> roundedBaseAmount
            else -> baseAmount + (bags * effectiveBagCharge)
        }

        val lotId = etStockLotId.text.toString()
            .trim()
            .ifEmpty { "SUP-010-01" }

        val line = PurchaseLineItem(
            itemName = itemName,
            lotId = lotId,
            bags = bags,
            bagChargePerBag = effectiveBagCharge,
            grossKgs = grossKgs,
            keethuKgs = keethuKgs,
            kudumiKgs = kudumiKgs,
            kgs = netKgs,
            ratePerKg = rate,
            amount = itemAmt
        )

        if (editingItemIndex in addedItems.indices) {
            addedItems[editingItemIndex] = line
            editingItemIndex = -1
            btnAddItem.text = "⊕   Add Item to Purchase Bill"
        } else {
            addedItems.add(line)
        }

        etBags.setText("0")
        etPurchaseKgs.setText("")
        etKeethuKgs.setText("")
        etKudumiKgs.setText("0")
        etRatePerKg.setText("")
        recalculateCoconutPreview()

        refreshLotIdForItem()
        refreshAddedItemsTable()
    }

    private fun refreshAddedItemsTable() {
        llAddedItemsRows.removeAllViews()

        var totalBags = 0
        var totalKgs = 0.0
        var totalBagCharges = 0.0
        var grandTotal = 0.0

        if (addedItems.isEmpty()) {
            llAddedItemsRows.addView(TextView(this).apply {
                text = "No items added yet."
                textSize = 12f
                setTextColor(inkMuted)
                setPadding(dp(8), dp(10), dp(8), dp(10))
            })
        } else {
            addedItems.forEachIndexed { idx, rowItem ->
                totalBags += rowItem.bags
                totalKgs += rowItem.kgs
                totalBagCharges += (rowItem.bags * rowItem.bagChargePerBag)
                grandTotal += rowItem.amount

                val rowView = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundColor(if (idx % 2 == 0) cardWhite else Color.parseColor("#F8FAFC"))
                    setPadding(dp(6), dp(8), dp(6), dp(8))
                }

                fun cell(txt: String, wDp: Int, bold: Boolean = false, colorHex: Int = inkDark, align: Int = Gravity.CENTER): TextView {
                    return TextView(this).apply {
                        text = txt
                        textSize = 11.5f
                        if (bold) setTypeface(null, Typeface.BOLD)
                        setTextColor(colorHex)
                        gravity = align
                        minimumWidth = dp(wDp)
                    }
                }

                val detailsText = when {
                    rowItem.itemName.equals("COCONUT", ignoreCase = true) -> {
                        "G:${fmtKgs(rowItem.grossKgs)} | கீத்து:${fmtKgs(rowItem.keethuKgs)} | குடுமி:${rowItem.kudumiKgs.toLong()}\nNet: ${fmtKgs(rowItem.kgs)} Kgs"
                    }
                    rowItem.bags > 0 -> {
                        "${rowItem.bags} Bags\n(${fmtKgs(rowItem.kgs)} Kgs)"
                    }
                    else -> {
                        "${fmtKgs(rowItem.kgs)} Kgs"
                    }
                }

                rowView.addView(cell((idx + 1).toString(), 32, true, inkDark, Gravity.START))
                rowView.addView(cell(rowItem.itemName, 88, true, inkDark, Gravity.START))
                rowView.addView(cell(detailsText, 145, false, inkDark, Gravity.CENTER))
                rowView.addView(cell("₹${fmtMoney(rowItem.ratePerKg)}", 72, false, inkDark, Gravity.CENTER))
                rowView.addView(cell("₹${fmtMoney(rowItem.amount)}", 84, true, inkDark, Gravity.CENTER))

                val actionRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    minimumWidth = dp(86)
                }

                val btnEditRow = TextView(this).apply {
                    text = "✎"
                    textSize = 14f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    background = roundBg(headerBlue, 6)
                    layoutParams = LinearLayout.LayoutParams(dp(32), dp(30)).apply {
                        marginEnd = dp(4)
                    }
                    setOnClickListener {
                        editingItemIndex = idx
                        btnAddItem.text = "✓   Update Item in Purchase Bill"
                        val iIdx = itemOptions.indexOfFirst { it.equals(rowItem.itemName, true) }
                        if (iIdx >= 0) spItem.setSelection(iIdx)
                        updateItemSpecificMode()
                        etStockLotId.setText(rowItem.lotId)
                        etBags.setText(rowItem.bags.toString())
                        etBagCharge.setText(
                            if (abs(rowItem.bagChargePerBag % 1.0) < 0.005) rowItem.bagChargePerBag.toLong().toString()
                            else fmtMoney(rowItem.bagChargePerBag)
                        )
                        etPurchaseKgs.setText(fmtKgs(rowItem.grossKgs))
                        etKeethuKgs.setText(if (rowItem.keethuKgs > 0.0) fmtKgs(rowItem.keethuKgs) else "")
                        etRatePerKg.setText(fmtMoney(rowItem.ratePerKg))
                        recalculateCoconutPreview()
                    }
                }

                val btnDelRow = TextView(this).apply {
                    text = "🗑"
                    textSize = 14f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    background = roundBg(Color.parseColor("#DC2626"), 6)
                    layoutParams = LinearLayout.LayoutParams(dp(32), dp(30))
                    setOnClickListener {
                        addedItems.removeAt(idx)
                        if (editingItemIndex == idx) {
                            editingItemIndex = -1
                            btnAddItem.text = "⊕   Add Item to Purchase Bill"
                        }
                        refreshAddedItemsTable()
                    }
                }

                actionRow.addView(btnEditRow)
                actionRow.addView(btnDelRow)
                rowView.addView(actionRow)
                llAddedItemsRows.addView(rowView)
            }
        }

        tvSummaryBags.text = "Total Bags          :  $totalBags"
        tvSummaryKgs.text = "Total Net Kgs      :  ${fmtKgs(totalKgs)} Kgs"
        tvSummaryBagCharges.text = "Bag Charges       :  ₹${fmtMoney(totalBagCharges)}"
        tvGrandTotal.text = "₹${fmtMoney(grandTotal)}"
    }

    private fun savePurchaseDocument(isDraft: Boolean) {
        val supplier = actvSupplier.text.toString().trim()
        if (supplier.isEmpty()) {
            Toast.makeText(this, "Please select or enter Supplier", Toast.LENGTH_SHORT).show()
            return
        }

        if (addedItems.isEmpty()) {
            val kgs = etPurchaseKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
            val rate = etRatePerKg.text.toString().trim().toDoubleOrNull() ?: 0.0
            if (kgs > 0.0 && rate > 0.0) {
                addOrUpdatePurchaseItem()
            }
        }

        if (addedItems.isEmpty()) {
            Toast.makeText(this, "Please add at least one item", Toast.LENGTH_SHORT).show()
            return
        }

        val billNo = etBillNo.text.toString().trim()
        val payMode = spPaymentMode.selectedItem?.toString() ?: "Credit"
        val totalBags = addedItems.sumOf { it.bags }
        val totalGrossKgs = addedItems.sumOf { it.grossKgs }
        val totalKeethuKgs = addedItems.sumOf { it.keethuKgs }
        val totalKudumiKgs = addedItems.sumOf { it.kudumiKgs }
        val totalKgs = addedItems.sumOf { it.kgs }
        val totalBagCharges = addedItems.sumOf { it.bags * it.bagChargePerBag }
        val grandTotal = addedItems.sumOf { it.amount }
        val statusText = if (isDraft) "DRAFT" else "CONFIRMED"

        val batch: WriteBatch = db.batch()
        val purchaseDoc = db.collection("purchases").document()

        val itemsPayload = addedItems.map { line ->
            mapOf(
                "itemName" to line.itemName,
                "lotId" to line.lotId,
                "bags" to line.bags,
                "bagChargePerBag" to line.bagChargePerBag,
                "grossKgs" to line.grossKgs,
                "keethuKgs" to line.keethuKgs,
                "kudumiKgs" to line.kudumiKgs,
                "kgs" to line.kgs,
                "netKgs" to line.kgs,
                "ratePerKg" to line.ratePerKg,
                "amount" to line.amount
            )
        }

        val purchaseMap = hashMapOf<String, Any>(
            "date" to selectedDateStr,
            "billNo" to billNo,
            "supplierName" to supplier,
            "name" to supplier,
            "paymentMode" to payMode,
            "status" to statusText,
            "totalBags" to totalBags,
            "grossKgs" to totalGrossKgs,
            "keethuKgs" to totalKeethuKgs,
            "kudumiKgs" to totalKudumiKgs,
            "totalKgs" to totalKgs,
            "bagCharges" to totalBagCharges,
            "grandTotal" to grandTotal,
            "amount" to grandTotal,
            "items" to itemsPayload,
            "createdAt" to System.currentTimeMillis()
        )
        batch.set(purchaseDoc, purchaseMap)

        if (!isDraft) {
            for (line in addedItems) {
                val stockRef = db.collection("stock_batches").document()
                val stockMap = hashMapOf<String, Any>(
                    "date" to selectedDateStr,
                    "billNo" to billNo,
                    "supplierName" to supplier,
                    "stockCode" to line.lotId,
                    "batchNo" to line.lotId,
                    "itemName" to line.itemName,
                    "name" to line.itemName,
                    "availableBags" to line.bags,
                    "bags" to line.bags,
                    "grossKgs" to line.grossKgs,
                    "keethuKgs" to line.keethuKgs,
                    "kudumiKgs" to line.kudumiKgs,
                    "totalKgs" to line.kgs,
                    "kgs" to line.kgs,
                    "netKgs" to line.kgs,
                    "rate" to line.ratePerKg,
                    "purchaseRate" to line.ratePerKg,
                    "createdAt" to System.currentTimeMillis()
                )
                batch.set(stockRef, stockMap)
            }
        }

        btnSavePurchase.isEnabled = false
        btnSaveDraft.isEnabled = false

        batch.commit()
            .addOnSuccessListener {
                btnSavePurchase.isEnabled = true
                btnSaveDraft.isEnabled = true
                val msg = if (isDraft) "Draft saved ($billNo)" else "Purchase saved & stock created ($billNo)"
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                clearAllFields()
            }
            .addOnFailureListener { e ->
                btnSavePurchase.isEnabled = true
                btnSaveDraft.isEnabled = true
                Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun clearAllFields() {
        addedItems.clear()
        editingItemIndex = -1
        btnAddItem.text = "⊕   Add Item to Purchase Bill"
        actvSupplier.setText("")
        tvSupplierOutstanding.text = "✓  Outstanding: Rs. 0.00"
        spPaymentMode.setSelection(0)
        spItem.setSelection(0)
        etBags.setText("0")
        etBagCharge.setText("0")
        etPurchaseKgs.setText("")
        etKeethuKgs.setText("")
        etKudumiKgs.setText("0")
        etRatePerKg.setText("")
        updateItemSpecificMode()
        refreshAddedItemsTable()
        generateNextPurchaseBillNo()
    }

    private fun loadSavedPurchasesForEdit() {
        db.collection("purchases")
            .get()
            .addOnSuccessListener { snap ->
                savedPurchases.clear()
                val labels = ArrayList<String>()
                for (doc in snap.documents) {
                    val bNo = doc.getString("billNo") ?: ""
                    val sup = doc.getString("supplierName") ?: doc.getString("name") ?: ""
                    val amt = safeDouble(doc, "grandTotal", "amount")
                    val lbl = "$bNo | $sup | ₹${fmtMoney(amt)}"
                    savedPurchases.add(
                        SavedPurchaseDoc(
                            docId = doc.id,
                            label = lbl,
                            supplierName = sup,
                            itemName = "",
                            bags = safeDouble(doc, "totalBags").toInt(),
                            kgs = safeDouble(doc, "totalKgs"),
                            rate = 0.0,
                            amount = amt
                        )
                    )
                    labels.add(lbl)
                }
                spSavedPurchases.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
                if (savedPurchases.isNotEmpty()) populateEditPurchaseForm(0)
            }
    }

    private fun populateEditPurchaseForm(pos: Int) {
        if (pos !in savedPurchases.indices) return
        val p = savedPurchases[pos]
        etEditSupplier.setText(p.supplierName)
        etEditBags.setText(p.bags.toString())
        etEditKgs.setText(fmtKgs(p.kgs))
        etEditAmount.setText(fmtMoney(p.amount))
    }

    private fun updateSavedPurchaseBill() {
        val pos = spSavedPurchases.selectedItemPosition
        if (pos !in savedPurchases.indices) return
        val target = savedPurchases[pos]
        val sup = etEditSupplier.text.toString().trim()
        val bags = etEditBags.text.toString().trim().toIntOrNull() ?: 0
        val kgs = etEditKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val amt = etEditAmount.text.toString().trim().toDoubleOrNull() ?: 0.0

        db.collection("purchases").document(target.docId)
            .update(
                mapOf(
                    "supplierName" to sup,
                    "name" to sup,
                    "totalBags" to bags,
                    "totalKgs" to kgs,
                    "grandTotal" to amt,
                    "amount" to amt
                )
            )
            .addOnSuccessListener {
                Toast.makeText(this, "Updated ${target.label}", Toast.LENGTH_SHORT).show()
                loadSavedPurchasesForEdit()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Update failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }
}
