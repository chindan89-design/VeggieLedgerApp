package com.shop.veggieledger

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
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

class CustomerLedgerStatementActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var btnSelectCustomers: Button
    private lateinit var etFromDate: EditText
    private lateinit var etToDate: EditText
    private lateinit var tvSummary: TextView
    private lateinit var listContainer: LinearLayout
    private lateinit var btnSharePdf: Button

    private val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
    private var fromDateStr = ""
    private var toDateStr = ""

    private val customerList = ArrayList<String>()
    private val customerOpBalMap = HashMap<String, Double>()
    private val selectedCustomers = ArrayList<String>()
    private var checkedItems = BooleanArray(0)

    data class LedgerRow(
        val dateStr: String,
        val ymd: Int,
        val customerName: String,
        val particulars: String,
        val debit: Double,  // Sales
        val credit: Double  // Receipts / Cash / GPay / Discount
    )

    private val ledgerRows = ArrayList<LedgerRow>()
    private var openingBalance = 0.0
    private var totalSales = 0.0
    private var totalReceived = 0.0
    private var closingBalance = 0.0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = "Customer Ledger Statement"

        val cal = Calendar.getInstance()
        toDateStr = sdf.format(cal.time)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        fromDateStr = sdf.format(cal.time)

        buildUi()
        loadCustomers()
    }

    private fun cardBg(fill: Int = Color.WHITE, stroke: String = "#CBD5E1"): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            setStroke(2, Color.parseColor(stroke))
            cornerRadius = 12f
        }

    private fun label(txt: String): TextView = TextView(this).apply {
        text = txt
        textSize = 13f
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.parseColor("#1E293B"))
        setPadding(0, 10, 0, 4)
    }

    private fun buildUi() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F1F5F9"))
            setPadding(16, 16, 16, 28)
        }
        val main = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(main)

        // Filter Card
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(18, 16, 18, 18)
        }

        card.addView(TextView(this).apply {
            text = "CUSTOMER LEDGER STATEMENT"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#047857"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 10)
        })

        // Multi-Select Customer Button
        card.addView(label("Select Customers (Multiple) *"))
        btnSelectCustomers = Button(this).apply {
            text = "Select Customers (0 selected) ▾"
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            setTextColor(Color.parseColor("#0F172A"))
            isAllCaps = false
            textSize = 14f
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(24, 18, 24, 18)
            background = cardBg(Color.parseColor("#F8FAFC"), "#94A3B8")
            setOnClickListener { showCustomerMultiSelectDialog() }
        }
        card.addView(btnSelectCustomers)

        // From & To Dates
        val dateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 2f
        }

        val colFrom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, 8, 0)
            }
        }
        colFrom.addView(label("From Date *"))
        etFromDate = EditText(this).apply {
            setText(fromDateStr)
            isFocusable = false
            isClickable = true
            setBackgroundResource(android.R.drawable.edit_text)
            textSize = 14f
            setOnClickListener { pickDate(true) }
        }
        colFrom.addView(etFromDate)

        val colTo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(8, 0, 0, 0)
            }
        }
        colTo.addView(label("To Date *"))
        etToDate = EditText(this).apply {
            setText(toDateStr)
            isFocusable = false
            isClickable = true
            setBackgroundResource(android.R.drawable.edit_text)
            textSize = 14f
            setOnClickListener { pickDate(false) }
        }
        colTo.addView(etToDate)

        dateRow.addView(colFrom)
        dateRow.addView(colTo)
        card.addView(dateRow)

        val btnShow = Button(this).apply {
            text = "SHOW STATEMENT"
            setBackgroundColor(Color.parseColor("#1D4ED8"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 14, 0, 0) }
            setOnClickListener { generateStatement() }
        }
        card.addView(btnShow)

        btnSharePdf = Button(this).apply {
            text = "📄 SHARE PDF ON WHATSAPP"
            setBackgroundColor(Color.parseColor("#0F766E"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            isEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 10, 0, 0) }
            setOnClickListener { sharePdfWhatsApp() }
        }
        card.addView(btnSharePdf)

        main.addView(card)

        // Summary Card
        tvSummary = TextView(this).apply {
            text = "Select one or more customers and tap SHOW STATEMENT."
            textSize = 13f
            setTextColor(Color.parseColor("#0F172A"))
            typeface = Typeface.MONOSPACE
            background = cardBg(Color.parseColor("#FFFBEB"), "#F59E0B")
            setPadding(16, 14, 16, 14)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 14, 0, 12) }
        }
        main.addView(tvSummary)

        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        main.addView(listContainer)

        setContentView(scroll)
    }

    private fun pickDate(isFrom: Boolean) {
        val cal = Calendar.getInstance()
        try {
            val d = sdf.parse(if (isFrom) fromDateStr else toDateStr)
            if (d != null) cal.time = d
        } catch (_: Exception) {}

        DatePickerDialog(this, { _, y, m, d ->
            cal.set(y, m, d)
            val chosen = sdf.format(cal.time)
            if (isFrom) {
                fromDateStr = chosen
                etFromDate.setText(chosen)
            } else {
                toDateStr = chosen
                etToDate.setText(chosen)
            }
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun loadCustomers() {
        db.collection("customers").get().addOnSuccessListener { snap ->
            customerList.clear()
            customerOpBalMap.clear()
            for (d in snap) {
                val nm = d.getString("name") ?: d.getString("customerName") ?: continue
                if (nm.isNotBlank() && !customerList.contains(nm)) {
                    customerList.add(nm)
                    val op = safeDouble(d, "opbal").let {
                        if (it != 0.0) it else safeDouble(d, "openingBalance")
                    }
                    customerOpBalMap[nm] = op
                }
            }
            customerList.sortBy { it.lowercase(Locale.getDefault()) }
            checkedItems = BooleanArray(customerList.size)
        }.addOnFailureListener {
            Toast.makeText(this, "Error loading customers: ${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showCustomerMultiSelectDialog() {
        if (customerList.isEmpty()) {
            Toast.makeText(this, "No customers loaded yet!", Toast.LENGTH_SHORT).show()
            return
        }

        val namesArray = customerList.toTypedArray()
        if (checkedItems.size != namesArray.size) {
            checkedItems = BooleanArray(namesArray.size)
            for (i in namesArray.indices) {
                checkedItems[i] = selectedCustomers.contains(namesArray[i])
            }
        }

        AlertDialog.Builder(this)
            .setTitle("Select Customers")
            .setMultiChoiceItems(namesArray, checkedItems) { _, which, isChecked ->
                checkedItems[which] = isChecked
            }
            .setNeutralButton("SELECT ALL") { _, _ ->
                selectedCustomers.clear()
                selectedCustomers.addAll(customerList)
                checkedItems = BooleanArray(customerList.size) { true }
                updateCustomerBtnText()
            }
            .setNegativeButton("CLEAR") { _, _ ->
                selectedCustomers.clear()
                checkedItems = BooleanArray(customerList.size) { false }
                updateCustomerBtnText()
            }
            .setPositiveButton("OK") { _, _ ->
                selectedCustomers.clear()
                for (i in namesArray.indices) {
                    if (checkedItems[i]) selectedCustomers.add(namesArray[i])
                }
                updateCustomerBtnText()
            }
            .show()
    }

    private fun updateCustomerBtnText() {
        btnSelectCustomers.text = when {
            selectedCustomers.isEmpty() -> "Select Customers (0 selected) ▾"
            selectedCustomers.size == 1 -> "${selectedCustomers[0]} ▾"
            selectedCustomers.size == customerList.size -> "ALL Customers (${selectedCustomers.size}) ▾"
            else -> "${selectedCustomers.size} Customers Selected ▾"
        }
    }

    private fun safeDouble(doc: DocumentSnapshot, field: String): Double {
        val raw = doc.get(field) ?: return 0.0
        return when (raw) {
            is Number -> raw.toDouble()
            is String -> raw.trim().replace(",", "").toDoubleOrNull() ?: 0.0
            else -> 0.0
        }
    }

    private fun safeString(doc: DocumentSnapshot, field: String): String {
        return doc.get(field)?.toString()?.trim().orEmpty()
    }

    private fun dateToYmd(dateStr: String): Int {
        val clean = dateStr.trim().substringBefore(" ")
        val parts = clean.split("-", "/", ".")
        if (parts.size != 3) return -1
        val p0 = parts[0].trim().toIntOrNull() ?: return -1
        val p1 = parts[1].trim().toIntOrNull() ?: return -1
        val p2 = parts[2].trim().toIntOrNull() ?: return -1
        return if (p0 > 1000) {
            (p0 * 10000) + (p1 * 100) + p2
        } else {
            ((if (p2 < 100) 2000 + p2 else p2) * 10000) + (p1 * 100) + p0
        }
    }

    private fun fmt(v: Double): String {
        return if (abs(v) < 0.005) "0.00" else String.format(Locale.US, "%.2f", v)
    }

    private fun generateStatement() {
        if (selectedCustomers.isEmpty()) {
            Toast.makeText(this, "Please select at least 1 customer!", Toast.LENGTH_SHORT).show()
            return
        }

        val fromYmd = dateToYmd(fromDateStr)
        val toYmd = dateToYmd(toDateStr)
        if (fromYmd == -1 || toYmd == -1 || fromYmd > toYmd) {
            Toast.makeText(this, "Select valid From / To dates!", Toast.LENGTH_SHORT).show()
            return
        }

        ledgerRows.clear()
        listContainer.removeAllViews()
        openingBalance = 0.0
        for (c in selectedCustomers) {
            openingBalance += customerOpBalMap[c] ?: 0.0
        }
        totalSales = 0.0
        totalReceived = 0.0
        closingBalance = 0.0

        tvSummary.text = "Loading..."
        btnSharePdf.isEnabled = false

        db.collection("sales").get().addOnSuccessListener { salSnap ->
            for (d in salSnap.documents) {
                val nm = safeString(d, "customerName").ifEmpty { safeString(d, "name") }
                if (selectedCustomers.none { it.equals(nm, ignoreCase = true) }) continue

                val dtStr = safeString(d, "date")
                val ymd = dateToYmd(dtStr)
                if (ymd == -1 || ymd > toYmd) continue

                val saleAmt = safeDouble(d, "grandTotal").let {
                    if (it > 0.0) it else safeDouble(d, "amount")
                }
                val cashPaid = safeDouble(d, "cashAmount") + safeDouble(d, "cash")
                val gpayPaid = safeDouble(d, "gpayAmount") + safeDouble(d, "gpay")
                val disc = safeDouble(d, "discount") + safeDouble(d, "discountAmount")
                val directPaid = cashPaid + gpayPaid

                if (ymd < fromYmd) {
                    openingBalance += (saleAmt - directPaid - disc)
                } else {
                    val item = safeString(d, "itemName").ifEmpty { "Item" }
                    val qty = safeDouble(d, "qtyKgs").let { if (it > 0.0) it else safeDouble(d, "kgs") }
                    val rt = safeDouble(d, "rate")
                    val desc = if (qty > 0.0) "Sale: $item (${fmt(qty)}x${fmt(rt)})" else "Sale: $item"

                    ledgerRows.add(LedgerRow(dtStr, ymd, nm, desc, saleAmt, 0.0))
                    totalSales += saleAmt

                    if (directPaid > 0.0) {
                        ledgerRows.add(LedgerRow(dtStr, ymd, nm, "Paid on Bill", 0.0, directPaid))
                        totalReceived += directPaid
                    }
                    if (disc > 0.0) {
                        ledgerRows.add(LedgerRow(dtStr, ymd, nm, "Discount", 0.0, disc))
                        totalReceived += disc
                    }
                }
            }

            db.collection("receipts").get().addOnSuccessListener { recSnap ->
                for (d in recSnap.documents) {
                    val nm = safeString(d, "customerName").ifEmpty { safeString(d, "name") }
                    if (selectedCustomers.none { it.equals(nm, ignoreCase = true) }) continue

                    val dtStr = safeString(d, "date")
                    val ymd = dateToYmd(dtStr)
                    if (ymd == -1 || ymd > toYmd) continue

                    val amt = safeDouble(d, "amount")
                    val disc = safeDouble(d, "discount") + safeDouble(d, "discountAmount")
                    val mode = safeString(d, "mode").ifEmpty { safeString(d, "paymentMode") }

                    if (ymd < fromYmd) {
                        openingBalance -= (amt + disc)
                    } else {
                        if (amt > 0.0) {
                            val desc = if (mode.isNotEmpty()) "Receipt ($mode)" else "Receipt"
                            ledgerRows.add(LedgerRow(dtStr, ymd, nm, desc, 0.0, amt))
                            totalReceived += amt
                        }
                        if (disc > 0.0) {
                            ledgerRows.add(LedgerRow(dtStr, ymd, nm, "Receipt Discount", 0.0, disc))
                            totalReceived += disc
                        }
                    }
                }

                ledgerRows.sortBy { it.ymd }
                closingBalance = openingBalance + totalSales - totalReceived

                renderSummaryAndList()
                btnSharePdf.isEnabled = true
            }
        }.addOnFailureListener {
            Toast.makeText(this, "Error: ${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderSummaryAndList() {
        val custTitle = if (selectedCustomers.size <= 2) {
            selectedCustomers.joinToString(", ")
        } else {
            "${selectedCustomers.size} Customers"
        }

        tvSummary.text = buildString {
            append("Customers : $custTitle\n")
            append("Period    : $fromDateStr to $toDateStr\n")
            append("-------------------------------\n")
            append("Opening   : Rs. ${fmt(openingBalance)}\n")
            append("Sales (+) : Rs. ${fmt(totalSales)}\n")
            append("Paid (-)  : Rs. ${fmt(totalReceived)}\n")
            append("Closing   : Rs. ${fmt(closingBalance)}")
        }

        listContainer.removeAllViews()
        if (ledgerRows.isEmpty()) {
            listContainer.addView(TextView(this).apply {
                text = "No transactions in this period."
                setPadding(12, 16, 12, 16)
                setTextColor(Color.GRAY)
            })
            return
        }

        for (r in ledgerRows) {
            val isSale = r.debit > 0.0
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = cardBg(Color.WHITE, if (isSale) "#CBD5E1" else "#6EE7B7")
                setPadding(14, 10, 14, 10)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 8) }
            }

            val top = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            top.addView(TextView(this).apply {
                text = "${r.dateStr}  |  ${r.customerName}"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#0F172A"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            top.addView(TextView(this).apply {
                text = if (isSale) "+Rs. ${fmt(r.debit)}" else "-Rs. ${fmt(r.credit)}"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (isSale) Color.parseColor("#1D4ED8") else Color.parseColor("#047857"))
            })
            card.addView(top)

            card.addView(TextView(this).apply {
                text = r.particulars
                textSize = 12f
                setTextColor(Color.parseColor("#475569"))
                setPadding(0, 3, 0, 0)
            })

            listContainer.addView(card)
        }
    }

    private fun sharePdfWhatsApp() {
        try {
            val pdfDoc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = pdfDoc.startPage(pageInfo)
            val canvas = page.canvas

            val titlePaint = Paint().apply {
                textSize = 17f
                isFakeBoldText = true
                color = Color.BLACK
                textAlign = Paint.Align.CENTER
            }
            val subPaint = Paint().apply {
                textSize = 11f
                color = Color.DKGRAY
                textAlign = Paint.Align.CENTER
            }
            val textPaint = Paint().apply {
                textSize = 10f
                color = Color.BLACK
            }
            val boldPaint = Paint().apply {
                textSize = 10.5f
                isFakeBoldText = true
                color = Color.BLACK
            }
            val linePaint = Paint().apply {
                color = Color.GRAY
                strokeWidth = 1f
            }

            var y = 40f
            canvas.drawText("THIRUVENI COCONUTS", 297f, y, titlePaint)
            y += 16f
            canvas.drawText("Customer Ledger Statement ($fromDateStr to $toDateStr)", 297f, y, subPaint)
            y += 22f

            val custLabel = if (selectedCustomers.size <= 3) {
                selectedCustomers.joinToString(", ")
            } else {
                "${selectedCustomers.size} Selected Customers"
            }
            canvas.drawText("Customers: $custLabel", 30f, y, boldPaint)
            y += 10f
            canvas.drawLine(30f, y, 565f, y, linePaint)
            y += 16f

            canvas.drawText("Opening Balance:", 30f, y, boldPaint)
            canvas.drawText("Rs. ${fmt(openingBalance)}", 460f, y, boldPaint)
            y += 12f
            canvas.drawLine(30f, y, 565f, y, linePaint)
            y += 16f

            // Header
            canvas.drawText("Date", 30f, y, boldPaint)
            canvas.drawText("Customer", 95f, y, boldPaint)
            canvas.drawText("Particulars", 220f, y, boldPaint)
            canvas.drawText("Sales (+)", 415f, y, boldPaint)
            canvas.drawText("Paid (-)", 495f, y, boldPaint)
            y += 8f
            canvas.drawLine(30f, y, 565f, y, linePaint)
            y += 14f

            for (r in ledgerRows) {
                if (y > 760f) break
                canvas.drawText(r.dateStr, 30f, y, textPaint)
                canvas.drawText(r.customerName.take(20), 95f, y, textPaint)
                canvas.drawText(r.particulars.take(32), 220f, y, textPaint)
                if (r.debit > 0.0) canvas.drawText(fmt(r.debit), 415f, y, textPaint)
                if (r.credit > 0.0) canvas.drawText(fmt(r.credit), 495f, y, textPaint)
                y += 14f
            }

            y += 8f
            canvas.drawLine(30f, y, 565f, y, linePaint)
            y += 16f

            canvas.drawText("Total Sales:", 330f, y, boldPaint)
            canvas.drawText("Rs. ${fmt(totalSales)}", 460f, y, boldPaint)
            y += 14f
            canvas.drawText("Total Paid / Disc:", 330f, y, boldPaint)
            canvas.drawText("Rs. ${fmt(totalReceived)}", 460f, y, boldPaint)
            y += 16f
            canvas.drawText("CLOSING BALANCE:", 330f, y, boldPaint)
            canvas.drawText("Rs. ${fmt(closingBalance)}", 460f, y, boldPaint)

            pdfDoc.finishPage(page)

            val file = File(cacheDir, "LedgerStatement_${fromDateStr}_to_${toDateStr}.pdf")
            FileOutputStream(file).use { pdfDoc.writeTo(it) }
            pdfDoc.close()

            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                setPackage("com.whatsapp")
            }
            try {
                startActivity(intent)
            } catch (_: Exception) {
                val fallback = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(fallback, "Share Statement PDF"))
            }
        } catch (e: Exception) {
            Toast.makeText(this, "PDF Error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
