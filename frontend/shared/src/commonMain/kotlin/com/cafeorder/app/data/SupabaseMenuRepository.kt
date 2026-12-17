package com.cafeorder.app.data

import com.cafeorder.app.model.MenuItem
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MenuDto(
    val id: String,
    @SerialName("store_id") val storeId: String? = null,
    @SerialName("category_id") val categoryId: String,
    val name: String,
    val price: Int,
    val description: String? = "",
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("is_available") val isAvailable: Boolean,
) {
    fun toModel(): MenuItem = MenuItem(
        id = id,
        categoryId = categoryId,
        name = name,
        price = price,
        description = description.orEmpty(),
        imageUrl = imageUrl,
        storeId = storeId,
        isAvailable = isAvailable,
    )
}

/** Reuse the app's single Supabase client and its active session. */
class MenuRepository(private val client: SupabaseClient) {
    suspend fun fetchMenus(storeId: String? = null): List<MenuItem> =
        client.from("menus").select {
            if (!storeId.isNullOrBlank()) filter { eq("store_id", storeId) }
        }.decodeList<MenuDto>().map { it.toModel() }
}
