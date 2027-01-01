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
        supportActionBar?.title = "A. Thisai Eswaran - Thermal Bill"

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

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(18, 16, 18, 18)
        }

        card.addView(TextView(this).apply {
            text = "A. THISAI ESWARAN"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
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
            text = "Select Date & Customer Name, then tap SUBMIT."
            textSize = 12.5f
            setTextColor(Color.BLACK)
            typeface = Typeface.MONOSPACE
            gravity = Gravity.START
        }
        previewCard.addView(tvPreview)
        main.addView(previewCard)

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
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 10) }
            setOnClickListener { shareThermalPdfWhatsApp() }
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

    private fun sumFields(doc: DocumentSnapshot, vararg fields: String): Double {
        var total = 0.0
        for (f in fields) {
            total += safeDouble(doc, f)
        }
        return total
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
                val nm = safeString(d, "customerName")
                    .ifEmpty { safeString(d, "name") }
                    .ifEmpty { safeString(d, "customer") }
                if (!nm.equals(cust, ignoreCase = true)) continue

                val ymd = dateToYmd(
                    safeString(d, "date").ifEmpty { safeString(d, "billDate") }
                )
                if (ymd == -1 || ymd > targetYmd) continue

                val saleAmt = safeDouble(d, "grandTotal").let {
                    if (it > 0.0) it
                    else safeDouble(d, "totalAmount").let { t ->
                        if (t > 0.0) t else safeDouble(d, "amount")
                    }
                }

                val cashPaid = sumFields(d, "cashAmount", "cash", "cashPaid")
                val gpayPaid = sumFields(d, "gpayAmount", "gpay", "gpayPaid", "upiAmount", "upi")
                val extraPaid = if (cashPaid == 0.0 && gpayPaid == 0.0) {
                    sumFields(d, "paidAmount", "receivedAmount", "totalPaid")
                } else {
                    0.0
                }
                val disc = sumFields(d, "discount", "discountAmount")
                val directPaid = cashPaid + gpayPaid + extraPaid

                if (ymd < targetYmd) {
                    openingBalance += (saleAmt - directPaid - disc)
                } else {
                    val bNo = safeString(d, "billNo").ifEmpty { safeString(d, "invoiceNo") }
                    if (bNo.isNotEmpty()) billNos.add(bNo)

                    val rawItem = safeString(d, "itemName").ifEmpty { "COCONUT" }
                    val qty = safeDouble(d, "qtyKgs").let { if (it > 0.0) it else safeDouble(d, "kgs") }
                    val rt = safeDouble(d, "rate")

                    billItems.add(BillItem(bNo, rawItem.uppercase(Locale.getDefault()), qty, rt, saleAmt))
                    todaySalesTotal += saleAmt
                    todayPaidCash += (cashPaid + extraPaid)
                    todayPaidGpay += gpayPaid
                    todayDiscount += disc
                }
            }

            billNoDisplay = if (billNos.isNotEmpty()) billNos.joinToString(", ") else ""

            db.collection("receipts").get().addOnSuccessListener { recSnap ->
                for (d in recSnap.documents) {
                    val nm = safeString(d, "customerName")
                        .ifEmpty { safeString(d, "name") }
                        .ifEmpty { safeString(d, "customer") }
                    if (!nm.equals(cust, ignoreCase = true)) continue

                    val ymd = dateToYmd(
                        safeString(d, "date").ifEmpty { safeString(d, "receiptDate") }
                    )
                    if (ymd == -1 || ymd > targetYmd) continue

                    val amt = safeDouble(d, "amount").let {
                        if (it > 0.0) it
                        else sumFields(d, "receivedAmount", "paidAmount", "cashAmount", "gpayAmount")
                    }
                    val disc = sumFields(d, "discount", "discountAmount")
                    val recType = safeString(d, "type").ifEmpty { safeString(d, "mode") }

                    val isDiscountOnly = recType.equals("Discount", ignoreCase = true)
                    val netAmt = if (isDiscountOnly) 0.0 else amt
                    val netDisc = if (isDiscountOnly) (disc + amt) else disc

                    if (ymd < targetYmd) {
                        openingBalance -= (netAmt + netDisc)
                    } else {
                        todayReceipts += netAmt
                        todayDiscount += netDisc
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

    private fun padLeftRight(left: String, right: String, width: Int = 32): String {
        val spaces = (width - left.length - right.length).coerceAtLeast(1)
        return left + " ".repeat(spaces) + right
    }

    private fun buildFormattedThermalText() {
        val sb = StringBuilder()
        val line = "--------------------------------"
        sb.append("       A. THISAI ESWARAN\n")
        sb.append("Tomato, Coconut, Onion Wholesale\n")
        sb.append("Shop M38, B98, Koyambedu, Ch-107\n")
        sb.append("Cell: 9840457613 | GPay: 9841666651\n")
        sb.append("$line\n")
        sb.append("Date: $selectedDateStr\n")
        sb.append("Name: $currentCustomer\n")
        if (billNoDisplay.isNotEmpty()) sb.append("Bill: $billNoDisplay\n")
        sb.append("$line\n")
        sb.append(padLeftRight("Opening Balance", fmt(openingBalance)) + "\n")
        sb.append("$line\n")

        if (billItems.isNotEmpty()) {
            sb.append("TODAY'S BILL\n")
            for (item in billItems) {
                sb.append(padLeftRight(item.itemName, fmt(item.amount)) + "\n")
                if (item.kgs > 0.0) {
                    sb.append("  ${fmt(item.kgs)} x ${fmt(item.rate)}\n")
                }
            }
            sb.append(padLeftRight("Today Total", fmt(todaySalesTotal)) + "\n")
            sb.append("$line\n")
        }

        val totalPay = todayPaidCash + todayPaidGpay + todayReceipts
        sb.append(padLeftRight("Cash Paid", fmt(todayPaidCash)) + "\n")
        sb.append(padLeftRight("GPay Paid", fmt(todayPaidGpay)) + "\n")
        sb.append(padLeftRight("Receipt", fmt(todayReceipts)) + "\n")
        if (todayDiscount > 0.0) sb.append(padLeftRight("Discount", "-${fmt(todayDiscount)}") + "\n")
        sb.append(padLeftRight("Total Paid", fmt(totalPay)) + "\n")
        sb.append("$line\n")

        sb.append(padLeftRight("CLOSING BALANCE", fmt(closingBalance)) + "\n")
        sb.append("$line\n")
        sb.append("           Thank You!\n")

        formattedTextBill = sb.toString()
    }

    private fun drawThermalReceipt(canvas: Canvas, width: Int, height: Int) {
        canvas.drawColor(Color.WHITE)

        val centerX = width / 2f
        val leftX = 18f
        val rightX = width - 18f

        val mono = Typeface.MONOSPACE

        val titlePaint = Paint().apply {
            typeface = Typeface.create(mono, Typeface.BOLD)
            textSize = 15f
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
        }
        val centerSub = Paint().apply {
            typeface = mono
            textSize = 10f
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
        }
        val leftPaint = Paint().apply {
            typeface = mono
            textSize = 11f
            color = Color.BLACK
            textAlign = Paint.Align.LEFT
        }
        val rightPaint = Paint().apply {
            typeface = mono
            textSize = 11f
            color = Color.BLACK
            textAlign = Paint.Align.RIGHT
        }
        val dashPaint = Paint().apply {
            typeface = mono
            textSize = 10.5f
            color = Color.BLACK
            textAlign = Paint.Align.LEFT
        }
        val dashLine = "--------------------------------"

        var y = 32f
        canvas.drawText("A. THISAI ESWARAN", centerX, y, titlePaint)
        y += 16f
        canvas.drawText("Tomato, Coconut, Onion Wholesale", centerX, y, centerSub)
        y += 14f
        canvas.drawText("Shop M38, B98, Koyambedu, Ch-107", centerX, y, centerSub)
        y += 14f
        canvas.drawText("Cell: 9840457613 | GPay: 9841666651", centerX, y, centerSub)
        y += 18f

        canvas.drawText(dashLine, leftX, y, dashPaint)
        y += 16f

        canvas.drawText("Date: $selectedDateStr", leftX, y, leftPaint)
        y += 16f
        canvas.drawText("Name: $currentCustomer", leftX, y, leftPaint)
        if (billNoDisplay.isNotEmpty()) {
            y += 16f
            canvas.drawText("Bill: $billNoDisplay", leftX, y, leftPaint)
        }
        y += 16f

        canvas.drawText(dashLine, leftX, y, dashPaint)
        y += 18f

        canvas.drawText("Opening Balance", leftX, y, leftPaint)
        canvas.drawText(fmt(openingBalance), rightX, y, rightPaint)
        y += 16f

        canvas.drawText(dashLine, leftX, y, dashPaint)
        y += 18f

        if (billItems.isNotEmpty()) {
            canvas.drawText("TODAY'S BILL", leftX, y, leftPaint)
            y += 16f
            for (item in billItems) {
                canvas.drawText(item.itemName.take(18), leftX, y, leftPaint)
                canvas.drawText(fmt(item.amount), rightX, y, rightPaint)
                y += 15f
                if (item.kgs > 0.0) {
                    canvas.drawText("  ${fmt(item.kgs)} x ${fmt(item.rate)}", leftX, y, leftPaint)
                    y += 15f
                }
            }
            canvas.drawText("Today Total", leftX, y, leftPaint)
            canvas.drawText(fmt(todaySalesTotal), rightX, y, rightPaint)
            y += 16f
            canvas.drawText(dashLine, leftX, y, dashPaint)
            y += 16f
        }

        val totalPay = todayPaidCash + todayPaidGpay + todayReceipts
        canvas.drawText("Cash Paid", leftX, y, leftPaint)
        canvas.drawText(fmt(todayPaidCash), rightX, y, rightPaint)
        y += 15f

        canvas.drawText("GPay Paid", leftX, y, leftPaint)
        canvas.drawText(fmt(todayPaidGpay), rightX, y, rightPaint)
        y += 15f

        canvas.drawText("Receipt", leftX, y, leftPaint)
        canvas.drawText(fmt(todayReceipts), rightX, y, rightPaint)
        y += 15f

        if (todayDiscount > 0.0) {
            canvas.drawText("Discount", leftX, y, leftPaint)
            canvas.drawText("-${fmt(todayDiscount)}", rightX, y, rightPaint)
            y += 15f
        }
        canvas.drawText("Total Paid", leftX, y, leftPaint)
        canvas.drawText(fmt(totalPay), rightX, y, rightPaint)
        y += 16f

        canvas.drawText(dashLine, leftX, y, dashPaint)
        y += 16f

        canvas.drawText("CLOSING BALANCE", leftX, y, leftPaint)
        canvas.drawText(fmt(closingBalance), rightX, y, rightPaint)
        y += 16f

        canvas.drawText(dashLine, leftX, y, dashPaint)
        y += 22f

        canvas.drawText("Thank You!", centerX, y, Paint().apply {
            typeface = mono
            textSize = 11.5f
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
        })
    }

    private fun estimateReceiptHeight(): Int {
        var h = 345
        if (billNoDisplay.isNotEmpty()) h += 16
        if (billItems.isNotEmpty()) {
            h += 48
            for (item in billItems) {
                h += if (item.kgs > 0.0) 30 else 15
            }
        }
        if (todayDiscount > 0.0) h += 15
        return h + 20
    }

    private fun createHighResBillBitmap(): Bitmap {
        val baseWidth = 260
        val baseHeight = estimateReceiptHeight()
        val scale = 3f
        val bitmap = Bitmap.createBitmap(
            (baseWidth * scale).toInt(),
            (baseHeight * scale).toInt(),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        drawThermalReceipt(canvas, baseWidth, baseHeight)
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
                putExtra(Intent.EXTRA_SUBJECT, "A. Thisai Eswaran Bill - $currentCustomer ($selectedDateStr)")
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

    private fun shareThermalPdfWhatsApp() {
        try {
            val width = 260
            val height = estimateReceiptHeight()
            val pdfDoc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(width, height, 1).create()
            val page = pdfDoc.startPage(pageInfo)
            drawThermalReceipt(page.canvas, width, height)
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
