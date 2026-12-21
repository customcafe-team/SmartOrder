package com.cafeorder.app.model

/** Display model; IDs are used for authorized in-app navigation. */
data class InboxNotification(
    val id: String,
    val title: String,
    val message: String,
    val timeLabel: String,
    val isRead: Boolean,
    val type: String? = null,
    val relatedOrderId: String? = null,
    val relatedSessionId: String? = null,
)

/** Server text is retained verbatim; the type supplies only presentation and routing. */
enum class NotificationKind(val label: String, val symbol: String) {
    ORDER_RECEIVED("주문 접수", "≡"),
    ORDER_READY("준비 완료", "✓"),
    ORDER_CANCELLED("주문 취소", "×"),
    PAYMENT_REFUNDED("환불 완료", "↩"),
    GROUP_ORDER_CONFIRMED("그룹 주문 확정", "✓"),
    GROUP_DEADLINE_1M("마감 임박", "◷"),
    GROUP_ALL_READY("메뉴 선택 완료", "✓"),
    UNKNOWN("알림", "•"),
}

val InboxNotification.kind: NotificationKind
    get() = NotificationKind.entries.firstOrNull { it.name == type } ?: NotificationKind.UNKNOWN

/** Personal history is the only connected order-detail route so far. Never route a known group session here. */
val InboxNotification.personalOrderTarget: String?
    get() = when (kind) {
        NotificationKind.ORDER_RECEIVED, NotificationKind.ORDER_READY,
        NotificationKind.ORDER_CANCELLED, NotificationKind.PAYMENT_REFUNDED ->
            relatedOrderId?.takeIf { it.isNotBlank() && relatedSessionId.isNullOrBlank() }
        else -> null
    }

/** No fabricated notifications or successful empty response before integration. */
sealed interface NotificationInbox {
    data object NotConnected : NotificationInbox
    data object Loading : NotificationInbox
    data object Error : NotificationInbox
    data class Ready(val ownerId: String, val items: List<InboxNotification>) : NotificationInbox

    val unreadCount: Int
        get() = (this as? Ready)?.items?.count { !it.isRead } ?: 0

    fun forAccount(userId: String?): NotificationInbox = when {
        userId == null -> NotConnected
        this is Ready && ownerId != userId -> NotConnected
        else -> this
    }
}

/** Snapshot the unread IDs for this account only; newer alerts must not be marked read. */
fun NotificationInbox.unreadIds(userId: String): List<String> =
    (forAccount(userId) as? NotificationInbox.Ready)?.items.orEmpty().filter { !it.isRead }.map { it.id }
