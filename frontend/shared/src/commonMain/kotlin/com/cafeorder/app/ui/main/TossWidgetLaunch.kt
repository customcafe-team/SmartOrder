package com.cafeorder.app.ui.main

import com.cafeorder.app.model.TossPaymentAuthorization
import com.cafeorder.app.model.TossPaymentPresenter
import com.cafeorder.app.model.TossWidgetCallback
import com.cafeorder.app.payment.PersonalPaymentCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** One native handoff shared by checkout and recovery. Callbacks arrive on the UI thread. */
internal fun presentTossPayment(
    payment: PersonalPaymentCoordinator,
    presenter: TossPaymentPresenter,
    scope: CoroutineScope,
    onFinished: () -> Unit = {},
): Boolean {
    val request = payment.claimWidget() ?: return false
    var delivered = false

    fun complete(action: suspend () -> Unit) {
        if (delivered) return
        delivered = true
        scope.launch {
            action()
            // If navigation/session disposal cancels this scope, leave the persisted
            // attempt for recovery rather than navigating an obsolete screen.
            onFinished()
        }
    }
    try {
        presenter.present(request, object : TossWidgetCallback {
            override fun onAuthorized(orderId: String, paymentKey: String, amount: Int) =
                complete { payment.widgetAuthorized(request.orderId, TossPaymentAuthorization(orderId, paymentKey, amount)) }

            override fun onCancelled() =
                complete { payment.widgetClosed(request.orderId, failed = false) }

            override fun onFailed() =
                complete { payment.widgetClosed(request.orderId, failed = true) }

            override fun onUnknown() =
                complete { payment.widgetUnknown(request.orderId) }
        })
    } catch (_: Exception) {
        // Presentation may have started before the OS threw. Never assume cancellation.
        complete { payment.widgetUnknown(request.orderId) }
    }
    return true
}
