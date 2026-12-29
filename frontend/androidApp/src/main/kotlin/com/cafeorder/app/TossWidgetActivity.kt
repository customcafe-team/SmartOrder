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
    private var normalPayText = "결제하기"
    private var statusCheckAvailable = false
    private var leftHostForRequest = false
    // Silence is not a failed payment. Offer a status check, never a second native request.
    private val offerStatusCheck = Runnable { makeStatusCheckAvailable() }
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
        normalPayText = "$amountText 결제하기"
        payButton.text = normalPayText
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
                if (completed) return@setOnClickListener
                if (started) {
                    if (statusCheckAvailable) finishWith("unknown")
                    return@setOnClickListener
                }
                if (!methodsReady || !agreementReady) return@setOnClickListener
                if (System.currentTimeMillis() >= deadline) { finishWith("cancelled"); return@setOnClickListener }
                started = true
                statusCheckAvailable = false
                leftHostForRequest = false
                updateButton()
                showNotice("결제창 연결 중…")
                payButton.removeCallbacks(offerStatusCheck)
                payButton.postDelayed(offerStatusCheck, 8_000L)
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
                                if (completed) return@runOnUiThread
                                if (fail.errorCode.orEmpty() in validationErrors) {
                                    resetRequestState()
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
            if (completed) return@runOnUiThread
            if (fail.errorCode.orEmpty() in validationErrors) {
                resetRequestState()
                showNotice("결제수단과 필수 이용약관을 확인해 주세요.")
                updateButton()
            } else {
                // A render failure before requesting payment can safely release the reservation.
                // Once a request was dispatched, the result must instead be checked.
                finishWith(if (started) "unknown" else "failed")
            }
        }
    }

    private fun showNotice(message: String?) {
        notice.text = message.orEmpty()
        notice.visibility = if (message.isNullOrBlank()) View.GONE else View.VISIBLE
    }

    private fun resetRequestState() {
        started = false
        statusCheckAvailable = false
        leftHostForRequest = false
        if (::payButton.isInitialized) payButton.removeCallbacks(offerStatusCheck)
    }

    private fun makeStatusCheckAvailable() {
        if (!started || completed || !::payButton.isInitialized) return
        statusCheckAvailable = true
        showNotice("결제창에서 돌아왔거나 열리지 않았다면 상태를 확인해 주세요.")
        updateButton()
    }

    private fun updateButton() {
        if (::payButton.isInitialized) {
            payButton.text = if (started && statusCheckAvailable) "결제 상태 확인" else normalPayText
            payButton.isEnabled = !completed && (if (started) statusCheckAvailable else methodsReady && agreementReady)
        }
    }

    override fun onPause() {
        if (started && !completed) leftHostForRequest = true
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (leftHostForRequest && started && !completed) makeStatusCheckAvailable()
    }

    override fun onDestroy() {
        if (::payButton.isInitialized) payButton.removeCallbacks(offerStatusCheck)
        super.onDestroy()
    }

    private fun closeFromUser() = finishWith(if (started) "unknown" else "cancelled")

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("started", started)
        super.onSaveInstanceState(outState)
    }

    private fun finishWith(status: String, orderId: String? = null, paymentKey: String? = null, amount: Int = 0) {
        if (completed) return
        completed = true
        if (::payButton.isInitialized) payButton.removeCallbacks(offerStatusCheck)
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
