package com.cafeorder.app.model

/** Staff may leave quantity tracking off. Zero can never be sold as AVAILABLE. */
data class StaffMenuChange(val status: MenuSaleStatus, val stock: Int?)

fun staffMenuChange(status: MenuSaleStatus, track: Boolean, input: String): StaffMenuChange? {
    if (status == MenuSaleStatus.UNKNOWN) return null
    val stock = if (track) input.trim().toIntOrNull()?.takeIf { it >= 0 } ?: return null else null
    val next = if (status == MenuSaleStatus.AVAILABLE && stock == 0) MenuSaleStatus.SOLD_OUT else status
    return StaffMenuChange(next, stock)
}

/** Paid orders start preparing immediately; legacy paid states share this stage. */
enum class StaffOrderStage(val label: String) {
    PREPARING("준비 중"), READY("준비 완료"),
}

fun staffOrderStage(status: String): StaffOrderStage? = when (status) {
    "CONFIRMED", "RECEIVED", "PREPARING" -> StaffOrderStage.PREPARING
    "READY" -> StaffOrderStage.READY
    else -> null
}

/** The server must validate the direct transition and payment status. */
fun nextStaffOrderStatus(status: String, paymentStatus: String): String? =
    if (paymentStatus == "PAID" && staffOrderStage(status) == StaffOrderStage.PREPARING) "READY" else null


/** Match the row's displayed status and the status dropdown, without changing persisted sale status. */
val MenuItem.staffDisplaySaleStatus: MenuSaleStatus
    get() = if (saleStatus == MenuSaleStatus.AVAILABLE && stockQuantity == 0) MenuSaleStatus.SOLD_OUT
        else saleStatus

fun filterStaffMenus(menus: List<MenuItem>, categoryId: String, status: MenuSaleStatus?): List<MenuItem> =
    menus.filter { menu ->
        (categoryId == "all" || menu.categoryId == categoryId) &&
            (status == null || menu.staffDisplaySaleStatus == status)
    }


/** Show at most three distinct menu names; combine option variants only in the list preview. */
data class StaffOrderMenuPreview(val labels: List<String>, val additionalCount: Int)

fun staffOrderMenuPreview(
    lines: List<Pair<String, Int>>,
    menuNames: Map<String, String>,
): StaffOrderMenuPreview {
    val grouped = lines.groupBy({ it.first }, { it.second })
    return StaffOrderMenuPreview(
        labels = grouped.entries.take(3).map { (id, quantities) ->
            val name = menuNames[id]?.takeIf { it.isNotBlank() } ?: "메뉴 정보 확인 필요"
            "$name × ${quantities.sumOf { it.toLong() }}"
        },
        additionalCount = (grouped.size - 3).coerceAtLeast(0),
    )
}

/** The staff list uses Korean local time with minute precision. */
fun staffOrderTimeLabel(raw: String): String =
    historyTimeLabel(raw).takeIf { it.endsWith(" (KST)") }?.removeSuffix(" (KST)")
        ?: "주문 시각 확인 필요"
