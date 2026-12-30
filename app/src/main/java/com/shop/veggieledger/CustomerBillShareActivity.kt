package com.shop.veggieledger

import android.app.DatePickerDialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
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
    private lateinit var btnSaveImage: Button
    private lateinit var btnShareImage: Button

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
        supportActionBar?.title = "A.T.E. Bill (WhatsApp / Image)"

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
            text = "A. திசை ஈஸ்வரன் - பில்"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#7A1228"))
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
            setBackgroundColor(Color.parseColor("#7A1228"))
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
            background = cardBg(Color.WHITE, "#7A1228")
            setPadding(18, 16, 18, 16)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 14, 0, 14) }
        }

        tvPreview = TextView(this).apply {
            text = "தேதி & கஸ்டமர் பெயரைத் தேர்வு செய்து SUBMIT அழுத்தவும்."
            textSize = 12.5f
            setTextColor(Color.parseColor("#2B0A12"))
            typeface = Typeface.MONOSPACE
            gravity = Gravity.START
        }
        previewCard.addView(tvPreview)
        main.addView(previewCard)

        // Share & Save Buttons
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
            text = "🧾 SHARE A.T.E. BILL PDF ON WHATSAPP"
            setBackgroundColor(Color.parseColor("#7A1228"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            isEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 10) }
            setOnClickListener { shareAtePdfWhatsApp() }
        }
        main.addView(btnWhatsAppPdf)

        btnSaveImage = Button(this).apply {
            text = "🖼️ SAVE BILL AS IMAGE (GALLERY)"
            setBackgroundColor(Color.parseColor("#0284C7"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            isEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 10) }
            setOnClickListener { saveBillImageToGallery() }
        }
        main.addView(btnSaveImage)

        btnShareImage = Button(this).apply {
            text = "📤 SHARE IMAGE (WHATSAPP / GMAIL)"
            setBackgroundColor(Color.parseColor("#4F46E5"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            isEnabled = false
            setOnClickListener { shareBillImageAnyApp() }
        }
        main.addView(btnShareImage)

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

    private fun isCoconut(name: String): Boolean {
        return name.contains("coconut", ignoreCase = true) || name.contains("தேங்காய்")
    }

    private fun isOnion(name: String): Boolean {
        return name.contains("onion", ignoreCase = true) || name.contains("வெங்காயம்")
    }

    private fun setActionButtonsEnabled(enabled: Boolean) {
        btnWhatsAppText.isEnabled = enabled
        btnWhatsAppPdf.isEnabled = enabled
        btnSaveImage.isEnabled = enabled
        btnShareImage.isEnabled = enabled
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
        setActionButtonsEnabled(false)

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

                    val rawItem = safeString(d, "itemName").ifEmpty { "தேங்காய்" }
                    val qty = safeDouble(d, "qtyKgs").let { if (it > 0.0) it else safeDouble(d, "kgs") }
                    val rt = safeDouble(d, "rate")

                    billItems.add(BillItem(bNo, rawItem, qty, rt, saleAmt))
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
                setActionButtonsEnabled(true)
            }
        }.addOnFailureListener {
            Toast.makeText(this, "Error: ${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun buildFormattedThermalText() {
        val sb = StringBuilder()
        val line = "--------------------------------"
        sb.append("   ஸ்ரீ அங்காள பரமேஸ்வரி துணை\n")
        sb.append("        A. திசை ஈஸ்வரன்\n")
        sb.append("தக்காளி, தேங்காய், வெங்காயம் மொத்தவியாபாரம்\n")
        sb.append("A.T.E. நெ.M38, B98, கோயம்பேடு, சென்னை-107\n")
        sb.append("G.Pay: 9841666651 | Cell: 9840457613\n")
        sb.append("$line\n")
        sb.append("எண்: $billNoDisplay    தேதி: $selectedDateStr\n")
        sb.append("பெயர்: $currentCustomer\n")
        sb.append("$line\n")

        val coconutItems = billItems.filter { isCoconut(it.itemName) }
        val onionItems = billItems.filter { isOnion(it.itemName) }

        if (coconutItems.isNotEmpty()) {
            val kg = coconutItems.sumOf { it.kgs }
            val rt = coconutItems.last().rate
            val amt = coconutItems.sumOf { it.amount }
            sb.append("தேங்காய்  : ${fmtQty(kg)} x ${fmtQty(rt)} = Rs. ${fmt(amt)}\n")
        }
        if (onionItems.isNotEmpty()) {
            val kg = onionItems.sumOf { it.kgs }
            val rt = onionItems.last().rate
            val amt = onionItems.sumOf { it.amount }
            sb.append("வெங்காயம் : ${fmtQty(kg)} x ${fmtQty(rt)} = Rs. ${fmt(amt)}\n")
        }
        sb.append("$line\n")
        sb.append("பழைய பாக்கி (Op): Rs. ${fmt(openingBalance)}\n")
        sb.append("இன்றைய மொத்தம்  : Rs. ${fmt(todaySalesTotal)}\n")

        val totalPay = todayPaidCash + todayPaidGpay + todayReceipts
        if (totalPay > 0.0) sb.append("வரவு / Payment  : -Rs. ${fmt(totalPay)}\n")
        if (todayDiscount > 0.0) sb.append("தள்ளுபடி / Disc : -Rs. ${fmt(todayDiscount)}\n")

        sb.append("$line\n")
        sb.append("Rs. மொத்த பாக்கி : Rs. ${fmt(closingBalance)}\n")
        sb.append("$line\n")

        formattedTextBill = sb.toString()
    }

    /**
     * Common drawing function used by both PDF and Image (Bitmap) export
     * so both look identical to the A. திசை ஈஸ்வரன் paper bill.
     */
    private fun drawAteBill(canvas: Canvas, width: Int, height: Int) {
        val maroon = Color.parseColor("#7A1228")
        val inkDark = Color.parseColor("#1E293B")

        val bgPaint = Paint().apply { color = Color.parseColor("#FAF6F7") }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val maroonLine = Paint().apply {
            color = maroon
            strokeWidth = 1.6f
            style = Paint.Style.STROKE
        }
        val thinLine = Paint().apply {
            color = maroon
            strokeWidth = 1.0f
            style = Paint.Style.STROKE
        }
        val centerBoldTitle = Paint().apply {
            textSize = 20f
            isFakeBoldText = true
            color = maroon
            textAlign = Paint.Align.CENTER
        }
        val centerMaroon = Paint().apply {
            textSize = 9.5f
            isFakeBoldText = true
            color = maroon
            textAlign = Paint.Align.CENTER
        }
        val rightMaroon = Paint().apply {
            textSize = 9.5f
            isFakeBoldText = true
            color = maroon
            textAlign = Paint.Align.RIGHT
        }
        val leftMaroonBold = Paint().apply {
            textSize = 11f
            isFakeBoldText = true
            color = maroon
        }
        val leftDarkBold = Paint().apply {
            textSize = 12f
            isFakeBoldText = true
            color = inkDark
        }
        val rightDarkBold = Paint().apply {
            textSize = 12f
            isFakeBoldText = true
            color = inkDark
            textAlign = Paint.Align.RIGHT
        }

        // Header Top
        canvas.drawText("ஸ்ரீ அங்காள பரமேஸ்வரி துணை", 190f, 24f, Paint().apply {
            textSize = 8.5f
            isFakeBoldText = true
            color = maroon
            textAlign = Paint.Align.CENTER
        })
        canvas.drawText("G.Pay: 9841666651", width - 16f, 24f, rightMaroon)
        canvas.drawText("Cell: 9840457613", width - 16f, 36f, rightMaroon)

        // Shop Title
        canvas.drawText("A. திசை ஈஸ்வரன்", width / 2f, 60f, centerBoldTitle)
        canvas.drawText("தக்காளி, தேங்காய், வெங்காயம் மொத்தவியாபாரம்", width / 2f, 75f, centerMaroon)
        canvas.drawText("A.T.E. நெ. M38, B98, பெரியார் மார்க்கெட், கோயம்பேடு, சென்னை-107.", width / 2f, 90f, centerMaroon)

        // Bill No & Date
        canvas.drawText("எண்.", 16f, 118f, leftMaroonBold)
        canvas.drawText(billNoDisplay, 56f, 118f, Paint().apply {
            textSize = 16f
            isFakeBoldText = true
            color = inkDark
        })
        canvas.drawText("தேதி : $selectedDateStr", width - 18f, 118f, Paint().apply {
            textSize = 11.5f
            isFakeBoldText = true
            color = maroon
            textAlign = Paint.Align.RIGHT
        })

        // Name with line
        canvas.drawText("பெயர்: $currentCustomer", 16f, 144f, leftDarkBold)
        canvas.drawLine(16f, 148f, width - 16f, 148f, thinLine)

        // Table Columns
        val xL = 16f
        val xNo = 50f
        val xItem = 148f
        val xKg = 208f
        val xRate = 266f
        val xR = width - 16f

        val tTop = 158f
        val tHeadBot = 182f
        val tOnionBot = 334f
        val tRsBot = 362f

        // Horizontal lines
        canvas.drawLine(xL, tTop, xR, tTop, maroonLine)
        canvas.drawLine(xL, tHeadBot, xR, tHeadBot, maroonLine)
        canvas.drawLine(xL, tOnionBot, xR, tOnionBot, maroonLine)
        canvas.drawLine(xItem, tRsBot, xR, tRsBot, maroonLine)

        // Vertical lines
        canvas.drawLine(xL, tTop, xL, tOnionBot, maroonLine)
        canvas.drawLine(xNo, tTop, xNo, tOnionBot, maroonLine)
        canvas.drawLine(xItem, tTop, xItem, tRsBot, maroonLine)
        canvas.drawLine(xKg, tTop, xKg, tOnionBot, maroonLine)
        canvas.drawLine(xRate, tTop, xRate, tOnionBot, maroonLine)
        canvas.drawLine(xR, tTop, xR, tRsBot, maroonLine)

        // Header Labels
        canvas.drawText("எண்.", 21f, 174f, leftMaroonBold)
        canvas.drawText("பொருள்", 76f, 174f, leftMaroonBold)
        canvas.drawText("கிலோ", 160f, 174f, leftMaroonBold)
        canvas.drawText("விலை", 218f, 174f, leftMaroonBold)
        canvas.drawText("ரூபாய்", 296f, 174f, leftMaroonBold)

        // Fixed Row 1: தேங்காய்
        val coconutItems = billItems.filter { isCoconut(it.itemName) }
        canvas.drawText("தேங்காய்", 58f, 224f, Paint().apply {
            textSize = 14f
            isFakeBoldText = true
            color = maroon
        })
        if (coconutItems.isNotEmpty()) {
            val cKg = coconutItems.sumOf { it.kgs }
            val cRt = coconutItems.last().rate
            val cAmt = coconutItems.sumOf { it.amount }
            canvas.drawText("1", 28f, 224f, leftDarkBold)
            if (cKg > 0.0) canvas.drawText(fmtQty(cKg), xKg - 6f, 224f, rightDarkBold)
            if (cRt > 0.0) canvas.drawText(fmtQty(cRt), xRate - 6f, 224f, rightDarkBold)
            canvas.drawText(fmt(cAmt), xR - 6f, 224f, rightDarkBold)
        }

        // Fixed Row 2: வெங்காயம்
        val onionItems = billItems.filter { isOnion(it.itemName) }
        canvas.drawText("வெங்காயம்", 58f, 300f, Paint().apply {
            textSize = 14f
            isFakeBoldText = true
            color = maroon
        })
        if (onionItems.isNotEmpty()) {
            val oKg = onionItems.sumOf { it.kgs }
            val oRt = onionItems.last().rate
            val oAmt = onionItems.sumOf { it.amount }
            canvas.drawText(if (coconutItems.isNotEmpty()) "2" else "1", 28f, 300f, leftDarkBold)
            if (oKg > 0.0) canvas.drawText(fmtQty(oKg), xKg - 6f, 300f, rightDarkBold)
            if (oRt > 0.0) canvas.drawText(fmtQty(oRt), xRate - 6f, 300f, rightDarkBold)
            canvas.drawText(fmt(oAmt), xR - 6f, 300f, rightDarkBold)
        }

        // Total Rs. Box
        canvas.drawText("Rs.", xItem + 12f, 353f, Paint().apply {
            textSize = 13f
            isFakeBoldText = true
            color = maroon
        })
        canvas.drawText(fmt(todaySalesTotal), xR - 6f, 353f, rightDarkBold)

        // CR mark if credit
        val totalPay = todayPaidCash + todayPaidGpay + todayReceipts
        if (totalPay == 0.0 && todaySalesTotal > 0.0) {
            canvas.drawText("CR", 64f, 353f, Paint().apply {
                textSize = 15f
                isFakeBoldText = true
                color = inkDark
            })
        }

        // Bottom Ledger Summary (Opening, Payment, Discount, Closing)
        var sy = 388f
        val sLabel = Paint().apply { textSize = 10f; isFakeBoldText = true; color = maroon }
        val sVal = Paint().apply { textSize = 10f; isFakeBoldText = true; color = inkDark; textAlign = Paint.Align.RIGHT }

        canvas.drawText("பழைய பாக்கி (Opening):", 18f, sy, sLabel)
        canvas.drawText("Rs. ${fmt(openingBalance)}", xR - 4f, sy, sVal)
        sy += 16f

        if (totalPay > 0.0) {
            canvas.drawText("வரவு / Payment:", 18f, sy, sLabel)
            canvas.drawText("-Rs. ${fmt(totalPay)}", xR - 4f, sy, sVal)
            sy += 16f
        }
        if (todayDiscount > 0.0) {
            canvas.drawText("தள்ளுபடி / Discount:", 18f, sy, sLabel)
            canvas.drawText("-Rs. ${fmt(todayDiscount)}", xR - 4f, sy, sVal)
            sy += 16f
        }

        canvas.drawLine(16f, sy - 6f, xR, sy - 6f, maroonLine)
        sy += 12f
        canvas.drawText("மொத்த பாக்கி (Closing):", 18f, sy, leftMaroonBold)
        canvas.drawText("Rs. ${fmt(closingBalance)}", xR - 4f, sy, rightDarkBold)
    }

    private fun createHighResBillBitmap(): Bitmap {
        val baseWidth = 380
        val baseHeight = 470
        val scale = 3f // High resolution (1140 x 1410) for crisp text on WhatsApp & Gmail
        val bitmap = Bitmap.createBitmap(
            (baseWidth * scale).toInt(),
            (baseHeight * scale).toInt(),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        drawAteBill(canvas, baseWidth, baseHeight)
        return bitmap
    }

    private fun getSafeImageFileName(): String {
        val safeCustomer = currentCustomer
            .trim()
            .replace("[^a-zA-Z0-9\\s]".toRegex(), "")
            .replace("\\s+".toRegex(), "_")
            .ifEmpty { "Customer" }
        val safeDate = selectedDateStr.trim().replace("/", "-").replace(".", "-")
        return "${safeCustomer}_${safeDate}.jpg"
    }

    private fun saveBillImageToGallery(): Uri? {
        return try {
            val bitmap = createHighResBillBitmap()
            val fileName = getSafeImageFileName()

            val savedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ATE_Bills")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    contentResolver.update(uri, values, null, null)
                }
                uri
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "ATE_Bills"
                )
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                }
                FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            }

            if (savedUri != null) {
                Toast.makeText(
                    this,
                    "Saved in Gallery (Pictures/ATE_Bills):\n$fileName",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                Toast.makeText(this, "Could not save image!", Toast.LENGTH_SHORT).show()
            }
            savedUri
        } catch (e: Exception) {
            Toast.makeText(this, "Image Save Error: ${e.message}", Toast.LENGTH_LONG).show()
            null
        }
    }

    private fun shareBillImageAnyApp() {
        try {
            val bitmap = createHighResBillBitmap()
            val fileName = getSafeImageFileName()
            val cacheFile = File(cacheDir, fileName)
            FileOutputStream(cacheFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", cacheFile)

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "A.T.E. Bill - $currentCustomer ($selectedDateStr)")
                putExtra(Intent.EXTRA_TEXT, "Bill for $currentCustomer dated $selectedDateStr")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "Share Bill Image (WhatsApp / Gmail)"))
        } catch (e: Exception) {
            Toast.makeText(this, "Share Error: ${e.message}", Toast.LENGTH_LONG).show()
        }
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

    private fun shareAtePdfWhatsApp() {
        try {
            val width = 380
            val height = 470
            val pdfDoc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(width, height, 1).create()
            val page = pdfDoc.startPage(pageInfo)
            drawAteBill(page.canvas, width, height)
            pdfDoc.finishPage(page)

            val safeName = getSafeImageFileName().removeSuffix(".jpg")
            val file = File(cacheDir, "${safeName}.pdf")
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
