package com.shop.veggieledger

import android.app.AlertDialog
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

    // Non-Coconut Bags Row (New Bill)
    private lateinit var llBagsRow: LinearLayout
    private lateinit var etBags: EditText
    private lateinit var etBagCharge: EditText

    // Coconut Nos, Keethu & Kudumi Rows (New Bill)
    private lateinit var llCoconutNosRow: LinearLayout
    private lateinit var etCoconutNos: EditText
    private lateinit var llCoconutDeductionRow: LinearLayout
    private lateinit var etKeethuKgs: EditText
    private lateinit var etKudumiKgs: EditText
    private lateinit var tvCoconutNetPreview: TextView

    // Kgs & Rate Row (New Bill)
    private lateinit var tvPurchaseKgsLabel: TextView
    private lateinit var etPurchaseKgs: EditText
    private lateinit var etRatePerKg: EditText
    private lateinit var btnAddItem: Button

    // Added Items Table & Summary (New Bill)
    private lateinit var llAddedItemsRows: LinearLayout
    private lateinit var tvSummaryBags: TextView
    private lateinit var tvSummaryCoconutNos: TextView
    private lateinit var tvSummaryKgs: TextView
    private lateinit var tvSummaryBagCharges: TextView
    private lateinit var tvGrandTotal: TextView

    // Edit Bill Tab Views (Date Filter -> Supplier Purchase List -> Edit & Delete)
    private lateinit var etEditFilterDate: EditText
    private lateinit var tvEditListCount: TextView
    private lateinit var spSavedPurchases: Spinner
    private lateinit var llEditFormFieldsContainer: LinearLayout
    private lateinit var etEditDate: EditText
    private lateinit var etEditBillNo: EditText
    private lateinit var actvEditSupplier: AutoCompleteTextView
    private lateinit var spEditPaymentMode: Spinner
    private lateinit var spEditItem: Spinner
    private lateinit var etEditLotId: EditText

    private lateinit var tvEditKgsLabel: TextView
    private lateinit var etEditKgs: EditText
    private lateinit var etEditRate: EditText

    // Coconut Nos, Keethu & Kudumi in Edit Mode
    private lateinit var llEditCoconutNosRow: LinearLayout
    private lateinit var etEditCoconutNos: EditText
    private lateinit var llEditCoconutRow: LinearLayout
    private lateinit var etEditKeethuKgs: EditText
    private lateinit var etEditKudumiKgs: EditText
    private lateinit var tvEditCoconutPreview: TextView

    // Non-Coconut Bags in Edit Mode
    private lateinit var llEditBagsRow: LinearLayout
    private lateinit var etEditBags: EditText
    private lateinit var etEditBagCharge: EditText

    private lateinit var etEditAmount: EditText

    // Bottom Actions (New Bill)
    private lateinit var bottomActionsBar: LinearLayout
    private lateinit var btnSaveDraft: Button
    private lateinit var btnSavePurchase: Button
    private lateinit var btnClear: Button

    data class PurchaseLineItem(
        var itemName: String,
        var lotId: String,
        var bags: Int,
        var bagChargePerBag: Double,
        var coconutNos: Int,
        var grossKgs: Double,
        var keethuKgs: Double,
        var kudumiKgs: Double,
        var kgs: Double,
        var ratePerKg: Double,
        var amount: Double
    )

    data class SavedPurchaseDoc(
        val docId: String,
        val billNo: String,
        val billNumInt: Int,
        val createdAtMs: Long,
        val dateStr: String,
        val dateYmd: Int,
        val label: String,
        val supplierName: String,
        val paymentMode: String,
        val itemName: String,
        val lotId: String,
        val bags: Int,
        val bagChargePerBag: Double,
        val coconutNos: Int,
        val grossKgs: Double,
        val keethuKgs: Double,
        val kudumiKgs: Double,
        val netKgs: Double,
        val rate: Double,
        val amount: Double
    )

    private val supplierNames = ArrayList<String>()
    private val supplierOutstandingMap = HashMap<String, Double>()
    private val addedItems = ArrayList<PurchaseLineItem>()
    private val allSavedPurchases = ArrayList<SavedPurchaseDoc>()
    private val filteredSavedPurchases = ArrayList<SavedPurchaseDoc>()

    private val itemOptions = listOf("COCONUT", "Onion", "Tomato", "Potato")
    private val paymentModes = listOf("Credit", "Cash", "GPay / UPI", "Multiple / Split")

    private var selectedDateStr = ""
    private var editFilterDateStr = ""
    private var editingItemIndex = -1
    private var isEditBillMode = false
    private var isPopulatingEdit = false
    private var isUpdatingKudumiAuto = false
    private var isUpdatingEditKudumiAuto = false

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
    private val redBtn = Color.parseColor("#DC2626")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        buildPurchaseUi()

        val cal = Calendar.getInstance()
        val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
        selectedDateStr = sdf.format(cal.time)
        editFilterDateStr = selectedDateStr
        etPurchaseDate.setText(selectedDateStr)
        etEditFilterDate.setText(editFilterDateStr)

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

        etEditFilterDate.setOnClickListener {
            val fCal = Calendar.getInstance()
            DatePickerDialog(
                this,
                { _, y, m, d ->
                    fCal.set(y, m, d)
                    editFilterDateStr = sdf.format(fCal.time)
                    etEditFilterDate.setText(editFilterDateStr)
                    applyEditDateFilter()
                },
                fCal.get(Calendar.YEAR),
                fCal.get(Calendar.MONTH),
                fCal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        etEditDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, y, m, d ->
                    cal.set(y, m, d)
                    etEditDate.setText(sdf.format(cal.time))
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        loadSuppliers()
        generateNextPurchaseBillNo()
        updateItemSpecificMode()
        updateEditItemSpecificMode()
        refreshAddedItemsTable()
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

    private fun fmtKudumiText(v: Double): String {
        return if (abs(v - v.toLong()) < 0.005) v.toLong().toString()
        else String.format(Locale.US, "%.2f", v)
    }

    private fun dateToYmd(dateStr: String): Int {
        val clean = dateStr.trim().substringBefore(" ")
        val parts = clean.split("-", "/", ".")
        if (parts.size != 3) return -1
        val p0 = parts[0].trim().toIntOrNull() ?: return -1
        val p1 = parts[1].trim().toIntOrNull() ?: return -1
        val p2 = parts[2].trim().toIntOrNull() ?: return -1
        return if (p0 > 1000) (p0 * 10000) + (p1 * 100) + p2
        else ((if (p2 < 100) 2000 + p2 else p2) * 10000) + (p1 * 100) + p0
    }

    private fun extractDocDateStrAndYmd(doc: DocumentSnapshot): Pair<String, Int> {
        val rawDate = doc.get("date") ?: doc.get("purchaseDate") ?: doc.get("billDate")
        if (rawDate is Number) {
            val num = rawDate.toLong()
            if (num in 30000..70000) {
                val baseCal = Calendar.getInstance().apply {
                    clear()
                    set(1899, Calendar.DECEMBER, 30, 12, 0, 0)
                    add(Calendar.DAY_OF_YEAR, num.toInt())
                }
                val s = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(baseCal.time)
                return Pair(s, dateToYmd(s))
            } else if (num > 1000000000L) {
                val ms = if (num < 100000000000L) num * 1000L else num
                val c = Calendar.getInstance().apply { timeInMillis = ms }
                val s = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(c.time)
                return Pair(s, dateToYmd(s))
            }
        }
        val str = (rawDate?.toString() ?: "").trim()
        val asLong = str.toLongOrNull()
        if (asLong != null && asLong in 30000..70000) {
            val baseCal = Calendar.getInstance().apply {
                clear()
                set(1899, Calendar.DECEMBER, 30, 12, 0, 0)
                add(Calendar.DAY_OF_YEAR, asLong.toInt())
            }
            val s = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(baseCal.time)
            return Pair(s, dateToYmd(s))
        }
        val eff = str.ifEmpty { selectedDateStr }
        return Pair(eff, dateToYmd(eff))
    }

    private fun isCoconutSelected(): Boolean {
        val item = spItem.selectedItem?.toString() ?: "COCONUT"
        return item.equals("COCONUT", ignoreCase = true)
    }

    private fun isEditCoconutSelected(): Boolean {
        val item = spEditItem.selectedItem?.toString() ?: "COCONUT"
        return item.equals("COCONUT", ignoreCase = true)
    }

    private fun calculateKudumi3Percent(grossKgs: Double): Double {
        if (grossKgs <= 0.0) return 0.0
        val rawKudumi = grossKgs * 0.03
        return floor(rawKudumi + 0.5)
    }

    private fun computeLineAmount(
        itemName: String,
        netKgs: Double,
        rate: Double,
        bags: Int,
        bagCharge: Double
    ): Double {
        val baseAmount = netKgs * rate
        val roundedBaseAmount = floor(baseAmount + 0.5)
        return when (itemName.lowercase(Locale.getDefault())) {
            "onion" -> roundedBaseAmount + (bags * 10.0)
            "coconut" -> roundedBaseAmount
            else -> baseAmount + (bags * bagCharge)
        }
    }

    private fun recalculateCoconutPreview(autoFillKudumi: Boolean = false) {
        if (!isCoconutSelected()) return
        val nos = etCoconutNos.text.toString().trim().toIntOrNull() ?: 0
        val gross = etPurchaseKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val keethu = etKeethuKgs.text.toString().trim().toDoubleOrNull() ?: 0.0

        val kudumi: Double = if (autoFillKudumi) {
            val autoVal = calculateKudumi3Percent(gross)
            isUpdatingKudumiAuto = true
            etKudumiKgs.setText(autoVal.toLong().toString())
            isUpdatingKudumiAuto = false
            autoVal
        } else {
            etKudumiKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        }

        val netKgs = (gross - keethu - kudumi).coerceAtLeast(0.0)
        tvCoconutNetPreview.text =
            "Nos: $nos  |  Gross: ${fmtKgs(gross)} kg  |  கீத்து: ${fmtKgs(keethu)}  |  குடுமி: ${fmtKudumiText(kudumi)}  ➔  Net Kgs: ${fmtKgs(netKgs)}"
    }

    private fun recalculateEditLiveValues(autoFillKudumi: Boolean = false) {
        if (isPopulatingEdit) return
        val itemName = spEditItem.selectedItem?.toString() ?: "COCONUT"
        val isCoco = itemName.equals("coconut", ignoreCase = true)
        val gross = etEditKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val rate = etEditRate.text.toString().trim().toDoubleOrNull() ?: 0.0

        if (isCoco) {
            val nos = etEditCoconutNos.text.toString().trim().toIntOrNull() ?: 0
            val keethu = etEditKeethuKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
            val kudumi: Double = if (autoFillKudumi) {
                val autoVal = calculateKudumi3Percent(gross)
                isUpdatingEditKudumiAuto = true
                etEditKudumiKgs.setText(autoVal.toLong().toString())
                isUpdatingEditKudumiAuto = false
                autoVal
            } else {
                etEditKudumiKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
            }

            val netKgs = (gross - keethu - kudumi).coerceAtLeast(0.0)
            tvEditCoconutPreview.text =
                "Nos: $nos  |  Gross: ${fmtKgs(gross)} kg  |  கீத்து: ${fmtKgs(keethu)}  |  குடுமி: ${fmtKudumiText(kudumi)}  ➔  Net Kgs: ${fmtKgs(netKgs)}"

            val amt = computeLineAmount(itemName, netKgs, rate, 0, 0.0)
            etEditAmount.setText(fmtPlain(amt))
        } else {
            val bags = etEditBags.text.toString().trim().toIntOrNull() ?: 0
            val bagCharge = if (itemName.equals("onion", ignoreCase = true)) {
                10.0
            } else {
                etEditBagCharge.text.toString().trim().toDoubleOrNull() ?: 0.0
            }
            val amt = computeLineAmount(itemName, gross, rate, bags, bagCharge)
            etEditAmount.setText(fmtPlain(amt))
        }
    }

    private fun updateItemSpecificMode() {
        if (isCoconutSelected()) {
            llBagsRow.visibility = View.GONE
            llCoconutNosRow.visibility = View.VISIBLE
            llCoconutDeductionRow.visibility = View.VISIBLE
            tvCoconutNetPreview.visibility = View.VISIBLE
            tvPurchaseKgsLabel.text = "Gross Kgs *"
            etBags.setText("0")
            etBagCharge.setText("0")
            recalculateCoconutPreview(autoFillKudumi = false)
        } else {
            llBagsRow.visibility = View.VISIBLE
            llCoconutNosRow.visibility = View.GONE
            llCoconutDeductionRow.visibility = View.GONE
            tvCoconutNetPreview.visibility = View.GONE
            tvPurchaseKgsLabel.text = "Purchase Kgs *"
            etCoconutNos.setText("")
            val itemLower = (spItem.selectedItem?.toString() ?: "").lowercase(Locale.getDefault())
            if (itemLower == "onion") {
                etBagCharge.setText("10")
            } else if (etBagCharge.text.toString().trim() == "0") {
                etBagCharge.setText("10")
            }
        }
    }

    private fun updateEditItemSpecificMode() {
        if (isEditCoconutSelected()) {
            llEditBagsRow.visibility = View.GONE
            llEditCoconutNosRow.visibility = View.VISIBLE
            llEditCoconutRow.visibility = View.VISIBLE
            tvEditCoconutPreview.visibility = View.VISIBLE
            tvEditKgsLabel.text = "Gross Kgs *"
        } else {
            llEditBagsRow.visibility = View.VISIBLE
            llEditCoconutNosRow.visibility = View.GONE
            llEditCoconutRow.visibility = View.GONE
            tvEditCoconutPreview.visibility = View.GONE
            tvEditKgsLabel.text = "Purchase Kgs *"
            val itemLower = (spEditItem.selectedItem?.toString() ?: "").lowercase(Locale.getDefault())
            if (itemLower == "onion" && !isPopulatingEdit) {
                etEditBagCharge.setText("10")
            }
        }
        recalculateEditLiveValues(autoFillKudumi = false)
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

        // ==========================================
        // 1. NEW BILL CONTAINER
        // ==========================================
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

        etCoconutNos = makeStyledEdit("0", InputType.TYPE_CLASS_NUMBER, tintedBg = true).apply {
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    recalculateCoconutPreview(autoFillKudumi = false)
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        val cocoNosBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etCoconutNos)
        }
        llCoconutNosRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
            addView(makeFieldCard("Coconut Nos (தேங்காய் எண்ணிக்கை)", required = false, contentView = cocoNosBox))
        }
        llNewBillContainer.addView(llCoconutNosRow)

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
                    recalculateCoconutPreview(autoFillKudumi = true)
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

        etKeethuKgs = makeStyledEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    recalculateCoconutPreview(autoFillKudumi = false)
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        val keethuBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etKeethuKgs)
        }

        etKudumiKgs = makeStyledEdit(
            "0",
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL,
            tintedBg = false,
            readOnly = false
        ).apply {
            setText("0")
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    if (!isUpdatingKudumiAuto) {
                        recalculateCoconutPreview(autoFillKudumi = false)
                    }
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        val kudumiBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etKudumiKgs)
        }

        llCoconutDeductionRow = twoColumnPair(
            makeFieldCard("கீத்து (Manual Kgs)", required = false, contentView = keethuBox),
            makeFieldCard("குடுமி (Auto 3% / Editable)", required = false, contentView = kudumiBox)
        )
        llNewBillContainer.addView(llCoconutDeductionRow)

        tvCoconutNetPreview = TextView(this).apply {
            text = "Nos: 0  |  Gross: 0.00 kg  |  கீத்து: 0.00  |  குடுமி: 0  ➔  Net Kgs: 0.00"
            textSize = 11.5f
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
                    "Details / Net Kgs" -> dp(155)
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
        tvSummaryCoconutNos = TextView(this).apply {
            text = "Coconut Nos       :  0"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(headerDarkBlue)
            setPadding(0, dp(2), 0, dp(2))
        }
        tvSummaryBags = TextView(this).apply {
            text = "Total Bags          :  0"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(0, dp(2), 0, dp(2))
        }
        tvSummaryKgs = TextView(this).apply {
            text = "Total Net Kgs      :  0.00 Kgs"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(0, dp(2), 0, dp(2))
        }
        tvSummaryBagCharges = TextView(this).apply {
            text = "Bag Charges       :  ₹0.00"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setPadding(0, dp(2), 0, dp(2))
        }
        leftStats.addView(tvSummaryCoconutNos)
        leftStats.addView(tvSummaryBags)
        leftStats.addView(tvSummaryKgs)
        leftStats.addView(tvSummaryBagCharges)

        val divider = View(this).apply {
            setBackgroundColor(borderGray)
            layoutParams = LinearLayout.LayoutParams(dp(1), dp(86)).apply {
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

        // ==========================================
        // 2. EDIT BILL CONTAINER (DATE FILTER -> SUPPLIER LIST -> EDIT & DELETE)
        // ==========================================
        llEditBillContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        body.addView(llEditBillContainer)

        // Step A: Select Purchase Date to list suppliers purchased on that date
        val filterDateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        etEditFilterDate = makeStyledEdit("dd-MM-yyyy", InputType.TYPE_CLASS_TEXT, tintedBg = true, readOnly = true).apply {
            isClickable = true
        }
        val btnFilterCal = TextView(this).apply {
            text = "📅"
            textSize = 17f
            gravity = Gravity.CENTER
            background = roundBg(headerBlue, 8)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply {
                marginStart = dp(6)
            }
            setOnClickListener { etEditFilterDate.performClick() }
        }
        filterDateRow.addView(etEditFilterDate)
        filterDateRow.addView(btnFilterCal)

        tvEditListCount = TextView(this).apply {
            text = "Select Date to view purchased suppliers"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(headerDarkBlue)
            setPadding(2, dp(6), 0, 0)
        }

        llEditBillContainer.addView(
            makeFieldCard(
                "1. Select Purchase Date",
                required = true,
                contentView = filterDateRow,
                footerView = tvEditListCount
            ).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(8)
                }
            }
        )

        // Step B: Supplier Purchase List for Selected Date
        spSavedPurchases = Spinner(this).apply {
            background = roundBg(fieldBlueTint, 8, borderBlue, 1)
            minimumHeight = dp(44)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    populateEditPurchaseForm(position)
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        llEditBillContainer.addView(
            makeFieldCard("2. Purchased Suppliers on Selected Date", required = true, contentView = spSavedPurchases).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(8)
                }
            }
        )

        // Step C: Editable Form + Update & Delete Buttons
        llEditFormFieldsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        llEditBillContainer.addView(llEditFormFieldsContainer)

        val editDateBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        etEditDate = makeStyledEdit("dd-MM-yyyy", InputType.TYPE_CLASS_TEXT).apply {
            isFocusable = false
            isClickable = true
        }
        val editCalBtn = TextView(this).apply {
            text = "📅"
            textSize = 16f
            gravity = Gravity.CENTER
            background = roundBg(fieldBlueTint, 8, borderBlue, 1)
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                marginStart = dp(6)
            }
            setOnClickListener { etEditDate.performClick() }
        }
        editDateBox.addView(etEditDate)
        editDateBox.addView(editCalBtn)

        etEditBillNo = makeStyledEdit("PUR-010", InputType.TYPE_CLASS_TEXT, tintedBg = true)
        val editBillBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etEditBillNo)
        }

        llEditFormFieldsContainer.addView(
            twoColumnPair(
                makeFieldCard("Purchase Date", required = true, contentView = editDateBox),
                makeFieldCard("Bill No", required = false, contentView = editBillBox)
            )
        )

        actvEditSupplier = AutoCompleteTextView(this).apply {
            hint = "Supplier Name..."
            threshold = 1
            textSize = 13f
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = roundBg(cardWhite, 8, borderGray, 1)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            minHeight = dp(40)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { showDropDown() }
        }
        val editSupBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(actvEditSupplier)
        }

        spEditPaymentMode = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@PurchaseActivity,
                android.R.layout.simple_spinner_dropdown_item,
                paymentModes
            )
            background = roundBg(fieldBlueTint, 8, borderBlue, 1)
            minimumHeight = dp(40)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val editModeBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(spEditPaymentMode)
        }

        llEditFormFieldsContainer.addView(
            twoColumnPair(
                makeFieldCard("Supplier", required = true, contentView = editSupBox),
                makeFieldCard("Payment Mode", required = true, contentView = editModeBox)
            )
        )

        spEditItem = Spinner(this).apply {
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
                    updateEditItemSpecificMode()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        val editItemBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(spEditItem)
        }

        etEditLotId = makeStyledEdit("SUP-010-01", InputType.TYPE_CLASS_TEXT, tintedBg = true)
        val editLotBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etEditLotId)
        }

        llEditFormFieldsContainer.addView(
            twoColumnPair(
                makeFieldCard("Item", required = true, contentView = editItemBox),
                makeFieldCard("Stock Lot ID", required = false, contentView = editLotBox)
            )
        )

        etEditCoconutNos = makeStyledEdit("0", InputType.TYPE_CLASS_NUMBER, tintedBg = true).apply {
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    recalculateEditLiveValues(autoFillKudumi = false)
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        val editCocoNosBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etEditCoconutNos)
        }
        llEditCoconutNosRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
            addView(makeFieldCard("Coconut Nos (தேங்காய் எண்ணிக்கை)", required = false, contentView = editCocoNosBox))
        }
        llEditFormFieldsContainer.addView(llEditCoconutNosRow)

        tvEditKgsLabel = TextView(this).apply {
            text = "Gross Kgs *"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
        }

        etEditKgs = makeStyledEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    recalculateEditLiveValues(autoFillKudumi = true)
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        val editKgsBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etEditKgs)
        }

        etEditRate = makeStyledEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    recalculateEditLiveValues(autoFillKudumi = false)
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        val editRateBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etEditRate)
        }

        llEditFormFieldsContainer.addView(
            twoColumnPair(
                makeFieldCard("Gross Kgs", required = true, contentView = editKgsBox, customTitleView = tvEditKgsLabel),
                makeFieldCard("Rate / Kg (Rs)", required = true, contentView = editRateBox)
            )
        )

        etEditKeethuKgs = makeStyledEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    recalculateEditLiveValues(autoFillKudumi = false)
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        val editKeethuBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etEditKeethuKgs)
        }

        etEditKudumiKgs = makeStyledEdit(
            "0",
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL,
            tintedBg = false,
            readOnly = false
        ).apply {
            setText("0")
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    if (!isUpdatingEditKudumiAuto) {
                        recalculateEditLiveValues(autoFillKudumi = false)
                    }
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        val editKudumiBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etEditKudumiKgs)
        }

        llEditCoconutRow = twoColumnPair(
            makeFieldCard("கீத்து (Manual Kgs)", required = false, contentView = editKeethuBox),
            makeFieldCard("குடுமி (Auto 3% / Editable)", required = false, contentView = editKudumiBox)
        )
        llEditFormFieldsContainer.addView(llEditCoconutRow)

        tvEditCoconutPreview = TextView(this).apply {
            text = "Nos: 0  |  Gross: 0.00 kg  |  கீத்து: 0.00  |  குடுமி: 0  ➔  Net Kgs: 0.00"
            textSize = 11.5f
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
        llEditFormFieldsContainer.addView(tvEditCoconutPreview)

        etEditBags = makeStyledEdit("0", InputType.TYPE_CLASS_NUMBER).apply {
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    recalculateEditLiveValues(autoFillKudumi = false)
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        val editBagsBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etEditBags)
        }

        etEditBagCharge = makeStyledEdit("10", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tintedBg = true).apply {
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    recalculateEditLiveValues(autoFillKudumi = false)
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        val editBagChargeBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etEditBagCharge)
        }

        llEditBagsRow = twoColumnPair(
            makeFieldCard("No. of Bags", required = false, contentView = editBagsBox),
            makeFieldCard("Bag Charge / Bag (Rs)", required = false, contentView = editBagChargeBox)
        )
        llEditFormFieldsContainer.addView(llEditBagsRow)

        etEditAmount = makeStyledEdit("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, tintedBg = true)
        val editAmtBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(etEditAmount)
        }
        llEditFormFieldsContainer.addView(
            makeFieldCard("Grand Total Amount (Rs)", required = true, contentView = editAmtBox).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(10)
                }
            }
        )

        val editActionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(12)
            }
        }

        val btnUpdateBill = Button(this).apply {
            text = "✓  Update Purchase Bill"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBg(headerBlue, 10)
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply {
                marginEnd = dp(5)
            }
            setOnClickListener { updateSavedPurchaseBill() }
        }

        val btnDeleteBill = Button(this).apply {
            text = "🗑  Delete Bill"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBg(redBtn, 10)
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f).apply {
                marginStart = dp(5)
            }
            setOnClickListener { confirmDeleteSavedPurchaseBill() }
        }

        editActionsRow.addView(btnUpdateBill)
        editActionsRow.addView(btnDeleteBill)
        llEditFormFieldsContainer.addView(editActionsRow)

        // Bottom Actions (New Bill)
        bottomActionsBar = LinearLayout(this).apply {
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

        bottomActionsBar.addView(btnSaveDraft)
        bottomActionsBar.addView(btnSavePurchase)
        bottomActionsBar.addView(btnClear)
        outerRoot.addView(bottomActionsBar)

        setContentView(outerRoot)
    }

    private fun switchBillMode(editMode: Boolean) {
        isEditBillMode = editMode
        if (editMode) {
            llNewBillContainer.visibility = View.GONE
            bottomActionsBar.visibility = View.GONE
            llEditBillContainer.visibility = View.VISIBLE
            btnTabEditBill.setTextColor(Color.WHITE)
            btnTabEditBill.background = roundBg(headerBlue, 9)
            btnTabNewBill.setTextColor(inkDark)
            btnTabNewBill.background = roundBg(Color.TRANSPARENT, 9)
            loadSavedPurchasesForEdit()
        } else {
            llNewBillContainer.visibility = View.VISIBLE
            bottomActionsBar.visibility = View.VISIBLE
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
                val adapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, supplierNames)
                actvSupplier.setAdapter(adapter)
                actvEditSupplier.setAdapter(adapter)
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
        val coconutNos = if (isCoco) (etCoconutNos.text.toString().trim().toIntOrNull() ?: 0) else 0
        val grossKgs = etPurchaseKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val rate = etRatePerKg.text.toString().trim().toDoubleOrNull() ?: 0.0

        if (grossKgs <= 0.0 || rate <= 0.0) {
            Toast.makeText(this, "Enter Kgs and Rate / Kg", Toast.LENGTH_SHORT).show()
            return
        }

        val keethuKgs = if (isCoco) (etKeethuKgs.text.toString().trim().toDoubleOrNull() ?: 0.0) else 0.0
        val kudumiKgs = if (isCoco) (etKudumiKgs.text.toString().trim().toDoubleOrNull() ?: 0.0) else 0.0
        val netKgs = if (isCoco) (grossKgs - keethuKgs - kudumiKgs).coerceAtLeast(0.0) else grossKgs

        if (netKgs <= 0.0) {
            Toast.makeText(this, "Net Kgs must be greater than 0", Toast.LENGTH_SHORT).show()
            return
        }

        val effectiveBagCharge = when (itemName.lowercase(Locale.getDefault())) {
            "onion" -> 10.0
            "coconut" -> 0.0
            else -> bagCharge
        }

        val itemAmt = computeLineAmount(itemName, netKgs, rate, bags, effectiveBagCharge)

        val lotId = etStockLotId.text.toString()
            .trim()
            .ifEmpty { "SUP-010-01" }

        val line = PurchaseLineItem(
            itemName = itemName,
            lotId = lotId,
            bags = bags,
            bagChargePerBag = effectiveBagCharge,
            coconutNos = coconutNos,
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
        etCoconutNos.setText("")
        etPurchaseKgs.setText("")
        etKeethuKgs.setText("")
        isUpdatingKudumiAuto = true
        etKudumiKgs.setText("0")
        isUpdatingKudumiAuto = false
        etRatePerKg.setText("")
        recalculateCoconutPreview(autoFillKudumi = false)

        refreshLotIdForItem()
        refreshAddedItemsTable()
    }

    private fun refreshAddedItemsTable() {
        llAddedItemsRows.removeAllViews()

        var totalBags = 0
        var totalCocoNos = 0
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
                totalCocoNos += rowItem.coconutNos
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
                        "Nos:${rowItem.coconutNos} | G:${fmtKgs(rowItem.grossKgs)}\nகீத்து:${fmtKgs(rowItem.keethuKgs)} | குடுமி:${fmtKudumiText(rowItem.kudumiKgs)} | Net:${fmtKgs(rowItem.kgs)}"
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
                rowView.addView(cell(detailsText, 155, false, inkDark, Gravity.CENTER))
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
                        etCoconutNos.setText(if (rowItem.coconutNos > 0) rowItem.coconutNos.toString() else "")
                        etBags.setText(rowItem.bags.toString())
                        etBagCharge.setText(
                            if (abs(rowItem.bagChargePerBag % 1.0) < 0.005) rowItem.bagChargePerBag.toLong().toString()
                            else fmtMoney(rowItem.bagChargePerBag)
                        )
                        isUpdatingKudumiAuto = true
                        etPurchaseKgs.setText(fmtKgs(rowItem.grossKgs))
                        etKeethuKgs.setText(if (rowItem.keethuKgs > 0.0) fmtKgs(rowItem.keethuKgs) else "")
                        etKudumiKgs.setText(fmtKudumiText(rowItem.kudumiKgs))
                        isUpdatingKudumiAuto = false
                        etRatePerKg.setText(fmtMoney(rowItem.ratePerKg))
                        recalculateCoconutPreview(autoFillKudumi = false)
                    }
                }

                val btnDelRow = TextView(this).apply {
                    text = "🗑"
                    textSize = 14f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    background = roundBg(redBtn, 6)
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

        tvSummaryCoconutNos.text = "Coconut Nos       :  $totalCocoNos"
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
        val firstItem = addedItems.first()
        val totalBags = addedItems.sumOf { it.bags }
        val totalCocoNos = addedItems.sumOf { it.coconutNos }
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
                "coconutNos" to line.coconutNos,
                "nos" to line.coconutNos,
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
            "itemName" to firstItem.itemName,
            "lotId" to firstItem.lotId,
            "rate" to firstItem.ratePerKg,
            "bagChargePerBag" to firstItem.bagChargePerBag,
            "totalBags" to totalBags,
            "coconutNos" to totalCocoNos,
            "totalCoconutNos" to totalCocoNos,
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
                    "coconutNos" to line.coconutNos,
                    "availableNos" to line.coconutNos,
                    "nos" to line.coconutNos,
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
        etCoconutNos.setText("")
        etPurchaseKgs.setText("")
        etKeethuKgs.setText("")
        isUpdatingKudumiAuto = true
        etKudumiKgs.setText("0")
        isUpdatingKudumiAuto = false
        etRatePerKg.setText("")
        updateItemSpecificMode()
        refreshAddedItemsTable()
        generateNextPurchaseBillNo()
    }

    // ==========================================
    // EDIT MODE: DATE FILTER -> SUPPLIER LIST -> EDIT & DELETE
    // ==========================================
    private fun loadSavedPurchasesForEdit() {
        tvEditListCount.text = "Loading purchases..."
        db.collection("purchases")
            .get()
            .addOnSuccessListener { snap ->
                allSavedPurchases.clear()
                for (doc in snap.documents) {
                    val bNo = (doc.getString("billNo") ?: "").trim()
                    val bInt = bNo.filter { it.isDigit() }.toIntOrNull() ?: 0
                    val createdMs = doc.getLong("createdAt") ?: 0L
                    val (dt, dtYmd) = extractDocDateStrAndYmd(doc)
                    val sup = (doc.getString("supplierName") ?: doc.getString("name") ?: "").trim()
                    val pMode = (doc.getString("paymentMode") ?: "Credit").trim()

                    val itemsList = doc.get("items") as? List<*>
                    val firstMap = itemsList?.firstOrNull() as? Map<*, *>

                    val itm = (firstMap?.get("itemName")?.toString()
                        ?: doc.getString("itemName")
                        ?: "COCONUT").trim()
                    val lot = (firstMap?.get("lotId")?.toString()
                        ?: doc.getString("lotId")
                        ?: "").trim()

                    val bags = (firstMap?.get("bags") as? Number)?.toInt()
                        ?: safeDouble(doc, "totalBags", "bags").toInt()
                    val bagChg = (firstMap?.get("bagChargePerBag") as? Number)?.toDouble()
                        ?: safeDouble(doc, "bagChargePerBag")
                    val cocoNos = (firstMap?.get("coconutNos") as? Number)?.toInt()
                        ?: (firstMap?.get("nos") as? Number)?.toInt()
                        ?: safeDouble(doc, "coconutNos", "totalCoconutNos", "nos").toInt()
                    val netKgs = (firstMap?.get("kgs") as? Number)?.toDouble()
                        ?: safeDouble(doc, "totalKgs", "kgs", "netKgs")
                    val grossKgs = ((firstMap?.get("grossKgs") as? Number)?.toDouble()
                        ?: safeDouble(doc, "grossKgs")).let { if (it > 0.0) it else netKgs }
                    val keethuKgs = (firstMap?.get("keethuKgs") as? Number)?.toDouble()
                        ?: safeDouble(doc, "keethuKgs")
                    val kudumiKgs = (firstMap?.get("kudumiKgs") as? Number)?.toDouble()
                        ?: safeDouble(doc, "kudumiKgs")
                    val rateVal = ((firstMap?.get("ratePerKg") as? Number)?.toDouble()
                        ?: safeDouble(doc, "rate", "ratePerKg")).let {
                        if (it > 0.0) it else if (netKgs > 0.0) safeDouble(doc, "grandTotal", "amount") / netKgs else 0.0
                    }
                    val amt = safeDouble(doc, "grandTotal", "amount")

                    val lbl = "$sup  |  $bNo ($itm)  |  ₹${fmtMoney(amt)}"
                    allSavedPurchases.add(
                        SavedPurchaseDoc(
                            docId = doc.id,
                            billNo = bNo,
                            billNumInt = bInt,
                            createdAtMs = createdMs,
                            dateStr = dt,
                            dateYmd = dtYmd,
                            label = lbl,
                            supplierName = sup,
                            paymentMode = pMode,
                            itemName = itm,
                            lotId = lot,
                            bags = bags,
                            bagChargePerBag = bagChg,
                            coconutNos = cocoNos,
                            grossKgs = grossKgs,
                            keethuKgs = keethuKgs,
                            kudumiKgs = kudumiKgs,
                            netKgs = netKgs,
                            rate = rateVal,
                            amount = amt
                        )
                    )
                }

                applyEditDateFilter()
            }
            .addOnFailureListener { e ->
                tvEditListCount.text = "Error: ${e.message}"
            }
    }

    private fun applyEditDateFilter() {
        val targetYmd = dateToYmd(editFilterDateStr)
        filteredSavedPurchases.clear()
        for (p in allSavedPurchases) {
            if (targetYmd != -1 && p.dateYmd == targetYmd) {
                filteredSavedPurchases.add(p)
            }
        }

        filteredSavedPurchases.sortWith(
            compareBy<SavedPurchaseDoc> { it.billNumInt }
                .thenBy { it.createdAtMs }
                .thenBy { it.billNo }
        )

        if (filteredSavedPurchases.isEmpty()) {
            tvEditListCount.text = "No purchases found on $editFilterDateStr"
            spSavedPurchases.adapter = ArrayAdapter(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("No purchases on $editFilterDateStr")
            )
            llEditFormFieldsContainer.visibility = View.GONE
        } else {
            tvEditListCount.text = "${filteredSavedPurchases.size} supplier purchase(s) found on $editFilterDateStr"
            val labels = filteredSavedPurchases.map { it.label }
            spSavedPurchases.adapter = ArrayAdapter(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                labels
            )
            llEditFormFieldsContainer.visibility = View.VISIBLE
            populateEditPurchaseForm(0)
        }
    }

    private fun populateEditPurchaseForm(pos: Int) {
        if (pos !in filteredSavedPurchases.indices) return
        val p = filteredSavedPurchases[pos]
        isPopulatingEdit = true

        etEditDate.setText(p.dateStr)
        etEditBillNo.setText(p.billNo)
        actvEditSupplier.setText(p.supplierName)

        val modeIdx = paymentModes.indexOfFirst { it.equals(p.paymentMode, ignoreCase = true) }
        spEditPaymentMode.setSelection(if (modeIdx >= 0) modeIdx else 0)

        val itemIdx = itemOptions.indexOfFirst { it.equals(p.itemName, ignoreCase = true) }
        spEditItem.setSelection(if (itemIdx >= 0) itemIdx else 0)

        etEditLotId.setText(p.lotId)
        etEditCoconutNos.setText(if (p.coconutNos > 0) p.coconutNos.toString() else "")
        etEditKgs.setText(fmtPlain(p.grossKgs))
        etEditRate.setText(fmtPlain(p.rate))
        etEditKeethuKgs.setText(if (p.keethuKgs > 0.0) fmtPlain(p.keethuKgs) else "")
        etEditKudumiKgs.setText(fmtKudumiText(p.kudumiKgs))
        etEditBags.setText(p.bags.toString())
        etEditBagCharge.setText(
            if (abs(p.bagChargePerBag % 1.0) < 0.005) p.bagChargePerBag.toLong().toString()
            else fmtPlain(p.bagChargePerBag)
        )
        etEditAmount.setText(fmtPlain(p.amount))

        isPopulatingEdit = false
        updateEditItemSpecificMode()
        etEditAmount.setText(fmtPlain(p.amount))
    }

    private fun updateSavedPurchaseBill() {
        val pos = spSavedPurchases.selectedItemPosition
        if (pos !in filteredSavedPurchases.indices) return
        val target = filteredSavedPurchases[pos]

        val dt = etEditDate.text.toString().trim()
        val bNo = etEditBillNo.text.toString().trim()
        val sup = actvEditSupplier.text.toString().trim()
        val pMode = spEditPaymentMode.selectedItem?.toString() ?: "Credit"
        val itm = spEditItem.selectedItem?.toString() ?: "COCONUT"
        val lot = etEditLotId.text.toString().trim()
        val isCoco = itm.equals("coconut", ignoreCase = true)

        val cocoNos = if (isCoco) (etEditCoconutNos.text.toString().trim().toIntOrNull() ?: 0) else 0
        val grossKgs = etEditKgs.text.toString().trim().toDoubleOrNull() ?: 0.0
        val rate = etEditRate.text.toString().trim().toDoubleOrNull() ?: 0.0
        val keethuKgs = if (isCoco) (etEditKeethuKgs.text.toString().trim().toDoubleOrNull() ?: 0.0) else 0.0
        val kudumiKgs = if (isCoco) (etEditKudumiKgs.text.toString().trim().toDoubleOrNull() ?: 0.0) else 0.0
        val netKgs = if (isCoco) (grossKgs - keethuKgs - kudumiKgs).coerceAtLeast(0.0) else grossKgs

        val bags = if (isCoco) 0 else (etEditBags.text.toString().trim().toIntOrNull() ?: 0)
        val bagChg = if (isCoco) 0.0 else (etEditBagCharge.text.toString().trim().toDoubleOrNull() ?: 0.0)
        val bagChargesTotal = bags * bagChg
        val amt = etEditAmount.text.toString().trim().toDoubleOrNull()
            ?: computeLineAmount(itm, netKgs, rate, bags, bagChg)

        val updatedItemsList = listOf(
            mapOf(
                "itemName" to itm,
                "lotId" to lot,
                "bags" to bags,
                "bagChargePerBag" to bagChg,
                "coconutNos" to cocoNos,
                "nos" to cocoNos,
                "grossKgs" to grossKgs,
                "keethuKgs" to keethuKgs,
                "kudumiKgs" to kudumiKgs,
                "kgs" to netKgs,
                "netKgs" to netKgs,
                "ratePerKg" to rate,
                "amount" to amt
            )
        )

        db.collection("purchases").document(target.docId)
            .update(
                mapOf(
                    "date" to dt,
                    "billNo" to bNo,
                    "supplierName" to sup,
                    "name" to sup,
                    "paymentMode" to pMode,
                    "itemName" to itm,
                    "lotId" to lot,
                    "rate" to rate,
                    "bagChargePerBag" to bagChg,
                    "totalBags" to bags,
                    "coconutNos" to cocoNos,
                    "totalCoconutNos" to cocoNos,
                    "grossKgs" to grossKgs,
                    "keethuKgs" to keethuKgs,
                    "kudumiKgs" to kudumiKgs,
                    "totalKgs" to netKgs,
                    "bagCharges" to bagChargesTotal,
                    "grandTotal" to amt,
                    "amount" to amt,
                    "items" to updatedItemsList
                )
            )
            .addOnSuccessListener {
                if (lot.isNotEmpty()) {
                    db.collection("stock_batches")
                        .whereEqualTo("stockCode", lot)
                        .get()
                        .addOnSuccessListener { stSnap ->
                            for (stDoc in stSnap.documents) {
                                stDoc.reference.update(
                                    mapOf(
                                        "date" to dt,
                                        "billNo" to bNo,
                                        "supplierName" to sup,
                                        "itemName" to itm,
                                        "name" to itm,
                                        "bags" to bags,
                                        "availableBags" to bags,
                                        "coconutNos" to cocoNos,
                                        "availableNos" to cocoNos,
                                        "nos" to cocoNos,
                                        "grossKgs" to grossKgs,
                                        "keethuKgs" to keethuKgs,
                                        "kudumiKgs" to kudumiKgs,
                                        "totalKgs" to netKgs,
                                        "kgs" to netKgs,
                                        "netKgs" to netKgs,
                                        "rate" to rate,
                                        "purchaseRate" to rate
                                    )
                                )
                            }
                        }
                }
                Toast.makeText(this, "Updated $bNo successfully!", Toast.LENGTH_SHORT).show()
                loadSavedPurchasesForEdit()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Update failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun confirmDeleteSavedPurchaseBill() {
        val pos = spSavedPurchases.selectedItemPosition
        if (pos !in filteredSavedPurchases.indices) return
        val target = filteredSavedPurchases[pos]

        AlertDialog.Builder(this)
            .setTitle("Delete Purchase Bill")
            .setMessage("Are you sure you want to delete ${target.label}?")
            .setPositiveButton("Delete") { _, _ ->
                db.collection("purchases").document(target.docId)
                    .delete()
                    .addOnSuccessListener {
                        if (target.lotId.isNotEmpty()) {
                            db.collection("stock_batches")
                                .whereEqualTo("stockCode", target.lotId)
                                .get()
                                .addOnSuccessListener { stSnap ->
                                    for (stDoc in stSnap.documents) {
                                        stDoc.reference.delete()
                                    }
                                }
                        }
                        Toast.makeText(this, "Deleted ${target.billNo}", Toast.LENGTH_SHORT).show()
                        loadSavedPurchasesForEdit()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(this, "Delete failed: ${e.message}", Toast.LENGTH_LONG).show()
                    }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
