package com.cafeorder.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** One DB row, never identified only by menu_id: different option variants are independent. */
@Serializable
data class ServerCartItem(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("menu_id") val menuId: String,
    @SerialName("selected_options") val selectedOptions: JsonElement,
    val quantity: Int,
    @SerialName("unit_price") val unitPrice: Int,
    @SerialName("created_at") val createdAt: String,
)

/** JSON keys use the verified Supabase cart_items contract. */
fun MenuOptions.toCartJson(): JsonObject = buildJsonObject {
    temperature?.let { put("temperature", it.name) }
    size?.let { put("size", it.name) }
    put("extraShot", extraShot)
    put("vanillaSyrup", vanillaSyrup)
    fork?.let { put("fork", it) }
}

/** Malformed/unknown options stay removable, but cannot be silently converted into another order. */
fun decodeServerCartOptions(menu: MenuItem, raw: JsonElement): MenuOptions? {
    val obj = raw as? JsonObject ?: return null
    if (obj.keys.any { it !in setOf("temperature", "size", "extraShot", "vanillaSyrup", "fork") }) return null
    fun string(key: String): String? = (obj[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
    fun boolean(key: String): Boolean? = (obj[key] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
    val temperature = if ("temperature" in obj) {
        DrinkTemperature.entries.firstOrNull { it.name == string("temperature") } ?: return null
    } else null
    val size = if ("size" in obj) {
        DrinkSize.entries.firstOrNull { it.name == string("size") } ?: return null
    } else null
    val shot = if ("extraShot" in obj) boolean("extraShot") ?: return null else false
    val syrup = if ("vanillaSyrup" in obj) boolean("vanillaSyrup") ?: return null else false
    val fork = if ("fork" in obj) boolean("fork") ?: return null else if (supportsFork(menu)) false else null
    return MenuOptions(temperature, size, shot, syrup, fork).takeIf { validMenuOptions(menu, it) }
}

/** Preserve all server row IDs, including unavailable or unrecognized rows, for removal. */
fun resolveServerCart(rows: List<ServerCartItem>, menus: List<MenuItem>): List<ConfiguredCartItem> =
    rows.sortedWith(compareBy<ServerCartItem> { it.createdAt }.thenBy { it.id }).map { row ->
        val current = menus.firstOrNull { it.id == row.menuId }
        val options = current?.let { decodeServerCartOptions(it, row.selectedOptions) }
        val displayMenu = current ?: MenuItem(
            id = row.menuId,
            categoryId = "",
            name = "메뉴 정보 확인 필요",
            price = row.unitPrice.coerceAtLeast(0),
            isAvailable = false,
            saleStatus = MenuSaleStatus.UNKNOWN,
        )
        ConfiguredCartItem(
            menu = displayMenu,
            options = options ?: MenuOptions(),
            quantity = row.quantity,
            serverId = row.id,
            serverDataValid = current != null && options != null && row.quantity in 1..MAX_CART_QUANTITY && row.unitPrice >= 0,
        )
    }
