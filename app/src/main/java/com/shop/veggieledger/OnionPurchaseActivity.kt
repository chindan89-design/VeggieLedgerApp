package com.shop.veggieledger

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
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale
import java.util.TreeMap
import kotlin.math.roundToLong

class OnionPurchaseActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var spInward: Spinner
    private lateinit var tvInwardInfo: TextView
    private lateinit var rgType: RadioGroup
    private lateinit var rbPurchase: RadioButton
    private lateinit var rbCommission: RadioButton

    // Optional Transport / Area (pre-filled from Inward, editable)
    private lateinit var etLorryNo: EditText
    private lateinit var etDriverName: EditText
    private lateinit var etDriverPhone: EditText
    private lateinit var etArea: EditText

    // Local Purchase Views
    private lateinit var layoutPurchase: LinearLayout
    private lateinit var etBagAmount: EditText
    private lateinit var etLocalUnloading: EditText
    private lateinit var etWeighCoolie: EditText
    private lateinit var etLocalTotalAmt: EditText

    // Commission Views
    private lateinit var layoutCommission: LinearLayout
    private lateinit var tblActualSummary: TableLayout
    private lateinit var markRowsContainer: LinearLayout
    private lateinit var etLorryFreight: EditText
    private lateinit var etCommUnloading: EditText
    private lateinit var etCommissionAmt: EditText
    private lateinit var etCharity: EditText
    private lateinit var etKumastha: EditText
    private lateinit var etPhone: EditText
    private lateinit var etPaidCash: EditText
    private lateinit var etAssociation: EditText
    private lateinit var tvCommSummary: TextView

    private val pendingDocs = ArrayList<DocumentSnapshot>()
    private var selectedInward: DocumentSnapshot? = null
    private var actualSalesTotalAmt = 0.0
    private var actualSalesTotalKg = 0.0

    data class MarkRowUi(
        val tvSno: TextView,
        val etMark: EditText,
        val etKg: EditText,
        val etRate50: EditText,
        val tvAmt: TextView,
        val root: LinearLayout
    )

    private val markRows = ArrayList<MarkRowUi>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = "Onion Purchase / Commission"

        buildUi()
        loadPendingInwards(intent.getStringExtra("INWARD_ID"))
    }

    private fun cardBg(): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(Color.WHITE)
        setStroke(2, Color.parseColor("#CBD5E1"))
        cornerRadius = 12f
    }

    private fun label(txt: String): TextView = TextView(this).apply {
        text = txt
        textSize = 12.5f
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.parseColor("#1E293B"))
        setPadding(0, 8, 0, 2)
    }

    private fun numInput(hintTxt: String): EditText = EditText(this).apply {
        hint = hintTxt
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        setBackgroundResource(android.R.drawable.edit_text)
        textSize = 13.5f
    }

    private fun txtInput(hintTxt: String): EditText = EditText(this).apply {
        hint = hintTxt
        setBackgroundResource(android.R.drawable.edit_text)
        textSize = 13.5f
    }

    private fun buildUi() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#ECEFF1"))
            setPadding(14, 14, 14, 24)
        }
        val main = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(main)

        // Step 1: Select Stock Inward
        val topCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(16, 14, 16, 14)
        }
        topCard.addView(TextView(this).apply {
            text = "SELECT PENDING STOCK INWARD *"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1B5E20"))
        })
        spInward = Spinner(this).apply { setBackgroundResource(android.R.drawable.btn_dropdown) }
        topCard.addView(spInward)

        tvInwardInfo = TextView(this).apply {
            text = "No inward selected"
            textSize = 12.5f
            setTextColor(Color.parseColor("#334155"))
            setPadding(0, 6, 0, 6)
        }
        topCard.addView(tvInwardInfo)

        // Radio Group: Purchase vs Commission
        rgType = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        rbPurchase = RadioButton(this).apply {
            id = View.generateViewId()
            text = "Purchase (Local)"
            isChecked = true
            setTypeface(null, Typeface.BOLD)
        }
        rbCommission = RadioButton(this).apply {
            id = View.generateViewId()
            text = "Commission Bill"
            setTypeface(null, Typeface.BOLD)
            setPadding(24, 0, 0, 0)
        }
        rgType.addView(rbPurchase)
        rgType.addView(rbCommission)
        topCard.addView(rgType)

        // Optional Transport / Area Fields (for both modes)
        topCard.addView(label("Transport & Area (Optional — leaves blank as null)"))
        etLorryNo = txtInput("Lorry No (Optional)")
        etDriverName = txtInput("Lorry Driver Name (Optional)")
        etDriverPhone = txtInput("Driver Phone (Optional)").apply { inputType = InputType.TYPE_CLASS_PHONE }
        etArea = txtInput("Area / Origin (e.g. Nagari, Odisha, AP)")
        topCard.addView(etLorryNo)
        topCard.addView(etDriverName)
        topCard.addView(etDriverPhone)
        topCard.addView(etArea)

        main.addView(topCard)

        // --- LOCAL PURCHASE LAYOUT ---
        layoutPurchase = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(16, 14, 16, 16)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 12, 0, 12) }
        }
        layoutPurchase.addView(TextView(this).apply {
            text = "LOCAL PURCHASE DETAILS"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0284C7"))
        })
        layoutPurchase.addView(label("Bag Amount (Optional)"))
        etBagAmount = numInput("0")
        layoutPurchase.addView(etBagAmount)

        layoutPurchase.addView(label("Unloading / Unloading Coolie"))
        etLocalUnloading = numInput("0")
        layoutPurchase.addView(etLocalUnloading)

        layoutPurchase.addView(label("Weigh Coolie"))
        etWeighCoolie = numInput("0")
        layoutPurchase.addView(etWeighCoolie)

        layoutPurchase.addView(label("Total Amount *"))
        etLocalTotalAmt = numInput("Enter Total Purchase Amount")
        layoutPurchase.addView(etLocalTotalAmt)

        main.addView(layoutPurchase)

        // --- COMMISSION BILL LAYOUT ---
        layoutCommission = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = cardBg()
            setPadding(16, 14, 16, 16)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 12, 0, 12) }
        }

        layoutCommission.addView(TextView(this).apply {
            text = "ACTUAL SALES — RATE-WISE SUMMARY (AUTO)"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1B5E20"))
        })
        tblActualSummary = TableLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            setPadding(1, 1, 1, 1)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 6, 0, 14) }
        }
        layoutCommission.addView(tblActualSummary)

        layoutCommission.addView(TextView(this).apply {
            text = "COMMISSION BILL — MARK-WISE ENTRY (MANUAL)"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#B45309"))
        })
        layoutCommission.addView(TextView(this).apply {
            text = "Formula: Amount = Round((KG × Rate) ÷ 50)"
            textSize = 11.5f
            setTextColor(Color.GRAY)
        })

        markRowsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        layoutCommission.addView(markRowsContainer)

        layoutCommission.addView(Button(this).apply {
            text = "+ ADD MARK ROW"
            setBackgroundColor(Color.parseColor("#475569"))
            setTextColor(Color.WHITE)
            setOnClickListener { addMarkRow() }
        })

        layoutCommission.addView(TextView(this).apply {
            text = "EXPENSES / DEDUCTIONS"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#B91C1C"))
            setPadding(0, 14, 0, 4)
        })

        val expWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { recalcCommission() }
        }

        layoutCommission.addView(label("Lorry Freight"))
        etLorryFreight = numInput("0").apply { addTextChangedListener(expWatcher) }
        layoutCommission.addView(etLorryFreight)

        layoutCommission.addView(label("Unloading (Auto: Total Bags × 10)"))
        etCommUnloading = numInput("0").apply { addTextChangedListener(expWatcher) }
        layoutCommission.addView(etCommUnloading)

        layoutCommission.addView(label("Commission (Auto: 5% of Bill Sales)"))
        etCommissionAmt = numInput("0").apply { addTextChangedListener(expWatcher) }
        layoutCommission.addView(etCommissionAmt)

        layoutCommission.addView(label("Charity (Optional)"))
        etCharity = numInput("0").apply { addTextChangedListener(expWatcher) }
        layoutCommission.addView(etCharity)

        layoutCommission.addView(label("Kumastha"))
        etKumastha = numInput("100").apply {
            setText("100")
            addTextChangedListener(expWatcher)
        }
        layoutCommission.addView(etKumastha)

        layoutCommission.addView(label("Phone (Optional)"))
        etPhone = numInput("0").apply { addTextChangedListener(expWatcher) }
        layoutCommission.addView(etPhone)

        layoutCommission.addView(label("Paid Cash / Advance (Optional)"))
        etPaidCash = numInput("0").apply { addTextChangedListener(expWatcher) }
        layoutCommission.addView(etPaidCash)

        layoutCommission.addView(label("Association"))
        etAssociation = numInput("5").apply {
            setText("5")
            addTextChangedListener(expWatcher)
        }
        layoutCommission.addView(etAssociation)

        tvCommSummary = TextView(this).apply {
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.parseColor("#FEF08A"))
            setPadding(12, 12, 12, 12)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 12, 0, 0) }
        }
        layoutCommission.addView(tvCommSummary)

        main.addView(layoutCommission)

        // Save Button
        main.addView(Button(this).apply {
            text = "SAVE BILL & MARK INWARD AS BILLED"
            setBackgroundColor(Color.parseColor("#1B5E20"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 12, 0, 24) }
            setOnClickListener { saveBill() }
        })

        rgType.setOnCheckedChangeListener { _, checkedId ->
            if (checkedId == rbPurchase.id) {
                layoutPurchase.visibility = View.VISIBLE
                layoutCommission.visibility = View.GONE
            } else {
                layoutPurchase.visibility = View.GONE
                layoutCommission.visibility = View.VISIBLE
                if (markRows.isEmpty()) addMarkRow()
                recalcCommission()
            }
        }

        setContentView(scroll)
    }

    private fun addMarkRow() {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 6, 0, 6)
        }
        val tvSno = TextView(this).apply {
            text = "${markRows.size + 1}."
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 6, 0)
        }
        val etMark = txtInput("Mark").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f)
        }
        val etKg = numInput("KG").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val etRate50 = numInput("Rate").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvAmt = TextView(this).apply {
            text = "0"
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.END
            setPadding(6, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f)
        }

        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val kg = etKg.text.toString().toDoubleOrNull() ?: 0.0
                val rt = etRate50.text.toString().toDoubleOrNull() ?: 0.0
                val amt = ((kg * rt) / 50.0).roundToLong()
                tvAmt.text = amt.toString()
                recalcCommission()
            }
        }
        etKg.addTextChangedListener(watcher)
        etRate50.addTextChangedListener(watcher)

        row.addView(tvSno)
        row.addView(etMark)
        row.addView(etKg)
        row.addView(etRate50)
        row.addView(tvAmt)

        markRows.add(MarkRowUi(tvSno, etMark, etKg, etRate50, tvAmt, row))
        markRowsContainer.addView(row)
    }

    private fun loadPendingInwards(preselectId: String?) {
        db.collection("onion_inwards").whereEqualTo("status", "PENDING").get().addOnSuccessListener { snap ->
            pendingDocs.clear()
            val labels = ArrayList<String>()
            var selectIdx = 0
            for ((idx, d) in snap.withIndex()) {
                pendingDocs.add(d)
                val lot = d.getString("lotNo") ?: "-"
                val sup = d.getString("supplierName") ?: "-"
                val bags = d.getLong("totalBags") ?: 0L
                val kgs = d.getDouble("totalKgs") ?: 0.0
                labels.add("Lot $lot | $sup | ${bags}b / ${kgs}kg")
                if (preselectId != null && d.id == preselectId) selectIdx = idx
            }
            if (labels.isEmpty()) {
                labels.add("No pending Stock Inwards")
            }
            spInward.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
            spInward.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    if (pos < pendingDocs.size) {
                        selectedInward = pendingDocs[pos]
                        onInwardSelected(pendingDocs[pos])
                    }
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
            if (pendingDocs.isNotEmpty()) spInward.setSelection(selectIdx)
        }
    }

    private fun onInwardSelected(d: DocumentSnapshot) {
        val lot = d.getString("lotNo") ?: ""
        val sup = d.getString("supplierName") ?: ""
        val dt = d.getString("date") ?: ""
        val bags = (d.getLong("totalBags") ?: 0L).toInt()
        val kgs = d.getDouble("totalKgs") ?: 0.0

        tvInwardInfo.text = "Date: $dt  |  Supplier: $sup  |  Lot: $lot  |  $bags Bags / $kgs KG"
        etLorryNo.setText(d.getString("lorryNo").orEmpty())
        etDriverName.setText(d.getString("driverName").orEmpty())
        etDriverPhone.setText(d.getString("driverPhone").orEmpty())
        etArea.setText(d.getString("area").orEmpty())

        // Auto Unloading = Total Bags * 10
        etCommUnloading.setText((bags * 10).toString())

        // Load Actual Sales for this Lot to build Rate-wise Summary
        loadActualSalesSummary(lot)
    }

    private fun loadActualSalesSummary(lotNo: String) {
        tblActualSummary.removeAllViews()
        actualSalesTotalAmt = 0.0
        actualSalesTotalKg = 0.0

        val hdr = TableRow(this).apply { setBackgroundColor(Color.BLACK) }
        listOf("Bags", "KG", "Rate", "Amount").forEach { h ->
            hdr.addView(makeCell(h, true, Color.parseColor("#E2E8F0")))
        }
        tblActualSummary.addView(hdr)

        db.collection("sales").whereEqualTo("itemName", "Onion").get().addOnSuccessListener { snap ->
            val map = TreeMap<Double, DoubleArray>(compareByDescending { it })
            for (doc in snap) {
                val stockId = doc.getString("stockId") ?: ""
                if (lotNo.isNotEmpty() && !stockId.contains(lotNo, true)) continue
                val bags = (doc.getDouble("bags") ?: 0.0)
                val kg = doc.getDouble("qtyKgs") ?: doc.getDouble("kgs") ?: 0.0
                val rt = doc.getDouble("rate") ?: 0.0
                val amt = doc.getDouble("grandTotal") ?: doc.getDouble("amount") ?: (kg * rt)
                val arr = map.getOrPut(rt) { doubleArrayOf(0.0, 0.0, 0.0) }
                arr[0] += bags
                arr[1] += kg
                arr[2] += amt
                actualSalesTotalKg += kg
                actualSalesTotalAmt += amt
            }
            for ((rt, arr) in map) {
                val tr = TableRow(this).apply { setBackgroundColor(Color.BLACK) }
                tr.addView(makeCell(arr[0].toInt().toString(), false, Color.WHITE))
                tr.addView(makeCell(String.format(Locale.US, "%.1f", arr[1]), false, Color.WHITE))
                tr.addView(makeCell(String.format(Locale.US, "%.0f", rt), false, Color.WHITE))
                tr.addView(makeCell(String.format(Locale.US, "%.0f", arr[2]), false, Color.WHITE))
                tblActualSummary.addView(tr)
            }
            val trTot = TableRow(this).apply { setBackgroundColor(Color.BLACK) }
            trTot.addView(makeCell("TOTAL", true, Color.parseColor("#DCFCE7")))
            trTot.addView(makeCell(String.format(Locale.US, "%.1f", actualSalesTotalKg), true, Color.parseColor("#DCFCE7")))
            trTot.addView(makeCell("-", true, Color.parseColor("#DCFCE7")))
            trTot.addView(makeCell(String.format(Locale.US, "%.0f", actualSalesTotalAmt), true, Color.parseColor("#DCFCE7")))
            tblActualSummary.addView(trTot)
            recalcCommission()
        }
    }

    private fun makeCell(txt: String, bold: Boolean, bg: Int): TextView = TextView(this).apply {
        text = txt
        textSize = 12f
        setBackgroundColor(bg)
        setTextColor(Color.BLACK)
        setPadding(10, 6, 10, 6)
        gravity = Gravity.END
        if (bold) setTypeface(null, Typeface.BOLD)
        layoutParams = TableRow.LayoutParams(0, TableRow.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(1, 1, 1, 1)
        }
    }

    private fun recalcCommission() {
        var billKg = 0.0
        var billSalesAmt = 0.0
        for (m in markRows) {
            billKg += m.etKg.text.toString().toDoubleOrNull() ?: 0.0
            billSalesAmt += m.tvAmt.text.toString().toDoubleOrNull() ?: 0.0
        }

        // Auto 5% commission if user hasn't typed custom value
        val autoComm = (billSalesAmt * 0.05).roundToLong().toDouble()
        if (etCommissionAmt.text.isNullOrEmpty() && billSalesAmt > 0.0) {
            etCommissionAmt.setText(autoComm.toLong().toString())
        }

        val freight = etLorryFreight.text.toString().toDoubleOrNull() ?: 0.0
        val unload = etCommUnloading.text.toString().toDoubleOrNull() ?: 0.0
        val comm = etCommissionAmt.text.toString().toDoubleOrNull() ?: autoComm
        val charity = etCharity.text.toString().toDoubleOrNull() ?: 0.0
        val kumastha = etKumastha.text.toString().toDoubleOrNull() ?: 0.0
        val phone = etPhone.text.toString().toDoubleOrNull() ?: 0.0
        val paidCash = etPaidCash.text.toString().toDoubleOrNull() ?: 0.0
        val assoc = etAssociation.text.toString().toDoubleOrNull() ?: 0.0

        val totalExp = freight + unload + comm + charity + kumastha + phone + paidCash + assoc
        val netPayable = billSalesAmt - totalExp
        val diffProfit = actualSalesTotalAmt - billSalesAmt

        tvCommSummary.text =
            "Entered KG: $billKg  (Actual: $actualSalesTotalKg)\n" +
            "Bill Sales: Rs. ${billSalesAmt.toLong()}  |  Total Exp: Rs. ${totalExp.toLong()}\n" +
            "Net Payable to Party: Rs. ${netPayable.toLong()}\n" +
            "Margin (Actual Sales − Bill Sales): Rs. ${diffProfit.toLong()}"
    }

    private fun saveBill() {
        val inward = selectedInward ?: run {
            Toast.makeText(this, "Select a Stock Inward first!", Toast.LENGTH_SHORT).show()
            return
        }

        val isLocalPurchase = rbPurchase.isChecked
        val lot = inward.getString("lotNo") ?: ""
        val sup = inward.getString("supplierName") ?: ""
        val dt = inward.getString("date") ?: ""
        val bags = (inward.getLong("totalBags") ?: 0L).toInt()
        val kgs = inward.getDouble("totalKgs") ?: 0.0

        val payload = hashMapOf<String, Any?>(
            "inwardId" to inward.id,
            "date" to dt,
            "itemName" to "Onion",
            "purchaseType" to if (isLocalPurchase) "PURCHASE" else "COMMISSION",
            "supplierName" to sup,
            "lotNo" to lot,
            "totalBags" to bags,
            "totalKgs" to kgs,
            "lorryNo" to etLorryNo.text.toString().trim().ifEmpty { null },
            "driverName" to etDriverName.text.toString().trim().ifEmpty { null },
            "driverPhone" to etDriverPhone.text.toString().trim().ifEmpty { null },
            "area" to etArea.text.toString().trim().ifEmpty { null },
            "createdAt" to System.currentTimeMillis()
        )

        if (isLocalPurchase) {
            val totalAmt = etLocalTotalAmt.text.toString().toDoubleOrNull() ?: 0.0
            if (totalAmt <= 0.0) {
                Toast.makeText(this, "Enter Total Amount!", Toast.LENGTH_SHORT).show()
                return
            }
            payload["bagAmount"] = etBagAmount.text.toString().toDoubleOrNull()
            payload["unloadingCoolie"] = etLocalUnloading.text.toString().toDoubleOrNull() ?: 0.0
            payload["weighCoolie"] = etWeighCoolie.text.toString().toDoubleOrNull() ?: 0.0
            payload["grandTotal"] = totalAmt
        } else {
            val marksList = ArrayList<HashMap<String, Any>>()
            var billSalesAmt = 0.0
            for (m in markRows) {
                val mk = m.etMark.text.toString().trim()
                val kg = m.etKg.text.toString().toDoubleOrNull() ?: 0.0
                val rt = m.etRate50.text.toString().toDoubleOrNull() ?: 0.0
                val amt = m.tvAmt.text.toString().toDoubleOrNull() ?: 0.0
                if (kg > 0.0 && rt > 0.0) {
                    marksList.add(hashMapOf("mark" to mk, "kgs" to kg, "rate50" to rt, "amount" to amt))
                    billSalesAmt += amt
                }
            }
            val freight = etLorryFreight.text.toString().toDoubleOrNull() ?: 0.0
            val unload = etCommUnloading.text.toString().toDoubleOrNull() ?: 0.0
            val comm = etCommissionAmt.text.toString().toDoubleOrNull() ?: 0.0
            val charity = etCharity.text.toString().toDoubleOrNull() ?: 0.0
            val kumastha = etKumastha.text.toString().toDoubleOrNull() ?: 0.0
            val phone = etPhone.text.toString().toDoubleOrNull() ?: 0.0
            val paidCash = etPaidCash.text.toString().toDoubleOrNull() ?: 0.0
            val assoc = etAssociation.text.toString().toDoubleOrNull() ?: 0.0
            val totalExp = freight + unload + comm + charity + kumastha + phone + paidCash + assoc
            val netPayable = billSalesAmt - totalExp

            payload["markRows"] = marksList
            payload["billSalesTotal"] = billSalesAmt
            payload["actualSalesTotal"] = actualSalesTotalAmt
            payload["rateDiffProfit"] = actualSalesTotalAmt - billSalesAmt
            payload["lorryFreight"] = freight
            payload["unloading"] = unload
            payload["commission"] = comm
            payload["charity"] = charity
            payload["kumastha"] = kumastha
            payload["phone"] = phone
            payload["paidCash"] = paidCash
            payload["association"] = assoc
            payload["totalExpenses"] = totalExp
            payload["grandTotal"] = netPayable
        }

        db.collection("purchases").add(payload).addOnSuccessListener {
            db.collection("onion_inwards").document(inward.id).update("status", "BILLED")
            Toast.makeText(this, "Onion Bill Saved & Inward Marked as BILLED!", Toast.LENGTH_LONG).show()
            finish()
        }.addOnFailureListener {
            Toast.makeText(this, "Error: ${it.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
