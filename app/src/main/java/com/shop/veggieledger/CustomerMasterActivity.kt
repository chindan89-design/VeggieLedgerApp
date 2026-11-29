package com.shop.veggieledger

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.roundToLong

class CustomerMasterActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var etSearch: EditText
    private lateinit var tvCountSummary: TextView
    private lateinit var listContainer: LinearLayout

    private val allCustomers = ArrayList<CustomerItem>()
    private val groupOptions = listOf("Group A", "Group B", "Group C", "Group D")

    data class CustomerItem(
        val docId: String,
        val name: String,
        val phone: String,
        val group: String,
        val area: String,
        val opBal: Double
    )

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = result.data?.data
            if (uri != null) {
                syncPhonesFromFile(uri)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = "Customer Master"
        buildUi()
        loadCustomers()
    }

    private fun fmt(v: Double): String {
        return if (abs(v) < 0.005) "0.00" else String.format(Locale.getDefault(), "%.2f", v)
    }

    private fun safeDouble(doc: DocumentSnapshot, field: String): Double {
        val raw = doc.get(field) ?: return 0.0
        return when (raw) {
            is Number -> raw.toDouble()
            is String -> raw.trim().replace(",", "").toDoubleOrNull() ?: 0.0
            else -> 0.0
        }
    }

    private fun keepPhoneAsText(raw: Any?): String {
        if (raw == null) return ""
        return when (raw) {
            is Number -> {
                val d = raw.toDouble()
                if (d == 0.0 || d == 1.0 || d == 2.0 || d == -1.0) "" else d.roundToLong().toString()
            }
            is String -> {
                val s = raw.trim()
                if (s.isEmpty() || s.equals("nan", true) || s == "-" || s == "0" || s == "1" || s == "2" || s == "-1") {
                    ""
                } else {
                    val asDouble = s.toDoubleOrNull()
                    if (asDouble != null && (s.contains("e", true) || s.endsWith(".0"))) {
                        asDouble.roundToLong().toString()
                    } else {
                        s.filter { it.isDigit() }
                    }
                }
            }
            else -> ""
        }
    }

    private fun buildUi() {
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.parseColor("#ECEFF1"))
        scroll.setPadding(16, 16, 16, 16)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        scroll.addView(root)

        val topCard = LinearLayout(this)
        topCard.orientation = LinearLayout.VERTICAL
        topCard.setBackgroundColor(Color.WHITE)
        topCard.setPadding(16, 16, 16, 16)
        val topLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        topLp.setMargins(0, 0, 0, 12)
        topCard.layoutParams = topLp

        val title = TextView(this)
        title.text = "CUSTOMER MASTER"
        title.textSize = 18f
        title.setTypeface(null, Typeface.BOLD)
        title.setTextColor(Color.parseColor("#1B5E20"))
        title.gravity = Gravity.CENTER
        title.setPadding(0, 0, 0, 10)
        topCard.addView(title)

        etSearch = EditText(this)
        etSearch.hint = "Search by customer name or phone..."
        etSearch.textSize = 13.5f
        etSearch.setTextColor(Color.BLACK)
        etSearch.setBackgroundResource(android.R.drawable.edit_text)
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderFilteredList(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        topCard.addView(etSearch)

        val btnRow = LinearLayout(this)
        btnRow.orientation = LinearLayout.HORIZONTAL
        btnRow.weightSum = 2f
        val rowLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        rowLp.setMargins(0, 10, 0, 0)
        btnRow.layoutParams = rowLp

        val btnAdd = Button(this)
        btnAdd.text = "+ ADD CUSTOMER"
        btnAdd.setBackgroundColor(Color.parseColor("#1B5E20"))
        btnAdd.setTextColor(Color.WHITE)
        btnAdd.setTypeface(null, Typeface.BOLD)
        btnAdd.textSize = 12f
        val lpAdd = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        lpAdd.setMargins(0, 0, 5, 0)
        btnAdd.layoutParams = lpAdd
        btnAdd.setOnClickListener { showCustomerDialog(null) }

        val btnSync = Button(this)
        btnSync.text = "SYNC PHONES (TEXT)"
        btnSync.setBackgroundColor(Color.parseColor("#1565C0"))
        btnSync.setTextColor(Color.WHITE)
        btnSync.setTypeface(null, Typeface.BOLD)
        btnSync.textSize = 12f
        val lpSync = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        lpSync.setMargins(5, 0, 0, 0)
        btnSync.layoutParams = lpSync
        btnSync.setOnClickListener { openPhoneFilePicker() }

        btnRow.addView(btnAdd)
        btnRow.addView(btnSync)
        topCard.addView(btnRow)

        tvCountSummary = TextView(this)
        tvCountSummary.text = "Loading customers..."
        tvCountSummary.textSize = 12.5f
        tvCountSummary.setTypeface(null, Typeface.BOLD)
        tvCountSummary.setTextColor(Color.parseColor("#37474F"))
        tvCountSummary.setPadding(4, 10, 4, 0)
        topCard.addView(tvCountSummary)

        root.addView(topCard)

        listContainer = LinearLayout(this)
        listContainer.orientation = LinearLayout.VERTICAL
        root.addView(listContainer)

        setContentView(scroll)
    }

    private fun loadCustomers() {
        tvCountSummary.text = "Loading customers from Firestore..."
        db.collection("customers").get().addOnSuccessListener { snap ->
            allCustomers.clear()
            for (doc in snap.documents) {
                val name = (doc.getString("name") ?: doc.getString("customerName") ?: "").trim()
                if (name.isEmpty()) continue
                val phoneText = keepPhoneAsText(doc.get("phone") ?: doc.get("contact") ?: doc.get("contactNo"))
                val group = (doc.getString("group") ?: "Group A").trim().ifEmpty { "Group A" }
                val area = (doc.getString("area") ?: "").trim()
                val opBal = safeDouble(doc, "opbal").let {
                    if (abs(it) > 0.005) it else safeDouble(doc, "openingBalance")
                }
                allCustomers.add(CustomerItem(doc.id, name, phoneText, group, area, opBal))
            }
            allCustomers.sortBy { it.name.lowercase(Locale.getDefault()) }
            renderFilteredList(etSearch.text?.toString() ?: "")
        }.addOnFailureListener { e ->
            tvCountSummary.text = "Error loading customers: ${e.message}"
        }
    }

    private fun renderFilteredList(query: String) {
        listContainer.removeAllViews()
        val q = query.trim().lowercase(Locale.getDefault())
        val filtered = if (q.isEmpty()) {
            allCustomers
        } else {
            allCustomers.filter {
                it.name.lowercase(Locale.getDefault()).contains(q) ||
                    it.phone.lowercase(Locale.getDefault()).contains(q) ||
                    it.area.lowercase(Locale.getDefault()).contains(q)
            }
        }

        val withPhone = filtered.count { it.phone.isNotEmpty() }
        tvCountSummary.text = "Customers: ${filtered.size}  |  Phone (Text): $withPhone"

        for (item in filtered) {
            val rowCard = LinearLayout(this)
            rowCard.orientation = LinearLayout.HORIZONTAL
            rowCard.gravity = Gravity.CENTER_VERTICAL
            rowCard.setBackgroundColor(Color.WHITE)
            rowCard.setPadding(14, 12, 14, 12)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 0, 0, 8)
            rowCard.layoutParams = lp

            val infoBox = LinearLayout(this)
            infoBox.orientation = LinearLayout.VERTICAL
            infoBox.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

            val tvName = TextView(this)
            tvName.text = item.name
            tvName.textSize = 14f
            tvName.setTypeface(null, Typeface.BOLD)
            tvName.setTextColor(Color.BLACK)

            val tvSub = TextView(this)
            val phoneDisplay = if (item.phone.isNotEmpty()) item.phone else "No Phone"
            val areaPart = if (item.area.isNotEmpty()) " • ${item.area}" else ""
            tvSub.text = "Phone: $phoneDisplay • ${item.group}$areaPart"
            tvSub.textSize = 12f
            tvSub.setTextColor(if (item.phone.isNotEmpty()) Color.parseColor("#1B5E20") else Color.DKGRAY)

            infoBox.addView(tvName)
            infoBox.addView(tvSub)

            val tvBal = TextView(this)
            tvBal.text = "Rs. ${fmt(item.opBal)}"
            tvBal.textSize = 13f
            tvBal.setTypeface(null, Typeface.BOLD)
            tvBal.setTextColor(Color.parseColor("#C62828"))
            tvBal.gravity = Gravity.END

            rowCard.addView(infoBox)
            rowCard.addView(tvBal)

            rowCard.setOnClickListener { showCustomerDialog(item) }
            listContainer.addView(rowCard)
        }
    }

    private fun showCustomerDialog(existing: CustomerItem?) {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(40, 20, 40, 10)

        val etDlgName = EditText(this).apply {
            hint = "Customer Name"
            setText(existing?.name ?: "")
        }
        val etDlgPhone = EditText(this).apply {
            hint = "Phone Number (Saved as Text)"
            inputType = InputType.TYPE_CLASS_PHONE
            setText(existing?.phone ?: "")
        }
        val etDlgArea = EditText(this).apply {
            hint = "Area"
            setText(existing?.area ?: "")
        }
        val spDlgGroup = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@CustomerMasterActivity,
                android.R.layout.simple_spinner_dropdown_item,
                groupOptions
            )
            val idx = groupOptions.indexOfFirst { it.equals(existing?.group, ignoreCase = true) }
            if (idx >= 0) setSelection(idx)
        }
        val etDlgOpBal = EditText(this).apply {
            hint = "Opening Balance"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
            setText(existing?.opBal?.let { if (abs(it) > 0.005) it.toString() else "0" } ?: "0")
        }

        box.addView(etDlgName)
        box.addView(etDlgPhone)
        box.addView(etDlgArea)
        box.addView(spDlgGroup)
        box.addView(etDlgOpBal)

        AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Add Customer" else "Edit Customer")
            .setView(box)
            .setPositiveButton("SAVE") { _, _ ->
                val name = etDlgName.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(this, "Name required", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val phoneText = keepPhoneAsText(etDlgPhone.text.toString())
                val area = etDlgArea.text.toString().trim()
                val group = spDlgGroup.selectedItem?.toString() ?: "Group A"
                val opBal = etDlgOpBal.text.toString().trim().toDoubleOrNull() ?: 0.0

                val dataMap = hashMapOf<String, Any>(
                    "name" to name,
                    "customerName" to name,
                    "phone" to phoneText,
                    "contact" to phoneText,
                    "contactNo" to phoneText,
                    "area" to area,
                    "group" to group,
                    "opbal" to opBal,
                    "openingBalance" to opBal
                )

                if (existing == null) {
                    dataMap["createdAt"] = System.currentTimeMillis()
                    db.collection("customers").add(dataMap).addOnSuccessListener {
                        Toast.makeText(this, "Customer added", Toast.LENGTH_SHORT).show()
                        loadCustomers()
                    }
                } else {
                    db.collection("customers").document(existing.docId).update(dataMap).addOnSuccessListener {
                        Toast.makeText(this, "Customer updated", Toast.LENGTH_SHORT).show()
                        loadCustomers()
                    }
                }
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }

    private fun openPhoneFilePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf(
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "text/csv",
                    "text/comma-separated-values",
                    "application/csv"
                )
            )
        }
        filePickerLauncher.launch(intent)
    }

    private fun syncPhonesFromFile(uri: Uri) {
        try {
            val fileName = uri.lastPathSegment?.lowercase(Locale.getDefault()) ?: ""
            val rows: List<List<String>> = contentResolver.openInputStream(uri)?.use { input ->
                if (fileName.endsWith(".xlsx")) parseXlsxRows(input) else parseCsvRows(input)
            } ?: emptyList()

            if (rows.size < 2) {
                Toast.makeText(this, "No rows found in file", Toast.LENGTH_SHORT).show()
                return
            }

            val headers = rows[0].map { it.trim().lowercase(Locale.getDefault()) }
            val nameIdx = headers.indexOfFirst { it.contains("name") }.let { if (it >= 0) it else 0 }
            val phoneIdx = headers.indexOfFirst { it.contains("phone") || it.contains("contact") || it.contains("mobile") }
                .let { if (it >= 0) it else 1 }

            val nameToPhone = LinkedHashMap<String, String>()
            for (i in 1 until rows.size) {
                val r = rows[i]
                if (nameIdx >= r.size) continue
                val custName = r[nameIdx].replace("\n", " ").trim()
                if (custName.isEmpty()) continue
                val rawPhone = if (phoneIdx < r.size) r[phoneIdx] else ""
                nameToPhone[custName] = keepPhoneAsText(rawPhone)
            }

            db.collection("customers").get().addOnSuccessListener { snap ->
                val batch = db.batch()
                var count = 0
                for (doc in snap.documents) {
                    val custName = (doc.getString("name") ?: doc.getString("customerName") ?: "").trim()
                    val matched = nameToPhone.entries.firstOrNull { it.key.equals(custName, ignoreCase = true) }
                    val phoneText = matched?.value?.trim()
                        ?: keepPhoneAsText(doc.get("phone") ?: doc.get("contact") ?: doc.get("contactNo"))

                    batch.update(
                        doc.reference,
                        mapOf(
                            "phone" to phoneText,
                            "contact" to phoneText,
                            "contactNo" to phoneText
                        )
                    )
                    count++
                }
                batch.commit().addOnSuccessListener {
                    Toast.makeText(this, "Synced $count customer phones as Text", Toast.LENGTH_LONG).show()
                    loadCustomers()
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Sync error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun parseCsvRows(input: InputStream): List<List<String>> {
        val result = ArrayList<List<String>>()
        val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8))
        var line: String?
        while (reader.readLine().also { line = it } != null) {
            val l = line ?: continue
            if (l.isBlank()) continue
            result.add(l.split(",").map { it.trim().trim('"') })
        }
        return result
    }

    private fun parseXlsxRows(input: InputStream): List<List<String>> {
        val sharedStrings = ArrayList<String>()
        val sheetXmlEntries = LinkedHashMap<String, ByteArray>()

        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name
                if (!entry.isDirectory) {
                    val bytes = zis.readBytes()
                    if (name == "xl/sharedStrings.xml") {
                        sharedStrings.addAll(parseSharedStringsXml(bytes))
                    } else if (name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml")) {
                        sheetXmlEntries[name] = bytes
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val targetSheetBytes = sheetXmlEntries["xl/worksheets/sheet2.xml"]
            ?: sheetXmlEntries.values.firstOrNull()
            ?: return emptyList()

        return parseSheetXml(targetSheetBytes, sharedStrings)
    }

    private fun parseSharedStringsXml(bytes: ByteArray): List<String> {
        val list = ArrayList<String>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(bytes.inputStream(), "UTF-8")

        var inSi = false
        var sb = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "si") {
                        inSi = true
                        sb = StringBuilder()
                    } else if (inSi && parser.name == "t") {
                        sb.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "si") {
                        list.add(sb.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseSheetXml(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = ArrayList<List<String>>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(bytes.inputStream(), "UTF-8")

        var currentRow = ArrayList<String>()
        var cellType = ""
        var cellValue = ""
        var event = parser.eventType

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> currentRow = ArrayList()
                        "c" -> {
                            cellType = parser.getAttributeValue(null, "t") ?: ""
                            cellValue = ""
                        }
                        "v" -> cellValue = parser.nextText()
                        "t" -> cellValue = parser.nextText()
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "c" -> {
                            val resolved = if (cellType == "s") {
                                val idx = cellValue.toIntOrNull() ?: -1
                                if (idx in sharedStrings.indices) sharedStrings[idx] else ""
                            } else {
                                cellValue
                            }
                            currentRow.add(resolved)
                        }
                        "row" -> {
                            if (currentRow.isNotEmpty()) rows.add(currentRow)
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }
}
