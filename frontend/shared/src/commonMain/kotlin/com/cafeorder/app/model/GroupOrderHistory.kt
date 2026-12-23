package com.cafeorder.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlin.time.ExperimentalTime

/** Read-only historical projection; current group membership is not an authorization proof. */
@Serializable
internal data class GroupOrderHistoryPage(
    @SerialName("user_id") val userId: String,
    val items: List<GroupHistoryOrderRow>,
    @SerialName("has_unavailable_history") val hasUnavailableHistory: Boolean = false,
)

@Serializable
internal data class GroupHistoryOrderRow(
    @SerialName("order_id") val orderId: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("store_name") val storeName: String?,
    @SerialName("group_name") val groupName: String?,
    @SerialName("pickup_mode") val pickupMode: String?,
    @SerialName("payment_mode") val paymentMode: String?,
    @SerialName("payment_status") val paymentStatus: String,
    val status: String,
    @SerialName("total_amount") val totalAmount: Int,
    @SerialName("my_items_amount") val myItemsAmount: Int,
    @SerialName("is_order_payer") val isOrderPayer: Boolean,
    @SerialName("is_test_order") val isTestOrder: Boolean = false,
    @SerialName("my_items") val myItems: List<GroupHistoryLineRow>,
)

@Serializable
internal data class GroupHistoryLineRow(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("menu_name") val menuName: String?,
    @SerialName("selected_options") val selectedOptions: JsonElement?,
    val quantity: Int,
    @SerialName("line_amount") val lineAmount: Int,
)

@OptIn(ExperimentalTime::class)
internal fun GroupOrderHistoryPage.checked(ownerId: String, pageSize: Int): List<GroupHistoryOrderRow> {
    require(ownerId.isNotBlank() && userId == ownerId)
    require(items.size <= pageSize && items.map { it.orderId }.distinct().size == items.size)
    items.forEach { order ->
        require(order.orderId.isNotBlank() && parseTrackingInstant(order.createdAt) != null)
        require(order.paymentStatus.isNotBlank() && order.status.isNotBlank())
        require(order.totalAmount >= 0 && order.myItemsAmount >= 0)
        require(order.isOrderPayer || order.myItems.isNotEmpty())
        require(order.myItems.map { it.id }.distinct().size == order.myItems.size)
        require(order.myItems.all { it.id.isNotBlank() && it.userId == ownerId &&
            it.quantity > 0 && it.lineAmount >= 0 })
        require(order.myItems.sumOf { it.lineAmount.toLong() } == order.myItemsAmount.toLong())
    }
    return items
}

internal fun GroupHistoryOrderRow.toHistoryOrder(): HistoryOrder = HistoryOrder(
    id = orderId,
    orderType = "GROUP",
    orderedAtLabel = historyTimeLabel(createdAt),
    storeName = storeName?.takeIf { it.isNotBlank() } ?: "매장 정보 확인 필요",
    pickupMode = pickupMode.orEmpty(),
    paymentMode = paymentMode,
    paymentStatus = paymentStatus,
    status = status,
    totalAmount = totalAmount,
    requestNote = null, // Group-wide notes need not be exposed to each participant.
    items = myItems.map { line ->
        HistoryOrderLine(line.id, line.menuName?.takeIf { it.isNotBlank() } ?: "메뉴 정보 확인 필요",
            historyOptionsLabel(line.selectedOptions), line.quantity, line.lineAmount)
    },
    isTestOrder = isTestOrder,
    createdAt = createdAt,
    groupName = groupName?.takeIf { it.isNotBlank() },
    myItemsAmount = myItemsAmount,
    isGroupPayer = isOrderPayer,
)
