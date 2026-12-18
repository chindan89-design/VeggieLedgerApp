package com.shop.veggieledger

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class OnionStockInwardActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var etDate: EditText
    private lateinit var spSupplier: Spinner
    private lateinit var etLotNo: EditText
    private lateinit var etBags: EditText
    private lateinit var etKgs: EditText

    // Optional Transport / Origin fields
    private lateinit var etLorryNo: EditText
    private lateinit var etDriverName: EditText
    private lateinit var etDriverPhone: EditText
    private lateinit var etArea: EditText

    private lateinit var listContainer: LinearLayout
    private val supplierList = ArrayList<String>()
    private var selectedDateStr = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = "Onion Stock Inward"

        val cal = Calendar.getInstance()
        selectedDateStr = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(cal.time)

        buildUi(cal)
        loadSuppliers()
        loadPendingInwards()
    }

    override fun onResume() {
        super.onResume()
        loadSuppliers()
        loadPendingInwards()
    }

    private fun cardBg(): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(Color.WHITE)
        setStroke(2, Color.parseColor("#CBD5E1"))
        cornerRadius = 12f
    }

    private fun label(txt: String, bold: Boolean = true): TextView = TextView(this).apply {
        text = txt
        textSize = 13f
        setTextColor(Color.parseColor("#1E293B"))
        if (bold) setTypeface(null, Typeface.BOLD)
        setPadding(0, 10, 0, 4)
    }

    private fun input(hintText: String, inputTypeFlag: Int = InputType.TYPE_CLASS_TEXT): EditText =
        EditText(this).apply {
            hint = hintText
            inputType = inputTypeFlag
            setBackgroundResource(android.R.drawable.edit_text)
            textSize = 14f
        }

    private fun buildUi(cal: Calendar) {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#ECEFF1"))
            setPadding(16, 16, 16, 24)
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
            text = "1. ONION STOCK INWARD ENTRY"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#B45309"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 10)
        })

        formCard.addView(label("Date *"))
        etDate = input("Select Date").apply {
            setText(selectedDateStr)
            isFocusable = false
            isClickable = true
            setOnClickListener {
                DatePickerDialog(this@OnionStockInwardActivity, { _, y, m, d ->
                    cal.set(y, m, d)
                    selectedDateStr = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(cal.time)
                    setText(selectedDateStr)
                }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
            }
        }
        formCard.addView(etDate)

        formCard.addView(label("Onion Supplier / Party Name *"))
        spSupplier = Spinner(this).apply {
            setBackgroundResource(android.R.drawable.btn_dropdown)
        }
        formCard.addView(spSupplier)

        formCard.addView(label("Lot No *"))
        etLotNo = input("Enter Lot No")
        formCard.addView(etLotNo)

        val rowBagKg = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 2f
        }
        val colBag = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, 8, 0)
            }
        }
        colBag.addView(label("Total Bags *"))
        etBags = input("Bags", InputType.TYPE_CLASS_NUMBER)
        colBag.addView(etBags)

        val colKg = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(8, 0, 0, 0)
            }
        }
        colKg.addView(label("Total KG *"))
        etKgs = input("KG", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        colKg.addView(etKgs)

        rowBagKg.addView(colBag)
        rowBagKg.addView(colKg)
        formCard.addView(rowBagKg)

        // Optional Transport / Area Details
        formCard.addView(TextView(this).apply {
            text = "Transport & Origin Details (Optional)"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#64748B"))
            setPadding(0, 14, 0, 2)
        })

        etLorryNo = input("Lorry No (Optional)")
        etDriverName = input("Driver Name (Optional)")
        etDriverPhone = input("Driver Phone (Optional)", InputType.TYPE_CLASS_PHONE)
        etArea = input("Area / Origin (e.g. Nagari, Odisha, AP)")

        formCard.addView(etLorryNo)
        formCard.addView(etDriverName)
        formCard.addView(etDriverPhone)
        formCard.addView(etArea)

        val btnSave = Button(this).apply {
            text = "SAVE STOCK INWARD"
            setBackgroundColor(Color.parseColor("#1B5E20"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 16, 0, 8) }
            setOnClickListener { saveInward() }
        }
        formCard.addView(btnSave)

        val btnGoPurchase = Button(this).apply {
            text = "GO TO ONION PURCHASE / COMMISSION →"
            setBackgroundColor(Color.parseColor("#0284C7"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            setOnClickListener {
                startActivity(Intent(this@OnionStockInwardActivity, OnionPurchaseActivity::class.java))
            }
        }
        formCard.addView(btnGoPurchase)

        main.addView(formCard)

        // Pending List Header
        main.addView(TextView(this).apply {
            text = "PENDING STOCK INWARDS (NOT YET BILLED)"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            setPadding(4, 20, 4, 8)
        })

        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        main.addView(listContainer)

        setContentView(scroll)
    }

    private fun loadSuppliers() {
        db.collection("suppliers").get().addOnSuccessListener { snap ->
            supplierList.clear()
            for (d in snap) {
                val cat = d.getString("category")?.trim().orEmpty()
                // Onion எனக் குறிப்பிட்ட சப்ளையர்கள் மட்டும்
                if (!cat.equals("ONION", ignoreCase = true)) continue
                val nm = d.getString("name") ?: d.getString("supplierName") ?: continue
                if (nm.isNotBlank() && !supplierList.contains(nm)) supplierList.add(nm)
            }
            supplierList.sort()
            if (supplierList.isEmpty()) {
                supplierList.add("No Onion Suppliers")
            }
            spSupplier.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, supplierList)
        }.addOnFailureListener {
            Toast.makeText(this, "Error loading suppliers: ${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveInward() {
        val supplier = spSupplier.selectedItem?.toString()?.trim().orEmpty()
        val lotNo = etLotNo.text.toString().trim()
        val bags = etBags.text.toString().trim().toIntOrNull() ?: 0
        val kgs = etKgs.text.toString().trim().toDoubleOrNull() ?: 0.0

        if (supplier.isEmpty() || supplier == "No Onion Suppliers") {
            Toast.makeText(this, "First add an ONION supplier in Supplier Master!", Toast.LENGTH_SHORT).show()
            return
        }
        if (lotNo.isEmpty() || bags <= 0 || kgs <= 0.0) {
            Toast.makeText(this, "Enter Lot No, Bags & KG!", Toast.LENGTH_SHORT).show()
            return
        }

        val data = hashMapOf<String, Any?>(
            "date" to selectedDateStr,
            "itemName" to "Onion",
            "supplierName" to supplier,
            "lotNo" to lotNo,
            "totalBags" to bags,
            "totalKgs" to kgs,
            "lorryNo" to etLorryNo.text.toString().trim().ifEmpty { null },
            "driverName" to etDriverName.text.toString().trim().ifEmpty { null },
            "driverPhone" to etDriverPhone.text.toString().trim().ifEmpty { null },
            "area" to etArea.text.toString().trim().ifEmpty { null },
            "status" to "PENDING",
            "createdAt" to System.currentTimeMillis()
        )

        db.collection("onion_inwards").add(data).addOnSuccessListener { docRef ->
            // Add to stock_batches immediately so sales can start right away
            val stockBatch = hashMapOf(
                "stockId" to "ONION-$lotNo",
                "inwardId" to docRef.id,
                "date" to selectedDateStr,
                "itemName" to "Onion",
                "supplierName" to supplier,
                "lotNo" to lotNo,
                "bags" to bags,
                "availableBags" to bags,
                "kgs" to kgs,
                "availableKgs" to kgs,
                "createdAt" to System.currentTimeMillis()
            )
            db.collection("stock_batches").add(stockBatch)

            Toast.makeText(this, "Stock Inward Saved! Lot: $lotNo", Toast.LENGTH_SHORT).show()
            etLotNo.text.clear()
            etBags.text.clear()
            etKgs.text.clear()
            etLorryNo.text.clear()
            etDriverName.text.clear()
            etDriverPhone.text.clear()
            etArea.text.clear()
            loadPendingInwards()
        }.addOnFailureListener {
            Toast.makeText(this, "Error: ${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadPendingInwards() {
        listContainer.removeAllViews()
        db.collection("onion_inwards").whereEqualTo("status", "PENDING").get().addOnSuccessListener { snap ->
            if (snap.isEmpty) {
                listContainer.addView(TextView(this).apply {
                    text = "No pending stock inwards."
                    setPadding(12, 12, 12, 12)
                    setTextColor(Color.GRAY)
                })
                return@addOnSuccessListener
            }
            for (d in snap) {
                val lot = d.getString("lotNo") ?: "-"
                val sup = d.getString("supplierName") ?: "-"
                val dt = d.getString("date") ?: "-"
                val bags = (d.getLong("totalBags") ?: 0L).toInt()
                val kgs = d.getDouble("totalKgs") ?: 0.0
                val area = d.getString("area")

                val box = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = cardBg()
                    setPadding(14, 12, 14, 12)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { setMargins(0, 0, 0, 10) }
                }
                box.addView(TextView(this).apply {
                    text = "Lot: $lot  |  $sup"
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#B45309"))
                })
                box.addView(TextView(this).apply {
                    text = "Date: $dt  |  Bags: $bags  |  KG: $kgs" + if (!area.isNullOrEmpty()) "  |  Area: $area" else ""
                    textSize = 12.5f
                    setTextColor(Color.parseColor("#334155"))
                    setPadding(0, 4, 0, 8)
                })
                box.addView(Button(this).apply {
                    text = "CREATE BILL FOR THIS LOT"
                    setBackgroundColor(Color.parseColor("#E65100"))
                    setTextColor(Color.WHITE)
                    setTypeface(null, Typeface.BOLD)
                    setOnClickListener {
                        val i = Intent(this@OnionStockInwardActivity, OnionPurchaseActivity::class.java)
                        i.putExtra("INWARD_ID", d.id)
                        startActivity(i)
                    }
                })
                listContainer.addView(box)
            }
        }
    }
}
