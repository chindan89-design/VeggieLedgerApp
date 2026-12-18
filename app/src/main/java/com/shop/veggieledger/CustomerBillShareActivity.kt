package com.shop.veggieledger

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.pdf.PdfDocument
import android.os.Bundle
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
import androidx.core.content.FileProvider
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

class CustomerBillShareActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var etDate: EditText
    private lateinit var spCustomer: Spinner
    private lateinit var tvPreview: TextView
    private lateinit var btnWhatsAppText: Button
    private lateinit var btnWhatsAppPdf: Button

    private val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
    private var selectedDateStr = ""

    private val customerList = ArrayList<String>()
    private val customerOpBalMap = HashMap<String, Double>()

    data class BillItem(
        val itemName: String,
        val qtyInfo: String,
        val amount: Double
    )

    private var currentCustomer = ""
    private var openingBalance = 0.0
    private val billItems = ArrayList<BillItem>()
    private var todaySalesTotal = 0.0
    private var todayPaidCash = 0.0
    private var todayPaidGpay = 0.0
    private var todayReceipts = 0.0
    private var todayDiscount = 0.0
    private var closingBalance = 0.0
    private var formattedTextBill = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = "Thermal Bill (WhatsApp)"

        val cal = Calendar.getInstance()
        selectedDateStr = sdf.format(cal.time)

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

        // Input Card
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(18, 16, 18, 18)
        }

        card.addView(TextView(this).apply {
            text = "THERMAL BILL (WHATSAPP)"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#047857"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 10)
        })

        card.addView(label("Date *"))
        etDate = EditText(this).apply {
            setText(selectedDateStr)
            isFocusable = false
            isClickable = true
            setBackgroundResource(android.R.drawable.edit_text)
            textSize = 14f
            setOnClickListener { pickDate() }
        }
        card.addView(etDate)

        card.addView(label("Customer Name *"))
        spCustomer = Spinner(this).apply {
            setBackgroundResource(android.R.drawable.btn_dropdown)
        }
        card.addView(spCustomer)

        val btnSubmit = Button(this).apply {
            text = "SUBMIT"
            setBackgroundColor(Color.parseColor("#1D4ED8"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 16, 0, 0) }
            setOnClickListener { generateThermalBill() }
        }
        card.addView(btnSubmit)

        main.addView(card)

        // Thermal Receipt Preview Card
        val previewCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg(Color.WHITE, "#334155")
            setPadding(20, 18, 20, 18)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 14, 0, 14) }
        }

        tvPreview = TextView(this).apply {
            text = "Select Date, Customer Name and tap SUBMIT."
            textSize = 12.5f
            setTextColor(Color.BLACK)
            typeface = Typeface.MONOSPACE
            gravity = Gravity.START
        }
        previewCard.addView(tvPreview)
        main.addView(previewCard)

        // Share Buttons
        btnWhatsAppText = Button(this).apply {
            text = "💬 SHARE TEXT ON WHATSAPP"
            setBackgroundColor(Color.parseColor("#16A34A"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            isEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 10) }
            setOnClickListener { shareTextWhatsApp() }
        }
        main.addView(btnWhatsAppText)

        btnWhatsAppPdf = Button(this).apply {
            text = "🧾 SHARE THERMAL PDF ON WHATSAPP"
            setBackgroundColor(Color.parseColor("#0F766E"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            isEnabled = false
            setOnClickListener { shareThermalPdfWhatsApp() }
        }
        main.addView(btnWhatsAppPdf)

        setContentView(scroll)
    }

    private fun pickDate() {
        val cal = Calendar.getInstance()
        try {
            val d = sdf.parse(selectedDateStr)
            if (d != null) cal.time = d
        } catch (_: Exception) {}

        DatePickerDialog(this, { _, y, m, d ->
            cal.set(y, m, d)
            selectedDateStr = sdf.format(cal.time)
            etDate.setText(selectedDateStr)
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
            customerList.sort()
            if (customerList.isEmpty()) customerList.add("No Customers Found")
            spCustomer.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, customerList)
        }.addOnFailureListener {
            Toast.makeText(this, "Error loading customers: ${it.message}", Toast.LENGTH_SHORT).show()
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

    private fun padLine(left: String, right: String, width: Int = 32): String {
        val space = (width - left.length - right.length).coerceAtLeast(1)
        return left + " ".repeat(space) + right
    }

    private fun generateThermalBill() {
        val cust = spCustomer.selectedItem?.toString()?.trim().orEmpty()
        if (cust.isEmpty() || cust == "No Customers Found") {
            Toast.makeText(this, "Select a valid customer!", Toast.LENGTH_SHORT).show()
            return
        }

        val targetYmd = dateToYmd(selectedDateStr)
        if (targetYmd == -1) {
            Toast.makeText(this, "Select a valid date!", Toast.LENGTH_SHORT).show()
            return
        }

        currentCustomer = cust
        openingBalance = customerOpBalMap[cust] ?: 0.0
        billItems.clear()
        todaySalesTotal = 0.0
        todayPaidCash = 0.0
        todayPaidGpay = 0.0
        todayReceipts = 0.0
        todayDiscount = 0.0
        closingBalance = 0.0

        tvPreview.text = "Loading..."
        btnWhatsAppText.isEnabled = false
        btnWhatsAppPdf.isEnabled = false

        db.collection("sales").get().addOnSuccessListener { salSnap ->
            for (d in salSnap.documents) {
                val nm = safeString(d, "customerName").ifEmpty { safeString(d, "name") }
                if (!nm.equals(cust, ignoreCase = true)) continue

                val ymd = dateToYmd(safeString(d, "date"))
                if (ymd == -1 || ymd > targetYmd) continue

                val saleAmt = safeDouble(d, "grandTotal").let {
                    if (it > 0.0) it else safeDouble(d, "amount")
                }
                val cashPaid = safeDouble(d, "cashAmount") + safeDouble(d, "cash")
                val gpayPaid = safeDouble(d, "gpayAmount") + safeDouble(d, "gpay")
                val disc = safeDouble(d, "discount") + safeDouble(d, "discountAmount")
                val directPaid = cashPaid + gpayPaid

                if (ymd < targetYmd) {
                    // Previous days balance
                    openingBalance += (saleAmt - directPaid - disc)
                } else {
                    // Today's sales details
                    val item = safeString(d, "itemName").ifEmpty { "Item" }
                    val qty = safeDouble(d, "qtyKgs").let { if (it > 0.0) it else safeDouble(d, "kgs") }
                    val rt = safeDouble(d, "rate")
                    val qtyTxt = if (qty > 0.0) "${fmt(qty)} x ${fmt(rt)}" else ""

                    billItems.add(BillItem(item, qtyTxt, saleAmt))
                    todaySalesTotal += saleAmt
                    todayPaidCash += cashPaid
                    todayPaidGpay += gpayPaid
                    todayDiscount += disc
                }
            }

            db.collection("receipts").get().addOnSuccessListener { recSnap ->
                for (d in recSnap.documents) {
                    val nm = safeString(d, "customerName").ifEmpty { safeString(d, "name") }
                    if (!nm.equals(cust, ignoreCase = true)) continue

                    val ymd = dateToYmd(safeString(d, "date"))
                    if (ymd == -1 || ymd > targetYmd) continue

                    val amt = safeDouble(d, "amount")
                    val disc = safeDouble(d, "discount") + safeDouble(d, "discountAmount")

                    if (ymd < targetYmd) {
                        openingBalance -= (amt + disc)
                    } else {
                        todayReceipts += amt
                        todayDiscount += disc
                    }
                }

                val totalPaidToday = todayPaidCash + todayPaidGpay + todayReceipts
                closingBalance = openingBalance + todaySalesTotal - totalPaidToday - todayDiscount

                buildFormattedThermalText()
                tvPreview.text = formattedTextBill
                btnWhatsAppText.isEnabled = true
                btnWhatsAppPdf.isEnabled = true
            }
        }.addOnFailureListener {
            Toast.makeText(this, "Error: ${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun buildFormattedThermalText() {
        val sb = StringBuilder()
        val line = "--------------------------------"
        sb.append("      THIRUVENI COCONUTS\n")
        sb.append("         Koyambedu, Ch\n")
        sb.append("$line\n")
        sb.append(padLine("Date: $selectedDateStr", "")).append("\n")
        sb.append("Name: $currentCustomer\n")
        sb.append("$line\n")
        sb.append(padLine("Opening Balance", fmt(openingBalance))).append("\n")
        sb.append("$line\n")

        if (billItems.isNotEmpty()) {
            sb.append("TODAY'S BILL\n")
            for (item in billItems) {
                sb.append(padLine(item.itemName.take(18), fmt(item.amount))).append("\n")
                if (item.qtyInfo.isNotEmpty()) {
                    sb.append("  ${item.qtyInfo}\n")
                }
            }
            sb.append(padLine("Today Total", fmt(todaySalesTotal))).append("\n")
            sb.append("$line\n")
        }

        val totalPay = todayPaidCash + todayPaidGpay + todayReceipts
        if (todayPaidCash > 0.0) {
            sb.append(padLine("Cash Paid", "-${fmt(todayPaidCash)}")).append("\n")
        }
        if (todayPaidGpay > 0.0) {
            sb.append(padLine("GPay Paid", "-${fmt(todayPaidGpay)}")).append("\n")
        }
        if (todayReceipts > 0.0) {
            sb.append(padLine("Receipt", "-${fmt(todayReceipts)}")).append("\n")
        }
        if (totalPay > 0.0) {
            sb.append(padLine("Total Payment", "-${fmt(totalPay)}")).append("\n")
        }
        if (todayDiscount > 0.0) {
            sb.append(padLine("Discount", "-${fmt(todayDiscount)}")).append("\n")
        }

        sb.append("$line\n")
        sb.append(padLine("CLOSING BALANCE", fmt(closingBalance))).append("\n")
        sb.append("$line\n")
        sb.append("           Thank You!\n")

        formattedTextBill = sb.toString()
    }

    private fun shareTextWhatsApp() {
        val textToSend = "```\n$formattedTextBill```"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, textToSend)
            setPackage("com.whatsapp")
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, formattedTextBill)
            }
            startActivity(Intent.createChooser(fallback, "Share Thermal Bill"))
        }
    }

    private fun shareThermalPdfWhatsApp() {
        try {
            // 80mm thermal receipt width ≈ 226pt
            val lines = formattedTextBill.trimEnd().split("\n")
            val lineHeight = 14f
            val pageHeight = (60 + (lines.size * lineHeight)).toInt().coerceAtLeast(220)

            val pdfDoc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(230, pageHeight, 1).create()
            val page = pdfDoc.startPage(pageInfo)
            val canvas = page.canvas

            val paint = Paint().apply {
                typeface = Typeface.MONOSPACE
                textSize = 9.5f
                color = Color.BLACK
            }

            var y = 26f
            for (l in lines) {
                canvas.drawText(l, 12f, y, paint)
                y += lineHeight
            }

            pdfDoc.finishPage(page)

            val safeName = currentCustomer.replace("[^a-zA-Z0-9]".toRegex(), "_")
            val file = File(cacheDir, "ThermalBill_${safeName}_$selectedDateStr.pdf")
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
                startActivity(Intent.createChooser(fallback, "Share Thermal Bill PDF"))
            }
        } catch (e: Exception) {
            Toast.makeText(this, "PDF Error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
