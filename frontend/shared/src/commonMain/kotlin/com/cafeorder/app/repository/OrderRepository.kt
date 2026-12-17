package com.cafeorder.app.repository

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class CartItem(
    val id: String,
    val menuId: String,
    val quantity: Int,
)

data class CreatedOrderResult(
    val orderId: String,
    val totalAmount: Int,
    val status: String,
    val duplicate: Boolean = false,
)

interface OrderRepository {
    suspend fun loadCart(): List<CartItem>
    suspend fun addToCart(menuId: String, quantity: Int = 1)
    suspend fun removeFromCart(cartItemId: String)
    suspend fun clearCart()
    suspend fun createPersonalOrder(
        storeId: String,
        pickupMode: String = "PICKUP",
        requestNote: String? = null,
        idempotencyKey: String? = null,
    ): CreatedOrderResult
}

@Serializable
private data class CartItemRow(
    val id: String,
    @SerialName("menu_id") val menuId: String,
    val quantity: Int,
)

@Serializable
private data class CreatePersonalOrderRpcResult(
    @SerialName("order_id") val orderId: String,
    @SerialName("total_amount") val totalAmount: Int = 0,
    val status: String = "PAID",
    val duplicate: Boolean = false,
)

/** Uses the same authenticated client as Auth. RLS remains the server-side authority. */
class SupabaseOrderRepository(
    private val client: SupabaseClient,
    private val userId: String,
) : OrderRepository {

    private fun requireOwnSession() {
        check(client.auth.currentSessionOrNull()?.user?.id == userId) { "Account changed" }
    }

    override suspend fun loadCart(): List<CartItem> {
        requireOwnSession()
        val rows = client.from("cart_items")
            .select(columns = Columns.list("id", "menu_id", "quantity")) {
                filter { eq("user_id", userId) }
            }.decodeList<CartItemRow>()
        requireOwnSession()
        return rows.map { CartItem(id = it.id, menuId = it.menuId, quantity = it.quantity) }
    }

    override suspend fun addToCart(menuId: String, quantity: Int) {
        requireOwnSession()
        require(menuId.isNotBlank())
        require(quantity > 0) { "수량은 1개 이상이어야 합니다." }

        // 같은 메뉴가 이미 장바구니에 있으면 수량 합산, 없으면 새로 추가
        val existing = client.from("cart_items")
            .select(columns = Columns.list("id", "menu_id", "quantity")) {
                filter {
                    eq("user_id", userId)
                    eq("menu_id", menuId)
                }
            }.decodeList<CartItemRow>().firstOrNull()

        if (existing != null) {
            client.from("cart_items").update(buildJsonObject {
                put("quantity", existing.quantity + quantity)
            }) {
                filter { eq("id", existing.id) }
            }
        } else {
            client.from("cart_items").insert(buildJsonObject {
                put("user_id", userId)
                put("menu_id", menuId)
                put("quantity", quantity)
            })
        }
        requireOwnSession()
    }

    override suspend fun removeFromCart(cartItemId: String) {
        requireOwnSession()
        client.from("cart_items").delete {
            filter {
                eq("id", cartItemId)
                eq("user_id", userId)
            }
        }
        requireOwnSession()
    }

    override suspend fun clearCart() {
        requireOwnSession()
        client.from("cart_items").delete {
            filter { eq("user_id", userId) }
        }
        requireOwnSession()
    }

    override suspend fun createPersonalOrder(
        storeId: String,
        pickupMode: String,
        requestNote: String?,
        idempotencyKey: String?,
    ): CreatedOrderResult {
        requireOwnSession()
        val result = client.postgrest.rpc(
            function = "create_personal_order",
            parameters = buildJsonObject {
                put("p_user_id", userId)
                put("p_store_id", storeId)
                put("p_pickup_mode", pickupMode)
                if (!requestNote.isNullOrBlank()) put("p_request_note", requestNote.trim())
                if (!idempotencyKey.isNullOrBlank()) put("p_idempotency_key", idempotencyKey)
            },
        ).decodeAs<CreatePersonalOrderRpcResult>()
        requireOwnSession()
        return CreatedOrderResult(
            orderId = result.orderId,
            totalAmount = result.totalAmount,
            status = result.status,
            duplicate = result.duplicate,
        )
    }
}