package com.cafeorder.app.model

import kotlinx.serialization.json.JsonNull

/** Only authorized, paid and confirmed personal history can be copied into a personal cart.
 * Group history currently lacks menu_id, so names must never be used as identity.
 */
internal val HistoryOrder.canReorderPersonal: Boolean
    get() = orderType == "PERSONAL" && paymentStatus == "PAID" &&
        status in setOf("CONFIRMED", "RECEIVED", "PREPARING", "READY", "COMPLETED") &&
        items.isNotEmpty() && items.map { it.id }.distinct().size == items.size &&
        items.any { !it.menuId.isNullOrBlank() }

internal data class PersonalReorderLine(
    val historyLineId: String,
    val menuName: String,
    val quantity: Int,
    val optionLabel: String,
    val targetMenuId: String? = null,
    val options: MenuOptions? = null,
    val unitPrice: Int? = null,
    val unavailableReason: String? = null,
) {
    val available: Boolean get() = targetMenuId != null && options != null && unitPrice != null && unavailableReason == null
    val lineAmount: Int? get() = unitPrice?.let { it * quantity }
}

internal data class PersonalReorderPlan(
    val orderId: String,
    val storeId: String,
    val storeName: String,
    val lines: List<PersonalReorderLine>,
) {
    val availableLines get() = lines.filter { it.available }
    val unavailableLines get() = lines.filterNot { it.available }
    val quantity get() = availableLines.sumOf { it.quantity }
    val totalAmount get() = availableLines.sumOf { it.lineAmount ?: 0 }
}

internal sealed interface PersonalReorderResult {
    data class Added(val quantity: Int, val skipped: Int) : PersonalReorderResult
    data class Changed(val plan: PersonalReorderPlan) : PersonalReorderResult
    data class Failed(val message: String, val mayHaveChangedCart: Boolean = false) : PersonalReorderResult
}

/**
 * Re-resolve exact historical menu ID and options at today's chosen store.
 * Respect stock and the quantity cap across BOTH the existing basket and proposed additions.
 * A line is accepted in full, or explicitly skipped; never substitute options, guess by name,
 * silently reduce a quantity, or use the old order's price.
 */
internal fun planPersonalReorder(
    order: HistoryOrder, menus: List<MenuItem>, branch: Branch, cart: List<ConfiguredCartItem>,
): PersonalReorderPlan {
    require(order.canReorderPersonal)
    val acceptedByMenu = mutableMapOf<String, Long>()
    val acceptedByVariant = mutableMapOf<Pair<String, MenuOptions>, Long>()
    var acceptedAmount = 0L

    val lines = order.items.map { old ->
        fun skip(reason: String) = PersonalReorderLine(old.id, old.menuName, old.quantity, old.optionLabel,
            unavailableReason = reason)
        if (!branch.isOpen) return@map skip("현재 지점은 영업 종료 상태예요.")
        if (old.quantity !in 1..MAX_CART_QUANTITY) return@map skip("이전 주문 수량을 확인해 주세요.")
        val source = menus.singleOrNull { it.id == old.menuId }
            ?: return@map skip("이전 메뉴 정보를 찾을 수 없어요.")
        val raw = old.selectedOptions?.takeUnless { it == JsonNull }
            ?: return@map skip("이전 옵션 기록을 확인할 수 없어요.")
        val options = decodeServerCartOptions(source, raw)
            ?: return@map skip("이전 옵션을 현재 이용할 수 없어요.")
        val projected = projectPersonalCartLine(ConfiguredCartItem(source, options, old.quantity), menus, branch.id)
        when (projected.cartStoreBlock) {
            CartStoreBlock.EXCLUSIVE_OTHER_STORE -> return@map skip("다른 지점 전용 메뉴예요.")
            CartStoreBlock.NOT_SOLD_AT_STORE -> return@map skip("현재 지점에서 판매하지 않는 메뉴예요.")
            CartStoreBlock.INVALID_OPTIONS -> return@map skip("현재 지점에서 이전 옵션을 이용할 수 없어요.")
            CartStoreBlock.INVALID_MAPPING, CartStoreBlock.NO_STORE -> return@map skip("현재 지점의 메뉴 정보를 확인할 수 없어요.")
            null -> Unit
        }
        val target = projected.menu
        if (!target.canSupply(1)) return@map skip(target.availabilityLabel ?: "현재 주문할 수 없는 메뉴예요.")
        val matching = cart.filter { it.menu.id == target.id && it.cartStoreBlock == null }
        val variant = target.id to options
        val inCart = matching.sumOf { it.quantity.coerceAtLeast(0).toLong() }
        val inVariant = matching.filter { it.serverDataValid && it.options == options }.sumOf { it.quantity.toLong() }
        val proposed = old.quantity.toLong()
        val alreadyPlanned = acceptedByMenu[target.id] ?: 0L
        val alreadyVariant = acceptedByVariant[variant] ?: 0L
        if (target.stockQuantity?.let { inCart + alreadyPlanned + proposed > it.toLong() } == true)
            return@map skip("현재 재고 또는 장바구니 수량을 초과해요.")
        if (inVariant + alreadyVariant + proposed > MAX_CART_QUANTITY)
            return@map skip("장바구니 최대 수량을 초과해요.")

        val price = target.price.toLong() + options.extraPrice
        val amount = price * proposed
        if (price !in 0L..Int.MAX_VALUE.toLong() || amount > Int.MAX_VALUE ||
            acceptedAmount + amount > Int.MAX_VALUE) return@map skip("현재 가격을 확인해 주세요.")
        acceptedByMenu[target.id] = alreadyPlanned + proposed
        acceptedByVariant[variant] = alreadyVariant + proposed
        acceptedAmount += amount
        PersonalReorderLine(old.id, target.name, old.quantity, options.label,
            targetMenuId = target.id, options = options, unitPrice = price.toInt())
    }
    return PersonalReorderPlan(order.id, branch.id, branch.name, lines)
}
