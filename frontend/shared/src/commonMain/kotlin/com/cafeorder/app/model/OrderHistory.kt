package com.cafeorder.app.model

/** Display models only: not a PostgREST DTO or a payment/authorization policy. */
enum class OrderHistoryFilter(val label: String) {
    ALL("전체"), PERSONAL("개인 주문"), GROUP("그룹 주문"),
}

data class HistoryOrderLine(
    val id: String,
    val menuName: String,
    val optionLabel: String,
    val quantity: Int,
    val lineAmount: Int?,
)

data class HistoryOrder(
    val id: String,
    val orderType: String,
    val orderedAtLabel: String,
    val storeName: String,
    val pickupMode: String,
    val paymentMode: String?,
    val paymentStatus: String,
    val status: String,
    val totalAmount: Int?,
    val requestNote: String?,
    val items: List<HistoryOrderLine>,
) {
    val typeLabel: String get() = when (orderType) {
        "PERSONAL" -> "개인 주문"
        "GROUP" -> "그룹 주문"
        else -> "주문 유형 확인 필요"
    }
    val pickupLabel: String get() = when (pickupMode) {
        "STORE" -> "매장 이용"
        "PICKUP" -> "포장"
        else -> "이용 방법 확인 필요"
    }
    // payment_mode is the group payment allocation, not a card/payment-provider method.
    val paymentModeLabel: String get() = when (paymentMode) {
        "LEADER_PAY" -> "대표 결제"
        "DUTCH_PAY" -> "더치페이"
        else -> if (orderType == "PERSONAL") "앱 선결제" else "결제 방식 확인 필요"
    }
    val paymentStatusLabel: String get() = when (paymentStatus) {
        "PENDING" -> "결제 대기"
        "PAID" -> "결제 완료"
        "FAILED" -> "결제 실패"
        "CANCELLED" -> "결제 취소"
        "REFUNDED" -> "환불 완료"
        else -> "결제 상태 확인 필요"
    }
    val statusLabel: String get() = when (status) {
        "CONFIRMED" -> "주문 확정"
        "RECEIVED" -> "주문 접수"
        "READY" -> "준비 완료"
        else -> "주문 상태 확인 필요"
    }
    val menuSummary: String get() = items.firstOrNull()?.let {
        if (items.size > 1) "${it.menuName} 외 ${items.size - 1}개 항목" else it.menuName
    } ?: "메뉴 정보 확인 필요"
}

/** Ready contains only rows already authorized by the backend for the given account. */
sealed interface OrderHistory {
    data object NotConnected : OrderHistory
    data object Loading : OrderHistory
    data object Error : OrderHistory
    data class Ready(val ownerId: String, val orders: List<HistoryOrder>) : OrderHistory

    fun forAccount(userId: String?): OrderHistory = when {
        userId == null -> NotConnected
        this is Ready && ownerId != userId -> NotConnected
        else -> this
    }

    fun filtered(userId: String?, filter: OrderHistoryFilter): List<HistoryOrder> =
        (forAccount(userId) as? Ready)?.orders.orEmpty().filter {
            filter == OrderHistoryFilter.ALL || it.orderType == filter.name
        }

    fun find(userId: String?, orderId: String): HistoryOrder? =
        (forAccount(userId) as? Ready)?.orders?.firstOrNull { it.id == orderId }
}
