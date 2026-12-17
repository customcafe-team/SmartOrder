package com.cafeorder.app.data

import com.cafeorder.app.model.MenuItem
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MenuCatalogDto(
    @SerialName("category_id") val categoryId: String,
    val name: String,
    val price: Int,
    val description: String? = "",
    @SerialName("image_url") val imageUrl: String? = null,
)

@Serializable
data class MenuDto(
    val id: String,
    @SerialName("store_id") val storeId: String? = null,
    val status: String = "AVAILABLE",
    @SerialName("stock_quantity") val stockQuantity: Int? = null,
    @SerialName("menu_catalog") val catalog: MenuCatalogDto,
) {
    fun toModel(): MenuItem = MenuItem(
        id = id,
        categoryId = catalog.categoryId,
        name = catalog.name,
        price = catalog.price,
        description = catalog.description.orEmpty(),
        imageUrl = catalog.imageUrl,
        storeId = storeId,
        isAvailable = status == "AVAILABLE" && (stockQuantity == null || stockQuantity > 0),
    )
}

/** Reuse the app's single Supabase client and its active session. */
class MenuRepository(private val client: SupabaseClient) {
    suspend fun fetchMenus(storeId: String? = null): List<MenuItem> =
        client.from("menus").select(
            columns = Columns.raw(
                """
                id,
                store_id,
                status,
                stock_quantity,
                menu_catalog!inner(
                    category_id,
                    name,
                    price,
                    description,
                    image_url
                )
                """.trimIndent()
            )
        ) {
            filter {
                if (!storeId.isNullOrBlank()) eq("store_id", storeId)
                // STOPPED 메뉴는 목록에서 제외
                neq("status", "STOPPED")
            }
        }.decodeList<MenuDto>().map { it.toModel() }
}