package com.shop.veggieledger

import android.app.DatePickerDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.Gravity
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

class CustomerOutstandingActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var etAsOnDate: EditText
    private lateinit var spCustomerFilter: Spinner
    private lateinit var btnSubmitFilter: Button
    private lateinit var tvLeftCustName: TextView
    private lateinit var tvRightDate: TextView
    private lateinit var tableLayout: TableLayout
    private lateinit var printWebView: WebView

    private var selectedDateStr: String = ""
    private val customerNames = arrayListOf("ALL CUSTOMERS")
    private val reportRows = JSONArray()

    private val ROWS_PER_A4_PAGE = 34

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = "Customer Outstanding (A4)"

        val cal = Calendar.getInstance()
        selectedDateStr = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(cal.time)

        buildA4ScreenUi(cal)
        preloadCustomerDropdownOnly()
    }

    private fun fmtVal(value: Double): String {
        return if (abs(value) < 0.005) "-" else String.format(Locale.US, "%.2f", value)
    }

    private fun safeDouble(doc: DocumentSnapshot, vararg keys: String): Double {
        for (k in keys) {
            val raw = doc.get(k) ?: continue
            when (raw) {
                is Number -> return raw.toDouble()
                is String -> {
                    val parsed = raw.trim().replace("₹", "").replace(",", "").toDoubleOrNull()
                    if (parsed != null) return parsed
                }
            }
        }
        return 0.0
    }

    private fun safeString(doc: DocumentSnapshot, vararg keys: String): String {
        for (k in keys) {
            val s = doc.get(k)?.toString()?.trim()
            if (!s.isNullOrEmpty() && !s.equals("null", ignoreCase = true)) return s
        }
        return ""
    }

    private fun normName(raw: String): String {
        return raw.trim().replace("\\s+".toRegex(), " ").lowercase(Locale.getDefault())
    }

    private fun buildA4ScreenUi(cal: Calendar) {
        val rootScroll = ScrollView(this)
        rootScroll.setBackgroundColor(Color.parseColor("#ECEFF1"))
        rootScroll.setPadding(16, 16, 16, 16)

        val mainCol = LinearLayout(this)
        mainCol.orientation = LinearLayout.VERTICAL
        rootScroll.addView(mainCol)

        val controlCard = LinearLayout(this)
        controlCard.orientation = LinearLayout.VERTICAL
        controlCard.setBackgroundColor(Color.WHITE)
        controlCard.setPadding(20, 20, 20, 20)
        val ctrlLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        ctrlLp.setMargins(0, 0, 0, 16)
        controlCard.layoutParams = ctrlLp

        val filterRow = LinearLayout(this)
        filterRow.orientation = LinearLayout.HORIZONTAL
        filterRow.weightSum = 2f

        val dateCol = LinearLayout(this)
        dateCol.orientation = LinearLayout.VERTICAL
        dateCol.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        val lblDate = TextView(this)
        lblDate.text = "As On Date"
        lblDate.textSize = 12f
        lblDate.setTypeface(null, Typeface.BOLD)
        etAsOnDate = EditText(this)
        etAsOnDate.setText(selectedDateStr)
        etAsOnDate.isFocusable = false
        etAsOnDate.isClickable = true
        etAsOnDate.setBackgroundResource(android.R.drawable.edit_text)
        etAsOnDate.setOnClickListener {
            DatePickerDialog(this, { _, y, m, d ->
                cal.set(y, m, d)
                selectedDateStr = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(cal.time)
                etAsOnDate.setText(selectedDateStr)
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
        }
        dateCol.addView(lblDate)
        dateCol.addView(etAsOnDate)

        val custCol = LinearLayout(this)
        custCol.orientation = LinearLayout.VERTICAL
        custCol.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        val lblCust = TextView(this)
        lblCust.text = "Filter Customer"
        lblCust.textSize = 12f
        lblCust.setTypeface(null, Typeface.BOLD)
        spCustomerFilter = Spinner(this)
        spCustomerFilter.setBackgroundResource(android.R.drawable.btn_dropdown)
        custCol.addView(lblCust)
        custCol.addView(spCustomerFilter)

        filterRow.addView(dateCol)
        filterRow.addView(custCol)
        controlCard.addView(filterRow)

        val actionBtnRow = LinearLayout(this)
        actionBtnRow.orientation = LinearLayout.HORIZONTAL
        actionBtnRow.weightSum = 2f
        val actLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        actLp.setMargins(0, 12, 0, 0)
        actionBtnRow.layoutParams = actLp

        btnSubmitFilter = Button(this)
        btnSubmitFilter.text = "SUBMIT"
        btnSubmitFilter.setBackgroundColor(Color.parseColor("#1E40AF"))
        btnSubmitFilter.setTextColor(Color.WHITE)
        btnSubmitFilter.setTypeface(null, Typeface.BOLD)
        val subLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        subLp.setMargins(0, 0, 6, 0)
        btnSubmitFilter.layoutParams = subLp
        btnSubmitFilter.setOnClickListener { loadOutstandingData() }

        val btnPrintA4 = Button(this)
        btnPrintA4.text = "PRINT / SAVE A4 PDF"
        btnPrintA4.setBackgroundColor(Color.parseColor("#1B5E20"))
        btnPrintA4.setTextColor(Color.WHITE)
        btnPrintA4.setTypeface(null, Typeface.BOLD)
        val prtLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        prtLp.setMargins(6, 0, 0, 0)
        btnPrintA4.layoutParams = prtLp
        btnPrintA4.setOnClickListener { generateAndPrintA4Pdf() }

        actionBtnRow.addView(btnSubmitFilter)
        actionBtnRow.addView(btnPrintA4)
        controlCard.addView(actionBtnRow)

        mainCol.addView(controlCard)

        val a4Sheet = LinearLayout(this)
        a4Sheet.orientation = LinearLayout.VERTICAL
        a4Sheet.setBackgroundColor(Color.WHITE)
        a4Sheet.setPadding(24, 28, 24, 28)

        val tvShopName = TextView(this)
        tvShopName.text = "THIRUVENI COCONUTS"
        tvShopName.textSize = 24f
        tvShopName.setTypeface(null, Typeface.BOLD)
        tvShopName.setTextColor(Color.BLACK)
        tvShopName.gravity = Gravity.CENTER
        a4Sheet.addView(tvShopName)

        val tvShopAddr = TextView(this)
        tvShopAddr.text = "SHOP NO B98, PERIYAR VEGETABLE MARKET, KOYAMBEDU"
        tvShopAddr.textSize = 16f
        tvShopAddr.setTypeface(null, Typeface.BOLD)
        tvShopAddr.setTextColor(Color.DKGRAY)
        tvShopAddr.gravity = Gravity.CENTER
        tvShopAddr.setPadding(0, 4, 0, 10)
        a4Sheet.addView(tvShopAddr)

        val tvSheetTitle = TextView(this)
        tvSheetTitle.text = "CUSTOMER OUTSTANDING"
        tvSheetTitle.textSize = 19f
        tvSheetTitle.setTypeface(null, Typeface.BOLD)
        tvSheetTitle.setTextColor(Color.BLACK)
        tvSheetTitle.gravity = Gravity.CENTER
        tvSheetTitle.setPadding(0, 4, 0, 16)
        a4Sheet.addView(tvSheetTitle)

        val infoRow = LinearLayout(this)
        infoRow.orientation = LinearLayout.HORIZONTAL
        infoRow.weightSum = 2f
        infoRow.setPadding(4, 8, 4, 12)

        tvLeftCustName = TextView(this)
        tvLeftCustName.text = "CUSTOMER NAME: ALL CUSTOMERS"
        tvLeftCustName.textSize = 16f
        tvLeftCustName.setTypeface(null, Typeface.BOLD)
        tvLeftCustName.setTextColor(Color.BLACK)
        tvLeftCustName.gravity = Gravity.START
        tvLeftCustName.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f)

        tvRightDate = TextView(this)
        tvRightDate.text = "DATE: $selectedDateStr"
        tvRightDate.textSize = 16f
        tvRightDate.setTypeface(null, Typeface.BOLD)
        tvRightDate.setTextColor(Color.BLACK)
        tvRightDate.gravity = Gravity.END
        tvRightDate.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f)

        infoRow.addView(tvLeftCustName)
        infoRow.addView(tvRightDate)
        a4Sheet.addView(infoRow)

        val hScroll = HorizontalScrollView(this)
        tableLayout = TableLayout(this)
        tableLayout.setBackgroundColor(Color.BLACK)
        tableLayout.setPadding(1, 1, 1, 1)
        hScroll.addView(tableLayout)
        a4Sheet.addView(hScroll)

        mainCol.addView(a4Sheet)
        setContentView(rootScroll)
    }

    private fun preloadCustomerDropdownOnly() {
        db.collection("customers").get().addOnSuccessListener { snap ->
            val names = LinkedHashSet<String>()
            names.add("ALL CUSTOMERS")
            names.add("Cash")
            val sorted = snap.documents
                .mapNotNull { safeString(it, "name", "customerName").takeIf { n -> n.isNotEmpty() } }
                .sortedBy { it.lowercase(Locale.getDefault()) }
            names.addAll(sorted)

            customerNames.clear()
            customerNames.addAll(names)
            val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, customerNames)
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            spCustomerFilter.adapter = adapter
        }
    }

    private fun extractYmdInt(doc: DocumentSnapshot): Int {
        val rawDate = doc.get("date") ?: doc.get("salesDate") ?: doc.get("billDate")
        if (rawDate is Number) {
            return numericDateToYmd(rawDate.toLong())
        }
        val str = safeString(doc, "date", "salesDate", "billDate")
        if (str.isEmpty()) return -1

        val asLong = str.toLongOrNull()
        if (asLong != null) {
            return numericDateToYmd(asLong)
        }
        return dateToYmdInt(str)
    }

    private fun numericDateToYmd(num: Long): Int {
        if (num in 30000..70000) {
            val baseCal = Calendar.getInstance().apply {
                clear()
                set(1899, Calendar.DECEMBER, 30, 12, 0, 0)
                add(Calendar.DAY_OF_YEAR, num.toInt())
            }
            return (baseCal.get(Calendar.YEAR) * 10000) +
                ((baseCal.get(Calendar.MONTH) + 1) * 100) +
                baseCal.get(Calendar.DAY_OF_MONTH)
        }
        val ms = when {
            num > 100000000000L -> num
            num > 1000000000L -> num * 1000L
            else -> return -1
        }
        val c = Calendar.getInstance().apply { timeInMillis = ms }
        return (c.get(Calendar.YEAR) * 10000) + ((c.get(Calendar.MONTH) + 1) * 100) + c.get(Calendar.DAY_OF_MONTH)
    }

    private fun dateToYmdInt(dateStr: String): Int {
        val clean = dateStr.trim().substringBefore(" ")
        if (clean.isEmpty()) return -1
        val parts = clean.split("-", "/", ".")
        if (parts.size != 3) return -1
        val p0 = parts[0].trim().toIntOrNull() ?: return -1
        val p1 = parts[1].trim().toIntOrNull() ?: return -1
        val p2 = parts[2].trim().toIntOrNull() ?: return -1

        return if (p0 > 1000) {
            (p0 * 10000) + (p1 * 100) + p2
        } else {
            val year = if (p2 < 100) 2000 + p2 else p2
            (year * 10000) + (p1 * 100) + p0
        }
    }

    private fun isAutoSaleReceipt(doc: DocumentSnapshot): Boolean {
        if (doc.getBoolean("isAutoCashSaleReceipt") == true) return true
        val recNo = safeString(doc, "receiptNo").uppercase(Locale.getDefault())
        return recNo.startsWith("AUTO-")
    }

    private fun loadOutstandingData() {
        tvRightDate.text = "DATE: $selectedDateStr"
        val targetYmd = dateToYmdInt(selectedDateStr)
        btnSubmitFilter.isEnabled = false

        db.collection("customers").get().addOnSuccessListener { custSnap ->
            db.collection("sales").get().addOnSuccessListener { salesSnap ->
                db.collection("receipts").get().addOnSuccessListener { recSnap ->

                    val idToCanonical = HashMap<String, String>()
                    val nameToCanonical = HashMap<String, String>()
                    val canonicalDisplayName = LinkedHashMap<String, String>()
                    val canonicalPhone = HashMap<String, String>()
                    val canonicalOpBal = HashMap<String, Double>()

                    for (doc in custSnap.documents) {
                        val rawName = safeString(doc, "name", "customerName")
                        if (rawName.isEmpty()) continue
                        val nName = normName(rawName)
                        val cKey = if (nName == "cash") "NAME_cash" else "CUST_${doc.id}"

                        idToCanonical[doc.id] = cKey
                        nameToCanonical[nName] = cKey
                        canonicalDisplayName[cKey] = if (nName == "cash") "Cash" else rawName

                        val phone = safeString(doc, "contact", "phone", "mobile", "contactNo")
                        canonicalPhone[cKey] = if (phone == "0" || phone == "-") "" else phone
                        canonicalOpBal[cKey] = if (nName == "cash") 0.0 else safeDouble(doc, "opbal", "openingBalance", "opBal")
                    }

                    fun resolveCanonicalKey(docIdRaw: String, nameRaw: String): String {
                        val effectiveName = nameRaw.trim().ifEmpty { "Cash" }
                        val nName = normName(effectiveName)
                        if (nName == "cash") {
                            nameToCanonical["cash"] = "NAME_cash"
                            if (!canonicalDisplayName.containsKey("NAME_cash")) {
                                canonicalDisplayName["NAME_cash"] = "Cash"
                                canonicalPhone["NAME_cash"] = ""
                                canonicalOpBal["NAME_cash"] = 0.0
                            }
                            return "NAME_cash"
                        }
                        if (docIdRaw.isNotEmpty() && idToCanonical.containsKey(docIdRaw)) {
                            return idToCanonical[docIdRaw]!!
                        }
                        if (nName.isNotEmpty() && nameToCanonical.containsKey(nName)) {
                            val existing = nameToCanonical[nName]!!
                            if (docIdRaw.isNotEmpty()) idToCanonical[docIdRaw] = existing
                            return existing
                        }
                        val newKey = "NAME_$nName"
                        nameToCanonical[nName] = newKey
                        if (docIdRaw.isNotEmpty()) idToCanonical[docIdRaw] = newKey
                        canonicalDisplayName[newKey] = effectiveName
                        canonicalPhone[newKey] = ""
                        canonicalOpBal[newKey] = 0.0
                        return newKey
                    }

                    val prevSalesMap = HashMap<String, Double>()
                    val prevIncomeMap = HashMap<String, Double>()
                    val prevDiscMap = HashMap<String, Double>()

                    val todaySalesMap = HashMap<String, Double>()
                    val todayIncomeMap = HashMap<String, Double>()
                    val todayDiscMap = HashMap<String, Double>()

                    val receiptLinkedRefs = HashSet<String>()

                    // 1. Process Receipts (Skip auto-generated bill receipts BEFORE adding to receiptLinkedRefs)
                    for (doc in recSnap.documents) {
                        if (isAutoSaleReceipt(doc)) continue

                        val docYmd = extractYmdInt(doc)
                        if (docYmd <= 0 || docYmd > targetYmd) continue

                        val linkedBill = safeString(doc, "billNo", "saleId").lowercase(Locale.getDefault())
                        if (linkedBill.isNotEmpty()) {
                            receiptLinkedRefs.add(linkedBill)
                        }
                        val rawAllocs = doc.get("billAllocations") as? List<*>
                        if (rawAllocs != null) {
                            for (a in rawAllocs) {
                                val m = a as? Map<*, *> ?: continue
                                val bId = m["billDocId"]?.toString()?.trim()?.lowercase(Locale.getDefault()) ?: ""
                                val bNo = m["billNo"]?.toString()?.trim()?.lowercase(Locale.getDefault()) ?: ""
                                if (bId.isNotEmpty()) receiptLinkedRefs.add(bId)
                                if (bNo.isNotEmpty()) receiptLinkedRefs.add(bNo)
                            }
                        }

                        val cKey = resolveCanonicalKey(
                            safeString(doc, "customerId"),
                            safeString(doc, "customerName", "name", "partyName")
                        )
                        if (cKey.isEmpty()) continue

                        val amt = safeDouble(doc, "amount", "paidAmount")
                        val disc = safeDouble(doc, "discount")

                        if (docYmd < targetYmd) {
                            prevIncomeMap[cKey] = (prevIncomeMap[cKey] ?: 0.0) + amt
                            prevDiscMap[cKey] = (prevDiscMap[cKey] ?: 0.0) + disc
                        } else {
                            todayIncomeMap[cKey] = (todayIncomeMap[cKey] ?: 0.0) + amt
                            todayDiscMap[cKey] = (todayDiscMap[cKey] ?: 0.0) + disc
                        }
                    }

                    // 2. Process Sales (Cash customer always settles 100% on the bill)
                    for (doc in salesSnap.documents) {
                        val docYmd = extractYmdInt(doc)
                        if (docYmd <= 0 || docYmd > targetYmd) continue

                        val cKey = resolveCanonicalKey(
                            safeString(doc, "customerId"),
                            safeString(doc, "customerName", "name", "partyName")
                        )
                        if (cKey.isEmpty()) continue

                        val tot = safeDouble(doc, "grandTotal", "amount", "totalAmount")
                        val billNo = safeString(doc, "billNo").lowercase(Locale.getDefault())
                        val alreadyInReceipts = (billNo.isNotEmpty() && receiptLinkedRefs.contains(billNo)) ||
                            receiptLinkedRefs.contains(doc.id.lowercase(Locale.getDefault()))

                        val explicitCash = safeDouble(doc, "cash", "cashAmt", "cashAmount")
                        val explicitGpay = safeDouble(doc, "gpay", "gpayAmt", "upi", "upiAmount")
                        val explicitCredit = safeDouble(doc, "credit", "creditAmt", "creditAmount", "balanceAmount")
                        val pMode = safeString(doc, "paymentMode", "payMode", "paymentTag")

                        val paidOnBill = when {
                            cKey == "NAME_cash" -> tot
                            alreadyInReceipts -> 0.0
                            explicitCash > 0.0 || explicitGpay > 0.0 -> (explicitCash + explicitGpay).coerceAtMost(tot)
                            explicitCredit > 0.0 -> (tot - explicitCredit).coerceAtLeast(0.0)
                            pMode.equals("Credit", ignoreCase = true) -> 0.0
                            else -> tot
                        }

                        if (docYmd < targetYmd) {
                            prevSalesMap[cKey] = (prevSalesMap[cKey] ?: 0.0) + tot
                            if (paidOnBill > 0.0) {
                                prevIncomeMap[cKey] = (prevIncomeMap[cKey] ?: 0.0) + paidOnBill
                            }
                        } else {
                            todaySalesMap[cKey] = (todaySalesMap[cKey] ?: 0.0) + tot
                            if (paidOnBill > 0.0) {
                                todayIncomeMap[cKey] = (todayIncomeMap[cKey] ?: 0.0) + paidOnBill
                            }
                        }
                    }

                    while (reportRows.length() > 0) reportRows.remove(0)
                    val prevSelection = spCustomerFilter.selectedItem?.toString() ?: "ALL CUSTOMERS"
                    customerNames.clear()
                    customerNames.add("ALL CUSTOMERS")

                    val sortedKeys = canonicalDisplayName.keys.sortedWith { k1, k2 ->
                        when {
                            k1 == "NAME_cash" -> -1
                            k2 == "NAME_cash" -> 1
                            else -> (canonicalDisplayName[k1] ?: "").compareTo(canonicalDisplayName[k2] ?: "", ignoreCase = true)
                        }
                    }

                    for (cKey in sortedKeys) {
                        val displayName = canonicalDisplayName[cKey] ?: continue
                        val cleanPhone = canonicalPhone[cKey] ?: ""
                        val masterOpBal = canonicalOpBal[cKey] ?: 0.0

                        val prevSales = prevSalesMap[cKey] ?: 0.0
                        val prevInc = prevIncomeMap[cKey] ?: 0.0
                        val prevDisc = prevDiscMap[cKey] ?: 0.0

                        val todayOpBal = if (cKey == "NAME_cash") {
                            0.0
                        } else {
                            (masterOpBal + prevSales - prevInc - prevDisc).coerceAtLeast(0.0)
                        }

                        val todaySales = todaySalesMap[cKey] ?: 0.0
                        val todayInc = todayIncomeMap[cKey] ?: 0.0
                        val todayDisc = todayDiscMap[cKey] ?: 0.0

                        val todayClBal = if (cKey == "NAME_cash") {
                            0.0
                        } else {
                            (todayOpBal + todaySales - todayInc - todayDisc).coerceAtLeast(0.0)
                        }

                        customerNames.add(displayName)

                        val obj = JSONObject()
                        obj.put("name", displayName)
                        obj.put("phone", cleanPhone)
                        obj.put("opBal", todayOpBal)
                        obj.put("sales", todaySales)
                        obj.put("income", todayInc)
                        obj.put("discount", todayDisc)
                        obj.put("clBal", todayClBal)
                        reportRows.put(obj)
                    }

                    val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, customerNames)
                    adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                    spCustomerFilter.adapter = adapter

                    val selIdx = customerNames.indexOf(prevSelection)
                    if (selIdx >= 0) spCustomerFilter.setSelection(selIdx)

                    btnSubmitFilter.isEnabled = true
                    renderTableForSelection()
                }
            }
        }.addOnFailureListener {
            btnSubmitFilter.isEnabled = true
            Toast.makeText(this, "Error loading data", Toast.LENGTH_SHORT).show()
        }
    }

    private fun makeBorderedCell(text: String, alignRight: Boolean = false, bold: Boolean = false, bgColor: Int = Color.WHITE, textColor: Int = Color.BLACK): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.setTextColor(textColor)
        tv.setBackgroundColor(bgColor)
        tv.textSize = 17f
        tv.setPadding(16, 18, 16, 18)
        tv.gravity = if (alignRight) Gravity.END else Gravity.START
        if (bold) tv.setTypeface(null, Typeface.BOLD)
        val lp = TableRow.LayoutParams(TableRow.LayoutParams.WRAP_CONTENT, TableRow.LayoutParams.MATCH_PARENT)
        lp.setMargins(1, 1, 1, 1)
        tv.layoutParams = lp
        return tv
    }

    private fun addSummaryRowToScreen(label: String, op: Double, sal: Double, inc: Double, disc: Double, cl: Double, bgColor: Int) {
        val row = TableRow(this)
        row.setBackgroundColor(Color.BLACK)
        row.addView(makeBorderedCell(label, bold = true, bgColor = bgColor))
        row.addView(makeBorderedCell(fmtVal(op), alignRight = true, bold = true, bgColor = bgColor))
        row.addView(makeBorderedCell(fmtVal(sal), alignRight = true, bold = true, bgColor = bgColor))
        row.addView(makeBorderedCell(fmtVal(inc), alignRight = true, bold = true, bgColor = bgColor))
        row.addView(makeBorderedCell(fmtVal(disc), alignRight = true, bold = true, bgColor = bgColor))
        row.addView(makeBorderedCell(fmtVal(cl), alignRight = true, bold = true, bgColor = bgColor))
        row.addView(makeBorderedCell("", bold = true, bgColor = bgColor))
        row.addView(makeBorderedCell("                    ", bold = true, bgColor = bgColor))
        tableLayout.addView(row)
    }

    private fun renderTableForSelection() {
        val chosenCust = spCustomerFilter.selectedItem?.toString() ?: "ALL CUSTOMERS"
        tvLeftCustName.text = "CUSTOMER NAME: $chosenCust"

        tableLayout.removeAllViews()

        val headerRow = TableRow(this)
        headerRow.setBackgroundColor(Color.BLACK)
        val hdrBg = Color.parseColor("#E0E0E0")

        headerRow.addView(makeBorderedCell("NAME", bold = true, bgColor = hdrBg))
        headerRow.addView(makeBorderedCell("OP.BAL", alignRight = true, bold = true, bgColor = hdrBg))
        headerRow.addView(makeBorderedCell("SALES", alignRight = true, bold = true, bgColor = hdrBg))
        headerRow.addView(makeBorderedCell("INCOME", alignRight = true, bold = true, bgColor = hdrBg))
        headerRow.addView(makeBorderedCell("DISCOUNT", alignRight = true, bold = true, bgColor = hdrBg))
        headerRow.addView(makeBorderedCell("CL.BAL", alignRight = true, bold = true, bgColor = hdrBg))
        headerRow.addView(makeBorderedCell("PH.NO", bold = true, bgColor = hdrBg))
        headerRow.addView(makeBorderedCell("PAYMENT", bold = true, bgColor = hdrBg))
        tableLayout.addView(headerRow)

        val filteredList = arrayListOf<JSONObject>()
        for (i in 0 until reportRows.length()) {
            val obj = reportRows.getJSONObject(i)
            val name = obj.getString("name")
            if (chosenCust != "ALL CUSTOMERS" && !name.equals(chosenCust, ignoreCase = true)) continue

            val op = obj.getDouble("opBal")
            val sal = obj.getDouble("sales")
            val inc = obj.getDouble("income")
            val disc = obj.getDouble("discount")
            val cl = obj.getDouble("clBal")
            if (chosenCust == "ALL CUSTOMERS" && op == 0.0 && sal == 0.0 && inc == 0.0 && disc == 0.0 && cl == 0.0) continue

            filteredList.add(obj)
        }

        var grandOp = 0.0
        var grandSales = 0.0
        var grandInc = 0.0
        var grandDisc = 0.0
        var grandCl = 0.0

        var pageOp = 0.0
        var pageSales = 0.0
        var pageInc = 0.0
        var pageDisc = 0.0
        var pageCl = 0.0
        var pageNo = 1

        for (idx in filteredList.indices) {
            val obj = filteredList[idx]
            val name = obj.getString("name")
            val phone = obj.optString("phone", "")
            val op = obj.getDouble("opBal")
            val sal = obj.getDouble("sales")
            val inc = obj.getDouble("income")
            val disc = obj.getDouble("discount")
            val cl = obj.getDouble("clBal")

            pageOp += op
            pageSales += sal
            pageInc += inc
            pageDisc += disc
            pageCl += cl

            grandOp += op
            grandSales += sal
            grandInc += inc
            grandDisc += disc
            grandCl += cl

            val tr = TableRow(this)
            tr.setBackgroundColor(Color.BLACK)
            tr.addView(makeBorderedCell(name, bold = true))
            tr.addView(makeBorderedCell(fmtVal(op), alignRight = true))
            tr.addView(makeBorderedCell(fmtVal(sal), alignRight = true))
            tr.addView(makeBorderedCell(fmtVal(inc), alignRight = true))
            tr.addView(makeBorderedCell(fmtVal(disc), alignRight = true))
            tr.addView(makeBorderedCell(fmtVal(cl), alignRight = true, bold = true))
            tr.addView(makeBorderedCell(phone))
            tr.addView(makeBorderedCell("                    "))
            tableLayout.addView(tr)

            val isEndOfPage = ((idx + 1) % ROWS_PER_A4_PAGE == 0)
            val isLastItem = (idx == filteredList.size - 1)

            if (isEndOfPage || isLastItem) {
                addSummaryRowToScreen(
                    "PAGE $pageNo TOTAL",
                    pageOp, pageSales, pageInc, pageDisc, pageCl,
                    Color.parseColor("#FFF9C4")
                )
                pageOp = 0.0
                pageSales = 0.0
                pageInc = 0.0
                pageDisc = 0.0
                pageCl = 0.0
                pageNo++
            }
        }

        addSummaryRowToScreen(
            "GRAND TOTAL",
            grandOp, grandSales, grandInc, grandDisc, grandCl,
            Color.parseColor("#C8E6C9")
        )
    }

    private fun generateAndPrintA4Pdf() {
        val chosenCust = spCustomerFilter.selectedItem?.toString() ?: "ALL CUSTOMERS"

        val filteredList = arrayListOf<JSONObject>()
        for (i in 0 until reportRows.length()) {
            val obj = reportRows.getJSONObject(i)
            val name = obj.getString("name")
            if (chosenCust != "ALL CUSTOMERS" && !name.equals(chosenCust, ignoreCase = true)) continue

            val op = obj.getDouble("opBal")
            val sal = obj.getDouble("sales")
            val inc = obj.getDouble("income")
            val disc = obj.getDouble("discount")
            val cl = obj.getDouble("clBal")
            if (chosenCust == "ALL CUSTOMERS" && op == 0.0 && sal == 0.0 && inc == 0.0 && disc == 0.0 && cl == 0.0) continue

            filteredList.add(obj)
        }

        val pagesHtml = StringBuilder()

        var grandOp = 0.0
        var grandSales = 0.0
        var grandInc = 0.0
        var grandDisc = 0.0
        var grandCl = 0.0

        val totalPages = if (filteredList.isEmpty()) 1 else ((filteredList.size + ROWS_PER_A4_PAGE - 1) / ROWS_PER_A4_PAGE)

        for (pageIdx in 0 until totalPages) {
            val startIdx = pageIdx * ROWS_PER_A4_PAGE
            val endIdx = minOf(startIdx + ROWS_PER_A4_PAGE, filteredList.size)

            var pageOp = 0.0
            var pageSales = 0.0
            var pageInc = 0.0
            var pageDisc = 0.0
            var pageCl = 0.0

            val pageRowsHtml = StringBuilder()

            for (i in startIdx until endIdx) {
                val obj = filteredList[i]
                val name = obj.getString("name")
                val phone = obj.optString("phone", "")
                val op = obj.getDouble("opBal")
                val sal = obj.getDouble("sales")
                val inc = obj.getDouble("income")
                val disc = obj.getDouble("discount")
                val cl = obj.getDouble("clBal")

                pageOp += op
                pageSales += sal
                pageInc += inc
                pageDisc += disc
                pageCl += cl

                grandOp += op
                grandSales += sal
                grandInc += inc
                grandDisc += disc
                grandCl += cl

                pageRowsHtml.append(
                    String.format(
                        Locale.US,
                        "<tr><td class='namecol'>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td style='font-weight:bold;'>%s</td><td style='text-align:center;'>%s</td><td></td></tr>",
                        name, fmtVal(op), fmtVal(sal), fmtVal(inc), fmtVal(disc), fmtVal(cl), phone
                    )
                )
            }

            pageRowsHtml.append(
                String.format(
                    Locale.US,
                    "<tr class='pagetotal'><td class='namecol'>PAGE %d TOTAL</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td></td><td></td></tr>",
                    (pageIdx + 1), fmtVal(pageOp), fmtVal(pageSales), fmtVal(pageInc), fmtVal(pageDisc), fmtVal(pageCl)
                )
            )

            if (pageIdx == totalPages - 1) {
                pageRowsHtml.append(
                    String.format(
                        Locale.US,
                        "<tr class='grandtotal'><td class='namecol'>GRAND TOTAL</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td></td><td></td></tr>",
                        fmtVal(grandOp), fmtVal(grandSales), fmtVal(grandInc), fmtVal(grandDisc), fmtVal(grandCl)
                    )
                )
            }

            val pageBreakStyle = if (pageIdx < totalPages - 1) "page-break-after: always;" else ""

            pagesHtml.append(
                """
                <div class="page-box" style="$pageBreakStyle">
                    <div class="center">
                        <h1>THIRUVENI COCONUTS</h1>
                        <h2>SHOP NO B98, PERIYAR VEGETABLE MARKET, KOYAMBEDU</h2>
                        <h3>CUSTOMER OUTSTANDING</h3>
                    </div>
                    <table class="meta">
                        <tr>
                            <td style="text-align:left;">CUSTOMER NAME: $chosenCust</td>
                            <td style="text-align:right;">DATE: $selectedDateStr  |  Page ${pageIdx + 1} of $totalPages</td>
                        </tr>
                    </table>
                    <table class="grid">
                        <colgroup>
                            <col style="width: 24%;">
                            <col style="width: 12%;">
                            <col style="width: 10%;">
                            <col style="width: 10%;">
                            <col style="width: 8.5%;">
                            <col style="width: 12.5%;">
                            <col style="width: 12.5%;">
                            <col style="width: 10.5%;">
                        </colgroup>
                        <thead>
                            <tr>
                                <th>NAME</th>
                                <th>OP.BAL</th>
                                <th>SALES</th>
                                <th>INCOME</th>
                                <th>DISCOUNT</th>
                                <th>CL.BAL</th>
                                <th>PH.NO</th>
                                <th>PAYMENT</th>
                            </tr>
                        </thead>
                        <tbody>
                            $pageRowsHtml
                        </tbody>
                    </table>
                </div>
                """.trimIndent()
            )
        }

        val htmlDoc = """
            <html>
            <head>
            <style>
                * { box-sizing: border-box; }
                @page { size: A4 portrait; margin: 4mm 4mm 4mm 4mm; }
                html, body { width: 100%; font-family: Arial, sans-serif; color: #000; margin: 0; padding: 0; }
                .page-box { width: 100%; }
                .center { text-align: center; }
                h1 { font-size: 21px; margin: 0; letter-spacing: 0.8px; }
                h2 { font-size: 14px; margin: 2px 0 3px 0; font-weight: bold; }
                h3 { font-size: 16px; margin: 2px 0 5px 0; text-decoration: underline; }
                .meta { width: 100%; margin-bottom: 4px; font-size: 13.5px; font-weight: bold; }
                .meta td { border: none; padding: 1px 0; }
                table.grid { width: 100%; table-layout: fixed; border-collapse: collapse; font-size: 14.5px; }
                table.grid th, table.grid td { border: 1px solid #000; padding: 5.5px 3px; text-align: right; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
                table.grid th { background-color: #E0E0E0; text-align: center; font-weight: bold; padding: 6px 2px; font-size: 13px; }
                td.namecol { text-align: left !important; font-weight: bold; }
                tr.pagetotal td { font-weight: bold; background-color: #FFFDE7; border-top: 2px solid #000; padding: 6px 3px; font-size: 14.5px; }
                tr.grandtotal td { font-weight: bold; background-color: #E8F5E9; border-top: 2px solid #000; border-bottom: 2px solid #000; font-size: 15px; padding: 6.5px 3px; }
            </style>
            </head>
            <body>
                $pagesHtml
            </body>
            </html>
        """.trimIndent()

        printWebView = WebView(this)
        printWebView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = getSystemService(Context.PRINT_SERVICE) as PrintManager
                val printAdapter = printWebView.createPrintDocumentAdapter("Customer_Outstanding_$selectedDateStr")
                val builder = PrintAttributes.Builder()
                builder.setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                builder.setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                printManager.print("Customer Outstanding A4", printAdapter, builder.build())
            }
        }
        printWebView.loadDataWithBaseURL(null, htmlDoc, "text/HTML", "UTF-8", null)
        Toast.makeText(this, "Preparing Customer Outstanding A4...", Toast.LENGTH_SHORT).show()
    }
}
