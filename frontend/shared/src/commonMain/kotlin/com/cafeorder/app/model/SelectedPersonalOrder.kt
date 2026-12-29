package com.cafeorder.app.model

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Reject out-of-range totals instead of wrapping Int line totals. */
internal fun personalCartAmount(lines: List<ConfiguredCartItem>): Int? {
    var total = 0L
    for (line in lines) {
        if (line.unitPrice < 0 || line.quantity !in 1..MAX_CART_QUANTITY) return null
        total += line.unitPrice.toLong() * line.quantity
        if (total > Int.MAX_VALUE) return null
    }
    return total.toInt()
}

/** The order screen reviews exactly these lines, not the live whole cart. */
internal data class SelectedPersonalCheckout(
    val storeId: String,
    val lines: List<ConfiguredCartItem>,
    val serverRows: List<ServerCartItem>,
) {
    val amount: Int get() = personalCartAmount(lines) ?: 0
    val count: Int get() = lines.sumOf { it.quantity }
    val keys: Set<String> get() = lines.map { it.key }.toSet()

    fun matches(current: List<ConfiguredCartItem>, rows: List<ServerCartItem>, currentStoreId: String?): Boolean {
        if (storeId != currentStoreId || lines.isEmpty() ||
            !sameSelectedServerRows(serverRows, rows)) return false
        val byKey = current.associateBy { it.key }
        // Ignore unrelated rows and cosmetic catalog updates, but never ignore a changed
        // fulfillment menu, price, quantity, selection or options.
        return lines.all { before ->
            val now = byKey[before.key] ?: return@all false
            before.sourceMenuId == now.sourceMenuId && before.menu.id == now.menu.id &&
                before.quantity == now.quantity && before.unitPrice == now.unitPrice &&
                before.options == now.options && now.serverDataValid && now.cartStoreBlock == null
        }
    }
}

internal fun sameSelectedServerRows(expected: List<ServerCartItem>, current: List<ServerCartItem>): Boolean {
    val ids = expected.map { it.id }.toSet()
    if (expected.size != ids.size) return false
    return expected.sortedBy { it.id } == current.filter { it.id in ids }.sortedBy { it.id }
}

/** Preserve the raw stored menu_id, selected_options and unit_price; server prices are authoritative. */
internal fun selectedPersonalOrderParameters(
    userId: String, storeId: String, pickupMode: String, requestNote: String?,
    idempotencyKey: String, rows: List<ServerCartItem>, userCouponId: String? = null,
) = buildJsonObject {
    require(userCouponId == null || userCouponId.isNotBlank())
    require(rows.isNotEmpty() && rows.map { it.id }.distinct().size == rows.size)
    require(rows.all { it.userId == userId && it.id.isNotBlank() && it.menuId.isNotBlank() &&
        it.quantity in 1..MAX_CART_QUANTITY && it.unitPrice >= 0 })
    put("p_user_id", userId)
    put("p_store_id", storeId)
    put("p_pickup_mode", pickupMode)
    if (requestNote.isNullOrBlank()) put("p_request_note", JsonNull)
    else put("p_request_note", requestNote.trim())
    put("p_idempotency_key", idempotencyKey)
    put("p_user_coupon_id", userCouponId?.let { JsonPrimitive(it) } ?: JsonNull)
    put("p_cart_item_ids", JsonArray(rows.map { JsonPrimitive(it.id) }))
    put("p_expected_cart_items", JsonArray(rows.map { row ->
        buildJsonObject {
            put("id", row.id)
            put("menu_id", row.menuId)
            put("quantity", row.quantity)
            put("selected_options", row.selectedOptions)
            put("unit_price", row.unitPrice)
        }
    }))
}

/** Aggregate only the rows being ordered, including distinct option rows of one store menu. */
internal fun selectedQuantityProblem(item: ConfiguredCartItem, current: MenuItem, selected: List<ConfiguredCartItem>): String? {
    val matching = selected.filter { it.menu.id == current.id && it.cartStoreBlock == null && it.serverDataValid }
    if (current.stockQuantity?.let { matching.sumOf { line -> line.quantity.toLong() } > it.toLong() } == true)
        return "현재 지점의 재고를 초과했습니다."
    if (matching.filter { it.options == item.options }.sumOf { it.quantity.toLong() } > MAX_CART_QUANTITY)
        return "선택 가능한 최대 수량을 초과했습니다."
    return null
}
