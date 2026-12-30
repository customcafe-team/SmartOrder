package com.cafeorder.app.model

internal fun sameCartEditLine(expected: ConfiguredCartItem, current: ConfiguredCartItem): Boolean =
    expected.key == current.key && expected.sourceMenuId == current.sourceMenuId &&
        expected.menu.id == current.menu.id && expected.quantity == current.quantity &&
        expected.options == current.options && current.serverDataValid && current.cartStoreBlock == null

internal data class CartOptionEditPlan(
    val original: ConfiguredCartItem,
    val target: ConfiguredCartItem?,
    val options: MenuOptions,
    val quantity: Int,
) {
    val savedQuantity: Int get() = quantity + (target?.quantity ?: 0)
    val unitPrice: Int get() = original.menu.price + options.extraPrice
    val result: ConfiguredCartItem get() = (target ?: original).copy(options = options, quantity = savedQuantity)
}

private fun matchingCartEditRows(
    original: ConfiguredCartItem, cart: List<ConfiguredCartItem>, options: MenuOptions,
): List<ConfiguredCartItem> = cart.filter {
    it.key != original.key && it.menu.id == original.menu.id &&
        it.options == options && it.serverDataValid && it.cartStoreBlock == null
}

/** Count other variants against shared stock, but do not count the row being replaced twice. */
internal fun cartOptionEditLimit(
    original: ConfiguredCartItem, cart: List<ConfiguredCartItem>, options: MenuOptions,
): Int {
    if (!original.serverDataValid || original.cartStoreBlock != null ||
        !original.menu.canSupply(1) || !validMenuOptions(original.menu, options)) return 0
    val matches = matchingCartEditRows(original, cart, options)
    // Legacy duplicate rows need separate review; never add a third quantity or guess a target.
    if (matches.size > 1) return 0
    val variantRemaining = MAX_CART_QUANTITY.toLong() - matches.sumOf { it.quantity.toLong() }
    val otherQuantity = cart.filter {
        it.key != original.key && it.menu.id == original.menu.id && it.cartStoreBlock == null
    }.sumOf { it.quantity.coerceAtLeast(0).toLong() }
    val stockRemaining = original.menu.stockQuantity?.let { it.toLong() - otherQuantity } ?: MAX_CART_QUANTITY.toLong()
    return minOf(variantRemaining, stockRemaining).coerceIn(0L, MAX_CART_QUANTITY.toLong()).toInt()
}

internal fun planCartOptionEdit(
    original: ConfiguredCartItem, cart: List<ConfiguredCartItem>, options: MenuOptions, quantity: Int,
): CartOptionEditPlan? {
    if (quantity !in 1..cartOptionEditLimit(original, cart, options)) return null
    val target = matchingCartEditRows(original, cart, options).singleOrNull()
    return CartOptionEditPlan(original, target, options, quantity)
}
