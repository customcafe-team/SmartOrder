package com.cafeorder.app.repository

import com.cafeorder.app.data.MenuCatalogDto
import com.cafeorder.app.model.MenuItem
import com.cafeorder.app.model.MenuSaleStatus
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Menu targets are global catalog IDs, store targets remain branch IDs. */
enum class FavoriteTarget { MENU, STORE }

data class FavoriteSnapshot(
    val menuIds: Set<String>,
    val storeIds: Set<String>,
    val catalogMenus: List<MenuItem> = emptyList(),
) {
    fun contains(target: FavoriteTarget, id: String): Boolean =
        id in (if (target == FavoriteTarget.MENU) menuIds else storeIds)
}

interface FavoriteRepository {
    suspend fun load(): FavoriteSnapshot
    suspend fun setFavorite(target: FavoriteTarget, id: String, selected: Boolean)
}

@Serializable
private data class FavoriteRow(
    @SerialName("store_id") val storeId: String? = null,
)

@Serializable
private data class CatalogFavoriteResponse(val items: List<MenuCatalogDto>)

/** Uses the same authenticated client as Auth. RLS remains the server-side authority. */
class SupabaseFavoriteRepository(
    private val client: SupabaseClient,
    private val userId: String,
) : FavoriteRepository {
    private fun requireOwnSession() {
        check(client.auth.currentSessionOrNull()?.user?.id == userId) { "Account changed" }
    }

    override suspend fun load(): FavoriteSnapshot {
        requireOwnSession()
        val rows = client.from("favorites").select(columns = Columns.list("store_id")) {
            filter { eq("user_id", userId) }
        }.decodeList<FavoriteRow>()
        requireOwnSession()
        val response = client.postgrest.rpc(function = "get_menu_catalog_favorites", parameters = buildJsonObject {}).decodeAs<CatalogFavoriteResponse>()
        requireOwnSession()
        check(response.items.all { it.id.isNotBlank() && it.price >= 0 })
        check(response.items.map { it.id }.distinct().size == response.items.size)
        val catalogMenus = response.items.map { item ->
            MenuItem(id = "favorite-catalog:${item.id}", categoryId = item.categoryId,
                name = item.name, price = item.price, description = item.description.orEmpty(), imageUrl = item.imageUrl,
                catalogId = item.id, isAvailable = false, saleStatus = MenuSaleStatus.STOPPED,
                catalogActive = item.isActive)
        }
        return FavoriteSnapshot(response.items.map { it.id }.toSet(),
            rows.mapNotNull { it.storeId }.toSet(), catalogMenus)
    }

    override suspend fun setFavorite(target: FavoriteTarget, id: String, selected: Boolean) {
        requireOwnSession()
        require(id.isNotBlank())
        if (target == FavoriteTarget.MENU) {
            client.postgrest.rpc(function = "set_menu_catalog_favorite", parameters = buildJsonObject {
                put("p_catalog_id", id)
                put("p_selected", selected)
            })
            requireOwnSession()
            return
        }
        if (selected) {
            // id and created_at have database defaults; the other target is NULL.
            client.from("favorites").insert(buildJsonObject {
                put("user_id", userId)
                put("store_id", id)
            })
        } else {
            client.from("favorites").delete {
                filter {
                    eq("user_id", userId)
                    eq("store_id", id)
                }
            }
        }
        requireOwnSession()
    }
}
