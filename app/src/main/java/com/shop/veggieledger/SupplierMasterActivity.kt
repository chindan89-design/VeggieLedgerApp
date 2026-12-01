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
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale
import kotlin.math.abs

class SupplierMasterActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    // Summary Card Views
    private lateinit var tvTotalSuppliers: TextView
    private lateinit var tvActiveSuppliers: TextView
    private lateinit var tvTotalOutstanding: TextView
    private lateinit var tvFormModeBadge: TextView

    // Form Fields (Supplier Type removed as requested)
    private lateinit var etSupplierName: EditText
    private lateinit var etMobileNumber: EditText
    private lateinit var etShopName: EditText
    private lateinit var etAddress: EditText
    private lateinit var etOpeningBalance: EditText
    private lateinit var etCreditLimit: EditText
    private lateinit var btnSaveSupplier: Button
    private lateinit var btnCancelEdit: Button

    // Supplier List Views
    private lateinit var etSearchSupplier: EditText
    private lateinit var llSupplierListContainer: LinearLayout

    data class SupplierRecord(
        val id: String,
        val name: String,
        val phone: String,
        val shopName: String,
        val address: String,
        val openingBalance: Double,
        val creditLimit: Double,
        val outstanding: Double,
        val isActive: Boolean
    )

    private val allSuppliers = ArrayList<SupplierRecord>()
    private var editingDocId: String? = null

    private val navyDark = Color.parseColor("#082F49")
    private val navyCard = Color.parseColor("#0F3D5E")
    private val pageBg = Color.parseColor("#F1F5F9")
    private val cardWhite = Color.parseColor("#FFFFFF")
    private val borderGray = Color.parseColor("#CBD5E1")
    private val textDark = Color.parseColor("#0F172A")
    private val textMuted = Color.parseColor("#64748B")
    private val greenPrimary = Color.parseColor("#16A34A")
    private val greenSoftBg = Color.parseColor("#DCFCE7")
    private val greenSoftText = Color.parseColor("#15803D")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        buildUi()
        loadSuppliersFromFirestore()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun fmtMoney(v: Double): String {
        return if (abs(v) < 0.005) "0.00" else String.format(Locale.US, "%.2f", v)
    }

    private fun fmtCompactRupees(v: Double): String {
        val absVal = abs(v)
        val sign = if (v < -0.005) "-" else ""
        return when {
            absVal >= 100000.0 -> "${sign}₹${String.format(Locale.US, "%.1f", absVal / 100000.0)}L"
            absVal >= 1000.0 -> "${sign}₹${String.format(Locale.US, "%.1f", absVal / 1000.0)}K"
            else -> "${sign}₹${fmtMoney(absVal)}"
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

    private fun safeString(doc: DocumentSnapshot, vararg keys: String): String {
        for (k in keys) {
            val s = doc.getString(k)?.trim()
            if (!s.isNullOrEmpty()) return s
        }
        return ""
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

    private fun makeFieldLabel(label: String, required: Boolean = false): TextView {
        return TextView(this).apply {
            text = if (required) "$label *" else label
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textDark)
            setPadding(0, 0, 0, dp(6))
        }
    }

    private fun makeInputBox(
        hintText: String,
        inputTypeFlags: Int,
        prefixRupee: Boolean = false,
        multiline: Boolean = false
    ): EditText {
        return EditText(this).apply {
            hint = if (prefixRupee) "₹ $hintText" else hintText
            inputType = inputTypeFlags
            textSize = 14f
            setTextColor(textDark)
            setHintTextColor(textMuted)
            background = roundBg(cardWhite, 12, borderGray, 1)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            if (multiline) {
                minLines = 3
                gravity = Gravity.TOP or Gravity.START
            } else {
                minHeight = dp(48)
                gravity = Gravity.CENTER_VERTICAL
            }
        }
    }

    private fun addLabeledInput(
        parent: LinearLayout,
        label: String,
        input: EditText,
        bottomMarginDp: Int = 14
    ) {
        val block = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(bottomMarginDp)
            }
        }
        block.addView(makeFieldLabel(label))
        block.addView(input)
        parent.addView(block)
    }

    private fun buildUi() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(pageBg)
            clipToPadding = false
            setPadding(dp(12), dp(12), dp(12), dp(28))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(root)

        // 1. DARK NAVY SUMMARY CARD
        val summaryCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(navyDark, 18)
            setPadding(dp(16), dp(16), dp(16), dp(16))
            elevation = dp(4).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(14)
            }
        }

        val topSummaryHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topSummaryHeader.addView(TextView(this).apply {
            text = "Supplier Master"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        topSummaryHeader.addView(TextView(this).apply {
            text = "Active"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(greenSoftBg)
            background = roundBg(greenSoftText, 10)
            setPadding(dp(10), dp(4), dp(10), dp(4))
        })
        summaryCard.addView(topSummaryHeader)

        tvTotalSuppliers = TextView(this).apply {
            text = "0 Suppliers"
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(8), 0, dp(12))
        }
        summaryCard.addView(tvTotalSuppliers)

        val statsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val activeBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(navyCard, 12)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
        }
        activeBox.addView(TextView(this).apply {
            text = "Active"
            textSize = 12f
            setTextColor(Color.parseColor("#CBD5E1"))
        })
        tvActiveSuppliers = TextView(this).apply {
            text = "0"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(4), 0, 0)
        }
        activeBox.addView(tvActiveSuppliers)

        val outstandingBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(navyCard, 12)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(6)
            }
        }
        outstandingBox.addView(TextView(this).apply {
            text = "Outstanding"
            textSize = 12f
            setTextColor(Color.parseColor("#CBD5E1"))
        })
        tvTotalOutstanding = TextView(this).apply {
            text = "₹0.00"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(4), 0, 0)
        }
        outstandingBox.addView(tvTotalOutstanding)

        statsRow.addView(activeBox)
        statsRow.addView(outstandingBox)
        summaryCard.addView(statsRow)
        root.addView(summaryCard)

        // 2. SUPPLIER DETAILS FORM CARD
        val formCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 18, borderGray, 1)
            setPadding(dp(16), dp(16), dp(16), dp(16))
            elevation = dp(2).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(14)
            }
        }

        val formHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(14)
            }
        }
        formHeader.addView(TextView(this).apply {
            text = "Supplier Details"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textDark)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        tvFormModeBadge = TextView(this).apply {
            text = "New Entry"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1D4ED8"))
            background = roundBg(Color.parseColor("#DBEAFE"), 10)
            setPadding(dp(10), dp(5), dp(10), dp(5))
        }
        formHeader.addView(tvFormModeBadge)
        formCard.addView(formHeader)

        etSupplierName = makeInputBox(
            "Enter supplier name",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        )
        addLabeledInput(formCard, "Supplier Name *", etSupplierName)

        etMobileNumber = makeInputBox(
            "10 digit mobile number",
            InputType.TYPE_CLASS_PHONE
        )
        addLabeledInput(formCard, "Mobile Number", etMobileNumber)

        etShopName = makeInputBox(
            "Enter shop name",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        )
        addLabeledInput(formCard, "Shop / Business Name", etShopName)

        etAddress = makeInputBox(
            "Enter supplier address",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            multiline = true
        )
        addLabeledInput(formCard, "Address", etAddress)

        etOpeningBalance = makeInputBox(
            "0.00",
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL,
            prefixRupee = true
        )
        addLabeledInput(formCard, "Opening Balance", etOpeningBalance)

        etCreditLimit = makeInputBox(
            "0.00",
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL,
            prefixRupee = true
        )
        addLabeledInput(formCard, "Credit Limit", etCreditLimit, bottomMarginDp = 16)

        btnSaveSupplier = Button(this).apply {
            text = "Save Supplier"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBg(greenPrimary, 12)
            minHeight = dp(50)
            setOnClickListener { saveOrUpdateSupplier() }
        }
        formCard.addView(btnSaveSupplier)

        btnCancelEdit = Button(this).apply {
            text = "Cancel Edit"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textDark)
            background = roundBg(pageBg, 10, borderGray, 1)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
            setOnClickListener { clearForm() }
        }
        formCard.addView(btnCancelEdit)

        root.addView(formCard)

        // 3. SUPPLIER LIST CARD
        val listCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 18, borderGray, 1)
            setPadding(dp(16), dp(16), dp(16), dp(16))
            elevation = dp(2).toFloat()
        }

        listCard.addView(TextView(this).apply {
            text = "Supplier List"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textDark)
            setPadding(0, 0, 0, dp(12))
        })

        etSearchSupplier = makeInputBox(
            "🔍 Search supplier name / mobile",
            InputType.TYPE_CLASS_TEXT
        ).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(12)
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    renderSupplierList(s?.toString() ?: "")
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        listCard.addView(etSearchSupplier)

        llSupplierListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        listCard.addView(llSupplierListContainer)

        root.addView(listCard)
        setContentView(scroll)
    }

    private fun loadSuppliersFromFirestore() {
        db.collection("suppliers")
            .get()
            .addOnSuccessListener { snap ->
                allSuppliers.clear()
                var totalOut = 0.0
                var activeCount = 0

                for (doc in snap.documents) {
                    val name = safeString(doc, "name", "supplierName")
                    if (name.isEmpty()) continue

                    val phone = safeString(doc, "phone", "mobile", "contact", "phoneNumber")
                    val shop = safeString(doc, "shopName", "businessName", "shop")
                    val addr = safeString(doc, "address", "area", "address1")
                    val opBal = safeDouble(doc, "openingBalance", "opbal", "opBal")
                    val creditLim = safeDouble(doc, "creditLimit")
                    val outBal = safeDouble(doc, "outstanding", "balance", "closingBalance").let {
                        if (abs(it) > 0.0) it else opBal
                    }
                    val active = doc.getBoolean("active") ?: true

                    if (active) activeCount++
                    totalOut += outBal

                    allSuppliers.add(
                        SupplierRecord(
                            id = doc.id,
                            name = name,
                            phone = phone,
                            shopName = shop,
                            address = addr,
                            openingBalance = opBal,
                            creditLimit = creditLim,
                            outstanding = outBal,
                            isActive = active
                        )
                    )
                }

                allSuppliers.sortBy { it.name.lowercase(Locale.getDefault()) }

                tvTotalSuppliers.text = "${allSuppliers.size} Suppliers"
                tvActiveSuppliers.text = activeCount.toString()
                tvTotalOutstanding.text = fmtCompactRupees(totalOut)

                renderSupplierList(etSearchSupplier.text.toString())
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Failed to load suppliers: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun renderSupplierList(queryRaw: String) {
        llSupplierListContainer.removeAllViews()
        val q = queryRaw.trim().lowercase(Locale.getDefault())

        val matches = if (q.isEmpty()) {
            allSuppliers
        } else {
            allSuppliers.filter { item ->
                item.name.lowercase(Locale.getDefault()).contains(q) ||
                    item.phone.lowercase(Locale.getDefault()).contains(q) ||
                    item.shopName.lowercase(Locale.getDefault()).contains(q) ||
                    item.address.lowercase(Locale.getDefault()).contains(q)
            }
        }

        if (matches.isEmpty()) {
            llSupplierListContainer.addView(TextView(this).apply {
                text = "No matching suppliers found."
                textSize = 13f
                setTextColor(textMuted)
                setPadding(dp(4), dp(12), dp(4), dp(12))
            })
            return
        }

        matches.forEachIndexed { idx, sup ->
            val itemCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(10), 0, dp(12))
                setOnClickListener { startEditingSupplier(sup) }
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            topRow.addView(TextView(this).apply {
                text = sup.name
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setTextColor(textDark)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            topRow.addView(TextView(this).apply {
                text = if (sup.isActive) "Active" else "Inactive"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (sup.isActive) greenSoftText else textMuted)
                background = roundBg(if (sup.isActive) greenSoftBg else pageBg, 10)
                setPadding(dp(10), dp(4), dp(10), dp(4))
            })
            itemCard.addView(topRow)

            val subMeta = buildString {
                if (sup.phone.isNotEmpty()) append(sup.phone)
                if (sup.shopName.isNotEmpty()) {
                    if (isNotEmpty()) append(" • ")
                    append(sup.shopName)
                }
                if (sup.address.isNotEmpty()) {
                    if (isNotEmpty()) append(" • ")
                    append(sup.address)
                }
            }
            if (subMeta.isNotEmpty()) {
                itemCard.addView(TextView(this).apply {
                    text = subMeta
                    textSize = 12.5f
                    setTextColor(textMuted)
                    setPadding(0, dp(4), 0, dp(8))
                })
            }

            val bottomRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            bottomRow.addView(TextView(this).apply {
                text = "Outstanding"
                textSize = 13.5f
                setTextColor(textMuted)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            bottomRow.addView(TextView(this).apply {
                text = "₹${fmtMoney(sup.outstanding)}"
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(textDark)
            })
            itemCard.addView(bottomRow)

            llSupplierListContainer.addView(itemCard)

            if (idx < matches.lastIndex) {
                llSupplierListContainer.addView(View(this).apply {
                    setBackgroundColor(Color.parseColor("#E2E8F0"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(1)
                    )
                })
            }
        }
    }

    private fun startEditingSupplier(sup: SupplierRecord) {
        editingDocId = sup.id
        tvFormModeBadge.text = "Editing"
        btnSaveSupplier.text = "Update Supplier"
        btnCancelEdit.visibility = View.VISIBLE

        etSupplierName.setText(sup.name)
        etMobileNumber.setText(sup.phone)
        etShopName.setText(sup.shopName)
        etAddress.setText(sup.address)
        etOpeningBalance.setText(if (abs(sup.openingBalance) < 0.005) "" else fmtMoney(sup.openingBalance))
        etCreditLimit.setText(if (abs(sup.creditLimit) < 0.005) "" else fmtMoney(sup.creditLimit))
    }

    private fun clearForm() {
        editingDocId = null
        tvFormModeBadge.text = "New Entry"
        btnSaveSupplier.text = "Save Supplier"
        btnCancelEdit.visibility = View.GONE

        etSupplierName.setText("")
        etMobileNumber.setText("")
        etShopName.setText("")
        etAddress.setText("")
        etOpeningBalance.setText("")
        etCreditLimit.setText("")
    }

    private fun saveOrUpdateSupplier() {
        val name = etSupplierName.text.toString().trim()
        if (name.isEmpty()) {
            Toast.makeText(this, "Please enter Supplier Name", Toast.LENGTH_SHORT).show()
            return
        }

        val phone = etMobileNumber.text.toString().trim()
        val shop = etShopName.text.toString().trim()
        val address = etAddress.text.toString().trim()
        val opBal = etOpeningBalance.text.toString().trim().toDoubleOrNull() ?: 0.0
        val creditLimit = etCreditLimit.text.toString().trim().toDoubleOrNull() ?: 0.0

        val payload = hashMapOf<String, Any>(
            "name" to name,
            "supplierName" to name,
            "phone" to phone,
            "mobile" to phone,
            "contact" to phone,
            "shopName" to shop,
            "address" to address,
            "openingBalance" to opBal,
            "creditLimit" to creditLimit,
            "active" to true
        )

        val currentId = editingDocId
        if (currentId != null) {
            db.collection("suppliers").document(currentId)
                .update(payload)
                .addOnSuccessListener {
                    Toast.makeText(this, "Updated $name", Toast.LENGTH_SHORT).show()
                    clearForm()
                    loadSuppliersFromFirestore()
                }
                .addOnFailureListener { e ->
                    Toast.makeText(this, "Update failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
        } else {
            payload["outstanding"] = opBal
            payload["createdAt"] = System.currentTimeMillis()
            db.collection("suppliers")
                .add(payload)
                .addOnSuccessListener {
                    Toast.makeText(this, "Saved $name", Toast.LENGTH_SHORT).show()
                    clearForm()
                    loadSuppliersFromFirestore()
                }
                .addOnFailureListener { e ->
                    Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
        }
    }
}
