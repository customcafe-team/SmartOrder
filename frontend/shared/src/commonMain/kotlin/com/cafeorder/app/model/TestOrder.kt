package com.cafeorder.app.model

import kotlinx.serialization.Serializable

const val TEST_ORDER_KEY_PREFIX = "test-"

/** Saved per account before dispatch so even a retry after app restart reuses the same key. */
@Serializable
data class PendingTestOrder(
    val idempotencyKey: String,
    val storeId: String,
    val pickupMode: String,
    val requestNote: String,
    val expectedAmount: Int,
    val cartRows: List<ServerCartItem>,
    // Older persisted attempts must still retry the original all-cart RPC.
    val selectedOnly: Boolean = false,
    // Persist the exact coupon and net preview with the original idempotency key.
    val userCouponId: String? = null,
    val expectedDiscountAmount: Int = 0,
) {
    // Compare the fresh gross subtotal against the original gross subtotal, not the discounted amount.
    fun matches(rows: List<ServerCartItem>, amount: Int, branchId: String?): Boolean =
        branchId == storeId && expectedAmount >= 0 && expectedDiscountAmount >= 0 &&
            (if (userCouponId == null) expectedDiscountAmount == 0
            else selectedOnly && userCouponId.isNotBlank() && expectedDiscountAmount > 0) &&
            amount > 0 && amount.toLong() == expectedAmount.toLong() + expectedDiscountAmount.toLong() &&
            (if (selectedOnly) sameSelectedServerRows(cartRows, rows)
            else cartRows.sortedBy { it.id } == rows.sortedBy { it.id })
}

data class TestOrderReceipt(
    val orderId: String,
    val amount: Int,
    val expectedAmount: Int,
    val status: String,
    val duplicate: Boolean,
) {
    val amountMatches: Boolean get() = amount == expectedAmount
    val statusLabel: String get() = when (status) {
        "CONFIRMED", "RECEIVED", "PREPARING" -> "준비 중"
        "READY" -> "준비 완료"
        "COMPLETED" -> "수령 완료"
        "CANCELLED" -> "주문 취소"
        "REFUNDED" -> "환불 완료"
        else -> "주문 상태 확인 필요"
    }
    val isPreparing: Boolean get() = status in setOf("CONFIRMED", "RECEIVED", "PREPARING")
}

val OrderServiceType.rpcPickupMode: String get() = when (this) {
    OrderServiceType.DINE_IN -> "STORE"
    OrderServiceType.TAKEOUT -> "PICKUP"
}
