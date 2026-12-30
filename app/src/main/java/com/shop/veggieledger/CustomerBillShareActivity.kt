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
        val billNo: String,
        val itemName: String,
        val kgs: Double,
        val rate: Double,
        val amount: Double
    )

    private var currentCustomer = ""
    private var billNoDisplay = ""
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
        supportActionBar?.title = "Thermal Bill (A.T.E.)"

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
            text = "A. திசை ஈஸ்வரன் - பில் (WHATSAPP)"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#047857"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 10)
        })

        card.addView(label("தேதி (Date) *"))
        etDate = EditText(this).apply {
            setText(selectedDateStr)
            isFocusable = false
            isClickable = true
            setBackgroundResource(android.R.drawable.edit_text)
            textSize = 14f
            setOnClickListener { pickDate() }
        }
        card.addView(etDate)

        card.addView(label("பெயர் (Customer Name) *"))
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

        // Preview Card
        val previewCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg(Color.WHITE, "#334155")
            setPadding(18, 16, 18, 16)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 14, 0, 14) }
        }

        tvPreview = TextView(this).apply {
            text = "தேதி & கஸ்டமர் பெயரைத் தேர்வு செய்து SUBMIT அழுத்தவும்."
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
            text = "🧾 SHARE BILL PDF ON WHATSAPP"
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

    private fun fmtQty(v: Double): String {
        return if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.US, "%.2f", v)
    }

    private fun toTamilItem(name: String): String {
        return when {
            name.contains("coconut", ignoreCase = true) -> "தேங்காய்"
            name.contains("onion", ignoreCase = true) -> "வெங்காயம்"
            name.contains("tomato", ignoreCase = true) -> "தக்காளி"
            else -> name
        }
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
        billNoDisplay = ""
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
            val billNos = LinkedHashSet<String>()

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
                    openingBalance += (saleAmt - directPaid - disc)
                } else {
                    val bNo = safeString(d, "billNo")
                    if (bNo.isNotEmpty()) billNos.add(bNo)

                    val rawItem = safeString(d, "itemName").ifEmpty { "Item" }
                    val qty = safeDouble(d, "qtyKgs").let { if (it > 0.0) it else safeDouble(d, "kgs") }
                    val rt = safeDouble(d, "rate")

                    billItems.add(BillItem(bNo, toTamilItem(rawItem), qty, rt, saleAmt))
                    todaySalesTotal += saleAmt
                    todayPaidCash += cashPaid
                    todayPaidGpay += gpayPaid
                    todayDiscount += disc
                }
            }

            billNoDisplay = if (billNos.isNotEmpty()) billNos.joinToString(", ") else "-"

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
        sb.append("     A. திசை ஈஸ்வரன் (A.T.E.)\n")
        sb.append("   தக்காளி, தேங்காய், வெங்காயம்\n")
        sb.append("     கோயம்பேடு, சென்னை-107\n")
        sb.append("  G.Pay: 9841666651 | 9840457613\n")
        sb.append("$line\n")
        sb.append("எண்: $billNoDisplay   தேதி: $selectedDateStr\n")
        sb.append("பெயர்: $currentCustomer\n")
        sb.append("$line\n")
        sb.append("பழைய பாக்கி (Op): Rs. ${fmt(openingBalance)}\n")
        sb.append("$line\n")

        if (billItems.isNotEmpty()) {
            for ((idx, item) in billItems.withIndex()) {
                val qtyTxt = if (item.kgs > 0.0) "${fmtQty(item.kgs)} x ${fmtQty(item.rate)}" else ""
                sb.append("${idx + 1}. ${item.itemName} $qtyTxt = Rs. ${fmt(item.amount)}\n")
            }
            sb.append("இன்றைய மொத்தம்: Rs. ${fmt(todaySalesTotal)}\n")
            sb.append("$line\n")
        }

        val totalPay = todayPaidCash + todayPaidGpay + todayReceipts
        if (todayPaidCash > 0.0) sb.append("Cash Paid : -Rs. ${fmt(todayPaidCash)}\n")
        if (todayPaidGpay > 0.0) sb.append("GPay Paid : -Rs. ${fmt(todayPaidGpay)}\n")
        if (todayReceipts > 0.0) sb.append("Receipt   : -Rs. ${fmt(todayReceipts)}\n")
        if (totalPay > 0.0) sb.append("மொத்த வரவு: -Rs. ${fmt(totalPay)}\n")
        if (todayDiscount > 0.0) sb.append("Discount  : -Rs. ${fmt(todayDiscount)}\n")

        if (totalPay == 0.0 && todaySalesTotal > 0.0) {
            sb.append("CR (Credit Bill)\n")
        }
        sb.append("$line\n")
        sb.append("மீதி (Closing): Rs. ${fmt(closingBalance)}\n")
        sb.append("$line\n")

        formattedTextBill = sb.toString()
    }

    private fun shareTextWhatsApp() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, formattedTextBill)
            setPackage("com.whatsapp")
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, formattedTextBill)
            }
            startActivity(Intent.createChooser(fallback, "Share Bill"))
        }
    }

    private fun shareThermalPdfWhatsApp() {
        try {
            // Exact receipt-style PDF (320pt width with boxed table)
            val width = 320
            val extraRows = billItems.size.coerceAtLeast(2)
            val height = 340 + (extraRows * 26)

            val pdfDoc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(width, height, 1).create()
            val page = pdfDoc.startPage(pageInfo)
            val canvas = page.canvas

            val centerBold = Paint().apply {
                textSize = 14f
                isFakeBoldText = true
                color = Color.BLACK
                textAlign = Paint.Align.CENTER
            }
            val centerSmall = Paint().apply {
                textSize = 8.5f
                color = Color.BLACK
                textAlign = Paint.Align.CENTER
            }
            val rightSmall = Paint().apply {
                textSize = 8f
                color = Color.BLACK
                textAlign = Paint.Align.RIGHT
            }
            val textPaint = Paint().apply {
                textSize = 9.5f
                color = Color.BLACK
            }
            val boldPaint = Paint().apply {
                textSize = 9.5f
                isFakeBoldText = true
                color = Color.BLACK
            }
            val rightBold = Paint().apply {
                textSize = 10f
                isFakeBoldText = true
                color = Color.BLACK
                textAlign = Paint.Align.RIGHT
            }
            val rightText = Paint().apply {
                textSize = 9.5f
                color = Color.BLACK
                textAlign = Paint.Align.RIGHT
            }
            val borderPaint = Paint().apply {
                color = Color.BLACK
                strokeWidth = 1f
                style = Paint.Style.STROKE
            }

            // Outer Border
            canvas.drawRect(8f, 8f, (width - 8).toFloat(), (height - 8).toFloat(), borderPaint)

            // Header
            canvas.drawText("G.Pay: 9841666651", (width - 14).toFloat(), 22f, rightSmall)
            canvas.drawText("Cell: 9840457613", (width - 14).toFloat(), 32f, rightSmall)

            canvas.drawText("A. திசை ஈஸ்வரன்", width / 2f, 52f, centerBold)
            canvas.drawText("தக்காளி, தேங்காய், வெங்காயம் மொத்தவியாபாரம்", width / 2f, 65f, centerSmall)
            canvas.drawText("A.T.E. பெரியார் மார்க்கெட், கோயம்பேடு, சென்னை-107.", width / 2f, 77f, centerSmall)

            // Bill No & Date
            canvas.drawText("எண்: $billNoDisplay", 16f, 98f, boldPaint)
            canvas.drawText("தேதி: $selectedDateStr", (width - 16).toFloat(), 98f, rightBold)
            canvas.drawText("பெயர்: $currentCustomer", 16f, 114f, boldPaint)

            // Table Columns
            val tableTop = 124f
            val xLeft = 12f
            val xNo = 38f
            val xItem = 148f
            val xKg = 198f
            val xRate = 240f
            val xRight = (width - 12).toFloat()

            // Header row
            val headerBottom = tableTop + 20f
            canvas.drawLine(xLeft, tableTop, xRight, tableTop, borderPaint)
            canvas.drawLine(xLeft, headerBottom, xRight, headerBottom, borderPaint)

            canvas.drawText("எண்", 16f, tableTop + 14f, boldPaint)
            canvas.drawText("பொருள்", 68f, tableTop + 14f, boldPaint)
            canvas.drawText("கிலோ", 156f, tableTop + 14f, boldPaint)
            canvas.drawText("விலை", 204f, tableTop + 14f, boldPaint)
            canvas.drawText("ரூபாய்", 254f, tableTop + 14f, boldPaint)

            // Item rows
            var y = headerBottom + 18f
            if (billItems.isEmpty()) {
                canvas.drawText("-", 20f, y, textPaint)
                canvas.drawText("தேங்காய் / வெங்காயம்", 44f, y, textPaint)
                y += 24f
            } else {
                for ((idx, item) in billItems.withIndex()) {
                    canvas.drawText("${idx + 1}", 19f, y, textPaint)
                    canvas.drawText(item.itemName.take(14), 44f, y, boldPaint)
                    if (item.kgs > 0.0) canvas.drawText(fmtQty(item.kgs), xKg - 4f, y, rightText)
                    if (item.rate > 0.0) canvas.drawText(fmtQty(item.rate), xRate - 4f, y, rightText)
                    canvas.drawText(fmt(item.amount), xRight - 4f, y, rightBold)
                    y += 22f
                }
            }

            // Leave a clean row for CR mark like the paper bill
            val totalPay = todayPaidCash + todayPaidGpay + todayReceipts
            val tableBottom = y + 12f
            if (totalPay == 0.0 && todaySalesTotal > 0.0) {
                canvas.drawText("CR", 60f, tableBottom - 6f, Paint().apply {
                    textSize = 14f
                    isFakeBoldText = true
                    color = Color.BLACK
                })
            }

            // Vertical lines for table
            canvas.drawLine(xLeft, tableTop, xLeft, tableBottom, borderPaint)
            canvas.drawLine(xNo, tableTop, xNo, tableBottom, borderPaint)
            canvas.drawLine(xItem, tableTop, xItem, tableBottom, borderPaint)
            canvas.drawLine(xKg, tableTop, xKg, tableBottom, borderPaint)
            canvas.drawLine(xRate, tableTop, xRate, tableBottom, borderPaint)
            canvas.drawLine(xRight, tableTop, xRight, tableBottom, borderPaint)
            canvas.drawLine(xLeft, tableBottom, xRight, tableBottom, borderPaint)

            // Summary section below table
            var sy = tableBottom + 18f
            canvas.drawText("பழைய பாக்கி (Opening):", 16f, sy, textPaint)
            canvas.drawText("Rs. ${fmt(openingBalance)}", xRight - 4f, sy, rightText)
            sy += 16f

            canvas.drawText("இன்றைய மொத்தம் (Today):", 16f, sy, boldPaint)
            canvas.drawText("Rs. ${fmt(todaySalesTotal)}", xRight - 4f, sy, rightBold)
            sy += 16f

            if (totalPay > 0.0) {
                canvas.drawText("வரவு / Payment:", 16f, sy, textPaint)
                canvas.drawText("-Rs. ${fmt(totalPay)}", xRight - 4f, sy, rightText)
                sy += 16f
            }
            if (todayDiscount > 0.0) {
                canvas.drawText("தள்ளுபடி / Discount:", 16f, sy, textPaint)
                canvas.drawText("-Rs. ${fmt(todayDiscount)}", xRight - 4f, sy, rightText)
                sy += 16f
            }

            canvas.drawLine(xLeft, sy - 6f, xRight, sy - 6f, borderPaint)
            sy += 12f
            canvas.drawText("Rs. மொத்த பாக்கி (Closing):", 16f, sy, boldPaint)
            canvas.drawText("Rs. ${fmt(closingBalance)}", xRight - 4f, sy, rightBold)

            pdfDoc.finishPage(page)

            val safeName = currentCustomer.replace("[^a-zA-Z0-9]".toRegex(), "_")
            val file = File(cacheDir, "ATE_Bill_${safeName}_$selectedDateStr.pdf")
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
                startActivity(Intent.createChooser(fallback, "Share Bill PDF"))
            }
        } catch (e: Exception) {
            Toast.makeText(this, "PDF Error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
