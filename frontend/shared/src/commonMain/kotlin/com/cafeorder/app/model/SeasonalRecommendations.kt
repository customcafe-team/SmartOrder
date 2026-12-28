package com.cafeorder.app.model

/** Promotional recommendations are real store inventory, not invented bundle/catalog items. */
internal fun seasonalRecommendations(
    menus: List<MenuItem>,
    storeId: String?,
    bannerId: String,
): List<MenuItem> {
    if (storeId == null) return emptyList()
    val categories = when (bannerId) {
        "seasonal_1" -> listOf("latte", "ade", "bakery")
        "seasonal_3" -> listOf("ade", "bakery")
        else -> return emptyList()
    }
    return menus.filter { menu ->
        menu.categoryId in categories &&
            (menu.storeId == storeId || menu.storeId == null) &&
            (menu.exclusiveStoreId == null || menu.exclusiveStoreId == storeId) &&
            menu.canSupply(1)
    }.distinctBy { it.id }
        .sortedWith(compareBy<MenuItem> { categories.indexOf(it.categoryId) }.thenBy { it.name })
}
