package com.shop.veggieledger

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.FirebaseFirestore
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.roundToLong

class CustomerPhoneSyncActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var tvStatus: TextView
    private lateinit var tvPreview: TextView
    private lateinit var btnPickFile: Button
    private lateinit var btnConvertExistingOnly: Button
    private lateinit var btnApplyFileUpdate: Button

    private val parsedNameToPhone = LinkedHashMap<String, String>()

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = result.data?.data
            if (uri != null) {
                parseSelectedFile(uri)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = "Update Customer Phones (Text)"
        buildUi()
    }

    private fun buildUi() {
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.parseColor("#ECEFF1"))
        scroll.setPadding(18, 18, 18, 18)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        scroll.addView(root)

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setBackgroundColor(Color.WHITE)
        card.setPadding(20, 20, 20, 20)
        root.addView(card)

        val title = TextView(this)
        title.text = "CUSTOMER PHONE NUMBER TEXT UPDATER"
        title.textSize = 17f
        title.setTypeface(null, Typeface.BOLD)
        title.setTextColor(Color.parseColor("#1B5E20"))
        title.gravity = Gravity.CENTER
        title.setPadding(0, 0, 0, 12)
        card.addView(title)

        tvStatus = TextView(this)
        tvStatus.text = "1. Convert existing Firestore phone fields to Text OR\n2. Select Updated_Customers_Phone_Text.xlsx / .csv to update by Name."
        tvStatus.textSize = 13.5f
        tvStatus.setTextColor(Color.DKGRAY)
        tvStatus.setBackgroundColor(Color.parseColor("#F1F8E9"))
        tvStatus.setPadding(14, 14, 14, 14)
        card.addView(tvStatus)

        btnConvertExistingOnly = Button(this)
        btnConvertExistingOnly.text = "CONVERT EXISTING DB PHONES TO TEXT"
        btnConvertExistingOnly.setBackgroundColor(Color.parseColor("#1565C0"))
        btnConvertExistingOnly.setTextColor(Color.WHITE)
        btnConvertExistingOnly.setTypeface(null, Typeface.BOLD)
        val lp1 = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp1.setMargins(0, 14, 0, 0)
        btnConvertExistingOnly.layoutParams = lp1
        btnConvertExistingOnly.setOnClickListener {
            updateCustomerPhonesInFirestore(emptyMap())
        }
        card.addView(btnConvertExistingOnly)

        btnPickFile = Button(this)
        btnPickFile.text = "SELECT EXCEL (.XLSX) OR CSV FILE"
        btnPickFile.setBackgroundColor(Color.parseColor("#2E7D32"))
        btnPickFile.setTextColor(Color.WHITE)
        btnPickFile.setTypeface(null, Typeface.BOLD)
        val lp2 = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp2.setMargins(0, 12, 0, 0)
        btnPickFile.layoutParams = lp2
        btnPickFile.setOnClickListener {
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
        card.addView(btnPickFile)

        btnApplyFileUpdate = Button(this)
        btnApplyFileUpdate.text = "UPDATE FIRESTORE PHONES FROM FILE"
        btnApplyFileUpdate.setBackgroundColor(Color.parseColor("#E65100"))
        btnApplyFileUpdate.setTextColor(Color.WHITE)
        btnApplyFileUpdate.setTypeface(null, Typeface.BOLD)
        btnApplyFileUpdate.isEnabled = false
        val lp3 = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp3.setMargins(0, 12, 0, 0)
        btnApplyFileUpdate.layoutParams = lp3
        btnApplyFileUpdate.setOnClickListener {
            if (parsedNameToPhone.isEmpty()) {
                Toast.makeText(this, "Please select a valid file first", Toast.LENGTH_SHORT).show()
            } else {
                updateCustomerPhonesInFirestore(parsedNameToPhone)
            }
        }
        card.addView(btnApplyFileUpdate)

        tvPreview = TextView(this)
        tvPreview.text = ""
        tvPreview.textSize = 12.5f
        tvPreview.setTextColor(Color.BLACK)
        tvPreview.setPadding(6, 16, 6, 6)
        card.addView(tvPreview)

        setContentView(scroll)
    }

    private fun normalizePhoneToText(raw: Any?): String {
        if (raw == null) return ""
        return when (raw) {
            is Number -> {
                val d = raw.toDouble()
                if (d <= 2.0) "" else d.roundToLong().toString()
            }
            is String -> {
                val s = raw.trim()
                if (s.isEmpty() || s.equals("nan", true) || s == "-" || s == "0" || s == "1" || s == "2" || s == "-1") {
                    ""
                } else {
                    val asDouble = s.toDoubleOrNull()
                    if (asDouble != null && (s.contains("e", true) || s.endsWith(".0"))) {
                        if (asDouble <= 2.0) "" else asDouble.roundToLong().toString()
                    } else {
                        val digits = s.filter { it.isDigit() }
                        if (digits.length < 6) "" else digits
                    }
                }
            }
            else -> ""
        }
    }

    private fun parseSelectedFile(uri: Uri) {
        try {
            val fileName = uri.lastPathSegment?.lowercase(Locale.getDefault()) ?: ""
            val rows: List<List<String>> = contentResolver.openInputStream(uri)?.use { input ->
                if (fileName.endsWith(".xlsx")) {
                    parseXlsxRows(input)
                } else {
                    parseCsvRows(input)
                }
            } ?: emptyList()

            if (rows.size < 2) {
                tvStatus.text = "No data rows found in selected file."
                return
            }

            val headers = rows[0].map { it.trim().lowercase(Locale.getDefault()) }
            val nameIdx = headers.indexOfFirst { it.contains("name") }.let { if (it >= 0) it else 0 }
            val phoneIdx = headers.indexOfFirst { it.contains("phone") || it.contains("contact") || it.contains("mobile") }
                .let { if (it >= 0) it else 1 }

            parsedNameToPhone.clear()
            for (i in 1 until rows.size) {
                val r = rows[i]
                if (nameIdx >= r.size) continue
                val custName = r[nameIdx].replace("\n", " ").trim()
                if (custName.isEmpty()) continue
                val rawPhone = if (phoneIdx < r.size) r[phoneIdx] else ""
                val cleanPhone = normalizePhoneToText(rawPhone)
                parsedNameToPhone[custName] = cleanPhone
            }

            val withPhone = parsedNameToPhone.count { it.value.isNotEmpty() }
            tvStatus.text = "Loaded ${parsedNameToPhone.size} customers ($withPhone with phone numbers as Text)."
            btnApplyFileUpdate.isEnabled = parsedNameToPhone.isNotEmpty()

            val previewSb = StringBuilder("Preview (First 15 rows):\n")
            parsedNameToPhone.entries.take(15).forEach { (k, v) ->
                previewSb.append("• $k -> ${if (v.isEmpty()) "(Blank)" else v}\n")
            }
            tvPreview.text = previewSb.toString()

        } catch (e: Exception) {
            tvStatus.text = "File read error: ${e.message}"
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

        // Prefer sheet2 (Name_Phone_Master) if available, otherwise sheet1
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

    private fun updateCustomerPhonesInFirestore(nameToPhoneMap: Map<String, String>) {
        tvStatus.text = "Updating Firestore customers phone numbers to Text..."
        db.collection("customers").get().addOnSuccessListener { snap ->
            if (snap.isEmpty) {
                tvStatus.text = "No customer records found in Firestore."
                return@addOnSuccessListener
            }

            val batch = db.batch()
            var updatedCount = 0

            for (doc in snap.documents) {
                val custName = (doc.getString("name") ?: doc.getString("customerName") ?: "").trim()
                val rawExisting = doc.get("phone") ?: doc.get("contact") ?: doc.get("contactNo")
                val existingAsText = normalizePhoneToText(rawExisting)

                val matchedEntry = nameToPhoneMap.entries.firstOrNull {
                    it.key.equals(custName, ignoreCase = true)
                }

                val finalPhoneText = if (matchedEntry != null) {
                    matchedEntry.value.trim()
                } else {
                    existingAsText
                }

                batch.update(
                    doc.reference,
                    mapOf(
                        "phone" to finalPhoneText,
                        "contact" to finalPhoneText,
                        "contactNo" to finalPhoneText
                    )
                )
                updatedCount++
            }

            batch.commit().addOnSuccessListener {
                tvStatus.text = "Success! Updated $updatedCount customer records in Firestore (Phone stored as Text)."
                Toast.makeText(this, "Updated $updatedCount customers!", Toast.LENGTH_LONG).show()
            }.addOnFailureListener { e ->
                tvStatus.text = "Firestore batch update failed: ${e.message}"
            }
        }.addOnFailureListener { e ->
            tvStatus.text = "Failed to load customers: ${e.message}"
        }
    }
}
