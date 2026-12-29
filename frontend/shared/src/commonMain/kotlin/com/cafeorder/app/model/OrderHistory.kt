package com.cafeorder.app.model

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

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
    // Personal history already reads these values. Group history does not yet expose menu_id.
    val menuId: String? = null,
    val selectedOptions: JsonElement? = null,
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
    val isTestOrder: Boolean = false,
    val createdAt: String? = null,
    val groupName: String? = null,
    val myItemsAmount: Int? = null,
    val isGroupPayer: Boolean = false,
) {
    val isGroupOrder: Boolean get() = orderType == "GROUP"
    val dateLabel: String get() = if (hasRecordedHistoryTime(createdAt)) orderedAtLabel.substringBefore(' ') else "일시 확인 필요"
    val clockLabel: String get() = if (hasRecordedHistoryTime(createdAt)) orderedAtLabel.substringAfter(' ').substringBefore(' ') else ""

    val typeLabel: String get() = when (orderType) {
        "PERSONAL" -> if (isTestOrder) "테스트 주문" else "개인 주문"
        "GROUP" -> "그룹 주문"
        else -> "주문 유형 확인 필요"
    }
    val pickupLabel: String get() = when (pickupMode) {
        "STORE" -> "매장 이용"
        "PICKUP" -> "포장"
        else -> "이용 방법 확인 필요"
    }
    // payment_mode is the group payment allocation, not a card/payment-provider method.
    val paymentModeLabel: String get() = if (isTestOrder) "개발용 테스트" else when (paymentMode) {
        "LEADER_PAY" -> "대표 결제"
        "DUTCH_PAY" -> "더치페이"
        else -> if (orderType == "PERSONAL") "결제수단 미기록" else "결제 방식 확인 필요"
    }
    val paymentStatusLabel: String get() = when (paymentStatus) {
        "PENDING" -> when {
            // These terminal reservation states are confirmed by the server, not the device clock.
            !isGroupOrder && status == "EXPIRED" -> "결제 시간 만료"
            !isGroupOrder && status == "CANCELLED" -> "결제 취소"
            else -> "결제 대기"
        }
        "PAID" -> if (isTestOrder) "테스트 결제 기록" else "결제 완료"
        "FAILED" -> "결제 실패"
        "CANCELLED" -> "결제 취소"
        "REFUNDED" -> "환불 완료"
        else -> "결제 상태 확인 필요"
    }
    val statusLabel: String get() = when (status) {
        "PENDING_PAYMENT" -> if (paymentStatus == "PENDING") "결제 대기" else "결제 확인 필요"
        "EXPIRED" -> if (paymentStatus == "PAID") "결제 확인 필요" else "결제 시간 만료"
        "CONFIRMED" -> if (paymentStatus == "PAID") "준비 중" else "주문 확정"
        "RECEIVED", "PREPARING" -> if (paymentStatus == "PAID") "준비 중" else "결제 확인 필요"
        "READY" -> "준비 완료"
        "COMPLETED" -> "수령 완료"
        "CANCELLED" -> "주문 취소"
        "REFUNDED" -> "환불 완료"
        else -> "주문 상태 확인 필요"
    }
    val menuSummary: String get() = items.firstOrNull()?.let {
        if (items.size > 1) "${it.menuName} 외 ${items.size - 1}개 항목" else it.menuName
    } ?: if (isGroupOrder && isGroupPayer) "내가 선택한 메뉴 없음" else "메뉴 정보 확인 필요"
}

/** The current server state determines progress, not event times or fabricated history. */
enum class OrderProgressStage(val label: String) {
    RECEIVED("주문 접수"),
    PREPARING("준비 중"),
    READY("준비 완료"),
}

val HistoryOrder.progressStage: OrderProgressStage?
    get() = orderProgressStage(paymentStatus, status)

internal fun orderProgressStage(paymentStatus: String, status: String): OrderProgressStage? =
    if (paymentStatus != "PAID") null else when (status) {
        "CONFIRMED", "RECEIVED", "PREPARING" -> OrderProgressStage.PREPARING
        "READY", "COMPLETED" -> OrderProgressStage.READY
        else -> null
    }

/** Lightweight tracking bar data, ordered newest first by the server. */
data class TrackedOrder(
    val id: String,
    val storeId: String,
    val isTestOrder: Boolean,
    val stage: OrderProgressStage,
)

data class TrackedOrders(val ownerId: String, val orders: List<TrackedOrder>) {
    fun forAccount(userId: String?): List<TrackedOrder> =
        if (userId != null && ownerId == userId) orders else emptyList()
}

internal val trackingOrderStatuses = listOf("CONFIRMED", "RECEIVED", "PREPARING", "READY")

internal fun isTrackedPersonalOrder(type: String, payment: String, status: String): Boolean =
    type == "PERSONAL" && payment == "PAID" && status in trackingOrderStatuses

@OptIn(kotlin.time.ExperimentalTime::class)
internal fun parseTrackingInstant(raw: String?): Instant? = try {
    raw?.let { Instant.parse(it.replace(' ', 'T').replace(Regex("([+-][0-9]{2})$"), "$1:00")) }
} catch (_: Exception) {
    null
}

@OptIn(kotlin.time.ExperimentalTime::class)
private fun isWithinTrackingWindow(raw: String?, now: Instant, duration: Duration): Boolean {
    val timestamp = parseTrackingInstant(raw) ?: return false
    return timestamp <= now && now - timestamp < duration
}

@OptIn(kotlin.time.ExperimentalTime::class)
internal fun isWithinTrackingHour(createdAt: String, now: Instant): Boolean =
    isWithinTrackingWindow(createdAt, now, 1.hours)

@OptIn(kotlin.time.ExperimentalTime::class)
internal fun isWithinReadyWindow(readyAt: String?, now: Instant): Boolean =
    isWithinTrackingWindow(readyAt, now, 5.minutes)

enum class GroupHistoryStatus { AVAILABLE, PARTIAL, NOT_CONNECTED, ERROR }

@OptIn(kotlin.time.ExperimentalTime::class)
private fun hasRecordedHistoryTime(value: String?): Boolean = parseTrackingInstant(value) != null

/** Combine order types by the actual UTC instant, not formatted date strings. */
@OptIn(kotlin.time.ExperimentalTime::class)
internal fun newestHistoryOrders(orders: List<HistoryOrder>): List<HistoryOrder> =
    orders.sortedWith(compareByDescending<HistoryOrder> { parseTrackingInstant(it.createdAt) }.thenByDescending { it.id })

/** Ready contains only rows already authorized by the backend for the given account. */
sealed interface OrderHistory {
    data object NotConnected : OrderHistory
    data object Loading : OrderHistory
    data object Error : OrderHistory
    data class Ready(
        val ownerId: String,
        val orders: List<HistoryOrder>,
        val groupStatus: GroupHistoryStatus = GroupHistoryStatus.AVAILABLE,
    ) : OrderHistory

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

/** Never infer missing options from today's menu defaults. */
internal fun historyOptionsLabel(raw: JsonElement?): String {
    if (raw == null || raw == kotlinx.serialization.json.JsonNull) return "옵션 기록 없음"
    val obj = raw as? JsonObject ?: return "옵션 정보 확인 필요"
    if (obj.isEmpty()) return "옵션 기록 없음"
    if (obj.keys.any { it !in setOf("temperature", "size", "extraShot", "vanillaSyrup", "fork") })
        return "옵션 정보 확인 필요"

    fun string(key: String): String? = (obj[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
    fun bool(key: String): Boolean? = (obj[key] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
    val temperature = if ("temperature" in obj) {
        DrinkTemperature.entries.firstOrNull { it.name == string("temperature") }
            ?: return "옵션 정보 확인 필요"
    } else null
    val size = if ("size" in obj) {
        DrinkSize.entries.firstOrNull { it.name == string("size") }
            ?: return "옵션 정보 확인 필요"
    } else null
    val shot = if ("extraShot" in obj) bool("extraShot") ?: return "옵션 정보 확인 필요" else false
    val syrup = if ("vanillaSyrup" in obj) bool("vanillaSyrup") ?: return "옵션 정보 확인 필요" else false
    val fork = if ("fork" in obj) bool("fork") ?: return "옵션 정보 확인 필요" else null
    return MenuOptions(temperature, size, shot, syrup, fork).label.ifBlank { "추가 옵션 없음" }
}

/** PostgreSQL timestamptz -> Korean local time; preserve unknown formats without guessing. */
@OptIn(kotlin.time.ExperimentalTime::class)
internal fun historyTimeLabel(raw: String): String = try {
    val normalized = raw.replace(' ', 'T').replace(Regex("([+-][0-9]{2})$"), "$1:00")
    val local = (Instant.parse(normalized) + 9.hours).toString()
    local.substring(0, 10).replace('-', '.') + " " + local.substring(11, 16) + " (KST)"
} catch (_: Exception) {
    raw.ifBlank { "주문 일시 확인 필요" }
}
