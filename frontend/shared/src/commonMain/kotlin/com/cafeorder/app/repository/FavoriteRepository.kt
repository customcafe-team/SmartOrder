package com.cafeorder.app.repository

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A favorite points to exactly one store or menu. */
enum class FavoriteTarget(val column: String) { MENU("menu_id"), STORE("store_id") }

data class FavoriteSnapshot(val menuIds: Set<String>, val storeIds: Set<String>) {
    fun contains(target: FavoriteTarget, id: String): Boolean =
        id in (if (target == FavoriteTarget.MENU) menuIds else storeIds)
}

interface FavoriteRepository {
    suspend fun load(): FavoriteSnapshot
    suspend fun setFavorite(target: FavoriteTarget, id: String, selected: Boolean)
}

@Serializable
private data class FavoriteRow(
    @SerialName("menu_id") val menuId: String? = null,
    @SerialName("store_id") val storeId: String? = null,
)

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
        val rows = client.from("favorites").select(columns = Columns.list("menu_id", "store_id")) {
            filter { eq("user_id", userId) }
        }.decodeList<FavoriteRow>()
        requireOwnSession()
        return FavoriteSnapshot(rows.mapNotNull { it.menuId }.toSet(), rows.mapNotNull { it.storeId }.toSet())
    }

    override suspend fun setFavorite(target: FavoriteTarget, id: String, selected: Boolean) {
        requireOwnSession()
        require(id.isNotBlank())
        if (selected) {
            // id and created_at have database defaults; the other target is NULL.
            client.from("favorites").insert(buildJsonObject {
                put("user_id", userId)
                put(target.column, id)
            })
        } else {
            client.from("favorites").delete {
                filter {
                    eq("user_id", userId)
                    eq(target.column, id)
                }
            }
        }
        requireOwnSession()
    }
}
