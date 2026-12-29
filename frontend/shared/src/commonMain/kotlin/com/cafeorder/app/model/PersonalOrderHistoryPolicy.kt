package com.cafeorder.app.model

/** Customer history is for accepted personal orders, not pre-payment reservations.
 * confirm_personal_order sets RECEIVED/PAID together; admin cancellation preserves PAID,
 * while the refund transition sets REFUNDED. Do not require a payment key or positive amount:
 * confirmed zero-won and legacy test orders may not have a Toss payment key.
 * Retain even a paid row with an unusual order status so the customer can verify their payment.
 */
internal val personalOrderHistoryPaymentStatuses = listOf("PAID", "REFUNDED")

internal fun isVisiblePersonalHistoryOrder(orderType: String, paymentStatus: String): Boolean =
    orderType == "PERSONAL" && paymentStatus in personalOrderHistoryPaymentStatuses
