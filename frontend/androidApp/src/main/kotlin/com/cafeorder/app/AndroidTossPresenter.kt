package com.cafeorder.app

import android.app.Activity
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.cafeorder.app.model.TossPaymentPresenter
import com.cafeorder.app.model.TossWidgetCallback
import com.cafeorder.app.model.TossWidgetRequest

/** Activity-result bridge; hosted payment is never performed in the shared UI or by a client secret. */
class AndroidTossPresenter(private val activity: ComponentActivity) : TossPaymentPresenter {
    private var waiting: TossWidgetCallback? = null
    private val launcher = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val callback = waiting ?: return@registerForActivityResult
        waiting = null
        val data = result.data
        if (result.resultCode != Activity.RESULT_OK || data == null) {
            callback.onUnknown()
        } else when (data.getStringExtra("result")) {
            "authorized" -> {
                val id = data.getStringExtra("orderId")
                val key = data.getStringExtra("paymentKey")
                val amount = data.getIntExtra("amount", -1)
                if (id.isNullOrBlank() || key.isNullOrBlank() || amount <= 0) callback.onUnknown()
                else callback.onAuthorized(id, key, amount)
            }
            "cancelled" -> callback.onCancelled()
            "failed" -> callback.onFailed()
            else -> callback.onUnknown()
        }
    }

    override fun present(request: TossWidgetRequest, callback: TossWidgetCallback) {
        check(waiting == null)
        waiting = callback
        try {
            launcher.launch(Intent(activity, TossWidgetActivity::class.java).apply {
                putExtra("clientKey", request.clientKey)
                putExtra("customerKey", request.customerKey)
                putExtra("orderId", request.orderId)
                putExtra("amount", request.amount)
                putExtra("orderName", request.orderName)
                putExtra("expiresAt", request.expiresAtEpochMillis)
            })
        } catch (e: Exception) {
            waiting = null
            throw e
        }
    }
}
