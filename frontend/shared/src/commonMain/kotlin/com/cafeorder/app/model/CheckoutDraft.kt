package com.cafeorder.app.model

enum class OrderServiceType(val label: String) {
    DINE_IN("매장 이용"), TAKEOUT("포장"),
}

/** UI draft only. Not an order, payment, or agreed server payload. */
data class CheckoutDraft(
    val serviceType: OrderServiceType? = null,
    val request: String = "",
)

const val MAX_ORDER_REQUEST_LENGTH = 200

/** A checkout must not silently combine menus from different stores. */
fun resolveCheckoutBranch(
    cart: List<ConfiguredCartItem>, branches: List<Branch>, selectedBranch: Branch?,
): Branch? {
    if (cart.isEmpty()) return null
    val ids = cart.map { it.menu.storeId ?: selectedBranch?.id }.distinct()
    val id = ids.singleOrNull() ?: return null
    return branches.firstOrNull { it.id == id }
}
