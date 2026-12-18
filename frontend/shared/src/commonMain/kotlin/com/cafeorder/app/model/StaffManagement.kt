package com.cafeorder.app.model

/** Staff may leave quantity tracking off. Zero can never be sold as AVAILABLE. */
data class StaffMenuChange(val status: MenuSaleStatus, val stock: Int?)

fun staffMenuChange(status: MenuSaleStatus, track: Boolean, input: String): StaffMenuChange? {
    if (status == MenuSaleStatus.UNKNOWN) return null
    val stock = if (track) input.trim().toIntOrNull()?.takeIf { it >= 0 } ?: return null else null
    val next = if (status == MenuSaleStatus.AVAILABLE && stock == 0) MenuSaleStatus.SOLD_OUT else status
    return StaffMenuChange(next, stock)
}

fun nextStaffOrderStatus(status: String, paymentStatus: String): String? =
    if (paymentStatus != "PAID") null else when (status) {
        "CONFIRMED" -> "RECEIVED"
        "RECEIVED" -> "READY"
        else -> null
    }


/** Match the row's displayed status and the status dropdown, without changing persisted sale status. */
val MenuItem.staffDisplaySaleStatus: MenuSaleStatus
    get() = if (saleStatus == MenuSaleStatus.AVAILABLE && stockQuantity == 0) MenuSaleStatus.SOLD_OUT
        else saleStatus

fun filterStaffMenus(menus: List<MenuItem>, categoryId: String, status: MenuSaleStatus?): List<MenuItem> =
    menus.filter { menu ->
        (categoryId == "all" || menu.categoryId == categoryId) &&
            (status == null || menu.staffDisplaySaleStatus == status)
    }
