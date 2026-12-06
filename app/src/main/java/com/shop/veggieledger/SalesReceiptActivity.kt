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
import kotlin.math.abs

class SalesReceiptActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    // Header & Mode Tabs
    private lateinit var tvRecHeader: TextView
    private lateinit var btnModeNewRec: TextView
    private lateinit var btnModeEditRec: TextView

    // Edit Mode Filter Panel
    private lateinit var layoutEditRecPanel: LinearLayout
    private lateinit var etEditRecFilterDate: EditText
    private lateinit var spEditRecFilterCustomer: Spinner
    private lateinit var btnEditRecSubmit: Button
    private lateinit var llMatchingRecList: LinearLayout

    // Form Fields
    private lateinit var etRecDate: EditText
    private lateinit var etRecNo: EditText
    private lateinit var etSearchCustomer: EditText
    private lateinit var tvCustOutstanding: TextView
    private lateinit var etRecAmount: EditText
    private lateinit var etRecDiscount: EditText
    private lateinit var tvRecTotalSettled: TextView
    private lateinit var spRecMode: Spinner
    private lateinit var llBillWiseRows: LinearLayout
    private lateinit var etRecRemarks: EditText

    // Action Buttons
    private lateinit var btnSaveReceipt: Button
    private lateinit var btnSendWhatsappReceipt: Button

    private val customerList = ArrayList<CustomerItem>()
    private val editFilterCustomerList = ArrayList<String>()
    private val pendingBills = ArrayList<PendingBill>()

    private var selectedCustomerId: String = ""
    private var selectedCustomerName: String = ""
    private var selectedCustomerPhone: String = ""
    private var selectedCustomerOpBal: Double = 0.0
    private var calculatedTotalOutstanding: Double = 0.0
    private var selectedDateStr: String = ""
    private var editFilterDateStr: String = ""
    private var targetSpecificBillDocId: String = ""

    // Edit Mode State
    private var isEditMode: Boolean = false
    private var editingReceiptDocId: String = ""
    private var oldReceiptCustomerId: String = ""
    private var oldReceiptAmount: Double = 0.0
    private var oldReceiptDiscount: Double = 0.0
    private val oldAllocationsJson = JSONArray()

    private val modes = arrayListOf("Cash", "GPay / UPI", "Bank Transfer", "Cheque")

    // Theme Colors
    private val greenDark = Color.parseColor("#0B5D1E")
    private val greenPrimary = Color.parseColor("#15803D")
    private val greenBright = Color.parseColor("#16A34A")
    private val greenPillBg = Color.parseColor("#DCFCE7")
    private val greenSoftBorder = Color.parseColor("#86EFAC")
    private val yellowBannerBg = Color.parseColor("#FEF9C3")
    private val yellowBannerBorder = Color.parseColor("#FDE047")
    private val pageBg = Color.parseColor("#F3F6F4")
    private val cardWhite = Color.parseColor("#FFFFFF")
    private val borderGray = Color.parseColor("#CBD5E1")
    private val inkDark = Color.parseColor("#0F172A")
    private val inkMuted = Color.parseColor("#475569")
    private val redBalance = Color.parseColor("#DC2626")
    private val orangeEdit = Color.parseColor("#D97706")

    data class CustomerItem(
        val id: String,
        val name: String,
        val phone: String,
        val balance: Double,
        val opBal: Double
    )

    data class PendingBill(
        val docId: String,
        val billNo: String,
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
        buildReceiptUi()

        val cal = Calendar.getInstance()
        val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
        selectedDateStr = sdf.format(cal.time)
        editFilterDateStr = selectedDateStr
        etRecDate.setText(selectedDateStr)
        etEditRecFilterDate.setText(editFilterDateStr)

        etRecDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, y, m, d ->
                    cal.set(y, m, d)
                    selectedDateStr = sdf.format(cal.time)
                    etRecDate.setText(selectedDateStr)
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        val editCal = Calendar.getInstance()
        etEditRecFilterDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, y, m, d ->
                    editCal.set(y, m, d)
                    editFilterDateStr = sdf.format(editCal.time)
                    etEditRecFilterDate.setText(editFilterDateStr)
                },
                editCal.get(Calendar.YEAR),
                editCal.get(Calendar.MONTH),
                editCal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        val modeAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, modes)
        modeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spRecMode.adapter = modeAdapter

        fetchNextReceiptNo()
        loadCustomers()
        refreshBillWiseGrid()

        etSearchCustomer.setOnClickListener { showCustomerSearchDialog() }

        val amountWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                allocateAmountToBills()
                refreshBillWiseGrid()
            }
            override fun afterTextChanged(s: Editable?) {}
        }
        etRecAmount.addTextChangedListener(amountWatcher)
        etRecDiscount.addTextChangedListener(amountWatcher)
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

            val hdr = LinearLayout(this@SalesReceiptActivity).apply {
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
            hdr.addView(TextView(this@SalesReceiptActivity).apply {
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

    private fun buildReceiptUi() {
        val outerRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pageBg)
        }

        // 1. TOP GREEN HEADER BAR
        val topHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(greenDark, greenPrimary)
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
            text = "🧾"
            textSize = 22f
            setPadding(0, 0, dp(8), 0)
        })

        topHeader.addView(TextView(this).apply {
            text = "Sales Receipt"
            textSize = 19f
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
            setTextColor(Color.parseColor("#DCFCE7"))
        })
        shopBrandBox.addView(shopNameStack)
        topHeader.addView(shopBrandBox)

        topHeader.addView(View(this).apply {
            setBackgroundColor(Color.parseColor("#86EFAC"))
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
                startActivity(Intent(this@SalesReceiptActivity, DashboardActivity::class.java))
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

        // 2. SECTION PILL BANNER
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
        tvRecHeader = TextView(this).apply {
            text = "📊  SALES RECEIPT (BILL-WISE)"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(greenDark)
            background = roundBg(greenPillBg, 20, greenSoftBorder, 1)
            setPadding(dp(14), dp(6), dp(14), dp(6))
        }
        bannerRow.addView(tvRecHeader)
        bannerRow.addView(View(this).apply {
            setBackgroundColor(borderGray)
            layoutParams = LinearLayout.LayoutParams(0, dp(1), 1f).apply {
                marginStart = dp(8)
            }
        })
        body.addView(bannerRow)

        // 3. MODE TABS: [+ NEW RECEIPT] | [✎ EDIT / DEL RECEIPT]
        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

        btnModeNewRec = TextView(this).apply {
            text = "⊕  NEW RECEIPT"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = pillGradientBg(greenDark, greenPrimary, 12)
            setPadding(dp(8), dp(11), dp(8), dp(11))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(5)
            }
            setOnClickListener { switchToNewMode() }
        }

        btnModeEditRec = TextView(this).apply {
            text = "✎  EDIT / DEL RECEIPT"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(greenDark)
            gravity = Gravity.CENTER
            background = roundBg(cardWhite, 12, greenPrimary, 1)
            setPadding(dp(8), dp(11), dp(8), dp(11))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(5)
            }
            setOnClickListener { switchToEditMode() }
        }
        modeRow.addView(btnModeNewRec)
        modeRow.addView(btnModeEditRec)
        body.addView(modeRow)

        // 4. EDIT / DELETE RECEIPT FILTER PANEL (Requires explicit SUBMIT click)
        layoutEditRecPanel = LinearLayout(this).apply {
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
        layoutEditRecPanel.addView(TextView(this).apply {
            text = "🔍  Filter Saved Receipts (Select Date & Customer, then tap SUBMIT)"
            textSize = 12f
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
        etEditRecFilterDate = EditText(this).apply {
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
        spEditRecFilterCustomer = Spinner(this).apply {
            background = roundBg(cardWhite, 9, borderGray, 1)
            minimumHeight = dp(40)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f).apply {
                marginStart = dp(5)
            }
        }
        editFilterRow.addView(etEditRecFilterDate)
        editFilterRow.addView(spEditRecFilterCustomer)
        layoutEditRecPanel.addView(editFilterRow)

        btnEditRecSubmit = Button(this).apply {
            text = "SUBMIT"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBg(orangeEdit, 10)
            minHeight = dp(40)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
            setOnClickListener { loadReceiptsForEditFilter() }
        }
        layoutEditRecPanel.addView(btnEditRecSubmit)

        llMatchingRecList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        layoutEditRecPanel.addView(llMatchingRecList)
        body.addView(layoutEditRecPanel)

        // 5. ROW 1: [1. Receipt Date *] | [Receipt No]
        val recDateBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundBg(Color.parseColor("#F8FAFC"), 10, borderGray, 1)
            setPadding(dp(10), dp(4), dp(6), dp(4))
        }
        etRecDate = EditText(this).apply {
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
            background = roundBg(greenPillBg, 8, greenSoftBorder, 1)
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
            setOnClickListener { etRecDate.performClick() }
        }
        recDateBox.addView(etRecDate)
        recDateBox.addView(calIconBtn)

        etRecNo = EditText(this).apply {
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            background = roundBg(greenPillBg, 10, greenSoftBorder, 1)
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }

        body.addView(
            twoCardRow(
                makeInputCard(
                    makeSmallBadge("📅", greenPillBg, greenDark),
                    "1. Receipt Date *",
                    inkDark,
                    recDateBox
                ),
                makeInputCard(
                    makeSmallBadge("🏷", greenPillBg, greenDark),
                    "Receipt No",
                    inkDark,
                    etRecNo
                )
            )
        )

        // 6. ROW 2: [2. Customer Name (Tap to Search) *]
        val custSearchBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundBg(Color.parseColor("#F8FAFC"), 10, borderGray, 1)
            setPadding(dp(10), dp(4), dp(6), dp(4))
        }
        etSearchCustomer = EditText(this).apply {
            hint = "Tap here to search customer..."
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
            background = roundBg(greenPillBg, 8, greenSoftBorder, 1)
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            setOnClickListener { showCustomerSearchDialog() }
        }
        custSearchBox.addView(etSearchCustomer)
        custSearchBox.addView(searchBtnIcon)

        body.addView(
            makeInputCard(
                makeSmallBadge("👥", greenPillBg, greenDark),
                "2. Customer Name (Tap to Search) *",
                inkDark,
                custSearchBox
            ).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(9)
                }
            }
        )

        // 7. YELLOW OUTSTANDING BALANCE BANNER
        val outstandingBanner = LinearLayout(this).apply {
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
        outstandingBanner.addView(TextView(this).apply {
            text = "⚖️"
            textSize = 20f
            setPadding(0, 0, dp(8), 0)
        })
        tvCustOutstanding = TextView(this).apply {
            text = "Total Outstanding Balance:  Rs. 0.00"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(redBalance)
        }
        outstandingBanner.addView(tvCustOutstanding)
        body.addView(outstandingBanner)

        // 8. ROW 3: [Received Amount (Rs) *] | [Discount (Rs)]
        etRecAmount = EditText(this).apply {
            hint = "0.00"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(inkDark)
            setHintTextColor(inkMuted)
            background = roundBg(Color.parseColor("#F8FAFC"), 10, borderGray, 1)
            setPadding(dp(10), dp(9), dp(10), dp(9))
        }

        etRecDiscount = EditText(this).apply {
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
                    makeSmallBadge("₹", greenBright, Color.WHITE, roundCircle = true),
                    "Received Amount (Rs) *",
                    greenDark,
                    etRecAmount
                ),
                makeInputCard(
                    makeSmallBadge("%", redBalance, Color.WHITE, roundCircle = true),
                    "Discount (Rs)",
                    redBalance,
                    etRecDiscount
                )
            )
        )

        // 9. ROW 4: [Total Settled Green Card] | [Payment Mode *]
        val settledCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundBg(greenPillBg, 14, greenSoftBorder, 1)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        settledCard.addView(TextView(this).apply {
            text = "💳"
            textSize = 22f
            setPadding(0, 0, dp(10), 0)
        })
        tvRecTotalSettled = TextView(this).apply {
            text = "Total Settled:\nRs. 0.00"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(greenDark)
        }
        settledCard.addView(tvRecTotalSettled)

        spRecMode = Spinner(this).apply {
            background = roundBg(Color.parseColor("#F8FAFC"), 10, borderGray, 1)
            minimumHeight = dp(40)
        }
        val payModeCard = makeInputCard(
            makeSmallBadge("👛", Color.parseColor("#7E22CE"), Color.WHITE),
            "Payment Mode *",
            inkDark,
            spRecMode
        )

        body.addView(twoCardRow(settledCard, payModeCard))

        // 10. BILL-WISE PENDING DETAILS TABLE CARD
        val billCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardWhite, 14, greenSoftBorder, 1)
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
                intArrayOf(greenDark, greenPrimary)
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
            text = "📄  BILL-WISE PENDING DETAILS (Tap a bill to pay it directly)"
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

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(greenPrimary)
            setPadding(dp(6), dp(8), dp(6), dp(8))
        }
        val colDefs = listOf(
            Pair("Bill No", 78),
            Pair("Date", 88),
            Pair("Bill Amt", 82),
            Pair("Pending", 82),
            Pair("This Rec+Disc", 98),
            Pair("New Bal", 82)
        )
        for ((title, wDp) in colDefs) {
            headerRow.addView(TextView(this).apply {
                text = title
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = if (title == "Bill No" || title == "Date") Gravity.START else Gravity.END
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
        etRecRemarks = EditText(this).apply {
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
                makeSmallBadge("📝", greenPillBg, greenDark),
                "Remarks / Notes",
                greenDark,
                etRecRemarks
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
        btnSaveReceipt = Button(this).apply {
            text = "💾   SUBMIT & SAVE RECEIPT"
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = pillGradientBg(greenDark, greenPrimary, 26)
            minHeight = dp(50)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(9)
            }
            setOnClickListener { handleSaveOrUpdateReceipt() }
        }
        body.addView(btnSaveReceipt)

        btnSendWhatsappReceipt = Button(this).apply {
            text = "➤   SEND JPG RECEIPT (3-INCH THERMAL / WHATSAPP)"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = pillGradientBg(greenBright, Color.parseColor("#22C55E"), 26)
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                if (selectedCustomerId.isEmpty() || selectedCustomerName.isEmpty()) {
                    Toast.makeText(this@SalesReceiptActivity, "Please select a Customer first", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val amt = etRecAmount.text.toString().toDoubleOrNull() ?: 0.0
                val disc = etRecDiscount.text.toString().toDoubleOrNull() ?: 0.0
                if (amt + disc <= 0.0) {
                    Toast.makeText(this@SalesReceiptActivity, "Enter valid Receipt Amount or Discount", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                allocateAmountToBills()
                val bmp = generateReceiptJpgBitmap()
                val recNo = etRecNo.text.toString().trim().ifEmpty { "REC" }
                shareBitmapJpgToWhatsapp(bmp, recNo, selectedCustomerPhone)
            }
        }
        body.addView(btnSendWhatsappReceipt)

        setContentView(outerRoot)
    }

    private fun handleSaveOrUpdateReceipt() {
        val amount = etRecAmount.text.toString().toDoubleOrNull() ?: 0.0
        val discount = etRecDiscount.text.toString().toDoubleOrNull() ?: 0.0
        val totalSettled = amount + discount
        val recNo = etRecNo.text.toString().trim()
        val mode = spRecMode.selectedItem?.toString() ?: "Cash"
        val remarks = etRecRemarks.text.toString().trim()

        if (selectedCustomerId.isEmpty()) {
            Toast.makeText(this, "Please select a Customer", Toast.LENGTH_SHORT).show()
            return
        }
        if (totalSettled <= 0.0) {
            Toast.makeText(this, "Enter valid Receipt Amount or Discount", Toast.LENGTH_SHORT).show()
            return
        }
        if (isEditMode && editingReceiptDocId.isEmpty()) {
            Toast.makeText(this, "Please select a receipt above to edit", Toast.LENGTH_SHORT).show()
            return
        }

        btnSaveReceipt.isEnabled = false
        allocateAmountToBills()

        val receiptBitmap = generateReceiptJpgBitmap()
        val targetCustName = selectedCustomerName
        val targetPhone = selectedCustomerPhone

        val allocationsForDb = ArrayList<Any>()
        for (b in pendingBills) {
            if (b.allocatedNow > 0.0) {
                val allocMap = HashMap<String, Any>()
                allocMap["billDocId"] = b.docId
                allocMap["billNo"] = b.billNo
                allocMap["billDate"] = b.date
                allocMap["allocatedAmount"] = b.allocatedNow
                allocMap["remainingBalance"] = (b.pendingAmount - b.allocatedNow).coerceAtLeast(0.0)
                allocationsForDb.add(allocMap)
            }
        }

        if (isEditMode && editingReceiptDocId.isNotEmpty()) {
            val updateData = hashMapOf<String, Any>(
                "receiptNo" to recNo,
                "date" to selectedDateStr,
                "customerId" to selectedCustomerId,
                "customerName" to selectedCustomerName,
                "amount" to amount,
                "discount" to discount,
                "totalSettled" to totalSettled,
                "payMode" to mode,
                "paymentMode" to mode,
                "remarks" to remarks,
                "billAllocations" to allocationsForDb
            )
            db.collection("receipts").document(editingReceiptDocId).update(updateData)
                .addOnSuccessListener {
                    applyReceiptBillUpdates(totalSettled, recNo, targetCustName, targetPhone, receiptBitmap)
                }
                .addOnFailureListener {
                    btnSaveReceipt.isEnabled = true
                    Toast.makeText(this, "Failed to update receipt", Toast.LENGTH_SHORT).show()
                }
        } else {
            val recId = db.collection("receipts").document().id
            val recData = hashMapOf(
                "id" to recId,
                "receiptNo" to recNo,
                "date" to selectedDateStr,
                "customerId" to selectedCustomerId,
                "customerName" to selectedCustomerName,
                "amount" to amount,
                "discount" to discount,
                "totalSettled" to totalSettled,
                "payMode" to mode,
                "paymentMode" to mode,
                "remarks" to remarks,
                "billAllocations" to allocationsForDb,
                "timestamp" to System.currentTimeMillis()
            )

            db.collection("receipts").document(recId).set(recData)
                .addOnSuccessListener {
                    applyReceiptBillUpdates(totalSettled, recNo, targetCustName, targetPhone, receiptBitmap)
                }
                .addOnFailureListener {
                    btnSaveReceipt.isEnabled = true
                    Toast.makeText(this, "Failed to save receipt", Toast.LENGTH_SHORT).show()
                }
        }
    }

    private fun generateReceiptJpgBitmap(): Bitmap {
        val width = 576
        val pad = 18f

        val settledBills = pendingBills.filter { it.allocatedNow > 0.005 }
        val rowCount = settledBills.size.coerceAtLeast(1)

        val minPortraitHeight = 840
        val estimatedHeight = 560 + (rowCount * 38)
        val height = maxOf(minPortraitHeight, estimatedHeight)

        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val boldType = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val regType = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        val italicBold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
        val italicReg = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)

        val pTitle = Paint().apply {
            color = Color.BLACK
            textSize = 31f
            typeface = boldType
            textAlign = Paint.Align.CENTER
        }
        val pSub = Paint().apply {
            color = Color.BLACK
            textSize = 17.5f
            typeface = boldType
            textAlign = Paint.Align.CENTER
        }
        val pPhoneLeft = Paint().apply {
            color = Color.BLACK
            textSize = 18.5f
            typeface = boldType
            textAlign = Paint.Align.LEFT
        }
        val pPhoneRight = Paint().apply {
            color = Color.BLACK
            textSize = 18.5f
            typeface = boldType
            textAlign = Paint.Align.RIGHT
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
        y += 25f
        canvas.drawText("Shop No B98, Periyar Vegetable Market", cx, y, pSub)
        y += 22f
        canvas.drawText("Koyambedu , Chennai - 107", cx, y, pSub)
        y += 28f
        canvas.drawText("9841666651", pad, y, pPhoneLeft)
        canvas.drawText("9840457613", width - pad, y, pPhoneRight)

        y += 14f
        canvas.drawLine(pad, y, width - pad, y, pDash)

        y += 28f
        val custDisplay = selectedCustomerName.ifEmpty { "Customer" }.take(22)
        canvas.drawText("Name : $custDisplay", pad, y, pBodyBold)
        canvas.drawText("Date : $selectedDateStr", width - pad, y, pBodyRightBold)
        canvas.drawLine(pad + 60f, y + 5f, 345f, y + 5f, pSolid)
        canvas.drawLine(width - 145f, y + 5f, width - pad, y + 5f, pSolid)

        y += 24f
        val recNo = etRecNo.text.toString().trim()
        val payMode = spRecMode.selectedItem?.toString() ?: "Cash"
        canvas.drawText("Receipt No : $recNo", pad, y, pBodyReg)
        canvas.drawText("Mode : $payMode", width - pad, y, pBodyRightBold)

        y += 14f
        canvas.drawLine(pad, y, width - pad, y, pDash)

        y += 26f
        val colBillX = pad
        val colDateX = 290f
        val colPendX = 430f
        val colPaidX = width - pad

        canvas.drawText("Bill / Ref", colBillX, y, pBodyBold)
        canvas.drawText("Date", colDateX, y, pBodyRightBold)
        canvas.drawText("Due", colPendX, y, pBodyRightBold)
        canvas.drawText("Settled", colPaidX, y, pBodyRightBold)

        y += 12f
        canvas.drawLine(pad, y, width - pad, y, pDash)

        val receivedAmt = etRecAmount.text.toString().toDoubleOrNull() ?: 0.0
        val discountAmt = etRecDiscount.text.toString().toDoubleOrNull() ?: 0.0
        val totalSettled = receivedAmt + discountAmt

        if (settledBills.isNotEmpty()) {
            for (b in settledBills) {
                y += 30f
                canvas.drawText(b.billNo.take(14), colBillX, y, pBodyReg)
                canvas.drawText(b.date, colDateX, y, pBodyRightReg)
                canvas.drawText(String.format(Locale.getDefault(), "%.2f", b.pendingAmount), colPendX, y, pBodyRightReg)
                canvas.drawText(String.format(Locale.getDefault(), "%.2f", b.allocatedNow), colPaidX, y, pBodyRightReg)
            }
        } else {
            y += 30f
            canvas.drawText("On-Account Receipt", colBillX, y, pBodyReg)
            canvas.drawText(selectedDateStr, colDateX, y, pBodyRightReg)
            canvas.drawText(String.format(Locale.getDefault(), "%.2f", calculatedTotalOutstanding), colPendX, y, pBodyRightReg)
            canvas.drawText(String.format(Locale.getDefault(), "%.2f", totalSettled), colPaidX, y, pBodyRightReg)
        }

        y += 24f
        canvas.drawLine(pad, y, width - pad, y, pDash)

        val opBal = calculatedTotalOutstanding
        val closingBal = (opBal - totalSettled).coerceAtLeast(0.0)

        val labelX = 375f
        val colonX = 392f
        val valX = width - pad

        val pLabelBold = Paint().apply {
            color = Color.BLACK
            textSize = 17.5f
            typeface = boldType
            textAlign = Paint.Align.RIGHT
        }
        val pLabelReg = Paint().apply {
            color = Color.BLACK
            textSize = 17f
            typeface = regType
            textAlign = Paint.Align.RIGHT
        }

        y += 28f
        canvas.drawText("Op. Bal", labelX, y, pLabelBold)
        canvas.drawText(":", colonX, y, pLabelBold)
        canvas.drawText(String.format(Locale.getDefault(), "Rs. %,.2f", opBal), valX, y, pBodyRightBold)

        y += 14f
        canvas.drawLine(pad, y, width - pad, y, pDash)

        y += 28f
        canvas.drawText("Received Amount", labelX, y, pLabelReg)
        canvas.drawText(":", colonX, y, pLabelReg)
        canvas.drawText(String.format(Locale.getDefault(), "Rs. %,.2f", receivedAmt), valX, y, pBodyRightReg)

        y += 26f
        canvas.drawText("Discount", labelX, y, pLabelReg)
        canvas.drawText(":", colonX, y, pLabelReg)
        canvas.drawText(String.format(Locale.getDefault(), "Rs. %,.2f", discountAmt), valX, y, pBodyRightReg)

        y += 10f
        canvas.drawLine(pad, y, width - pad, y, pSolid)

        y += 28f
        canvas.drawText("Closing Bal", labelX, y, pLabelBold)
        canvas.drawText(":", colonX, y, pLabelBold)
        canvas.drawText(String.format(Locale.getDefault(), "Rs. %,.2f", closingBal), valX, y, pBodyRightBold)

        y += 14f
        canvas.drawLine(pad, y, width - pad, y, pDash)

        y += 32f
        val pGpay = Paint().apply {
            color = Color.BLACK
            textSize = 20.5f
            typeface = boldType
            textAlign = Paint.Align.CENTER
        }
        val pAcc = Paint().apply {
            color = Color.BLACK
            textSize = 16f
            typeface = boldType
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("GPay No : 9841666651", cx, y, pGpay)
        y += 26f
        canvas.drawText("A/c No : ATE TOMATO WHOLESALE MERCHANT", cx, y, pAcc)

        y += 38f
        val pThank = Paint().apply {
            color = Color.BLACK
            textSize = 25f
            typeface = italicBold
            textAlign = Paint.Align.CENTER
        }
        val pVisit = Paint().apply {
            color = Color.BLACK
            textSize = 20f
            typeface = italicReg
            textAlign = Paint.Align.CENTER
        }
        canvas.drawLine(pad, y - 8f, cx - 98f, y - 8f, pSolid)
        canvas.drawText("Thank You !", cx, y, pThank)
        canvas.drawLine(cx + 98f, y - 8f, width - pad, y - 8f, pSolid)

        y += 26f
        canvas.drawText("Visit Again...", cx, y, pVisit)

        val finalHeight = (y + 30f).toInt().coerceAtLeast(820).coerceAtMost(height)
        return Bitmap.createBitmap(bmp, 0, 0, width, finalHeight)
    }

    private fun promptWhatsappJpgAfterSave(recNo: String, custName: String, phone: String, receiptBitmap: Bitmap) {
        AlertDialog.Builder(this)
            .setTitle("Receipt $recNo Saved")
            .setMessage("Send 3-inch JPG receipt to $custName on WhatsApp / Printer now?")
            .setPositiveButton("SEND JPG RECEIPT") { _, _ ->
                shareBitmapJpgToWhatsapp(receiptBitmap, recNo, phone)
            }
            .setNegativeButton("Later", null)
            .show()
    }

    private fun shareBitmapJpgToWhatsapp(bitmap: Bitmap, recNo: String, rawPhone: String) {
        try {
            val safeRec = recNo.replace("[^A-Za-z0-9_-]".toRegex(), "_")
            val fileName = "Receipt_${safeRec}_${System.currentTimeMillis()}.jpg"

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
                    startActivity(Intent.createChooser(shareIntent, "Send / Print 3-Inch Receipt JPG"))
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Error sharing JPG receipt: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun clearJsonArray(arr: JSONArray) {
        while (arr.length() > 0) arr.remove(0)
    }

    private fun applyReceiptBillUpdates(
        totalSettled: Double,
        recNo: String,
        targetCustName: String,
        targetPhone: String,
        receiptBitmap: Bitmap
    ) {
        for (b in pendingBills) {
            if (b.allocatedNow > 0.0) {
                val newPaid = b.alreadyPaid + b.allocatedNow
                val newBal = (b.totalAmount - newPaid).coerceAtLeast(0.0)
                val status = if (newBal <= 0.01) "Paid" else "Partial"
                db.collection("sales").document(b.docId).update(
                    mapOf(
                        "paidAmount" to newPaid,
                        "balanceAmount" to newBal,
                        "paymentStatus" to status
                    )
                )
            }
        }

        val updatedBalance = (calculatedTotalOutstanding - totalSettled).coerceAtLeast(0.0)
        db.collection("customers").document(selectedCustomerId)
            .set(mapOf("currentBalance" to updatedBalance), SetOptions.merge())
            .addOnCompleteListener {
                val msg = if (isEditMode) "Receipt Updated Successfully!" else "Receipt Saved & Bill-wise Adjusted!"
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                editingReceiptDocId = ""
                clearJsonArray(oldAllocationsJson)
                resetForm()
                if (isEditMode) loadReceiptsForEditFilter()
                promptWhatsappJpgAfterSave(recNo, targetCustName, targetPhone, receiptBitmap)
            }
    }

    private fun switchToNewMode() {
        isEditMode = false
        editingReceiptDocId = ""
        clearJsonArray(oldAllocationsJson)
        layoutEditRecPanel.visibility = View.GONE

        btnModeNewRec.background = pillGradientBg(greenDark, greenPrimary, 12)
        btnModeNewRec.setTextColor(Color.WHITE)

        btnModeEditRec.background = roundBg(cardWhite, 12, greenPrimary, 1)
        btnModeEditRec.setTextColor(greenDark)

        tvRecHeader.text = "📊  SALES RECEIPT (BILL-WISE)"
        btnSaveReceipt.text = "💾   SUBMIT & SAVE RECEIPT"
        btnSaveReceipt.background = pillGradientBg(greenDark, greenPrimary, 26)
        resetForm()
    }

    private fun switchToEditMode() {
        isEditMode = true
        editingReceiptDocId = ""
        clearJsonArray(oldAllocationsJson)
        layoutEditRecPanel.visibility = View.VISIBLE
        llMatchingRecList.removeAllViews()

        btnModeEditRec.background = pillGradientBg(orangeEdit, Color.parseColor("#EA580C"), 12)
        btnModeEditRec.setTextColor(Color.WHITE)

        btnModeNewRec.background = roundBg(cardWhite, 12, greenPrimary, 1)
        btnModeNewRec.setTextColor(greenDark)

        tvRecHeader.text = "✎  EDIT / DELETE SALES RECEIPT"
        btnSaveReceipt.text = "✓   UPDATE RECEIPT & BILLS"
        btnSaveReceipt.background = pillGradientBg(orangeEdit, Color.parseColor("#EA580C"), 26)
        resetForm()
    }

    private fun loadReceiptsForEditFilter() {
        val selectedFilterCust = spEditRecFilterCustomer.selectedItem?.toString() ?: "All Customers"
        llMatchingRecList.removeAllViews()
        btnEditRecSubmit.isEnabled = false

        llMatchingRecList.addView(TextView(this).apply {
            text = "Loading receipts..."
            setTextColor(inkMuted)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        })

        db.collection("receipts")
            .whereEqualTo("date", editFilterDateStr)
            .get()
            .addOnSuccessListener { snap ->
                btnEditRecSubmit.isEnabled = true
                llMatchingRecList.removeAllViews()

                val sortedDocs = snap.documents.sortedWith(
                    compareByDescending<DocumentSnapshot> {
                        (it.getString("receiptNo") ?: "").filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0
                    }.thenByDescending {
                        it.getLong("timestamp") ?: 0L
                    }
                )

                var matchCount = 0

                for (doc in sortedDocs) {
                    val cName = doc.getString("customerName") ?: ""
                    if (selectedFilterCust != "All Customers" && !cName.equals(selectedFilterCust, ignoreCase = true)) {
                        continue
                    }

                    matchCount++
                    val rNo = doc.getString("receiptNo") ?: doc.id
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
                    val amtStr = String.format(Locale.getDefault(), "%.2f", amt)
                    val infoTv = TextView(this).apply {
                        text = "$rNo | $cName\n$pMode | Rec: Rs. $amtStr$discInfo"
                        setTextColor(greenDark)
                        setTypeface(null, Typeface.BOLD)
                        textSize = 12.5f
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }

                    val editBtn = TextView(this).apply {
                        text = "EDIT"
                        setTextColor(Color.WHITE)
                        background = roundBg(Color.parseColor("#1D4ED8"), 7)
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
                            doc.data?.let { populateFormFromReceiptDoc(doc.id, it) }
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
                            doc.data?.let { confirmAndDeleteReceipt(doc.id, rNo, it) }
                        }
                    }

                    rowCard.addView(infoTv)
                    rowCard.addView(editBtn)
                    rowCard.addView(delBtn)
                    llMatchingRecList.addView(rowCard)
                }

                if (matchCount == 0) {
                    llMatchingRecList.addView(TextView(this).apply {
                        text = "No receipts found for $editFilterDateStr ($selectedFilterCust)."
                        setTextColor(redBalance)
                        textSize = 12.5f
                        setPadding(dp(8), dp(8), dp(8), dp(8))
                    })
                }
            }
            .addOnFailureListener {
                btnEditRecSubmit.isEnabled = true
                llMatchingRecList.removeAllViews()
                Toast.makeText(this, "Error loading receipts", Toast.LENGTH_SHORT).show()
            }
    }

    private fun confirmAndDeleteReceipt(docId: String, rNo: String, data: Map<String, Any>) {
        AlertDialog.Builder(this)
            .setTitle("Delete Receipt")
            .setMessage("Are you sure you want to delete $rNo? Bill balances and Customer outstanding will be restored.")
            .setPositiveButton("DELETE") { _, _ ->
                deleteReceiptAndRestore(docId, data)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun deleteReceiptAndRestore(docId: String, data: Map<String, Any>) {
        val custId = data["customerId"]?.toString() ?: ""
        val amt = (data["amount"] as? Number)?.toDouble() ?: 0.0
        val disc = (data["discount"] as? Number)?.toDouble() ?: 0.0
        val totalRev = amt + disc
        val rawAllocs = data["billAllocations"] as? List<*>

        db.collection("receipts").document(docId).delete()
            .addOnSuccessListener {
                if (rawAllocs != null) {
                    for (entry in rawAllocs) {
                        val map = entry as? Map<*, *> ?: continue
                        val bDocId = map["billDocId"]?.toString() ?: ""
                        val allocAmt = (map["allocatedAmount"] as? Number)?.toDouble() ?: 0.0
                        if (bDocId.isNotEmpty() && allocAmt > 0.0) {
                            val saleRef = db.collection("sales").document(bDocId)
                            db.runTransaction { tr ->
                                val snap = tr.get(saleRef)
                                if (snap.exists()) {
                                    val total = snap.getDouble("grandTotal") ?: snap.getDouble("amount") ?: 0.0
                                    val currPaid = snap.getDouble("paidAmount") ?: 0.0
                                    val restoredPaid = (currPaid - allocAmt).coerceAtLeast(0.0)
                                    val restoredBal = (total - restoredPaid).coerceAtLeast(0.0)
                                    val status = if (restoredPaid <= 0.01) "Unpaid" else "Partial"
                                    tr.update(
                                        saleRef,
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

                if (custId.isNotEmpty()) {
                    val custRef = db.collection("customers").document(custId)
                    db.runTransaction { tr ->
                        val snap = tr.get(custRef)
                        if (snap.exists()) {
                            val curr = snap.getDouble("currentBalance") ?: 0.0
                            tr.update(custRef, "currentBalance", curr + totalRev)
                        }
                    }
                }

                if (editingReceiptDocId == docId) {
                    editingReceiptDocId = ""
                    resetForm()
                }
                Toast.makeText(this, "Receipt Deleted & Balances Restored!", Toast.LENGTH_SHORT).show()
                loadReceiptsForEditFilter()
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to delete receipt", Toast.LENGTH_SHORT).show()
            }
    }

    private fun populateFormFromReceiptDoc(docId: String, data: Map<String, Any>) {
        editingReceiptDocId = docId
        oldReceiptCustomerId = data["customerId"]?.toString() ?: ""
        oldReceiptAmount = (data["amount"] as? Number)?.toDouble() ?: 0.0
        oldReceiptDiscount = (data["discount"] as? Number)?.toDouble() ?: 0.0

        val rNo = data["receiptNo"]?.toString() ?: ""
        val cName = data["customerName"]?.toString() ?: ""
        val rDate = data["date"]?.toString() ?: editFilterDateStr
        val pMode = (data["payMode"] ?: data["paymentMode"])?.toString() ?: "Cash"
        val remarks = data["remarks"]?.toString() ?: ""

        selectedDateStr = rDate
        selectedCustomerId = oldReceiptCustomerId
        selectedCustomerName = cName
        targetSpecificBillDocId = ""

        val foundCust = customerList.find { it.id == oldReceiptCustomerId || it.name.equals(cName, ignoreCase = true) }
        selectedCustomerOpBal = foundCust?.opBal ?: 0.0
        selectedCustomerPhone = foundCust?.phone ?: ""

        etRecDate.setText(rDate)
        etRecNo.setText(rNo)
        etSearchCustomer.setText(cName)
        etRecRemarks.setText(remarks)

        val modeIdx = modes.indexOfFirst { it.equals(pMode, ignoreCase = true) }
        if (modeIdx >= 0) spRecMode.setSelection(modeIdx)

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
                val saleRef = db.collection("sales").document(bDocId)
                db.runTransaction { tr ->
                    val snap = tr.get(saleRef)
                    if (snap.exists()) {
                        val total = snap.getDouble("grandTotal") ?: snap.getDouble("amount") ?: 0.0
                        val currPaid = snap.getDouble("paidAmount") ?: 0.0
                        val revPaid = (currPaid - prevAlloc).coerceAtLeast(0.0)
                        val revBal = (total - revPaid).coerceAtLeast(0.0)
                        tr.update(saleRef, mapOf("paidAmount" to revPaid, "balanceAmount" to revBal))
                    }
                }
            }
        }

        etRecAmount.setText(String.format(Locale.US, "%.2f", oldReceiptAmount))
        etRecDiscount.setText(if (oldReceiptDiscount > 0.0) String.format(Locale.US, "%.2f", oldReceiptDiscount) else "")
        loadPendingBillsForCustomer(selectedCustomerId, selectedCustomerName, selectedCustomerOpBal)
        Toast.makeText(this, "Loaded $rNo for editing", Toast.LENGTH_SHORT).show()
    }

    private fun showCustomerSearchDialog() {
        if (customerList.isEmpty()) {
            Toast.makeText(this, "Loading customers, please wait...", Toast.LENGTH_SHORT).show()
            loadCustomers()
            return
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(8))
        }

        val searchInput = EditText(this).apply {
            hint = "Type customer name to filter..."
            setSingleLine(true)
            background = roundBg(Color.parseColor("#F8FAFC"), 10, borderGray, 1)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        container.addView(searchInput)

        val listView = ListView(this)
        val filtered = ArrayList<CustomerItem>(customerList)
        val displayNames = ArrayList<String>()
        for (c in filtered) {
            displayNames.add(c.name)
        }

        val listAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, displayNames)
        listView.adapter = listAdapter
        container.addView(listView)

        val dialog = AlertDialog.Builder(this)
            .setTitle("Select Customer")
            .setView(container)
            .setNegativeButton("Close", null)
            .create()

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s?.toString()?.trim()?.lowercase(Locale.getDefault()) ?: ""
                filtered.clear()
                displayNames.clear()
                for (item in customerList) {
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
            selectedCustomerId = chosen.id
            selectedCustomerName = chosen.name
            selectedCustomerPhone = chosen.phone
            selectedCustomerOpBal = chosen.opBal
            targetSpecificBillDocId = ""
            etSearchCustomer.setText(chosen.name)
            tvCustOutstanding.text = "Calculating Outstanding..."
            loadPendingBillsForCustomer(chosen.id, chosen.name, chosen.opBal)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun loadPendingBillsForCustomer(custId: String, custName: String, opBal: Double) {
        pendingBills.clear()
        refreshBillWiseGrid()

        db.collection("sales")
            .get()
            .addOnSuccessListener { snap ->
                pendingBills.clear()
                var totalBillsPending = 0.0

                for (doc in snap) {
                    val docCustId = doc.getString("customerId") ?: ""
                    val docCustName = (doc.getString("customerName") ?: doc.getString("name") ?: "").trim()
                    if (docCustId != custId && !docCustName.equals(custName, ignoreCase = true)) continue

                    val total = safeNum(doc, "grandTotal", "amount")
                    val directCash = safeNum(doc, "cash", "cashAmt")
                    val directGpay = safeNum(doc, "gpay", "gpayAmt")
                    val creditAmt = safeNum(doc, "credit", "creditAmt")
                    val pMode = (doc.getString("payMode") ?: doc.getString("paymentMode") ?: "Credit").trim()

                    val billCreditPortion = when {
                        creditAmt > 0.01 -> creditAmt
                        directCash > 0.01 || directGpay > 0.01 -> (total - (directCash + directGpay)).coerceAtLeast(0.0)
                        pMode.equals("Credit", ignoreCase = true) -> total
                        else -> 0.0
                    }
                    if (billCreditPortion <= 0.01) continue

                    val paid = safeNum(doc, "paidAmount")
                    val bal = if (doc.contains("balanceAmount")) {
                        safeNum(doc, "balanceAmount").coerceAtMost(billCreditPortion)
                    } else {
                        (billCreditPortion - paid).coerceAtLeast(0.0)
                    }

                    if (bal > 0.01) {
                        totalBillsPending += bal
                        pendingBills.add(
                            PendingBill(
                                docId = doc.id,
                                billNo = doc.getString("billNo") ?: doc.id,
                                date = doc.getString("date") ?: "-",
                                totalAmount = billCreditPortion,
                                alreadyPaid = paid,
                                pendingAmount = bal,
                                timestamp = doc.getLong("timestamp") ?: doc.getLong("createdAt") ?: 0L
                            )
                        )
                    }
                }

                calculatedTotalOutstanding = totalBillsPending + opBal
                tvCustOutstanding.text = String.format(Locale.US, "Total Outstanding Balance:  Rs. %.2f", calculatedTotalOutstanding)

                if (custId.isNotEmpty()) {
                    db.collection("customers").document(custId)
                        .set(mapOf("currentBalance" to calculatedTotalOutstanding), SetOptions.merge())
                }

                pendingBills.sortBy { it.timestamp }
                allocateAmountToBills()
                refreshBillWiseGrid()
            }
    }

    private fun allocateAmountToBills() {
        val amt = etRecAmount.text.toString().toDoubleOrNull() ?: 0.0
        val disc = etRecDiscount.text.toString().toDoubleOrNull() ?: 0.0
        var remaining = amt + disc

        tvRecTotalSettled.text = String.format(Locale.US, "Total Settled:\nRs. %.2f", remaining)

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
                text = if (selectedCustomerId.isEmpty()) {
                    "Select a customer to view bill-wise pending details."
                } else {
                    "No pending credit bills found."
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
                        else -> Color.parseColor("#F0FDF4")
                    }
                )
            }

            rowLayout.addView(makeTableCell(b.billNo, 78, bold = true, colorInt = inkDark))
            rowLayout.addView(makeTableCell(b.date, 88, colorInt = inkDark))
            rowLayout.addView(makeTableCell(String.format(Locale.US, "%.2f", b.totalAmount), 82, alignRight = true))
            rowLayout.addView(makeTableCell(String.format(Locale.US, "%.2f", b.pendingAmount), 82, alignRight = true, bold = true, colorInt = Color.parseColor("#C2410C")))
            rowLayout.addView(makeTableCell(String.format(Locale.US, "%.2f", b.allocatedNow), 98, alignRight = true, bold = true, colorInt = greenDark))
            rowLayout.addView(makeTableCell(String.format(Locale.US, "%.2f", newBal), 82, alignRight = true, bold = true, colorInt = Color.parseColor("#1D4ED8")))

            rowLayout.setOnClickListener {
                targetSpecificBillDocId = b.docId
                val currDisc = etRecDiscount.text.toString().toDoubleOrNull() ?: 0.0
                val netToPay = (b.pendingAmount - currDisc).coerceAtLeast(0.0)
                etRecAmount.setText(String.format(Locale.US, "%.2f", netToPay))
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

    private fun fetchNextReceiptNo() {
        db.collection("receipts").get().addOnSuccessListener { snap ->
            var maxNum = 0
            for (d in snap.documents) {
                val rNo = d.getString("receiptNo") ?: ""
                if (rNo.startsWith("AUTO-", ignoreCase = true)) continue
                val n = rNo.filter { it.isDigit() }.toIntOrNull()
                if (n != null && n > maxNum) maxNum = n
            }
            val nextNo = maxNum + 1
            etRecNo.setText(String.format(Locale.US, "REC-%03d", nextNo))
        }
    }

    private fun loadCustomers() {
        db.collection("customers").get().addOnSuccessListener { snap ->
            customerList.clear()
            editFilterCustomerList.clear()
            editFilterCustomerList.add("All Customers")

            for (doc in snap) {
                val name = (doc.getString("name") ?: doc.getString("customerName") ?: "").trim()
                if (name.isEmpty()) continue
                val phone = (doc.getString("contact") ?: doc.getString("phone") ?: "").trim()
                val bal = safeNum(doc, "currentBalance", "outstanding", "balance")
                val opBal = safeNum(doc, "opbal", "openingBalance")
                customerList.add(CustomerItem(doc.id, name, phone, bal, opBal))
                editFilterCustomerList.add(name)
            }
            customerList.sortBy { it.name.lowercase(Locale.getDefault()) }

            val filterAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, editFilterCustomerList)
            filterAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            spEditRecFilterCustomer.adapter = filterAdapter
        }
    }

    private fun resetForm() {
        selectedCustomerId = ""
        selectedCustomerName = ""
        selectedCustomerPhone = ""
        selectedCustomerOpBal = 0.0
        calculatedTotalOutstanding = 0.0
        targetSpecificBillDocId = ""
        pendingBills.clear()
        refreshBillWiseGrid()

        etSearchCustomer.setText("")
        tvCustOutstanding.text = "Total Outstanding Balance:  Rs. 0.00"
        tvRecTotalSettled.text = "Total Settled:\nRs. 0.00"
        etRecAmount.setText("")
        etRecDiscount.setText("")
        etRecRemarks.setText("")
        spRecMode.setSelection(0)
        btnSaveReceipt.isEnabled = true
        if (!isEditMode) fetchNextReceiptNo() else etRecNo.setText("")
        loadCustomers()
    }
}
