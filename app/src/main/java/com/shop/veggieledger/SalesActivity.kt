
package com.shop.veggieledger

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.*
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

class SalesActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var etDate: EditText
    private lateinit var etBillNo: EditText
    private lateinit var actvCustomer: AutoCompleteTextView
    private lateinit var spItem: Spinner
    private lateinit var spStockId: Spinner
    private lateinit var spCoconutQuality: Spinner
    private lateinit var etKgs: EditText
    private lateinit var etRate: EditText
    private lateinit var etAmount: EditText
    private lateinit var etCashPersonName: EditText

    private lateinit var etCashAmt: EditText
    private lateinit var etGpayAmt: EditText
    private lateinit var etCreditAmt: EditText

    private lateinit var spPaymentMode: Spinner

    private lateinit var tvStockInfo: TextView
    private lateinit var tvQualityHint: TextView
    private lateinit var tvGridTotal: TextView
    private lateinit var tvGridCount: TextView

    private lateinit var llGridRows: LinearLayout
    private lateinit var rowQuality: LinearLayout
    private lateinit var rowCredit: LinearLayout
    private lateinit var rowCashPerson: LinearLayout

    private lateinit var btnAdd: Button

    private val itemOptions =
        listOf("COCONUT", "Onion", "Potato", "Tomato")

    private val qualities = listOf(
        "Big Size",
        "Medium Size",
        "Podi",
        "Best Quality",
        "கொண்டை கருப்பு",
        "Damage",
        "Azhugal"
    )

    private val paymentModes = listOf(
        "CASH",
        "Gpay / UPI",
        "Credit",
        "Multiple / Split"
    )

    data class BatchEntry(
        val id: String,
        val code: String,
        val item: String,
        val grossKgs: Double,
        val netKgs: Double,
        val bags: Int,
        val rate: Double,
        val sortTime: Long
    )

    data class GridSaleItem(
        var itemName: String,
        var quality: String,
        var stockId: String,
        var kgs: Double,
        var rate: Double,
        var amount: Double,
        var paymentTag: String
    )

    private val allBatches = ArrayList<BatchEntry>()
    private val filteredBatches = ArrayList<BatchEntry>()
    private val gridItems = ArrayList<GridSaleItem>()

    private val customerNames = ArrayList<String>()
    private val customerPhoneMap = HashMap<String, String>()

    private var selectedDate = ""
    private var editingIndex = -1
    private var updatingPayment = false

    // ------------------------------------------------
    // COLORS
    // ------------------------------------------------

    private val primary = Color.rgb(15, 118, 110)
    private val dark = Color.rgb(15, 23, 42)
    private val backgroundColor = Color.rgb(241, 245, 249)
    private val green = Color.rgb(21, 128, 61)
    private val red = Color.rgb(185, 28, 28)
    private val grey = Color.rgb(100, 116, 139)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        supportActionBar?.hide()

        buildBetterUi()

        val cal = Calendar.getInstance()
        val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())

        selectedDate = sdf.format(cal.time)
        etDate.setText(selectedDate)

        etDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, year, month, day ->
                    cal.set(year, month, day)
                    selectedDate = sdf.format(cal.time)
                    etDate.setText(selectedDate)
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
        updatePaymentVisibility()
    }

    // ------------------------------------------------
    // COMMON HELPERS
    // ------------------------------------------------

    private fun fmt(v: Double): String =
        String.format(Locale.US, "%.2f", v)

    private fun fmtKgs(v: Double): String {
        return if (abs(v % 1.0) < 0.005) {
            v.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", v)
        }
    }

    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()

    private fun rounded(
        color: Int,
        stroke: Int = Color.TRANSPARENT,
        radius: Int = 12
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != Color.TRANSPARENT) {
                setStroke(dp(1), stroke)
            }
        }
    }

    private fun text(
        value: String,
        size: Float = 14f,
        color: Int = dark,
        bold: Boolean = false
    ): TextView {
        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
        }
    }

    private fun makeInput(
        hintText: String,
        type: Int = android.text.InputType.TYPE_CLASS_TEXT
    ): EditText {
        return EditText(this).apply {
            hint = hintText
            inputType = type
            textSize = 14f
            setTextColor(dark)
            setHintTextColor(grey)
            background = rounded(Color.WHITE, Color.rgb(203, 213, 225), 9)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            minHeight = dp(45)
        }
    }

    private fun makeSpinner(options: List<String>): Spinner {
        return Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SalesActivity,
                android.R.layout.simple_spinner_dropdown_item,
                options
            )
            background = rounded(Color.WHITE, Color.rgb(203, 213, 225), 9)
            minimumHeight = dp(45)
        }
    }

    private fun section(
        title: String,
        subtitle: String = ""
    ): LinearLayout {

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Color.WHITE, Color.rgb(226, 232, 240), 14)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }

        val lp = LinearLayout.LayoutParams(
            -1,
            -2
        )
        lp.bottomMargin = dp(13)
        box.layoutParams = lp

        box.addView(text(title, 15f, dark, true))

        if (subtitle.isNotEmpty()) {
            val sub = text(subtitle, 11f, grey)
            sub.setPadding(0, dp(4), 0, dp(10))
            box.addView(sub)
        } else {
            val space = View(this)
            space.layoutParams = LinearLayout.LayoutParams(1, dp(10))
            box.addView(space)
        }

        return box
    }

    private fun field(
        parent: LinearLayout,
        label: String,
        view: View
    ) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val title = text(label, 12f, grey, true)
        title.setPadding(2, 0, 0, dp(5))

        container.addView(title)
        container.addView(view)

        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.bottomMargin = dp(11)
        container.layoutParams = lp

        parent.addView(container)
    }

    private fun horizontal(
        parent: LinearLayout,
        left: View,
        right: View
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val lp = LinearLayout.LayoutParams(0, -2, 1f)
        lp.marginEnd = dp(6)
        left.layoutParams = lp

        val rp = LinearLayout.LayoutParams(0, -2, 1f)
        rp.marginStart = dp(6)
        right.layoutParams = rp

        row.addView(left)
        row.addView(right)
        parent.addView(row)
    }

    private fun actionButton(
        label: String,
        color: Int,
        onClick: () -> Unit
    ): Button {
        return Button(this).apply {
            text = label
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = rounded(color, color, 10)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnClickListener { onClick() }
        }
    }

    // ------------------------------------------------
    // BUILD UI
    // ------------------------------------------------

    private fun buildBetterUi() {

        val scroll = ScrollView(this).apply {
            setBackgroundColor(backgroundColor)
            clipToPadding = false
            setPadding(dp(12), dp(12), dp(12), dp(30))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        scroll.addView(root)

        // HEADER

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(dark, dark, 16)
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }

        val shop = text(
            "THIRUVENI COCONUTS",
            17f,
            Color.WHITE,
            true
        )

        header.addView(shop)

        val heading = text(
            "New Sales Entry",
            23f,
            Color.WHITE,
            true
        )
        heading.setPadding(0, dp(8), 0, dp(4))
        header.addView(heading)

        header.addView(
            text(
                "WHOLESALE MANAGEMENT",
                10f,
                Color.rgb(153, 246, 228),
                true
            )
        )

        val hLp = LinearLayout.LayoutParams(-1, -2)
        hLp.bottomMargin = dp(14)
        header.layoutParams = hLp

        root.addView(header)

        // 1 CUSTOMER DETAILS

        val customerCard = section(
            "01  CUSTOMER DETAILS",
            "Bill information and customer selection"
        )

        etDate = makeInput("Select Date")
        etDate.isFocusable = false
        field(customerCard, "Bill Date", etDate)

        etBillNo = makeInput("Bill Number")
        field(customerCard, "Bill Number", etBillNo)

        actvCustomer = AutoCompleteTextView(this).apply {
            hint = "Search Customer / Cash"
            threshold = 1
            textSize = 14f
            setTextColor(dark)
            background = rounded(Color.WHITE, Color.LTGRAY, 9)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            minHeight = dp(45)

            setOnClickListener { showDropDown() }

            setOnItemClickListener { parent, _, position, _ ->
                val name = parent.getItemAtPosition(position).toString()
                setText(name)
                updatePaymentVisibility()
            }

            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(
                    s: CharSequence?, start: Int, count: Int, after: Int
                ) {}

                override fun onTextChanged(
                    s: CharSequence?, start: Int, before: Int, count: Int
                ) {
                    updatePaymentVisibility()
                }

                override fun afterTextChanged(s: Editable?) {}
            })
        }

        field(customerCard, "Customer Name", actvCustomer)

        root.addView(customerCard)

        // 2 PRODUCT ENTRY

        val productCard = section(
            "02  PRODUCT ENTRY",
            "Select product, stock and enter quantity"
        )

        spItem = makeSpinner(itemOptions)

        field(productCard, "Select Product", spItem)

        spItem.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {

                override fun onItemSelected(
                    parent: android.widget.AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    val coconut =
                        itemOptions[position].equals("COCONUT", true)

                    rowQuality.visibility =
                        if (coconut) View.VISIBLE else View.GONE

                    filterBatches()
                }

                override fun onNothingSelected(
                    parent: android.widget.AdapterView<*>?
                ) {}
            }

        spStockId = makeSpinner(emptyList())
        field(productCard, "Stock Batch", spStockId)

        tvStockInfo = text(
            "Available Stock: Loading...",
            13f,
            Color.rgb(30, 64, 175),
            true
        ).apply {
            background = rounded(Color.rgb(239, 246, 255), Color.rgb(147, 197, 253), 9)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

        productCard.addView(tvStockInfo)

        // QUALITY

        rowQuality = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        spCoconutQuality = makeSpinner(qualities)

        field(rowQuality, "Coconut Quality", spCoconutQuality)

        tvQualityHint = text(
            "Quality Category: Big Size",
            11f,
            grey
        )

        rowQuality.addView(tvQualityHint)

        productCard.addView(rowQuality)

        spCoconutQuality.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {

                override fun onItemSelected(
                    parent: android.widget.AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    applyQualityHint()
                }

                override fun onNothingSelected(
                    parent: android.widget.AdapterView<*>?
                ) {}
            }

        // KGS RATE

        etKgs = makeInput(
            "Enter KGs",
            android.text.InputType.TYPE_CLASS_NUMBER or
                    android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        )

        etRate = makeInput(
            "Enter Rate",
            android.text.InputType.TYPE_CLASS_NUMBER or
                    android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        )

        horizontal(
            productCard,
            fieldView("KGs", etKgs),
            fieldView("Rate / KG", etRate)
        )

        etAmount = makeInput("Amount")
        etAmount.isFocusable = false
        etAmount.setText("0.00")

        field(productCard, "Line Amount", etAmount)

        val amountWatcher = object : TextWatcher {
            override fun beforeTextChanged(
                s: CharSequence?, start: Int, count: Int, after: Int
            ) {}

            override fun onTextChanged(
                s: CharSequence?, start: Int, before: Int, count: Int
            ) {
                val kg = etKgs.text.toString().toDoubleOrNull() ?: 0.0
                val rate = etRate.text.toString().toDoubleOrNull() ?: 0.0
                etAmount.setText(fmt(kg * rate))
            }

            override fun afterTextChanged(s: Editable?) {}
        }

        etKgs.addTextChangedListener(amountWatcher)
        etRate.addTextChangedListener(amountWatcher)

        btnAdd = actionButton(
            "+  ADD ITEM TO BILL",
            primary
        ) {
            addGridItem()
        }

        productCard.addView(btnAdd)

        root.addView(productCard)

        // 3 BILL ITEMS

        val gridCard = section(
            "03  BILL ITEMS",
            "Review, edit or remove products"
        )

        tvGridCount = text("Items: 0", 12f, primary, true)
        gridCard.addView(tvGridCount)

        val gridScroll = HorizontalScrollView(this)

        val gridContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Color.WHITE, Color.LTGRAY, 8)
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }

        val gridHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(dark, dark, 5)
            setPadding(dp(5), dp(10), dp(5), dp(10))
        }

        val headers = listOf(
            "ITEM",
            "KG",
            "RATE",
            "AMOUNT",
            "EDIT",
            "DEL"
        )

        headers.forEach { title ->
            val cell = text(title, 10f, Color.WHITE, true)
            cell.minWidth = when (title) {
                "ITEM" -> dp(120)
                else -> dp(65)
            }
            gridHeader.addView(cell)
        }

        gridContainer.addView(gridHeader)

        llGridRows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        gridContainer.addView(llGridRows)
        gridScroll.addView(gridContainer)

        gridCard.addView(gridScroll)

        tvGridTotal = text(
            "GRAND TOTAL  ₹0.00",
            19f,
            green,
            true
        ).apply {
            background = rounded(Color.rgb(236, 253, 245), Color.rgb(110, 231, 183), 10)
            setPadding(dp(13), dp(14), dp(13), dp(14))
        }

        val totalLp = LinearLayout.LayoutParams(-1, -2)
        totalLp.topMargin = dp(12)
        tvGridTotal.layoutParams = totalLp

        gridCard.addView(tvGridTotal)

        root.addView(gridCard)

        // 4 PAYMENT

        val paymentCard = section(
            "04  PAYMENT DETAILS",
            "Cash, GPay and credit settlement"
        )

        spPaymentMode = makeSpinner(paymentModes)
        field(paymentCard, "Payment Mode", spPaymentMode)

        spPaymentMode.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {

                override fun onItemSelected(
                    parent: android.widget.AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    updatePaymentVisibility()
                    refreshGrid()
                }

                override fun onNothingSelected(
                    parent: android.widget.AdapterView<*>?
                ) {}
            }

        rowCashPerson = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        etCashPersonName = makeInput("Enter person name")

        field(
            rowCashPerson,
            "Cash Received Person",
            etCashPersonName
        )

        paymentCard.addView(rowCashPerson)

        etCashAmt = makeInput(
            "0.00",
            android.text.InputType.TYPE_CLASS_NUMBER or
                    android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        )
        etCashAmt.setText("0.00")

        field(paymentCard, "Cash Received (₹)", etCashAmt)

        etGpayAmt = makeInput(
            "0.00",
            android.text.InputType.TYPE_CLASS_NUMBER or
                    android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        )
        etGpayAmt.setText("0.00")

        field(paymentCard, "GPay / UPI Received (₹)", etGpayAmt)

        rowCredit = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        etCreditAmt = makeInput(
            "0.00",
            android.text.InputType.TYPE_CLASS_NUMBER or
                    android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        )

        field(rowCredit, "Credit Balance (₹)", etCreditAmt)
        rowCredit.addView(etCreditAmt.parent as View)

        // Rebuild credit row without duplicate field parent
        rowCredit.removeAllViews()
        field(rowCredit, "Credit Balance (₹)", etCreditAmt)

        paymentCard.addView(rowCredit)

        val paymentWatcher = object : TextWatcher {
            override fun beforeTextChanged(
                s: CharSequence?, start: Int, count: Int, after: Int
            ) {}

            override fun onTextChanged(
                s: CharSequence?, start: Int, before: Int, count: Int
            ) {
                if (!updatingPayment) {
                    recalculateCredit()
                    refreshGrid()
                }
            }

            override fun afterTextChanged(s: Editable?) {}
        }

        etCashAmt.addTextChangedListener(paymentWatcher)
        etGpayAmt.addTextChangedListener(paymentWatcher)

        root.addView(paymentCard)

        // SAVE BUTTON

        val save = actionButton(
            "SAVE SALE  ✓",
            green
        ) {
            confirmAndSave()
        }

        save.textSize = 16f
        save.minHeight = dp(55)

        val saveLp = LinearLayout.LayoutParams(-1, -2)
        saveLp.bottomMargin = dp(18)
        save.layoutParams = saveLp

        root.addView(save)

        setContentView(scroll)
    }

    // Helper to create a field container for horizontal layout

    private fun fieldView(
        label: String,
        view: View
    ): LinearLayout {

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val title = text(label, 12f, grey, true)
        title.setPadding(2, 0, 0, dp(5))

        box.addView(title)
        box.addView(view)

        return box
    }

    // ------------------------------------------------
    // CUSTOMER
    // ------------------------------------------------

    private fun isCashCustomer(): Boolean {
        val name = actvCustomer.text.toString().trim()
        return name.isEmpty() || name.equals("Cash", true)
    }

    private fun loadCustomers() {

        db.collection("customers")
            .get()
            .addOnSuccessListener { snap ->

                customerNames.clear()
                customerPhoneMap.clear()

                customerNames.add("Cash")

                for (doc in snap.documents) {

                    val name = (
                        doc.getString("name")
                            ?: doc.getString("customerName")
                            ?: ""
                        ).trim()

                    val phone = (
                        doc.getString("contact")
                            ?: doc.getString("phone")
                            ?: doc.getString("mobile")
                            ?: doc.getString("phoneNumber")
                            ?: ""
                        ).trim()

                    if (name.isNotEmpty()) {
                        if (!customerNames.contains(name)) {
                            customerNames.add(name)
                        }

                        if (phone.isNotEmpty()) {
                            customerPhoneMap[name.lowercase(Locale.getDefault())] = phone
                        }
                    }
                }

                customerNames.sortWith { a, b ->
                    when {
                        a.equals("Cash", true) -> -1
                        b.equals("Cash", true) -> 1
                        else -> a.compareTo(b, ignoreCase = true)
                    }
                }

                actvCustomer.setAdapter(
                    ArrayAdapter(
                        this,
                        android.R.layout.simple_dropdown_item_1line,
                        customerNames
                    )
                )
            }
    }

    // ------------------------------------------------
    // STOCK
    // ------------------------------------------------

    private fun safeNum(
        doc: DocumentSnapshot,
        vararg keys: String
    ): Double {

        for (key in keys) {
            val value = doc.get(key) ?: continue

            when (value) {
                is Number -> {
                    val number = value.toDouble()
                    if (number != 0.0) return number
                }

                is String -> {
                    val number = value.replace(",", "").toDoubleOrNull()
                    if (number != null && number != 0.0) return number
                }
            }
        }

        return 0.0
    }

    private fun resolveGross(doc: DocumentSnapshot): Double {

        val gross = safeNum(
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

        if (gross > 0.0) return gross

        val net = safeNum(
            doc,
            "netKgs",
            "netKg",
            "availableKgs",
            "balanceKgs",
            "qtyKgs"
        )

        val tare = safeNum(
            doc,
            "tareKgs",
            "bagWeightKgs",
            "bagKgs",
            "deductionKgs"
        )

        return net + tare
    }

    private fun batchTime(doc: DocumentSnapshot): Long {

        val timestamp =
            doc.getLong("createdAt")
                ?: doc.getLong("timestamp")

        if (timestamp != null && timestamp > 0) {
            return timestamp
        }

        val date = (
            doc.getString("date")
                ?: doc.getString("purchaseDate")
                ?: ""
            )

        val formats = listOf(
            "dd-MM-yyyy",
            "dd-MM-yy",
            "dd/MM/yyyy",
            "dd/MM/yy",
            "yyyy-MM-dd"
        )

        for (pattern in formats) {
            try {
                val parsed = SimpleDateFormat(
                    pattern,
                    Locale.getDefault()
                ).parse(date)

                if (parsed != null) return parsed.time

            } catch (_: Exception) {
            }
        }

        return 0L
    }

    private fun loadStockBatches() {

        db.collection("stock_batches")
            .get()
            .addOnSuccessListener { snap ->

                allBatches.clear()

                for (doc in snap.documents) {

                    val gross = resolveGross(doc)
                    if (gross <= 0.0) continue

                    val item = (
                        doc.getString("itemName")
                            ?: doc.getString("name")
                            ?: "COCONUT"
                        ).trim()

                    val net = safeNum(
                        doc,
                        "netKgs",
                        "netKg",
                        "availableKgs",
                        "balanceKgs",
                        "qtyKgs"
                    )

                    val bags = safeNum(
                        doc,
                        "availableBags",
                        "balanceBags",
                        "bags",
                        "bagCount"
                    ).toInt()

                    val rate = safeNum(
                        doc,
                        "rate",
                        "purchaseRate",
                        "price"
                    )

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
                            item = item,
                            grossKgs = gross,
                            netKgs = net,
                            bags = bags,
                            rate = rate,
                            sortTime = batchTime(doc)
                        )
                    )
                }

                allBatches.sortBy { it.sortTime }

                filterBatches()
            }
            .addOnFailureListener {
                Toast.makeText(
                    this,
                    "Stock loading failed: ${it.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun filterBatches() {

        if (!::spItem.isInitialized) return

        val selected = spItem.selectedItem?.toString() ?: "COCONUT"

        filteredBatches.clear()

        val labels = ArrayList<String>()

        allBatches.forEach { batch ->

            if (batch.grossKgs <= 0.0) return@forEach

            if (!batch.item.equals(selected, true)) {
                return@forEach
            }

            filteredBatches.add(batch)

            labels.add(
                if (selected.equals("COCONUT", true)) {
                    "${batch.code}  |  ${fmtKgs(batch.grossKgs)} KGs"
                } else {
                    "${batch.code}  |  ${batch.bags} Bags  |  ${fmtKgs(batch.grossKgs)} KGs"
                }
            )
        }

        spStockId.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            labels
        )

        if (filteredBatches.isEmpty()) {

            tvStockInfo.text = "No Available Stock"

        } else {
            updateStockInfo(0)
        }
    }

    private fun updateStockInfo(position: Int) {

        if (position !in filteredBatches.indices) return

        val batch = filteredBatches[position]

        tvStockInfo.text =
            "AVAILABLE STOCK\n" +
                    "${batch.code}  •  ${fmtKgs(batch.grossKgs)} KGs" +
                    if (batch.item.equals("COCONUT", true)) {
                        ""
                    } else {
                        "\n${batch.bags} Bags"
                    }

        if (batch.rate > 0.0 &&
            etRate.text.toString().isBlank()
        ) {
            etRate.setText(fmt(batch.rate))
        }

        applyQualityHint()
    }

    // ------------------------------------------------
    // QUALITY
    // ------------------------------------------------

    private fun applyQualityHint() {

        val quality =
            spCoconutQuality.selectedItem?.toString() ?: "Big Size"

        val baseRate =
            if (spStockId.selectedItemPosition in filteredBatches.indices) {
                filteredBatches[spStockId.selectedItemPosition].rate
            } else {
                0.0
            }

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
            tvQualityHint.text =
                "Suggested Rate: ₹${fmt(baseRate * factor)}"
        } else {
            tvQualityHint.text = "Quality: $quality"
        }
    }

    // ------------------------------------------------
    // PAYMENT
    // ------------------------------------------------

    private fun grandTotal(): Double =
        gridItems.sumOf { it.amount }

    private fun paymentTag(): String {

        val cash =
            etCashAmt.text.toString().toDoubleOrNull() ?: 0.0

        val gpay =
            etGpayAmt.text.toString().toDoubleOrNull() ?: 0.0

        val credit =
            if (isCashCustomer()) 0.0
            else etCreditAmt.text.toString().toDoubleOrNull() ?: 0.0

        val modes = ArrayList<String>()

        if (cash > 0.0) modes.add("CASH")
        if (gpay > 0.0) modes.add("GPAY")
        if (credit > 0.0) modes.add("CREDIT")

        return when {
            modes.size > 1 -> modes.joinToString("+")
            modes.size == 1 -> modes[0]
            isCashCustomer() -> "CASH"
            else -> "CREDIT"
        }
    }

    private fun updatePaymentVisibility() {

        if (!::rowCredit.isInitialized) return

        val cashCustomer = isCashCustomer()

        rowCredit.visibility =
            if (cashCustomer) View.GONE else View.VISIBLE

        rowCashPerson.visibility =
            if (spPaymentMode.selectedItemPosition == 0 ||
                spPaymentMode.selectedItemPosition == 3
            ) View.VISIBLE else View.GONE

        if (cashCustomer) {

            updatingPayment = true
            etCreditAmt.setText("0.00")
            updatingPayment = false

        } else {
            recalculateCredit()
        }
    }

    private fun recalculateCredit() {

        if (isCashCustomer()) return

        val total = grandTotal()

        val cash =
            etCashAmt.text.toString().toDoubleOrNull() ?: 0.0

        val gpay =
            etGpayAmt.text.toString().toDoubleOrNull() ?: 0.0

        val credit = (total - cash - gpay).coerceAtLeast(0.0)

        updatingPayment = true
        etCreditAmt.setText(fmt(credit))
        updatingPayment = false
    }

    // ------------------------------------------------
    // GRID
    // ------------------------------------------------

    private fun addGridItem() {

        val kgs =
            etKgs.text.toString().toDoubleOrNull() ?: 0.0

        val rate =
            etRate.text.toString().toDoubleOrNull() ?: 0.0

        val amount =
            etAmount.text.toString().toDoubleOrNull() ?: 0.0

        if (kgs <= 0.0 || rate <= 0.0 || amount <= 0.0) {
            Toast.makeText(
                this,
                "Enter valid KGs and Rate",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val selectedItem =
            spItem.selectedItem?.toString() ?: "COCONUT"

        val quality =
            if (selectedItem.equals("COCONUT", true)) {
                spCoconutQuality.selectedItem?.toString() ?: "Big Size"
            } else {
                "Standard"
            }

        val batch =
            filteredBatches.getOrNull(spStockId.selectedItemPosition)

        val entry = GridSaleItem(
            itemName = selectedItem,
            quality = quality,
            stockId = batch?.id ?: "",
            kgs = kgs,
            rate = rate,
            amount = amount,
            paymentTag = paymentTag()
        )

        if (editingIndex in gridItems.indices) {
            gridItems[editingIndex] = entry
            editingIndex = -1
            btnAdd.text = "+  ADD ITEM TO BILL"
        } else {
            gridItems.add(entry)
        }

        etKgs.setText("")
        etRate.setText("")
        etAmount.setText("0.00")

        refreshGrid()
        updatePaymentVisibility()
    }

    private fun refreshGrid() {

        if (!::llGridRows.isInitialized) return

        llGridRows.removeAllViews()

        gridItems.forEachIndexed { index, item ->

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(5), dp(10), dp(5), dp(10))
                setBackgroundColor(
                    if (index % 2 == 0) Color.WHITE
                    else Color.rgb(248, 250, 252)
                )
            }

            fun cell(
                value: String,
                width: Int,
                color: Int = dark,
                bold: Boolean = false
            ) {
                val t = text(value, 11f, color, bold)
                t.minWidth = dp(width)
                t.setPadding(dp(3), 0, dp(3), 0)
                row.addView(t)
            }

            val itemLabel =
                if (item.itemName.equals("COCONUT", true)) {
                    "COCONUT\n${item.quality}"
                } else {
                    item.itemName
                }

            cell(itemLabel, 120, primary, true)
            cell(fmtKgs(item.kgs), 65)
            cell(fmt(item.rate), 65)
            cell(fmt(item.amount), 75, green, true)

            val edit = Button(this).apply {
                text = "EDIT"
                textSize = 9f
                setTextColor(Color.WHITE)
                background = rounded(primary, primary, 5)
                setOnClickListener {

                    editingIndex = index

                    spItem.setSelection(
                        itemOptions.indexOf(item.itemName).coerceAtLeast(0)
                    )

                    if (item.itemName.equals("COCONUT", true)) {
                        spCoconutQuality.setSelection(
                            qualities.indexOf(item.quality).coerceAtLeast(0)
                        )
                    }

                    val batchIndex = filteredBatches.indexOfFirst {
                        it.id == item.stockId
                    }

                    if (batchIndex >= 0) {
                        spStockId.setSelection(batchIndex)
                    }

                    etKgs.setText(fmtKgs(item.kgs))
                    etRate.setText(fmt(item.rate))
                    etAmount.setText(fmt(item.amount))

                    btnAdd.text = "UPDATE ITEM"
                }
            }

            val delete = Button(this).apply {
                text = "DEL"
                textSize = 9f
                setTextColor(Color.WHITE)
                background = rounded(red, red, 5)
                setOnClickListener {

                    gridItems.removeAt(index)

                    if (editingIndex == index) {
                        editingIndex = -1
                        btnAdd.text = "+  ADD ITEM TO BILL"
                    } else if (editingIndex > index) {
                        editingIndex--
                    }

                    refreshGrid()
                    updatePaymentVisibility()
                }
            }

            row.addView(edit)
            row.addView(delete)

            llGridRows.addView(row)
        }

        tvGridCount.text = "TOTAL ITEMS: ${gridItems.size}"

        tvGridTotal.text =
            "GRAND TOTAL  ₹${fmt(grandTotal())}"

        if (!isCashCustomer() &&
            ::etCashAmt.isInitialized
        ) {
            recalculateCredit()
        }
    }

    // ------------------------------------------------
    // BILL NUMBER
    // ------------------------------------------------

    private fun generateNextBillNo() {

        db.collection("sales")
            .get()
            .addOnSuccessListener { snap ->

                var maxNumber = 228

                for (doc in snap.documents) {

                    val number =
                        (doc.getString("billNo") ?: "")
                            .filter { it.isDigit() }
                            .toIntOrNull()

                    if (number != null && number > maxNumber) {
                        maxNumber = number
                    }
                }

                etBillNo.setText("SAL-${maxNumber + 1}")
            }
    }

    // ------------------------------------------------
    // SAVE SALE
    // ------------------------------------------------

    private fun confirmAndSave() {

        if (gridItems.isEmpty()) {
            Toast.makeText(
                this,
                "Please add items to bill",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val customer =
            actvCustomer.text.toString().trim().ifEmpty { "Cash" }

        val total = grandTotal()

        val cash =
            etCashAmt.text.toString().toDoubleOrNull() ?: 0.0

        val gpay =
            etGpayAmt.text.toString().toDoubleOrNull() ?: 0.0

        val credit =
            if (customer.equals("Cash", true)) 0.0
            else etCreditAmt.text.toString().toDoubleOrNull() ?: 0.0

        if (cash < 0 || gpay < 0 || credit < 0) {
            Toast.makeText(
                this,
                "Invalid payment amount",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        if (cash + gpay > total + 0.005) {
            Toast.makeText(
                this,
                "Received amount exceeds bill total",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        if (!customer.equals("Cash", true) &&
            abs(cash + gpay + credit - total) > 0.02
        ) {
            Toast.makeText(
                this,
                "Payment total does not match bill total",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val effectiveCash =
            if (customer.equals("Cash", true) &&
                abs(cash) < 0.005 &&
                abs(gpay) < 0.005
            ) total else cash

        if (customer.equals("Cash", true) &&
            abs(effectiveCash + gpay - total) > 0.02
        ) {
            Toast.makeText(
                this,
                "Cash + GPay must equal bill total",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val billNo = etBillNo.text.toString().trim()
        val cashPerson = etCashPersonName.text.toString().trim()

        val items = gridItems.map {
            it.copy(paymentTag = paymentTag())
        }

        val batch = db.batch()
        val salesCollection = db.collection("sales")

        items.forEachIndexed { index, item ->

            val ratio =
                if (total > 0) item.amount / total
                else 1.0 / items.size

            val docRef = salesCollection.document()

            val record = hashMapOf<String, Any>(
                "date" to selectedDate,
                "billNo" to billNo,
                "lineIndex" to index + 1,
                "customerName" to customer,
                "name" to customer,
                "cashPersonName" to cashPerson,
                "personName" to cashPerson,
                "itemName" to item.itemName,
                "qualityCategory" to item.quality,
                "stockId" to item.stockId.ifEmpty { "sto-25-0" },
                "bags" to 0,
                "bagCharges" to 0.0,
                "qtyKgs" to item.kgs,
                "netKgs" to item.kgs,
                "rate" to item.rate,
                "amount" to item.amount,
                "grandTotal" to item.amount,
                "cash" to effectiveCash * ratio,
                "gpay" to gpay * ratio,
                "credit" to credit * ratio,
                "paymentMode" to item.paymentTag,
                "createdAt" to (System.currentTimeMillis() + index)
            )

            batch.set(docRef, record)
        }

        val grouped =
            items.filter { it.stockId.isNotEmpty() }
                .groupBy { it.stockId }

        for ((stockId, lines) in grouped) {

            val stock = allBatches.firstOrNull {
                it.id == stockId
            } ?: continue

            val sold = lines.sumOf { it.kgs }

            val updatedGross =
                (stock.grossKgs - sold).coerceAtLeast(0.0)

            val updatedNet =
                (stock.netKgs - sold).coerceAtLeast(0.0)

            val stockRef =
                db.collection("stock_batches").document(stockId)

            batch.update(
                stockRef,
                mapOf(
                    "grossKgs" to updatedGross,
                    "totalKgs" to updatedGross,
                    "kgs" to updatedGross,
                    "netKgs" to updatedNet
                )
            )
        }

        // Prevent accidental repeated taps while saving.
        // A save failure will re-enable the button.

        batch.commit()
            .addOnSuccessListener {

                Toast.makeText(
                    this,
                    "Sale saved successfully!",
                    Toast.LENGTH_SHORT
                ).show()

                showWhatsAppDialog(
                    billNo,
                    customer,
                    cashPerson,
                    items,
                    total,
                    effectiveCash,
                    gpay,
                    credit
                )
            }
            .addOnFailureListener {

                Toast.makeText(
                    this,
                    "Save failed: ${it.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    // ------------------------------------------------
    // WHATSAPP CONFIRMATION
    // ------------------------------------------------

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
            .setMessage("இந்த Bill-ஐ WhatsApp-ல் அனுப்ப வேண்டுமா?")
            .setPositiveButton("அனுப்பவும்") { _, _ ->

                sendBillWhatsApp(
                    billNo,
                    customer,
                    cashPerson,
                    items,
                    total,
                    cash,
                    gpay,
                    credit
                )

                resetPage()
            }
            .setNegativeButton("வேண்டாம்") { _, _ ->
                resetPage()
            }
            .setCancelable(false)
            .show()
    }

    // ------------------------------------------------
    // WHATSAPP BILL IMAGE
    // ------------------------------------------------

    private fun generateBillImage(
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
        val height = 560 + items.size * 55

        val bitmap = Bitmap.createBitmap(
            width,
            height,
            Bitmap.Config.ARGB_8888
        )

        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val header = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dark
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
        }

        val normal = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 18f
        }

        val linePaint = Paint().apply {
            color = Color.GRAY
            strokeWidth = 2f
        }

        var y = 55f

        canvas.drawText(
            "THIRUVENI COCONUTS",
            width / 2f,
            y,
            header
        )

        y += 35

        canvas.drawText(
            "SHOP NO B98, PERIYAR VEGETABLE MARKET, KOYAMBEDU",
            width / 2f,
            y,
            normal
        )

        y += 25

        canvas.drawLine(30f, y, 770f, y, linePaint)

        y += 40

        canvas.drawText("Bill No: $billNo", 40f, y, bold)

        canvas.drawText(
            "Date: $selectedDate",
            540f,
            y,
            bold
        )

        y += 35

        val customerLine =
            if (customer.equals("Cash", true) && cashPerson.isNotEmpty()) {
                "Customer: Cash ($cashPerson)"
            } else {
                "Customer: $customer"
            }

        canvas.drawText(customerLine, 40f, y, bold)

        y += 30

        canvas.drawLine(30f, y, 770f, y, linePaint)

        y += 35

        canvas.drawText("Item / Quality", 40f, y, bold)
        canvas.drawText("KGs", 430f, y, bold)
        canvas.drawText("Rate", 535f, y, bold)
        canvas.drawText("Amount", 655f, y, bold)

        y += 15

        canvas.drawLine(30f, y, 770f, y, linePaint)

        for (item in items) {

            y += 40

            val name =
                if (item.itemName.equals("COCONUT", true)) {
                    "${item.itemName} - ${item.quality}"
                } else {
                    item.itemName
                }

            canvas.drawText(name, 40f, y, normal)
            canvas.drawText(fmtKgs(item.kgs), 430f, y, normal)
            canvas.drawText(fmt(item.rate), 535f, y, normal)
            canvas.drawText(fmt(item.amount), 655f, y, normal)
        }

        y += 30

        canvas.drawLine(30f, y, 770f, y, linePaint)

        y += 40

        canvas.drawText(
            "TOTAL AMOUNT: Rs. ${fmt(total)}",
            40f,
            y,
            bold
        )

        y += 38

        canvas.drawText(
            "Cash: Rs. ${fmt(cash)}   |   GPay: Rs. ${fmt(gpay)}",
            40f,
            y,
            normal
        )

        if (!customer.equals("Cash", true)) {

            y += 35

            canvas.drawText(
                "Credit Balance: Rs. ${fmt(credit)}",
                40f,
                y,
                bold
            )
        }

        val directory = File(cacheDir, "bills")

        if (!directory.exists()) {
            directory.mkdirs()
        }

        val file = File(
            directory,
            "${billNo.replace("/", "_")}_bill.jpg"
        )

        FileOutputStream(file).use {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it)
        }

        bitmap.recycle()

        return file
    }

    private fun sendBillWhatsApp(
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

            val file = generateBillImage(
                billNo,
                customer,
                cashPerson,
                items,
                total,
                cash,
                gpay,
                credit
            )

            val uri: Uri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                file
            )

            val phone =
                customerPhoneMap[
                    customer.lowercase(Locale.getDefault())
                ] ?: ""

            val digits = phone.filter { it.isDigit() }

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
                    "THIRUVENI COCONUTS\n" +
                            "Bill: $billNo\n" +
                            "Date: $selectedDate\n" +
                            "Total: Rs. ${fmt(total)}"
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

                startActivity(
                    Intent.createChooser(
                        intent,
                        "Share Bill"
                    )
                )
            }

        } catch (e: Exception) {

            Toast.makeText(
                this,
                "WhatsApp error: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // ------------------------------------------------
    // RESET
    // ------------------------------------------------

    private fun resetPage() {

        gridItems.clear()
        editingIndex = -1

        actvCustomer.setText("")
        etCashPersonName.setText("")

        etKgs.setText("")
        etRate.setText("")
        etAmount.setText("0.00")

        updatingPayment = true

        etCashAmt.setText("0.00")
        etGpayAmt.setText("0.00")
        etCreditAmt.setText("0.00")

        updatingPayment = false

        spItem.setSelection(0)
        spPaymentMode.setSelection(0)

        btnAdd.text = "+  ADD ITEM TO BILL"

        refreshGrid()
        updatePaymentVisibility()

        generateNextBillNo()
        loadStockBatches()
    }
}
