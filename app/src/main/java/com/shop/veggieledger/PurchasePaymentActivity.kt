package com.shop.veggieledger

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class PurchasePaymentActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    // Header & Mode Tabs
    private lateinit var tvPayHeader: TextView
    private lateinit var btnModeNewPay: TextView
    private lateinit var btnModeEditPay: TextView

    // Edit Mode Filter Panel
    private lateinit var layoutEditPayPanel: LinearLayout
    private lateinit var etEditPayFilterDate: EditText
    private lateinit var spEditPayFilterSupplier: Spinner
    private lateinit var llMatchingPayList: LinearLayout

    // Form Fields
    private lateinit var etPayDate: EditText
    private lateinit var etPayNo: EditText
    private lateinit var etSearchSupplier: EditText
    private lateinit var tvSupPayable: TextView
    private lateinit var etPayAmount: EditText
    private lateinit var etPayDiscount: EditText
    private lateinit var tvPayTotalSettled: TextView
    private lateinit var spPayMode: Spinner
    private lateinit var llBillWiseRows: LinearLayout
    private lateinit var etPayRemarks: EditText

    // Action Buttons
    private lateinit var btnSavePayment: Button
    private lateinit var btnSendWhatsappVoucher: Button

    private val supplierList = ArrayList<SupplierItem>()
    private val editFilterSupplierList = ArrayList<String>()
    private val pendingBills = ArrayList<PendingPurBill>()

    private var selectedSupplierId: String = ""
    private var selectedSupplierName: String = ""
    private var selectedSupplierPhone: String = ""
    private var selectedSupplierOpBal: Double = 0.0
    private var calculatedTotalPayable: Double = 0.0
    private var selectedDateStr: String = ""
    private var editFilterDateStr: String = ""
    private var targetSpecificBillDocId: String = ""

    // Edit Mode State
    private var isEditMode: Boolean = false
    private var editingPaymentDocId: String = ""
    private var oldPaymentSupplierId: String = ""
    private var oldPaymentAmount: Double = 0.0
    private var oldPaymentDiscount: Double = 0.0
    private val oldAllocationsJson = JSONArray()

    private val modes = arrayListOf("Cash", "GPay / UPI", "Bank Transfer", "Cheque")

    // Theme Colors matching the sleek Card UI (Royal Blue accent for Purchase Payment)
    private val blueDark = Color.parseColor("#1E3A8A")
    private val bluePrimary = Color.parseColor("#1D4ED8")
    private val blueBright = Color.parseColor("#2563EB")
    private val bluePillBg = Color.parseColor("#DBEAFE")
    private val blueSoftBorder = Color.parseColor("#93C5FD")
    private val yellowBannerBg = Color.parseColor("#FEF9C3")
    private val yellowBannerBorder = Color.parseColor("#FDE047")
    private val pageBg = Color.parseColor("#F1F5F9")
    private val cardWhite = Color.parseColor("#FFFFFF")
    private val borderGray = Color.parseColor("#CBD5E1")
    private val inkDark = Color.parseColor("#0F172A")
    private val inkMuted = Color.parseColor("#475569")
    private val redBalance = Color.parseColor("#DC2626")
    private val greenAmt = Color.parseColor("#15803D")
    private val orangeEdit = Color.parseColor("#D97706")

    data class SupplierItem(
        val id: String,
        val name: String,
        val phone: String,
        val balance: Double,
        val opBal: Double
    )

    data class PendingPurBill(
        val docId: String,
        val billNo: String,
        val lotId: String,
        val date: String,
        val totalAmount: Double,
        val alreadyPaid: Double,
        val pendingAmount: Double,
        val timestamp: Long,
        var allocatedNow: Double = 0.0
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        buildPaymentUi()

        val cal = Calendar.getInstance()
        val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
        selectedDateStr = sdf.format(cal.time)
        editFilterDateStr = selectedDateStr
        etPayDate.setText(selectedDateStr)
        etEditPayFilterDate.setText(editFilterDateStr)

        etPayDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, y, m, d ->
                    cal.set(y, m, d)
                    selectedDateStr = sdf.format(cal.time)
                    etPayDate.setText(selectedDateStr)
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        val editCal = Calendar.getInstance()
        etEditPayFilterDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, y, m, d ->
                    editCal.set(y, m, d)
                    editFilterDateStr = sdf.format(editCal.time)
                    etEditPayFilterDate.setText(editFilterDateStr)
                    loadPaymentsForEditFilter()
                },
                editCal.get(Calendar.YEAR),
                editCal.get(Calendar.MONTH),
                editCal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        spEditPayFilterSupplier.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p0: AdapterView<*>?, p1: View?, pos: Int, p3: Long) {
                if (isEditMode) loadPaymentsForEditFilter()
            }
            override fun onNothingSelected(p0: AdapterView<*>?) {}
        }

        val modeAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, modes)
        modeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spPayMode.adapter = modeAdapter

        fetchNextPaymentNo()
        loadSuppliers()
        refreshBillWiseGrid()

        etSearchSupplier.setOnClickListener { showSupplierSearchDialog() }

        val amountWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                allocateAmountToBills()
                refreshBillWiseGrid()
            }
            override fun afterTextChanged(s: Editable?) {}
        }
        etPayAmount.addTextChangedListener(amountWatcher)
        etPayDiscount.addTextChangedListener(amountWatcher)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun roundBg(
        fillColor: Int,
        radiusDp: Int = 14,
        strokeColor: Int = Color.TRANSPARENT,
        strokeDp: Int = 1
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeColor != Color.TRANSPARENT) {
                setStroke(dp(strokeDp), strokeColor)
            }
        }
    }

    private fun pillGradientBg(startColor: Int, endColor: Int, radiusDp: Int = 14): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(startColor, endColor)
        ).apply {
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    private fun safeNum(doc: DocumentSnapshot, vararg keys: String): Double {
        for (k in keys) {
            val raw = doc.get(k) ?: continue
            when (raw) {
                is Number -> return raw.toDouble()
                is String -> {
                    val d = raw.trim().replace("₹", "").replace(",", "").toDoubleOrNull()
                    if (d != null) return d
                }
            }
        }
        return 0.0
    }

    private fun makeSmallBadge(
        symbol: String,
        bgColor: Int,
        txtColor: Int = Color.WHITE,
        roundCircle: Boolean = false
    ): TextView {
        return TextView(this).apply {
            text = symbol
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(txtColor)
            gravity = Gravity.CENTER
            background = roundBg(bgColor, if (roundCircle) 14 else 7)
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply {
                marginEnd = dp(7)
            }
        }
    }

    private fun makeInputCard(
        badgeView: View,
        titleText: String,
        titleColor: Int = inkDark,
        bodyView: View
    ): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 14, borderGray, 1)
            setPadding(dp(10), dp(9), dp(10), dp(10))
            elevation = dp(1).toFloat()

            val hdr = LinearLayout(this@PurchasePaymentActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(6)
                }
            }
            hdr.addView(badgeView)
            hdr.addView(TextView(this@PurchasePaymentActivity).apply {
                text = titleText
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(titleColor)
            })
            addView(hdr)
            addView(bodyView)
        }
    }

    private fun twoCardRow(leftCard: View, rightCard: View): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(9)
            }
            leftCard.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(5)
            }
            rightCard.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(5)
            }
            addView(leftCard)
            addView(rightCard)
        }
    }

    private fun buildPaymentUi() {
        val outerRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pageBg)
        }

        // 1. TOP HEADER BAR
        val topHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(blueDark, bluePrimary)
            )
            setPadding(dp(12), dp(12), dp(12), dp(12))
            elevation = dp(4).toFloat()
        }

        topHeader.addView(TextView(this).apply {
            text = "←"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(4), dp(2), dp(10), dp(2))
            setOnClickListener { finish() }
        })

        topHeader.addView(TextView(this).apply {
            text = "💸"
            textSize = 22f
            setPadding(0, 0, dp(8), 0)
        })

        topHeader.addView(TextView(this).apply {
            text = "Purchase Payment"
            textSize = 18.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })

        val shopBrandBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, dp(8), 0)
        }
        shopBrandBox.addView(TextView(this).apply {
            text = "🏪"
            textSize = 20f
            setPadding(0, 0, dp(5), 0)
        })
        val shopNameStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        shopNameStack.addView(TextView(this).apply {
            text = "THIRUVENI"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        shopNameStack.addView(TextView(this).apply {
            text = "COCONUTS"
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#DBEAFE"))
        })
        shopBrandBox.addView(shopNameStack)
        topHeader.addView(shopBrandBox)

        topHeader.addView(View(this).apply {
            setBackgroundColor(Color.parseColor("#93C5FD"))
            layoutParams = LinearLayout.LayoutParams(dp(1), dp(24)).apply {
                marginEnd = dp(8)
            }
        })

        topHeader.addView(TextView(this).apply {
            text = "🏠"
            textSize = 20f
            setTextColor(Color.WHITE)
            setPadding(dp(4), dp(2), dp(4), dp(2))
            setOnClickListener {
                startActivity(Intent(this@PurchasePaymentActivity, DashboardActivity::class.java))
                finish()
            }
        })
        outerRoot.addView(topHeader)

        val scroll = ScrollView(this).apply {
            clipToPadding = false
            setPadding(dp(11), dp(10), dp(11), dp(24))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(body)
        outerRoot.addView(scroll)

        // 2. SECTION PILL BANNER: 📊 PURCHASE PAYMENT (BILL-WISE)
        val bannerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }
        bannerRow.addView(View(this).apply {
            setBackgroundColor(borderGray)
            layoutParams = LinearLayout.LayoutParams(0, dp(1), 1f).apply {
                marginEnd = dp(8)
            }
        })
        tvPayHeader = TextView(this).apply {
            text = "📊  PURCHASE PAYMENT (BILL-WISE)"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(blueDark)
            background = roundBg(bluePillBg, 20, blueSoftBorder, 1)
            setPadding(dp(14), dp(6), dp(14), dp(6))
        }
        bannerRow.addView(tvPayHeader)
        bannerRow.addView(View(this).apply {
            setBackgroundColor(borderGray)
            layoutParams = LinearLayout.LayoutParams(0, dp(1), 1f).apply {
                marginStart = dp(8)
            }
        })
        body.addView(bannerRow)

        // 3. MODE TABS: [⊕ NEW PAYMENT] | [✎ EDIT / DEL PAYMENT]
        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

        btnModeNewPay = TextView(this).apply {
            text = "⊕  NEW PAYMENT"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = pillGradientBg(blueDark, bluePrimary, 12)
            setPadding(dp(8), dp(11), dp(8), dp(11))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(5)
            }
            setOnClickListener { switchToNewMode() }
        }

        btnModeEditPay = TextView(this).apply {
            text = "✎  EDIT / DEL PAYMENT"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(blueDark)
            gravity = Gravity.CENTER
            background = roundBg(cardWhite, 12, bluePrimary, 1)
            setPadding(dp(8), dp(11), dp(8), dp(11))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(5)
            }
            setOnClickListener { switchToEditMode() }
        }
        modeRow.addView(btnModeNewPay)
        modeRow.addView(btnModeEditPay)
        body.addView(modeRow)

        // 4. EDIT / DELETE PAYMENT FILTER PANEL (Visible only in Edit Mode)
        layoutEditPayPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = roundBg(Color.parseColor("#FFFBEB"), 14, Color.parseColor("#FCD34D"), 1)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }
        layoutEditPayPanel.addView(TextView(this).apply {
            text = "🔍  Filter Saved Payments (Latest First)"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(orangeEdit)
            setPadding(0, 0, 0, dp(6))
        })

        val editFilterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
        }
        etEditPayFilterDate = EditText(this).apply {
            isFocusable = false
            isClickable = true
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            background = roundBg(cardWhite, 9, borderGray, 1)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f).apply {
                marginEnd = dp(5)
            }
        }
        spEditPayFilterSupplier = Spinner(this).apply {
            background = roundBg(cardWhite, 9, borderGray, 1)
            minimumHeight = dp(40)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f).apply {
                marginStart = dp(5)
            }
        }
        editFilterRow.addView(etEditPayFilterDate)
        editFilterRow.addView(spEditPayFilterSupplier)
        layoutEditPayPanel.addView(editFilterRow)

        llMatchingPayList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        layoutEditPayPanel.addView(llMatchingPayList)
        body.addView(layoutEditPayPanel)

        // 5. ROW 1: [1. Payment Date *] | [Payment No]
        val payDateBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundBg(Color.parseColor("#F8FAFC"), 10, borderGray, 1)
            setPadding(dp(10), dp(4), dp(6), dp(4))
        }
        etPayDate = EditText(this).apply {
            isFocusable = false
            isClickable = true
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            background = null
            setPadding(0, dp(6), 0, dp(6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val calIconBtn = TextView(this).apply {
            text = "📅"
            textSize = 15f
            gravity = Gravity.CENTER
            background = roundBg(bluePillBg, 8, blueSoftBorder, 1)
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
            setOnClickListener { etPayDate.performClick() }
        }
        payDateBox.addView(etPayDate)
        payDateBox.addView(calIconBtn)

        etPayNo = EditText(this).apply {
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            background = roundBg(bluePillBg, 10, blueSoftBorder, 1)
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }

        body.addView(
            twoCardRow(
                makeInputCard(
                    makeSmallBadge("📅", bluePillBg, blueDark),
                    "1. Payment Date *",
                    inkDark,
                    payDateBox
                ),
                makeInputCard(
                    makeSmallBadge("🏷", bluePillBg, blueDark),
                    "Payment No",
                    inkDark,
                    etPayNo
                )
            )
        )

        // 6. ROW 2: [2. Supplier Name (Tap to Search) *]
        val supSearchBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundBg(Color.parseColor("#F8FAFC"), 10, borderGray, 1)
            setPadding(dp(10), dp(4), dp(6), dp(4))
        }
        etSearchSupplier = EditText(this).apply {
            hint = "Tap here to search supplier..."
            isFocusable = false
            isClickable = true
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = null
            setPadding(0, dp(7), 0, dp(7))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val searchBtnIcon = TextView(this).apply {
            text = "🔍"
            textSize = 15f
            gravity = Gravity.CENTER
            background = roundBg(bluePillBg, 8, blueSoftBorder, 1)
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            setOnClickListener { showSupplierSearchDialog() }
        }
        supSearchBox.addView(etSearchSupplier)
        supSearchBox.addView(searchBtnIcon)

        body.addView(
            makeInputCard(
                makeSmallBadge("🚚", bluePillBg, blueDark),
                "2. Supplier Name (Tap to Search) *",
                inkDark,
                supSearchBox
            ).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(9)
                }
            }
        )

        // 7. YELLOW PAYABLE BALANCE BANNER
        val payableBanner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundBg(yellowBannerBg, 14, yellowBannerBorder, 1)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(9)
            }
        }
        payableBanner.addView(TextView(this).apply {
            text = "⚖️"
            textSize = 20f
            setPadding(0, 0, dp(8), 0)
        })
        tvSupPayable = TextView(this).apply {
            text = "Total Payable Balance:  Rs. 0.00"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(redBalance)
        }
        payableBanner.addView(tvSupPayable)
        body.addView(payableBanner)

        // 8. ROW 3: [Paid Amount (Rs) *] | [Discount (Rs)]
        etPayAmount = EditText(this).apply {
            hint = "0.00"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = roundBg(Color.parseColor("#F8FAFC"), 10, borderGray, 1)
            setPadding(dp(10), dp(9), dp(10), dp(9))
        }

        etPayDiscount = EditText(this).apply {
            hint = "0.00"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = roundBg(Color.parseColor("#F8FAFC"), 10, borderGray, 1)
            setPadding(dp(10), dp(9), dp(10), dp(9))
        }

        body.addView(
            twoCardRow(
                makeInputCard(
                    makeSmallBadge("₹", greenAmt, Color.WHITE, roundCircle = true),
                    "Paid Amount (Rs) *",
                    greenAmt,
                    etPayAmount
                ),
                makeInputCard(
                    makeSmallBadge("%", redBalance, Color.WHITE, roundCircle = true),
                    "Discount (Rs)",
                    redBalance,
                    etPayDiscount
                )
            )
        )

        // 9. ROW 4: [Total Settled Card] | [Payment Mode *]
        val settledCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundBg(bluePillBg, 14, blueSoftBorder, 1)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        settledCard.addView(TextView(this).apply {
            text = "💳"
            textSize = 22f
            setPadding(0, 0, dp(10), 0)
        })
        tvPayTotalSettled = TextView(this).apply {
            text = "Total Settled:\nRs. 0.00"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(blueDark)
        }
        settledCard.addView(tvPayTotalSettled)

        spPayMode = Spinner(this).apply {
            background = roundBg(Color.parseColor("#F8FAFC"), 10, borderGray, 1)
            minimumHeight = dp(40)
        }
        val payModeCard = makeInputCard(
            makeSmallBadge("👛", Color.parseColor("#7E22CE"), Color.WHITE),
            "Payment Mode *",
            inkDark,
            spPayMode
        )

        body.addView(twoCardRow(settledCard, payModeCard))

        // 10. BILL-WISE PENDING PURCHASE DETAILS TABLE CARD
        val billCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 14, blueSoftBorder, 1)
            elevation = dp(2).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(9)
            }
        }

        val billTopBanner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(blueDark, bluePrimary)
            ).apply {
                cornerRadii = floatArrayOf(
                    dp(14).toFloat(), dp(14).toFloat(),
                    dp(14).toFloat(), dp(14).toFloat(),
                    0f, 0f, 0f, 0f
                )
            }
            setPadding(dp(12), dp(9), dp(12), dp(9))
        }
        billTopBanner.addView(TextView(this).apply {
            text = "📄  BILL-WISE PENDING PURCHASES (Tap a bill to pay directly)"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        billCard.addView(billTopBanner)

        val hScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = true
        }
        val tableContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Table Header Row
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(bluePrimary)
            setPadding(dp(6), dp(8), dp(6), dp(8))
        }
        val colDefs = listOf(
            Pair("Bill No", 76),
            Pair("Lot ID", 92),
            Pair("Date", 86),
            Pair("Bill Amt", 82),
            Pair("Pending", 82),
            Pair("This Pay+Disc", 98),
            Pair("New Bal", 82)
        )
        for ((title, wDp) in colDefs) {
            headerRow.addView(TextView(this).apply {
                text = title
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = if (title == "Bill No" || title == "Lot ID" || title == "Date") Gravity.START else Gravity.END
                setPadding(dp(4), 0, dp(4), 0)
                layoutParams = LinearLayout.LayoutParams(dp(wDp), LinearLayout.LayoutParams.WRAP_CONTENT)
            })
        }
        tableContainer.addView(headerRow)

        llBillWiseRows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        tableContainer.addView(llBillWiseRows)

        hScroll.addView(tableContainer)
        billCard.addView(hScroll)
        body.addView(billCard)

        // 11. REMARKS / NOTES CARD
        etPayRemarks = EditText(this).apply {
            hint = "Optional note..."
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            textSize = 13.5f
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = roundBg(Color.parseColor("#F8FAFC"), 10, borderGray, 1)
            setPadding(dp(10), dp(9), dp(10), dp(9))
        }
        body.addView(
            makeInputCard(
                makeSmallBadge("📝", bluePillBg, blueDark),
                "Remarks / Notes",
                blueDark,
                etPayRemarks
            ).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(12)
                }
            }
        )

        // 12. PILL ACTION BUTTONS
        btnSavePayment = Button(this).apply {
            text = "💾   SAVE PAYMENT & UPDATE BILLS"
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = pillGradientBg(blueDark, bluePrimary, 26)
            minHeight = dp(50)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(9)
            }
            setOnClickListener { handleSaveOrUpdatePayment() }
        }
        body.addView(btnSavePayment)

        btnSendWhatsappVoucher = Button(this).apply {
            text = "➤   SEND JPG VOUCHER (3-INCH THERMAL / WHATSAPP)"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = pillGradientBg(greenAmt, Color.parseColor("#22C55E"), 26)
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                if (selectedSupplierId.isEmpty() || selectedSupplierName.isEmpty()) {
                    Toast.makeText(this@PurchasePaymentActivity, "Please select a Supplier first", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val amt = etPayAmount.text.toString().toDoubleOrNull() ?: 0.0
                val disc = etPayDiscount.text.toString().toDoubleOrNull() ?: 0.0
                if (amt + disc <= 0.0) {
                    Toast.makeText(this@PurchasePaymentActivity, "Enter valid Paid Amount or Discount", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                allocateAmountToBills()
                val bmp = generatePaymentJpgBitmap()
                val payNo = etPayNo.text.toString().trim().ifEmpty { "PAY" }
                shareBitmapJpgToWhatsapp(bmp, payNo, selectedSupplierPhone)
            }
        }
        body.addView(btnSendWhatsappVoucher)

        setContentView(outerRoot)
    }

    private fun handleSaveOrUpdatePayment() {
        val amount = etPayAmount.text.toString().toDoubleOrNull() ?: 0.0
        val discount = etPayDiscount.text.toString().toDoubleOrNull() ?: 0.0
        val totalSettled = amount + discount
        val payNo = etPayNo.text.toString().trim()
        val mode = spPayMode.selectedItem?.toString() ?: "Cash"
        val remarks = etPayRemarks.text.toString().trim()

        if (selectedSupplierId.isEmpty()) {
            Toast.makeText(this, "Please select a Supplier", Toast.LENGTH_SHORT).show()
            return
        }
        if (totalSettled <= 0.0) {
            Toast.makeText(this, "Enter valid Paid Amount or Discount", Toast.LENGTH_SHORT).show()
            return
        }
        if (isEditMode && editingPaymentDocId.isEmpty()) {
            Toast.makeText(this, "Please select a payment voucher above to edit", Toast.LENGTH_SHORT).show()
            return
        }

        btnSavePayment.isEnabled = false
        allocateAmountToBills()

        val voucherBitmap = generatePaymentJpgBitmap()
        val targetSupName = selectedSupplierName
        val targetPhone = selectedSupplierPhone

        val allocationsForDb = ArrayList<Any>()
        for (b in pendingBills) {
            if (b.allocatedNow > 0.0) {
                val allocMap = HashMap<String, Any>()
                allocMap["billDocId"] = b.docId
                allocMap["billNo"] = b.billNo
                allocMap["lotId"] = b.lotId
                allocMap["billDate"] = b.date
                allocMap["allocatedAmount"] = b.allocatedNow
                allocMap["remainingBalance"] = (b.pendingAmount - b.allocatedNow).coerceAtLeast(0.0)
                allocationsForDb.add(allocMap)
            }
        }

        if (isEditMode && editingPaymentDocId.isNotEmpty()) {
            val updateData = hashMapOf<String, Any>(
                "paymentNo" to payNo,
                "date" to selectedDateStr,
                "supplierId" to selectedSupplierId,
                "supplierName" to selectedSupplierName,
                "amount" to amount,
                "discount" to discount,
                "totalSettled" to totalSettled,
                "payMode" to mode,
                "paymentMode" to mode,
                "remarks" to remarks,
                "billAllocations" to allocationsForDb
            )
            db.collection("payments").document(editingPaymentDocId).update(updateData)
                .addOnSuccessListener {
                    applyPaymentBillUpdates(totalSettled, payNo, targetSupName, targetPhone, voucherBitmap)
                }
                .addOnFailureListener {
                    btnSavePayment.isEnabled = true
                    Toast.makeText(this, "Failed to update payment", Toast.LENGTH_SHORT).show()
                }
        } else {
            val payId = db.collection("payments").document().id
            val payData = hashMapOf(
                "id" to payId,
                "paymentNo" to payNo,
                "date" to selectedDateStr,
                "supplierId" to selectedSupplierId,
                "supplierName" to selectedSupplierName,
                "amount" to amount,
                "discount" to discount,
                "totalSettled" to totalSettled,
                "payMode" to mode,
                "paymentMode" to mode,
                "remarks" to remarks,
                "billAllocations" to allocationsForDb,
                "timestamp" to System.currentTimeMillis()
            )

            db.collection("payments").document(payId).set(payData)
                .addOnSuccessListener {
                    applyPaymentBillUpdates(totalSettled, payNo, targetSupName, targetPhone, voucherBitmap)
                }
                .addOnFailureListener {
                    btnSavePayment.isEnabled = true
                    Toast.makeText(this, "Failed to save payment", Toast.LENGTH_SHORT).show()
                }
        }
    }

    private fun generatePaymentJpgBitmap(): Bitmap {
        val width = 576
        val pad = 18f

        val settledBills = pendingBills.filter { it.allocatedNow > 0.005 }
        val rowCount = settledBills.size.coerceAtLeast(1)

        val minPortraitHeight = 820
        val estimatedHeight = 540 + (rowCount * 38)
        val height = maxOf(minPortraitHeight, estimatedHeight)

        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val boldType = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val regType = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)

        val pTitle = Paint().apply {
            color = Color.BLACK
            textSize = 30f
            typeface = boldType
            textAlign = Paint.Align.CENTER
        }
        val pSub = Paint().apply {
            color = Color.BLACK
            textSize = 17.5f
            typeface = boldType
            textAlign = Paint.Align.CENTER
        }
        val pBodyBold = Paint().apply {
            color = Color.BLACK
            textSize = 17.5f
            typeface = boldType
            textAlign = Paint.Align.LEFT
        }
        val pBodyReg = Paint().apply {
            color = Color.BLACK
            textSize = 17f
            typeface = regType
            textAlign = Paint.Align.LEFT
        }
        val pBodyRightReg = Paint().apply {
            color = Color.BLACK
            textSize = 17f
            typeface = regType
            textAlign = Paint.Align.RIGHT
        }
        val pBodyRightBold = Paint().apply {
            color = Color.BLACK
            textSize = 17.5f
            typeface = boldType
            textAlign = Paint.Align.RIGHT
        }
        val pDash = Paint().apply {
            color = Color.BLACK
            strokeWidth = 2f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(8f, 5f), 0f)
        }
        val pSolid = Paint().apply {
            color = Color.BLACK
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }

        val cx = width / 2f
        var y = 42f

        canvas.drawText("THIRUVENI COCONUTS", cx, y, pTitle)
        y += 24f
        canvas.drawText("Shop No B98, Periyar Vegetable Market", cx, y, pSub)
        y += 22f
        canvas.drawText("Koyambedu, Chennai - 107", cx, y, pSub)
        y += 26f
        canvas.drawText("SUPPLIER PAYMENT VOUCHER", cx, y, pSub)

        y += 14f
        canvas.drawLine(pad, y, width - pad, y, pDash)

        y += 28f
        val supDisplay = selectedSupplierName.ifEmpty { "Supplier" }.take(22)
        canvas.drawText("Supplier : $supDisplay", pad, y, pBodyBold)
        canvas.drawText("Date : $selectedDateStr", width - pad, y, pBodyRightBold)

        y += 24f
        val payNo = etPayNo.text.toString().trim()
        val payMode = spPayMode.selectedItem?.toString() ?: "Cash"
        canvas.drawText("Voucher No : $payNo", pad, y, pBodyReg)
        canvas.drawText("Mode : $payMode", width - pad, y, pBodyRightBold)

        y += 14f
        canvas.drawLine(pad, y, width - pad, y, pDash)

        y += 26f
        canvas.drawText("Bill / Lot", pad, y, pBodyBold)
        canvas.drawText("Date", 290f, y, pBodyRightBold)
        canvas.drawText("Due", 430f, y, pBodyRightBold)
        canvas.drawText("Paid", width - pad, y, pBodyRightBold)

        y += 12f
        canvas.drawLine(pad, y, width - pad, y, pDash)

        val paidAmt = etPayAmount.text.toString().toDoubleOrNull() ?: 0.0
        val discAmt = etPayDiscount.text.toString().toDoubleOrNull() ?: 0.0
        val totalSettled = paidAmt + discAmt

        if (settledBills.isNotEmpty()) {
            for (b in settledBills) {
                y += 30f
                canvas.drawText(b.billNo.take(14), pad, y, pBodyReg)
                canvas.drawText(b.date, 290f, y, pBodyRightReg)
                canvas.drawText(String.format(Locale.US, "%.2f", b.pendingAmount), 430f, y, pBodyRightReg)
                canvas.drawText(String.format(Locale.US, "%.2f", b.allocatedNow), width - pad, y, pBodyRightReg)
            }
        } else {
            y += 30f
            canvas.drawText("On-Account Payment", pad, y, pBodyReg)
            canvas.drawText(selectedDateStr, 290f, y, pBodyRightReg)
            canvas.drawText(String.format(Locale.US, "%.2f", calculatedTotalPayable), 430f, y, pBodyRightReg)
            canvas.drawText(String.format(Locale.US, "%.2f", totalSettled), width - pad, y, pBodyRightReg)
        }

        y += 24f
        canvas.drawLine(pad, y, width - pad, y, pDash)

        val opBal = calculatedTotalPayable
        val closingBal = (opBal - totalSettled).coerceAtLeast(0.0)

        y += 28f
        canvas.drawText("Opening Payable :", 380f, y, pBodyRightBold)
        canvas.drawText(String.format(Locale.US, "Rs. %,.2f", opBal), width - pad, y, pBodyRightBold)

        y += 28f
        canvas.drawText("Paid Amount :", 380f, y, pBodyRightReg)
        canvas.drawText(String.format(Locale.US, "Rs. %,.2f", paidAmt), width - pad, y, pBodyRightReg)

        y += 26f
        canvas.drawText("Discount :", 380f, y, pBodyRightReg)
        canvas.drawText(String.format(Locale.US, "Rs. %,.2f", discAmt), width - pad, y, pBodyRightReg)

        y += 10f
        canvas.drawLine(pad, y, width - pad, y, pSolid)

        y += 28f
        canvas.drawText("Balance Payable :", 380f, y, pBodyRightBold)
        canvas.drawText(String.format(Locale.US, "Rs. %,.2f", closingBal), width - pad, y, pBodyRightBold)

        y += 24f
        canvas.drawLine(pad, y, width - pad, y, pDash)

        val finalHeight = (y + 35f).toInt().coerceAtLeast(800).coerceAtMost(height)
        return Bitmap.createBitmap(bmp, 0, 0, width, finalHeight)
    }

    private fun shareBitmapJpgToWhatsapp(bitmap: Bitmap, payNo: String, rawPhone: String) {
        try {
            val safePay = payNo.replace("[^A-Za-z0-9_-]".toRegex(), "_")
            val fileName = "Payment_${safePay}_${System.currentTimeMillis()}.jpg"

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/VeggieBills")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val resolver = contentResolver
            val imageUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (imageUri == null) {
                Toast.makeText(this, "Unable to create JPG file", Toast.LENGTH_SHORT).show()
                return
            }

            resolver.openOutputStream(imageUri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                out.flush()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(imageUri, values, null, null)
            }

            val digitsOnly = rawPhone.replace("[^0-9]".toRegex(), "")
            val formattedPhone = when {
                digitsOnly.length == 10 -> "91$digitsOnly"
                digitsOnly.length == 11 && digitsOnly.startsWith("0") -> "91${digitsOnly.substring(1)}"
                digitsOnly.length >= 12 -> digitsOnly
                else -> ""
            }

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, imageUri)
                if (formattedPhone.isNotEmpty()) {
                    putExtra("jid", "$formattedPhone@s.whatsapp.net")
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            try {
                shareIntent.setPackage("com.whatsapp")
                startActivity(shareIntent)
            } catch (e: Exception) {
                try {
                    shareIntent.setPackage("com.whatsapp.w4b")
                    startActivity(shareIntent)
                } catch (ex: Exception) {
                    shareIntent.setPackage(null)
                    startActivity(Intent.createChooser(shareIntent, "Send / Print Payment Voucher JPG"))
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Error sharing JPG voucher: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun clearJsonArray(arr: JSONArray) {
        while (arr.length() > 0) arr.remove(0)
    }

    private fun applyPaymentBillUpdates(
        totalSettled: Double,
        payNo: String,
        targetSupName: String,
        targetPhone: String,
        voucherBitmap: Bitmap
    ) {
        for (b in pendingBills) {
            if (b.allocatedNow > 0.0) {
                val newPaid = b.alreadyPaid + b.allocatedNow
                val newBal = (b.totalAmount - newPaid).coerceAtLeast(0.0)
                val status = if (newBal <= 0.01) "Paid" else "Partial"
                db.collection("purchases").document(b.docId).update(
                    mapOf(
                        "paidAmount" to newPaid,
                        "balanceAmount" to newBal,
                        "paymentStatus" to status
                    )
                )
            }
        }

        val updatedBalance = (calculatedTotalPayable - totalSettled).coerceAtLeast(0.0)
        db.collection("suppliers").document(selectedSupplierId)
            .set(mapOf("currentBalance" to updatedBalance), SetOptions.merge())
            .addOnCompleteListener {
                val msg = if (isEditMode) "Payment Updated Successfully!" else "Payment Saved & Bill-wise Adjusted!"
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                editingPaymentDocId = ""
                clearJsonArray(oldAllocationsJson)
                resetForm()
                if (isEditMode) loadPaymentsForEditFilter()

                AlertDialog.Builder(this)
                    .setTitle("Payment $payNo Saved")
                    .setMessage("Send 3-inch JPG voucher to $targetSupName on WhatsApp now?")
                    .setPositiveButton("SEND JPG VOUCHER") { _, _ ->
                        shareBitmapJpgToWhatsapp(voucherBitmap, payNo, targetPhone)
                    }
                    .setNegativeButton("Later", null)
                    .show()
            }
    }

    private fun switchToNewMode() {
        isEditMode = false
        editingPaymentDocId = ""
        clearJsonArray(oldAllocationsJson)
        layoutEditPayPanel.visibility = View.GONE

        btnModeNewPay.background = pillGradientBg(blueDark, bluePrimary, 12)
        btnModeNewPay.setTextColor(Color.WHITE)

        btnModeEditPay.background = roundBg(cardWhite, 12, bluePrimary, 1)
        btnModeEditPay.setTextColor(blueDark)

        tvPayHeader.text = "📊  PURCHASE PAYMENT (BILL-WISE)"
        btnSavePayment.text = "💾   SAVE PAYMENT & UPDATE BILLS"
        btnSavePayment.background = pillGradientBg(blueDark, bluePrimary, 26)
        resetForm()
    }

    private fun switchToEditMode() {
        isEditMode = true
        editingPaymentDocId = ""
        clearJsonArray(oldAllocationsJson)
        layoutEditPayPanel.visibility = View.VISIBLE

        btnModeEditPay.background = pillGradientBg(orangeEdit, Color.parseColor("#EA580C"), 12)
        btnModeEditPay.setTextColor(Color.WHITE)

        btnModeNewPay.background = roundBg(cardWhite, 12, bluePrimary, 1)
        btnModeNewPay.setTextColor(blueDark)

        tvPayHeader.text = "✎  EDIT / DELETE PURCHASE PAYMENT"
        btnSavePayment.text = "✓   UPDATE PAYMENT & BILLS"
        btnSavePayment.background = pillGradientBg(orangeEdit, Color.parseColor("#EA580C"), 26)
        resetForm()
        loadPaymentsForEditFilter()
    }

    private fun loadPaymentsForEditFilter() {
        val selectedFilterSup = spEditPayFilterSupplier.selectedItem?.toString() ?: "All Suppliers"
        llMatchingPayList.removeAllViews()

        llMatchingPayList.addView(TextView(this).apply {
            text = "Loading payments..."
            setTextColor(inkMuted)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        })

        db.collection("payments")
            .whereEqualTo("date", editFilterDateStr)
            .get()
            .addOnSuccessListener { snap ->
                llMatchingPayList.removeAllViews()

                val sortedDocs = snap.documents.sortedWith(
                    compareByDescending<DocumentSnapshot> {
                        (it.getString("paymentNo") ?: "").filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0
                    }.thenByDescending {
                        it.getLong("timestamp") ?: 0L
                    }
                )

                var matchCount = 0

                for (doc in sortedDocs) {
                    val sName = doc.getString("supplierName") ?: ""
                    if (selectedFilterSup != "All Suppliers" && !sName.equals(selectedFilterSup, ignoreCase = true)) {
                        continue
                    }

                    matchCount++
                    val pNo = doc.getString("paymentNo") ?: doc.id
                    val amt = safeNum(doc, "amount")
                    val disc = safeNum(doc, "discount")
                    val pMode = doc.getString("payMode") ?: doc.getString("paymentMode") ?: "Cash"

                    val rowCard = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        background = roundBg(cardWhite, 10, borderGray, 1)
                        setPadding(dp(10), dp(8), dp(10), dp(8))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            bottomMargin = dp(7)
                        }
                    }

                    val discInfo = if (disc > 0.0) " | Disc: %.2f".format(disc) else ""
                    val amtStr = String.format(Locale.US, "%.2f", amt)
                    val infoTv = TextView(this).apply {
                        text = "$pNo | $sName\n$pMode | Paid: Rs. $amtStr$discInfo"
                        setTextColor(blueDark)
                        setTypeface(null, Typeface.BOLD)
                        textSize = 12.5f
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }

                    val editBtn = TextView(this).apply {
                        text = "EDIT"
                        setTextColor(Color.WHITE)
                        background = roundBg(bluePrimary, 7)
                        setTypeface(null, Typeface.BOLD)
                        textSize = 11.5f
                        setPadding(dp(12), dp(7), dp(12), dp(7))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            marginStart = dp(6)
                            marginEnd = dp(6)
                        }
                        setOnClickListener {
                            doc.data?.let { populateFormFromPaymentDoc(doc.id, it) }
                        }
                    }

                    val delBtn = TextView(this).apply {
                        text = "DEL"
                        setTextColor(Color.WHITE)
                        background = roundBg(redBalance, 7)
                        setTypeface(null, Typeface.BOLD)
                        textSize = 11.5f
                        setPadding(dp(12), dp(7), dp(12), dp(7))
                        setOnClickListener {
                            doc.data?.let { confirmAndDeletePayment(doc.id, pNo, it) }
                        }
                    }

                    rowCard.addView(infoTv)
                    rowCard.addView(editBtn)
                    rowCard.addView(delBtn)
                    llMatchingPayList.addView(rowCard)
                }

                if (matchCount == 0) {
                    llMatchingPayList.addView(TextView(this).apply {
                        text = "No payments found for $editFilterDateStr ($selectedFilterSup)."
                        setTextColor(redBalance)
                        textSize = 12.5f
                        setPadding(dp(8), dp(8), dp(8), dp(8))
                    })
                }
            }
            .addOnFailureListener {
                llMatchingPayList.removeAllViews()
                Toast.makeText(this, "Error loading payments", Toast.LENGTH_SHORT).show()
            }
    }

    private fun confirmAndDeletePayment(docId: String, pNo: String, data: Map<String, Any>) {
        AlertDialog.Builder(this)
            .setTitle("Delete Payment")
            .setMessage("Are you sure you want to delete $pNo? Purchase bill balances and Supplier payable will be restored.")
            .setPositiveButton("DELETE") { _, _ ->
                deletePaymentAndRestore(docId, data)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun deletePaymentAndRestore(docId: String, data: Map<String, Any>) {
        val supId = data["supplierId"]?.toString() ?: ""
        val amt = (data["amount"] as? Number)?.toDouble() ?: 0.0
        val disc = (data["discount"] as? Number)?.toDouble() ?: 0.0
        val totalRev = amt + disc
        val rawAllocs = data["billAllocations"] as? List<*>

        db.collection("payments").document(docId).delete()
            .addOnSuccessListener {
                if (rawAllocs != null) {
                    for (entry in rawAllocs) {
                        val map = entry as? Map<*, *> ?: continue
                        val bDocId = map["billDocId"]?.toString() ?: ""
                        val allocAmt = (map["allocatedAmount"] as? Number)?.toDouble() ?: 0.0
                        if (bDocId.isNotEmpty() && allocAmt > 0.0) {
                            val purRef = db.collection("purchases").document(bDocId)
                            db.runTransaction { tr ->
                                val snap = tr.get(purRef)
                                if (snap.exists()) {
                                    val total = snap.getDouble("grandTotal") ?: snap.getDouble("amount") ?: 0.0
                                    val currPaid = snap.getDouble("paidAmount") ?: 0.0
                                    val restoredPaid = (currPaid - allocAmt).coerceAtLeast(0.0)
                                    val restoredBal = (total - restoredPaid).coerceAtLeast(0.0)
                                    val status = if (restoredPaid <= 0.01) "Unpaid" else "Partial"
                                    tr.update(
                                        purRef,
                                        mapOf(
                                            "paidAmount" to restoredPaid,
                                            "balanceAmount" to restoredBal,
                                            "paymentStatus" to status
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                if (supId.isNotEmpty()) {
                    val supRef = db.collection("suppliers").document(supId)
                    db.runTransaction { tr ->
                        val snap = tr.get(supRef)
                        if (snap.exists()) {
                            val curr = snap.getDouble("currentBalance") ?: 0.0
                            tr.update(supRef, "currentBalance", curr + totalRev)
                        }
                    }
                }

                if (editingPaymentDocId == docId) {
                    editingPaymentDocId = ""
                    resetForm()
                }
                Toast.makeText(this, "Payment Deleted & Balances Restored!", Toast.LENGTH_SHORT).show()
                loadPaymentsForEditFilter()
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to delete payment", Toast.LENGTH_SHORT).show()
            }
    }

    private fun populateFormFromPaymentDoc(docId: String, data: Map<String, Any>) {
        editingPaymentDocId = docId
        oldPaymentSupplierId = data["supplierId"]?.toString() ?: ""
        oldPaymentAmount = (data["amount"] as? Number)?.toDouble() ?: 0.0
        oldPaymentDiscount = (data["discount"] as? Number)?.toDouble() ?: 0.0

        val pNo = data["paymentNo"]?.toString() ?: ""
        val sName = data["supplierName"]?.toString() ?: ""
        val pDate = data["date"]?.toString() ?: editFilterDateStr
        val pMode = (data["payMode"] ?: data["paymentMode"])?.toString() ?: "Cash"
        val remarks = data["remarks"]?.toString() ?: ""

        selectedDateStr = pDate
        selectedSupplierId = oldPaymentSupplierId
        selectedSupplierName = sName
        targetSpecificBillDocId = ""

        val foundSup = supplierList.find { it.id == oldPaymentSupplierId || it.name.equals(sName, ignoreCase = true) }
        selectedSupplierOpBal = foundSup?.opBal ?: 0.0
        selectedSupplierPhone = foundSup?.phone ?: ""

        etPayDate.setText(pDate)
        etPayNo.setText(pNo)
        etSearchSupplier.setText(sName)
        etPayRemarks.setText(remarks)

        val modeIdx = modes.indexOfFirst { it.equals(pMode, ignoreCase = true) }
        if (modeIdx >= 0) spPayMode.setSelection(modeIdx)

        clearJsonArray(oldAllocationsJson)
        val rawAllocs = data["billAllocations"] as? List<*>
        if (rawAllocs != null) {
            for (entry in rawAllocs) {
                val map = entry as? Map<*, *> ?: continue
                val obj = JSONObject()
                obj.put("billDocId", map["billDocId"]?.toString() ?: "")
                obj.put("allocatedAmount", (map["allocatedAmount"] as? Number)?.toDouble() ?: 0.0)
                oldAllocationsJson.put(obj)
            }
        }

        for (i in 0 until oldAllocationsJson.length()) {
            val obj = oldAllocationsJson.getJSONObject(i)
            val bDocId = obj.optString("billDocId", "")
            val prevAlloc = obj.optDouble("allocatedAmount", 0.0)
            if (bDocId.isNotEmpty() && prevAlloc > 0.0) {
                val purRef = db.collection("purchases").document(bDocId)
                db.runTransaction { tr ->
                    val snap = tr.get(purRef)
                    if (snap.exists()) {
                        val total = snap.getDouble("grandTotal") ?: snap.getDouble("amount") ?: 0.0
                        val currPaid = snap.getDouble("paidAmount") ?: 0.0
                        val revPaid = (currPaid - prevAlloc).coerceAtLeast(0.0)
                        val revBal = (total - revPaid).coerceAtLeast(0.0)
                        tr.update(purRef, mapOf("paidAmount" to revPaid, "balanceAmount" to revBal))
                    }
                }
            }
        }

        etPayAmount.setText(String.format(Locale.US, "%.2f", oldPaymentAmount))
        etPayDiscount.setText(if (oldPaymentDiscount > 0.0) String.format(Locale.US, "%.2f", oldPaymentDiscount) else "")
        loadPendingBillsForSupplier(selectedSupplierId, selectedSupplierName, selectedSupplierOpBal)
        Toast.makeText(this, "Loaded $pNo for editing", Toast.LENGTH_SHORT).show()
    }

    private fun showSupplierSearchDialog() {
        if (supplierList.isEmpty()) {
            Toast.makeText(this, "Loading suppliers, please wait...", Toast.LENGTH_SHORT).show()
            loadSuppliers()
            return
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(8))
        }

        val searchInput = EditText(this).apply {
            hint = "Type supplier name to filter..."
            setSingleLine(true)
            background = roundBg(Color.parseColor("#F8FAFC"), 10, borderGray, 1)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        container.addView(searchInput)

        val listView = ListView(this)
        val filtered = ArrayList<SupplierItem>(supplierList)
        val displayNames = ArrayList<String>()
        for (s in filtered) {
            displayNames.add(s.name)
        }

        val listAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, displayNames)
        listView.adapter = listAdapter
        container.addView(listView)

        val dialog = AlertDialog.Builder(this)
            .setTitle("Select Supplier")
            .setView(container)
            .setNegativeButton("Close", null)
            .create()

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s?.toString()?.trim()?.lowercase(Locale.getDefault()) ?: ""
                filtered.clear()
                displayNames.clear()
                for (item in supplierList) {
                    if (item.name.lowercase(Locale.getDefault()).contains(query)) {
                        filtered.add(item)
                        displayNames.add(item.name)
                    }
                }
                listAdapter.notifyDataSetChanged()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        listView.setOnItemClickListener { _, _, position, _ ->
            val chosen = filtered[position]
            selectedSupplierId = chosen.id
            selectedSupplierName = chosen.name
            selectedSupplierPhone = chosen.phone
            selectedSupplierOpBal = chosen.opBal
            targetSpecificBillDocId = ""
            etSearchSupplier.setText(chosen.name)
            tvSupPayable.text = "Calculating Payable..."
            loadPendingBillsForSupplier(chosen.id, chosen.name, chosen.opBal)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun loadPendingBillsForSupplier(supId: String, supName: String, opBal: Double) {
        pendingBills.clear()
        refreshBillWiseGrid()

        db.collection("purchases")
            .get()
            .addOnSuccessListener { snap ->
                pendingBills.clear()
                var totalBillsPending = 0.0

                for (doc in snap) {
                    val docSupId = doc.getString("supplierId") ?: ""
                    val docSupName = (doc.getString("supplierName") ?: doc.getString("name") ?: "").trim()
                    if (docSupId != supId && !docSupName.equals(supName, ignoreCase = true)) continue

                    val pMode = (doc.getString("payMode") ?: doc.getString("paymentMode") ?: "Credit").trim()
                    if (!pMode.equals("Credit", ignoreCase = true)) continue

                    val total = safeNum(doc, "grandTotal", "amount")
                    val paid = safeNum(doc, "paidAmount")
                    val bal = if (doc.contains("balanceAmount")) {
                        safeNum(doc, "balanceAmount")
                    } else {
                        (total - paid).coerceAtLeast(0.0)
                    }

                    if (bal > 0.01) {
                        totalBillsPending += bal
                        pendingBills.add(
                            PendingPurBill(
                                docId = doc.id,
                                billNo = doc.getString("billNo") ?: doc.id,
                                lotId = doc.getString("lotId") ?: doc.getString("batchId") ?: "-",
                                date = doc.getString("date") ?: "-",
                                totalAmount = total,
                                alreadyPaid = paid,
                                pendingAmount = bal,
                                timestamp = doc.getLong("timestamp") ?: doc.getLong("createdAt") ?: 0L
                            )
                        )
                    }
                }

                calculatedTotalPayable = totalBillsPending + opBal
                tvSupPayable.text = String.format(Locale.US, "Total Payable Balance:  Rs. %.2f", calculatedTotalPayable)

                if (supId.isNotEmpty()) {
                    db.collection("suppliers").document(supId)
                        .set(mapOf("currentBalance" to calculatedTotalPayable), SetOptions.merge())
                }

                pendingBills.sortBy { it.timestamp }
                allocateAmountToBills()
                refreshBillWiseGrid()
            }
    }

    private fun allocateAmountToBills() {
        val amt = etPayAmount.text.toString().toDoubleOrNull() ?: 0.0
        val disc = etPayDiscount.text.toString().toDoubleOrNull() ?: 0.0
        var remaining = amt + disc

        tvPayTotalSettled.text = String.format(Locale.US, "Total Settled:\nRs. %.2f", remaining)

        for (b in pendingBills) b.allocatedNow = 0.0

        if (targetSpecificBillDocId.isNotEmpty()) {
            val target = pendingBills.find { it.docId == targetSpecificBillDocId }
            if (target != null && remaining > 0.0) {
                val alloc = minOf(remaining, target.pendingAmount)
                target.allocatedNow = alloc
                remaining -= alloc
            }
        }

        for (b in pendingBills) {
            if (remaining <= 0.0) break
            if (b.docId == targetSpecificBillDocId) continue
            val alloc = minOf(remaining, b.pendingAmount)
            b.allocatedNow = alloc
            remaining -= alloc
        }
    }

    private fun makeTableCell(
        textStr: String,
        widthDp: Int,
        alignRight: Boolean = false,
        bold: Boolean = false,
        colorInt: Int = inkDark
    ): TextView {
        return TextView(this).apply {
            text = textStr
            setTextColor(colorInt)
            textSize = 12f
            setPadding(dp(6), dp(10), dp(6), dp(10))
            gravity = (if (alignRight) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
            if (bold) setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(dp(widthDp), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun refreshBillWiseGrid() {
        llBillWiseRows.removeAllViews()

        if (pendingBills.isEmpty()) {
            val emptyRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(cardWhite)
                setPadding(dp(12), dp(14), dp(12), dp(14))
            }
            emptyRow.addView(TextView(this).apply {
                text = "ℹ️"
                textSize = 15f
                setPadding(0, 0, dp(8), 0)
            })
            emptyRow.addView(TextView(this).apply {
                text = if (selectedSupplierId.isEmpty()) {
                    "Select a supplier to view bill-wise pending details."
                } else {
                    "No pending credit purchase bills found."
                }
                setTextColor(inkMuted)
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
            })
            llBillWiseRows.addView(emptyRow)
            return
        }

        for (idx in pendingBills.indices) {
            val b = pendingBills[idx]
            val newBal = (b.pendingAmount - b.allocatedNow).coerceAtLeast(0.0)
            val isTargeted = (b.docId == targetSpecificBillDocId)

            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setBackgroundColor(
                    when {
                        isTargeted -> Color.parseColor("#FEF08A")
                        idx % 2 == 0 -> cardWhite
                        else -> Color.parseColor("#EFF6FF")
                    }
                )
            }

            rowLayout.addView(makeTableCell(b.billNo, 76, bold = true, colorInt = inkDark))
            rowLayout.addView(makeTableCell(b.lotId, 92, colorInt = inkMuted))
            rowLayout.addView(makeTableCell(b.date, 86, colorInt = inkDark))
            rowLayout.addView(makeTableCell(String.format(Locale.US, "%.2f", b.totalAmount), 82, alignRight = true))
            rowLayout.addView(makeTableCell(String.format(Locale.US, "%.2f", b.pendingAmount), 82, alignRight = true, bold = true, colorInt = Color.parseColor("#C2410C")))
            rowLayout.addView(makeTableCell(String.format(Locale.US, "%.2f", b.allocatedNow), 98, alignRight = true, bold = true, colorInt = greenAmt))
            rowLayout.addView(makeTableCell(String.format(Locale.US, "%.2f", newBal), 82, alignRight = true, bold = true, colorInt = bluePrimary))

            rowLayout.setOnClickListener {
                targetSpecificBillDocId = b.docId
                val currDisc = etPayDiscount.text.toString().toDoubleOrNull() ?: 0.0
                val netToPay = (b.pendingAmount - currDisc).coerceAtLeast(0.0)
                etPayAmount.setText(String.format(Locale.US, "%.2f", netToPay))
                Toast.makeText(
                    this,
                    String.format(Locale.US, "Selected %s (Rs. %.2f)", b.billNo, b.pendingAmount),
                    Toast.LENGTH_SHORT
                ).show()
            }

            llBillWiseRows.addView(rowLayout)
            llBillWiseRows.addView(View(this).apply {
                setBackgroundColor(borderGray)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(1)
                )
            })
        }
    }

    private fun fetchNextPaymentNo() {
        db.collection("payments").get().addOnSuccessListener { snap ->
            var maxNum = 0
            for (d in snap.documents) {
                val pNo = d.getString("paymentNo") ?: ""
                val n = pNo.filter { it.isDigit() }.toIntOrNull()
                if (n != null && n > maxNum) maxNum = n
            }
            val nextNo = maxOf(snap.size() + 1, maxNum + 1)
            etPayNo.setText(String.format(Locale.US, "PAY-%03d", nextNo))
        }
    }

    private fun loadSuppliers() {
        db.collection("suppliers").get().addOnSuccessListener { snap ->
            supplierList.clear()
            editFilterSupplierList.clear()
            editFilterSupplierList.add("All Suppliers")

            for (doc in snap) {
                val name = (doc.getString("name") ?: doc.getString("supplierName") ?: "").trim()
                if (name.isEmpty()) continue
                val phone = (doc.getString("contact") ?: doc.getString("phone") ?: "").trim()
                val bal = safeNum(doc, "currentBalance", "outstanding", "balance")
                val opBal = safeNum(doc, "opbal", "openingBalance")
                supplierList.add(SupplierItem(doc.id, name, phone, bal, opBal))
                editFilterSupplierList.add(name)
            }
            supplierList.sortBy { it.name.lowercase(Locale.getDefault()) }

            val filterAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, editFilterSupplierList)
            filterAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            spEditPayFilterSupplier.adapter = filterAdapter
        }
    }

    private fun resetForm() {
        selectedSupplierId = ""
        selectedSupplierName = ""
        selectedSupplierPhone = ""
        selectedSupplierOpBal = 0.0
        calculatedTotalPayable = 0.0
        targetSpecificBillDocId = ""
        pendingBills.clear()
        refreshBillWiseGrid()

        etSearchSupplier.setText("")
        tvSupPayable.text = "Total Payable Balance:  Rs. 0.00"
        tvPayTotalSettled.text = "Total Settled:\nRs. 0.00"
        etPayAmount.setText("")
        etPayDiscount.setText("")
        etPayRemarks.setText("")
        spPayMode.setSelection(0)
        btnSavePayment.isEnabled = true
        if (!isEditMode) fetchNextPaymentNo() else etPayNo.setText("")
        loadSuppliers()
    }
}
