package com.cafeorder.app.data

import com.cafeorder.app.model.MenuItem
import com.cafeorder.app.model.MenuSaleStatus
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MenuCatalogDto(
    val id: String,
    @SerialName("category_id") val categoryId: String,
    val name: String,
    val price: Int,
    val description: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("is_active") val isActive: Boolean,
    @SerialName("exclusive_store_id") val exclusiveStoreId: String? = null,
)

@Serializable
data class MenuDto(
    val id: String,
    @SerialName("store_id") val storeId: String,
    @SerialName("catalog_id") val catalogId: String?,
    val status: String,
    @SerialName("stock_quantity") val stockQuantity: Int?,
    @SerialName("menu_catalog") val catalog: MenuCatalogDto?,
) {
    fun toModel(): MenuItem {
        // A missing join is a data/permission error, not a valid empty menu.
        // Fail the refresh rather than silently dropping existing cart/favorite IDs.
        val common = checkNotNull(catalog) { "Missing menu catalog for $id" }
        check(common.id == catalogId && common.price >= 0)
        val saleStatus = MenuSaleStatus.entries.firstOrNull { it.name == status }
            ?: MenuSaleStatus.UNKNOWN
        return MenuItem(
            id = id, // Keep branch menu IDs used by favorites/cart/order_items.
            categoryId = common.categoryId,
            name = common.name,
            price = common.price,
            description = common.description.orEmpty(),
            imageUrl = common.imageUrl,
            storeId = storeId,
            // NULL means quantity tracking is disabled; negative stock is invalid.
            isAvailable = common.isActive && saleStatus == MenuSaleStatus.AVAILABLE &&
                (stockQuantity == null || stockQuantity > 0),
            catalogId = common.id,
            saleStatus = saleStatus,
            stockQuantity = stockQuantity,
            catalogActive = common.isActive,
            exclusiveStoreId = common.exclusiveStoreId,
        )
    }
}

/** Read all branch rows, including unavailable rows, to preserve cart/favorite references. */
class MenuRepository(private val client: SupabaseClient) {
    suspend fun fetchMenus(storeId: String? = null): List<MenuItem> =
        client.from("menus").select(columns = Columns.raw(
            "id,store_id,catalog_id,status,stock_quantity,menu_catalog(id,category_id,name,price,description,image_url,is_active,exclusive_store_id)"
        )) {
            if (!storeId.isNullOrBlank()) filter { eq("store_id", storeId) }
        }.decodeList<MenuDto>().map { it.toModel() }
}
