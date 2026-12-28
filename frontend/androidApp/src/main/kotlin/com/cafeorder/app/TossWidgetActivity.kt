package com.cafeorder.app

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.TextView
import android.widget.Button
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.tosspayments.paymentsdk.PaymentWidget
import com.tosspayments.paymentsdk.model.PaymentCallback
import com.tosspayments.paymentsdk.model.PaymentWidgetStatusListener
import com.tosspayments.paymentsdk.model.TossPaymentResult
import com.tosspayments.paymentsdk.view.Agreement
import com.tosspayments.paymentsdk.view.PaymentMethod
import java.text.NumberFormat
import java.util.Locale

/** SDK-provided payment method and agreement views, embedded in our own sandbox screen. */
class TossWidgetActivity : AppCompatActivity() {
    private lateinit var payButton: Button
    private lateinit var notice: TextView
    private var methodsReady = false
    private var agreementReady = false
    private var started = false
    private var completed = false
    private var deadline = 0L
    private val validationErrors = setOf("NEED_CARD_PAYMENT_DETAIL", "NEED_REFUND_ACCOUNT_DETAIL", "NOT_AGREED_TERMS")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // If Android recreated the host during authorization, never launch a second payment request.
        if (savedInstanceState?.getBoolean("started") == true) {
            finishWith("unknown")
            return
        }
        val clientKey = intent.getStringExtra("clientKey").orEmpty()
        val customerKey = intent.getStringExtra("customerKey").orEmpty()
        val orderId = intent.getStringExtra("orderId").orEmpty()
        val orderName = intent.getStringExtra("orderName").orEmpty()
        val amount = intent.getIntExtra("amount", -1)
        deadline = intent.getLongExtra("expiresAt", 0L)
        if (!clientKey.startsWith("test_gck_") || customerKey.length !in 22..255 ||
            !Regex("[A-Za-z0-9_=-]{10,64}").matches(orderId) || orderName.isBlank() ||
            amount <= 0 || deadline <= System.currentTimeMillis()) {
            finishWith("failed")
            return
        }
        setContentView(R.layout.activity_toss_widget)
        val root = findViewById<View>(R.id.toss_root)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }
        WindowCompat.getInsetsController(window, root).isAppearanceLightStatusBars = true
        WindowCompat.getInsetsController(window, root).isAppearanceLightNavigationBars = true
        ViewCompat.requestApplyInsets(root)
        payButton = findViewById(R.id.toss_pay)
        notice = findViewById(R.id.toss_notice)
        val amountText = NumberFormat.getIntegerInstance(Locale.KOREA).format(amount) + "원"
        findViewById<TextView>(R.id.toss_amount).text = amountText
        payButton.text = "$amountText 결제하기"
        payButton.background = GradientDrawable().apply {
            cornerRadius = 10 * resources.displayMetrics.density
            setColor(ColorStateList(
                arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                intArrayOf(ContextCompat.getColor(this@TossWidgetActivity, R.color.siso_payment_hairline),
                    ContextCompat.getColor(this@TossWidgetActivity, R.color.siso_payment_walnut)),
            ))
        }
        payButton.setTextColor(Color.WHITE)
        payButton.backgroundTintList = null
        findViewById<View>(R.id.toss_back).setOnClickListener { closeFromUser() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = closeFromUser()
        })
        try {
            val widget = PaymentWidget(activity = this, clientKey = clientKey, customerKey = customerKey)
            widget.renderPaymentMethods(
                method = findViewById<PaymentMethod>(R.id.toss_payment_methods),
                amount = PaymentMethod.Rendering.Amount(amount),
                paymentWidgetStatusListener = listener(methods = true),
            )
            widget.renderAgreement(
                findViewById<Agreement>(R.id.toss_agreement),
                paymentWidgetStatusListener = listener(methods = false),
            )
            payButton.setOnClickListener {
                if (started || !methodsReady || !agreementReady || completed) return@setOnClickListener
                if (System.currentTimeMillis() >= deadline) { finishWith("cancelled"); return@setOnClickListener }
                started = true
                payButton.isEnabled = false
                showNotice("결제창 연결 중…")
                try {
                    widget.requestPayment(
                        paymentInfo = PaymentMethod.PaymentInfo(orderId = orderId, orderName = orderName),
                        paymentCallback = object : PaymentCallback {
                            override fun onPaymentSuccess(success: TossPaymentResult.Success) = runOnUiThread {
                                val actualAmount = runCatching { success.amount.toString().toBigDecimal().intValueExact() }.getOrNull()
                                val callbackId = success.orderId.orEmpty()
                                val callbackKey = success.paymentKey.orEmpty()
                                if (actualAmount == null || actualAmount != amount || callbackId != orderId || callbackKey.isBlank()) {
                                    finishWith("unknown")
                                } else {
                                    finishWith("authorized", callbackId, callbackKey, actualAmount)
                                }
                            }
                            override fun onPaymentFailed(fail: TossPaymentResult.Fail) = runOnUiThread {
                                if (fail.errorCode.orEmpty() in validationErrors) {
                                    started = false
                                    showNotice("결제수단과 필수 이용약관을 확인해 주세요.")
                                    updateButton()
                                } else if (fail.errorCode.orEmpty() in setOf("INVALID_PAYMENT_RESULT", "INVALID_AMOUNT")) {
                                    finishWith("unknown")
                                } else {
                                    // SDK reported a closed/failed payment. No server approval has been requested.
                                    finishWith(if (fail.errorCode == "PAY_PROCESS_CANCELED") "cancelled" else "failed")
                                }
                            }
                        },
                    )
                } catch (_: Exception) {
                    finishWith("unknown")
                }
            }
        } catch (_: Exception) {
            // No requestPayment was dispatched when widget initialization failed.
            finishWith("failed")
        }
    }

    private fun listener(methods: Boolean) = object : PaymentWidgetStatusListener {
        override fun onLoad() = runOnUiThread {
            if (methods) methodsReady = true else agreementReady = true
            // The SDK already shows its mandatory test-environment banner.
            // Keep our own notice only for loading or validation/error feedback.
            if (methodsReady && agreementReady && !started) showNotice(null)
            updateButton()
        }
        override fun onFail(fail: TossPaymentResult.Fail) = runOnUiThread {
            if (fail.errorCode.orEmpty() in validationErrors) {
                started = false
                showNotice("결제수단과 필수 이용약관을 확인해 주세요.")
                updateButton()
            } else {
                showNotice("결제수단을 불러오지 못했어요. 뒤로 가서 다시 시도해 주세요.")
            }
        }
    }

    private fun showNotice(message: String?) {
        notice.text = message.orEmpty()
        notice.visibility = if (message.isNullOrBlank()) View.GONE else View.VISIBLE
    }

    private fun updateButton() {
        if (::payButton.isInitialized) payButton.isEnabled = methodsReady && agreementReady && !started && !completed
    }

    private fun closeFromUser() = finishWith(if (started) "unknown" else "cancelled")

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("started", started)
        super.onSaveInstanceState(outState)
    }

    private fun finishWith(status: String, orderId: String? = null, paymentKey: String? = null, amount: Int = 0) {
        if (completed) return
        completed = true
        setResult(RESULT_OK, Intent().apply {
            putExtra("result", status)
            if (status == "authorized") {
                putExtra("orderId", orderId)
                putExtra("paymentKey", paymentKey)
                putExtra("amount", amount)
            }
        })
        finish()
    }
}
