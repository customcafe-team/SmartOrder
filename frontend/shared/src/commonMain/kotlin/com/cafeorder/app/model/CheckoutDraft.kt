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

/** Personal checkout always targets the explicitly selected store.
 * Individual cart lines must be re-resolved and validated before ordering.
 */
fun resolveCheckoutBranch(
    cart: List<ConfiguredCartItem>, branches: List<Branch>, selectedBranch: Branch?,
): Branch? {
    if (cart.isEmpty()) return null
    val id = selectedBranch?.id ?: return null
    return branches.firstOrNull { it.id == id }
}
