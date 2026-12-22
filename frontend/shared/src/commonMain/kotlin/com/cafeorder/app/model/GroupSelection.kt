package com.cafeorder.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** Separate from personal cart_items. The server returns the caller's selection only. */
@Serializable
data class GroupSelectionSnapshot(
    @SerialName("group_id") val groupId: String,
    @SerialName("session_id") val sessionId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("store_id") val storeId: String,
    @SerialName("max_items_per_user") val maxItems: Int?,
    @SerialName("max_amount_per_user") val maxAmount: Int?,
    @SerialName("my_status") val myStatus: String,
    val revision: String,
    val items: List<GroupSelectionItem>,
)

@Serializable
data class GroupSelectionItem(
    @SerialName("menu_id") val menuId: String,
    @SerialName("selected_options") val selectedOptions: JsonElement,
    val quantity: Int,
    @SerialName("unit_price") val unitPrice: Int,
)

internal fun GroupSelectionSnapshot.checked(groupId: String, sessionId: String, ownerId: String): GroupSelectionSnapshot {
    require(this.groupId == groupId && this.sessionId == sessionId && userId == ownerId)
    require(storeId.isNotBlank() && revision.isNotBlank() && myStatus in setOf("JOINED", "MENU_CONFIRMED"))
    require(maxItems == null || maxItems > 0)
    require(maxAmount == null || maxAmount > 0)
    require(items.all { it.menuId.isNotBlank() && it.quantity in 1..MAX_CART_QUANTITY && it.unitPrice >= 0 })
    require(items.map { it.menuId to it.selectedOptions }.distinct().size == items.size)
    return this
}

@OptIn(ExperimentalTime::class)
internal fun GroupRoomSession.canEditSelection(sessionId: String): Boolean =
    id == sessionId && myStatus in setOf("JOINED", "MENU_CONFIRMED") &&
        (remainingSeconds(Clock.System.now()) ?: 0L) > 0L

/** The server never receives a price from this draft; it computes prices itself. */
internal fun List<ConfiguredCartItem>.groupSelectionJson(): JsonArray =
    JsonArray(map { line -> buildJsonObject {
        put("menu_id", line.menu.id)
        put("selected_options", line.options.toCartJson())
        put("quantity", line.quantity)
    } })

internal fun GroupSelectionSnapshot.resolveDraft(menus: List<MenuItem>): List<ConfiguredCartItem> =
    items.mapIndexed { index, item ->
        val menu = menus.firstOrNull { it.id == item.menuId && it.storeId == storeId }
        val options = menu?.let { decodeServerCartOptions(it, item.selectedOptions) }
        ConfiguredCartItem(
            menu = menu ?: MenuItem(item.menuId, "", "판매 메뉴 확인 필요", item.unitPrice,
                storeId = storeId, isAvailable = false, saleStatus = MenuSaleStatus.UNKNOWN),
            options = options ?: MenuOptions(),
            quantity = item.quantity,
            // Local row key only. This is not a personal-cart or group-cart database ID.
            serverId = "group-draft-$index",
            serverDataValid = menu != null && options != null,
        )
    }

internal fun List<ConfiguredCartItem>.groupQuantity(): Long = sumOf { it.quantity.toLong() }
internal fun List<ConfiguredCartItem>.groupAmount(): Long =
    sumOf { (it.menu.price.toLong() + it.options.extraPrice) * it.quantity }

internal fun groupSelectionError(
    lines: List<ConfiguredCartItem>, selection: GroupSelectionSnapshot,
    requireItems: Boolean = true,
): String? {
    if (requireItems && lines.isEmpty()) return "메뉴를 1개 이상 담아 주세요."
    if (lines.any { !it.serverDataValid || it.menu.storeId != selection.storeId ||
            it.quantity !in 1..MAX_CART_QUANTITY || !validMenuOptions(it.menu, it.options) ||
            it.menu.price < 0 || it.menu.price.toLong() + it.options.extraPrice > Int.MAX_VALUE })
        return "메뉴 또는 옵션 정보를 다시 확인해 주세요."
    if (lines.map { it.variantKey }.distinct().size != lines.size) return "중복된 메뉴 옵션을 확인해 주세요."
    if (selection.maxItems != null && lines.groupQuantity() > selection.maxItems)
        return "1인 최대 ${selection.maxItems}개까지 담을 수 있어요."
    val amount = lines.groupAmount()
    if (selection.maxAmount != null && amount > selection.maxAmount)
        return "1인 최대 ${selection.maxAmount}원까지 담을 수 있어요."
    if (amount > Int.MAX_VALUE) return "주문 금액이 너무 커요."
    for (grouped in lines.groupBy { it.menu.id }.values) {
        val quantity = grouped.groupQuantity()
        if (quantity > Int.MAX_VALUE || !grouped.first().menu.canSupply(quantity.toInt()))
            return "${grouped.first().menu.name}의 판매 상태 또는 재고를 확인해 주세요."
    }
    return null
}

internal fun List<ConfiguredCartItem>.groupAdd(
    menu: MenuItem, options: MenuOptions, quantity: Int,
): List<ConfiguredCartItem> {
    val line = ConfiguredCartItem(menu, options, quantity)
    val existing = firstOrNull { it.serverDataValid && it.variantKey == line.variantKey }
    return if (existing == null) this + line
    else map { if (it.key == existing.key) it.copy(quantity = it.quantity + quantity) else it }
}

internal fun GroupSelectionSnapshot.matchesSaved(lines: List<ConfiguredCartItem>): Boolean {
    val requested: Map<Pair<String, JsonElement>, Int> = lines.associate {
        (it.menu.id to it.options.toCartJson()) to it.quantity
    }
    val returned = items.associate { (it.menuId to it.selectedOptions) to it.quantity }
    // JsonObject is a JsonElement; compare the normalized options, not raw row IDs/prices.
    return myStatus == "MENU_CONFIRMED" && requested.size == lines.size &&
        returned.size == items.size && requested == returned
}
