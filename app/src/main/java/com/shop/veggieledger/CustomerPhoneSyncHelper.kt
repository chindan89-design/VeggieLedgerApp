package com.shop.veggieledger

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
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

class CustomerPhoneSyncHelper(
    private val activity: AppCompatActivity,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val onSyncComplete: ((Int) -> Unit)? = null
) {

    private var fileLauncher: ActivityResultLauncher<Intent>? = null

    fun registerPicker() {
        fileLauncher = activity.registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val uri: Uri? = result.data?.data
                if (uri != null) {
                    syncPhonesFromFile(uri)
                }
            }
        }
    }

    fun attachButtonTo(parentContainer: ViewGroup): Button {
        val btn = Button(activity).apply {
            text = "SYNC PHONES FROM EXCEL/CSV (TEXT)"
            setBackgroundColor(Color.parseColor("#1565C0"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 12.5f
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 12, 0, 8)
            layoutParams = lp
            setOnClickListener { openFileChooser() }
        }
        parentContainer.addView(btn)
        return btn
    }

    fun openFileChooser() {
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
        val launcher = fileLauncher
        if (launcher != null) {
            launcher.launch(intent)
        } else {
            Toast.makeText(activity, "File picker not registered", Toast.LENGTH_SHORT).show()
        }
    }

    fun keepPhoneAsText(raw: Any?): String {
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

    private fun syncPhonesFromFile(uri: Uri) {
        try {
            val fileName = uri.lastPathSegment?.lowercase(Locale.getDefault()) ?: ""
            val rows: List<List<String>> = activity.contentResolver.openInputStream(uri)?.use { input ->
                if (fileName.endsWith(".xlsx")) {
                    parseXlsxRows(input)
                } else {
                    parseCsvRows(input)
                }
            } ?: emptyList()

            if (rows.size < 2) {
                Toast.makeText(activity, "No customer rows found in file", Toast.LENGTH_SHORT).show()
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

            applyPhonesToFirestore(nameToPhone)
        } catch (e: Exception) {
            Toast.makeText(activity, "Error reading file: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun applyPhonesToFirestore(nameToPhone: Map<String, String>) {
        Toast.makeText(activity, "Updating customer phones as Text...", Toast.LENGTH_SHORT).show()
        db.collection("customers").get().addOnSuccessListener { snap ->
            if (snap.isEmpty) {
                Toast.makeText(activity, "No customers in Firestore", Toast.LENGTH_SHORT).show()
                return@addOnSuccessListener
            }

            val batch = db.batch()
            var count = 0

            for (doc in snap.documents) {
                val custName = (doc.getString("name") ?: doc.getString("customerName") ?: "").trim()
                val matched = nameToPhone.entries.firstOrNull {
                    it.key.equals(custName, ignoreCase = true)
                }
                val phoneText = if (matched != null) {
                    matched.value.trim()
                } else {
                    keepPhoneAsText(doc.get("phone") ?: doc.get("contact") ?: doc.get("contactNo"))
                }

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
                Toast.makeText(activity, "Updated $count customers (Phone as Text)", Toast.LENGTH_LONG).show()
                onSyncComplete?.invoke(count)
            }.addOnFailureListener { e ->
                Toast.makeText(activity, "Update failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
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
