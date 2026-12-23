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

/** Missing availability is not proof that a catalog is exclusive. */
enum class CartStoreBlock { NO_STORE, EXCLUSIVE_OTHER_STORE, NOT_SOLD_AT_STORE, INVALID_MAPPING, INVALID_OPTIONS }

/**
 * The saved menu_id is a reference to the catalog, never a fulfillment-store choice.
 * Keep it and the server row id intact for update/delete and idempotent retry.
 * Only use a unique matching catalog row at the chosen store for price and stock.
 */
fun projectPersonalCartLine(
    line: ConfiguredCartItem, menus: List<MenuItem>, selectedStoreId: String?,
): ConfiguredCartItem {
    val source = menus.firstOrNull { it.id == line.sourceMenuId }
        ?: return line.copy(serverDataValid = false, cartStoreBlock = CartStoreBlock.INVALID_MAPPING)
    fun blocked(reason: CartStoreBlock) = line.copy(menu = source, cartStoreBlock = reason)
    if (selectedStoreId == null) return blocked(CartStoreBlock.NO_STORE)
    val exclusive = source.exclusiveStoreId
    if (exclusive != null && source.storeId != exclusive) return blocked(CartStoreBlock.INVALID_MAPPING)
    if (exclusive != null && exclusive != selectedStoreId) return blocked(CartStoreBlock.EXCLUSIVE_OTHER_STORE)
    val catalogId = source.catalogId?.takeIf { it.isNotBlank() }
    val candidates = if (catalogId != null) {
        menus.filter { it.catalogId == catalogId && it.storeId == selectedStoreId }
    } else {
        // Legacy local/demo entries may have no catalog ID. Never guess by name.
        listOfNotNull(source.takeIf { it.storeId == null || it.storeId == selectedStoreId })
    }
    if (candidates.isEmpty()) return blocked(CartStoreBlock.NOT_SOLD_AT_STORE)
    val target = candidates.singleOrNull() ?: return blocked(CartStoreBlock.INVALID_MAPPING)
    if (target.exclusiveStoreId != exclusive) return blocked(CartStoreBlock.INVALID_MAPPING)
    if (!validMenuOptions(target, line.options)) return blocked(CartStoreBlock.INVALID_OPTIONS)
    return line.copy(menu = target, cartStoreBlock = null)
}

fun resolvePersonalServerCart(
    rows: List<ServerCartItem>, menus: List<MenuItem>, selectedStoreId: String?,
): List<ConfiguredCartItem> = resolveServerCart(rows, menus).map {
    projectPersonalCartLine(it, menus, selectedStoreId)
}
