package com.shop.veggieledger

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class SupplierMasterActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var rgCategory: RadioGroup
    private lateinit var rbCoconut: RadioButton
    private lateinit var rbOnion: RadioButton
    private lateinit var etSupplierName: EditText
    private lateinit var etPhone: EditText
    private lateinit var etPlace: EditText
    private lateinit var etOpBal: EditText
    private lateinit var btnSave: Button
    private lateinit var btnCancelEdit: Button
    private lateinit var listContainer: LinearLayout

    // Filter buttons for list view
    private var currentFilter = "ALL" // ALL, COCONUT, ONION
    private var editingDocId: String? = null
    private val allSupplierDocs = ArrayList<DocumentSnapshot>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = "Supplier Master"

        buildUi()
        loadSuppliers()
    }

    private fun cardBg(fill: Int = Color.WHITE, stroke: String = "#CBD5E1"): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            setStroke(2, Color.parseColor(stroke))
            cornerRadius = 12f
        }
    }

    private fun label(txt: String): TextView = TextView(this).apply {
        text = txt
        textSize = 13f
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.parseColor("#1E293B"))
        setPadding(0, 10, 0, 4)
    }

    private fun input(hintText: String, inputTypeFlag: Int = InputType.TYPE_CLASS_TEXT): EditText =
        EditText(this).apply {
            hint = hintText
            inputType = inputTypeFlag
            setBackgroundResource(android.R.drawable.edit_text)
            textSize = 14f
        }

    private fun buildUi() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F1F5F9"))
            setPadding(16, 16, 16, 28)
        }
        val main = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(main)

        // Form Card
        val formCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(18, 16, 18, 18)
        }

        formCard.addView(TextView(this).apply {
            text = "SUPPLIER MASTER ENTRY"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#047857"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 8)
        })

        // Category Radio Group (COCONUT / ONION)
        formCard.addView(label("Supplier Type (Category) *"))
        rgCategory = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            setPadding(0, 4, 0, 6)
        }
        rbCoconut = RadioButton(this).apply {
            id = android.view.View.generateViewId()
            text = "🥥 COCONUT"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            isChecked = true
            setPadding(0, 0, 28, 0)
        }
        rbOnion = RadioButton(this).apply {
            id = android.view.View.generateViewId()
            text = "🧅 ONION"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
        }
        rgCategory.addView(rbCoconut)
        rgCategory.addView(rbOnion)
        formCard.addView(rgCategory)

        formCard.addView(label("Supplier Name *"))
        etSupplierName = input("Enter Supplier Name")
        formCard.addView(etSupplierName)

        formCard.addView(label("Phone Number (Optional)"))
        etPhone = input("Phone Number", InputType.TYPE_CLASS_PHONE)
        formCard.addView(etPhone)

        formCard.addView(label("Place / Area (Optional)"))
        etPlace = input("e.g. Pollachi, Nagari, Odisha")
        formCard.addView(etPlace)

        formCard.addView(label("Opening Balance (Rs.)"))
        etOpBal = input("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        formCard.addView(etOpBal)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 16, 0, 0) }
        }

        btnSave = Button(this).apply {
            text = "SAVE SUPPLIER"
            setBackgroundColor(Color.parseColor("#047857"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { saveSupplier() }
        }
        btnRow.addView(btnSave)

        btnCancelEdit = Button(this).apply {
            text = "CANCEL"
            visibility = android.view.View.GONE
            setBackgroundColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = 10 }
            setOnClickListener { clearForm() }
        }
        btnRow.addView(btnCancelEdit)
        formCard.addView(btnRow)

        main.addView(formCard)

        // Filter Bar for Supplier List
        main.addView(TextView(this).apply {
            text = "SUPPLIER LIST"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            setPadding(4, 20, 4, 8)
        })

        val filterRow = LinearLayout(this).apply {
            orientation = RadioGroup.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 10 }
        }

        fun makeFilterBtn(labelTxt: String, filterKey: String): Button {
            return Button(this).apply {
                text = labelTxt
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setBackgroundColor(
                    when (filterKey) {
                        "COCONUT" -> Color.parseColor("#047857")
                        "ONION" -> Color.parseColor("#B45309")
                        else -> Color.parseColor("#1D4ED8")
                    }
                )
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(4, 0, 4, 0)
                }
                setOnClickListener {
                    currentFilter = filterKey
                    renderSupplierList()
                }
            }
        }

        filterRow.addView(makeFilterBtn("ALL", "ALL"))
        filterRow.addView(makeFilterBtn("🥥 COCONUT", "COCONUT"))
        filterRow.addView(makeFilterBtn("🧅 ONION", "ONION"))
        main.addView(filterRow)

        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        main.addView(listContainer)

        setContentView(scroll)
    }

    private fun saveSupplier() {
        val name = etSupplierName.text.toString().trim()
        if (name.isEmpty()) {
            Toast.makeText(this, "Enter Supplier Name!", Toast.LENGTH_SHORT).show()
            return
        }

        val category = if (rbOnion.isChecked) "ONION" else "COCONUT"
        val phone = etPhone.text.toString().trim()
        val place = etPlace.text.toString().trim()
        val opBal = etOpBal.text.toString().trim().toDoubleOrNull() ?: 0.0

        val data = hashMapOf<String, Any>(
            "name" to name,
            "supplierName" to name,
            "category" to category,
            "phone" to phone,
            "place" to place,
            "opbal" to opBal,
            "openingBalance" to opBal,
            "updatedAt" to System.currentTimeMillis()
        )

        val docId = editingDocId
        if (docId == null) {
            data["createdAt"] = System.currentTimeMillis()
            db.collection("suppliers").add(data)
                .addOnSuccessListener {
                    Toast.makeText(this, "Supplier Added ($category)!", Toast.LENGTH_SHORT).show()
                    clearForm()
                    loadSuppliers()
                }
                .addOnFailureListener { e ->
                    Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
        } else {
            db.collection("suppliers").document(docId).update(data)
                .addOnSuccessListener {
                    Toast.makeText(this, "Supplier Updated ($category)!", Toast.LENGTH_SHORT).show()
                    clearForm()
                    loadSuppliers()
                }
                .addOnFailureListener { e ->
                    Toast.makeText(this, "Update Error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
        }
    }

    private fun clearForm() {
        editingDocId = null
        rbCoconut.isChecked = true
        etSupplierName.text.clear()
        etPhone.text.clear()
        etPlace.text.clear()
        etOpBal.text.clear()
        btnSave.text = "SAVE SUPPLIER"
        btnCancelEdit.visibility = android.view.View.GONE
    }

    private fun loadSuppliers() {
        db.collection("suppliers").get()
            .addOnSuccessListener { snap ->
                allSupplierDocs.clear()
                allSupplierDocs.addAll(snap.documents)
                allSupplierDocs.sortBy {
                    (it.getString("name") ?: it.getString("supplierName") ?: "").lowercase(Locale.getDefault())
                }
                renderSupplierList()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Load Error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun renderSupplierList() {
        listContainer.removeAllViews()

        val filtered = allSupplierDocs.filter { doc ->
            val cat = doc.getString("category")?.trim()?.uppercase(Locale.getDefault()).orEmpty()
            val effectiveCat = if (cat == "ONION") "ONION" else "COCONUT"
            when (currentFilter) {
                "COCONUT" -> effectiveCat == "COCONUT"
                "ONION" -> effectiveCat == "ONION"
                else -> true
            }
        }

        if (filtered.isEmpty()) {
            listContainer.addView(TextView(this).apply {
                text = "No suppliers found for $currentFilter."
                setPadding(12, 16, 12, 16)
                setTextColor(Color.GRAY)
            })
            return
        }

        for (doc in filtered) {
            val nm = doc.getString("name") ?: doc.getString("supplierName") ?: "-"
            val rawCat = doc.getString("category")?.trim()?.uppercase(Locale.getDefault()).orEmpty()
            val isOnion = rawCat == "ONION"
            val phone = doc.getString("phone").orEmpty()
            val place = doc.getString("place").orEmpty()
            val opBal = doc.getDouble("opbal") ?: doc.getDouble("openingBalance") ?: 0.0

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = cardBg(
                    fill = if (isOnion) Color.parseColor("#FFFBEB") else Color.WHITE,
                    stroke = if (isOnion) "#F59E0B" else "#10B981"
                )
                setPadding(14, 12, 14, 12)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 10) }
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            topRow.addView(TextView(this).apply {
                text = nm
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#0F172A"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            topRow.addView(TextView(this).apply {
                text = if (isOnion) "🧅 ONION" else "🥥 COCONUT"
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setBackgroundColor(if (isOnion) Color.parseColor("#B45309") else Color.parseColor("#047857"))
                setPadding(10, 4, 10, 4)
            })
            card.addView(topRow)

            val details = ArrayList<String>()
            if (phone.isNotEmpty()) details.add("Ph: $phone")
            if (place.isNotEmpty()) details.add("Place: $place")
            details.add("Op.Bal: Rs. ${String.format(Locale.US, "%.2f", opBal)}")

            card.addView(TextView(this).apply {
                text = details.joinToString("  |  ")
                textSize = 12.5f
                setTextColor(Color.parseColor("#475569"))
                setPadding(0, 6, 0, 8)
            })

            val actionRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            actionRow.addView(Button(this).apply {
                text = "EDIT"
                textSize = 12f
                setBackgroundColor(Color.parseColor("#1D4ED8"))
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = 6
                }
                setOnClickListener {
                    editingDocId = doc.id
                    if (isOnion) rbOnion.isChecked = true else rbCoconut.isChecked = true
                    etSupplierName.setText(nm)
                    etPhone.setText(phone)
                    etPlace.setText(place)
                    etOpBal.setText(if (opBal == 0.0) "" else opBal.toString())
                    btnSave.text = "UPDATE SUPPLIER"
                    btnCancelEdit.visibility = android.view.View.VISIBLE
                }
            })

            actionRow.addView(Button(this).apply {
                text = "DELETE"
                textSize = 12f
                setBackgroundColor(Color.parseColor("#B91C1C"))
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = 6
                }
                setOnClickListener {
                    AlertDialog.Builder(this@SupplierMasterActivity)
                        .setTitle("Delete Supplier")
                        .setMessage("Delete '$nm'?")
                        .setPositiveButton("DELETE") { _, _ ->
                            db.collection("suppliers").document(doc.id).delete()
                                .addOnSuccessListener {
                                    Toast.makeText(this@SupplierMasterActivity, "Deleted!", Toast.LENGTH_SHORT).show()
                                    loadSuppliers()
                                }
                        }
                        .setNegativeButton("CANCEL", null)
                        .show()
                }
            })

            card.addView(actionRow)
            listContainer.addView(card)
        }
    }
}
