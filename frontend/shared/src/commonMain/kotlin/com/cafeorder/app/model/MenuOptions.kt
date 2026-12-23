package com.cafeorder.app.model

// 임시 메뉴 옵션 계약. Supabase 연결 시 메뉴별 옵션 ID와 가격으로 대체한다.
const val MAX_CART_QUANTITY = 99

enum class DrinkTemperature { HOT, ICE }
enum class DrinkSize(val label: String, val extraPrice: Int) {
    REGULAR("Regular", 0), LARGE("Large", 500),
}

data class MenuOptions(
    val temperature: DrinkTemperature? = null,
    val size: DrinkSize? = null,
    val extraShot: Boolean = false,
    val vanillaSyrup: Boolean = false,
    val fork: Boolean? = null,
) {
    val extraPrice: Int get() = (size?.extraPrice ?: 0) + (if (extraShot) 500 else 0) + (if (vanillaSyrup) 500 else 0)
    val label: String get() = listOfNotNull(temperature?.name, size?.label,
        if (extraShot) "샷 추가" else null, if (vanillaSyrup) "바닐라 시럽" else null,
        fork?.let { if (it) "포크 필요" else "포크 불필요" }).joinToString(" · ")
    internal val code: String get() = "${temperature?.name ?: "-"}:${size?.name ?: "-"}:${(if (extraShot) 1 else 0) + (if (vanillaSyrup) 2 else 0) + (if (fork == true) 4 else 0)}"
}

fun availableTemperatures(menu: MenuItem): List<DrinkTemperature> = when (menu.categoryId) {
    "coffee", "latte" -> if (menu.name.contains("콜드브루") || menu.name.contains("아이스"))
        listOf(DrinkTemperature.ICE) else listOf(DrinkTemperature.HOT, DrinkTemperature.ICE)
    "ade" -> listOf(DrinkTemperature.ICE)
    else -> emptyList()
}
fun supportsSize(menu: MenuItem) = menu.categoryId in setOf("coffee", "latte", "ade")
fun supportsCoffeeExtras(menu: MenuItem) = menu.categoryId in setOf("coffee", "latte")
fun supportsFork(menu: MenuItem) = menu.categoryId in setOf("bakery", "dessert")
fun defaultMenuOptions(menu: MenuItem) = MenuOptions(
    temperature = availableTemperatures(menu).lastOrNull(),
    size = if (supportsSize(menu)) DrinkSize.REGULAR else null,
    fork = if (supportsFork(menu)) false else null,
)
fun validMenuOptions(menu: MenuItem, options: MenuOptions): Boolean {
    val temperatures = availableTemperatures(menu)
    return (if (temperatures.isEmpty()) options.temperature == null else options.temperature in temperatures) &&
        (supportsSize(menu) == (options.size != null)) &&
        (supportsCoffeeExtras(menu) || (!options.extraShot && !options.vanillaSyrup)) &&
        (supportsFork(menu) == (options.fork != null))
}

data class ConfiguredCartItem(
    val menu: MenuItem,
    val options: MenuOptions,
    val quantity: Int,
    val serverId: String? = null,
    val serverDataValid: Boolean = true,
    // Storage reference only; menu may be projected to the current ordering store.
    val sourceMenuId: String = menu.id,
    val cartStoreBlock: CartStoreBlock? = null,
) {
    val variantKey: String get() = "${menu.id}:${options.code}"
    val key: String get() = serverId?.let { "server:$it" } ?: "${sourceMenuId}:${options.code}"
    val unitPrice: Int get() = menu.price + options.extraPrice
    val lineTotal: Int get() = unitPrice * quantity
}

// 기존 포맷 유지: extras bit 1=shot, 2=syrup, 4=fork. 기존 디저트는 포크 불필요로 복원.
fun encodeCart(items: List<ConfiguredCartItem>): String = items.joinToString(",") {
    "${it.sourceMenuId}:${it.quantity}:${it.options.code}"
}
fun decodeCart(raw: String, menus: List<MenuItem>): List<ConfiguredCartItem> {
    val result = linkedMapOf<String, ConfiguredCartItem>()
    raw.split(',').forEach { entry ->
        val parts = entry.split(':')
        if (parts.size != 2 && parts.size != 5) return@forEach
        val menu = menus.firstOrNull { it.id == parts[0] } ?: return@forEach
        val quantity = parts[1].toIntOrNull()?.takeIf { it > 0 }?.coerceAtMost(MAX_CART_QUANTITY) ?: return@forEach
        val options = if (parts.size == 2) defaultMenuOptions(menu) else {
            val temp = if (parts[2] == "-") null else DrinkTemperature.entries.firstOrNull { it.name == parts[2] } ?: return@forEach
            val size = if (parts[3] == "-") null else DrinkSize.entries.firstOrNull { it.name == parts[3] } ?: return@forEach
            val extras = parts[4].toIntOrNull()?.takeIf { it in 0..7 } ?: return@forEach
            if (!supportsFork(menu) && extras and 4 != 0) return@forEach
            MenuOptions(temp, size, extras and 1 != 0, extras and 2 != 0,
                if (supportsFork(menu)) extras and 4 != 0 else null)
        }
        if (!validMenuOptions(menu, options)) return@forEach
        val line = ConfiguredCartItem(menu, options, quantity)
        val count = ((result[line.key]?.quantity ?: 0) + quantity).coerceAtMost(MAX_CART_QUANTITY)
        result[line.key] = line.copy(quantity = count)
    }
    return result.values.toList()
}
