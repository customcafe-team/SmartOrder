package com.cafeorder.app.repository

import com.cafeorder.app.data.remote.CafeSupabaseConfig
import com.cafeorder.app.model.MAX_CART_QUANTITY
import com.cafeorder.app.model.MenuOptions
import com.cafeorder.app.model.ServerCartItem
import com.cafeorder.app.model.TEST_ORDER_KEY_PREFIX
import com.cafeorder.app.model.toCartJson
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class CreatedOrderResult(
    val orderId: String,
    val totalAmount: Int,
    val status: String,
    val duplicate: Boolean = false,
    val discountAmount: Int = 0,
)

interface OrderRepository {
    suspend fun loadCart(): List<ServerCartItem>
    suspend fun insertCartItem(menuId: String, options: MenuOptions, quantity: Int, unitPrice: Int): ServerCartItem
    suspend fun updateCartItem(previous: ServerCartItem, quantity: Int, unitPrice: Int): ServerCartItem
    suspend fun removeCartItem(previous: ServerCartItem)
    suspend fun createPersonalOrder(
        storeId: String,
        pickupMode: String,
        requestNote: String?,
        idempotencyKey: String,
    ): CreatedOrderResult
    suspend fun createSelectedPersonalOrder(
        storeId: String,
        pickupMode: String,
        requestNote: String?,
        idempotencyKey: String,
        cartItemIds: List<String>,
        expectedCartItems: kotlinx.serialization.json.JsonArray,
        userCouponId: String? = null,
    ): CreatedOrderResult
    suspend fun findPersonalOrder(storeId: String, idempotencyKey: String): CreatedOrderResult?
}

@Serializable
private data class DeletedCartItem(val id: String)

@Serializable
private data class ExistingPersonalOrder(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("store_id") val storeId: String,
    @SerialName("order_type") val orderType: String,
    @SerialName("idempotency_key") val idempotencyKey: String,
    @SerialName("total_amount") val totalAmount: Int,
    val status: String,
)

@Serializable
private data class CreatePersonalOrderRpcResult(
    @SerialName("order_id") val orderId: String,
    @SerialName("total_amount") val totalAmount: Int,
    val status: String,
    val duplicate: Boolean = false,
    @SerialName("discount_amount") val discountAmount: Int = 0,
)

/** Uses the same authenticated client as Auth. RLS remains the server-side authority. */
class SupabaseOrderRepository(
    private val client: SupabaseClient,
    private val userId: String,
) : OrderRepository {

    private fun requireOwnSession() {
        check(client.auth.currentSessionOrNull()?.user?.id == userId) { "Account changed" }
    }

    private val cartColumns = Columns.list("id", "user_id", "menu_id", "selected_options", "quantity", "unit_price", "created_at")

    override suspend fun loadCart(): List<ServerCartItem> {
        requireOwnSession()
        val rows = client.from("cart_items").select(columns = cartColumns) {
            filter { eq("user_id", userId) }
        }.decodeList<ServerCartItem>()
        requireOwnSession()
        check(rows.all { it.userId == userId } && rows.map { it.id }.distinct().size == rows.size)
        return rows
    }

    override suspend fun insertCartItem(
        menuId: String, options: MenuOptions, quantity: Int, unitPrice: Int,
    ): ServerCartItem {
        requireOwnSession()
        require(menuId.isNotBlank() && quantity in 1..MAX_CART_QUANTITY && unitPrice >= 0)
        val json = options.toCartJson()
        val saved = client.from("cart_items").insert(buildJsonObject {
            put("user_id", userId)
            put("menu_id", menuId)
            put("selected_options", json)
            put("quantity", quantity)
            // Cart display snapshot only; the order server must calculate authoritative prices.
            put("unit_price", unitPrice)
        }) { select(cartColumns) }.decodeList<ServerCartItem>().single()
        requireOwnSession()
        check(saved.userId == userId && saved.menuId == menuId && saved.quantity == quantity &&
            saved.unitPrice == unitPrice && saved.selectedOptions == json)
        return saved
    }

    override suspend fun updateCartItem(previous: ServerCartItem, quantity: Int, unitPrice: Int): ServerCartItem {
        requireOwnSession()
        require(previous.userId == userId && quantity in 1..MAX_CART_QUANTITY && unitPrice >= 0)
        val saved = client.from("cart_items").update(buildJsonObject {
            put("quantity", quantity)
            put("unit_price", unitPrice)
        }) {
            // Compare the previous row so a concurrent device's quantity change is not overwritten.
            filter {
                eq("id", previous.id)
                eq("user_id", userId)
                eq("menu_id", previous.menuId)
                eq("quantity", previous.quantity)
                eq("unit_price", previous.unitPrice)
            }
            select(cartColumns)
        }.decodeList<ServerCartItem>().single()
        requireOwnSession()
        check(saved.id == previous.id && saved.userId == userId && saved.menuId == previous.menuId &&
            saved.selectedOptions == previous.selectedOptions && saved.quantity == quantity && saved.unitPrice == unitPrice)
        return saved
    }

    override suspend fun removeCartItem(previous: ServerCartItem) {
        requireOwnSession()
        require(previous.userId == userId)
        val deleted = client.from("cart_items").delete {
            filter {
                eq("id", previous.id)
                eq("user_id", userId)
                eq("menu_id", previous.menuId)
                eq("quantity", previous.quantity)
                eq("unit_price", previous.unitPrice)
            }
            select(Columns.list("id"))
        }.decodeList<DeletedCartItem>().single()
        requireOwnSession()
        check(deleted.id == previous.id)
    }

    override suspend fun createPersonalOrder(
        storeId: String,
        pickupMode: String,
        requestNote: String?,
        idempotencyKey: String,
    ): CreatedOrderResult {
        requireOwnSession()
        check(CafeSupabaseConfig.testOrdersEnabled) { "Development test orders disabled" }
        require(storeId.isNotBlank() && pickupMode in setOf("STORE", "PICKUP") && idempotencyKey.startsWith(TEST_ORDER_KEY_PREFIX))
        val result = client.postgrest.rpc(
            function = "create_personal_order",
            parameters = buildJsonObject {
                put("p_user_id", userId)
                put("p_store_id", storeId)
                put("p_pickup_mode", pickupMode)
                // The SQL function has five required arguments, including nullable request_note.
                if (requestNote.isNullOrBlank()) put("p_request_note", JsonNull)
                else put("p_request_note", requestNote.trim())
                put("p_idempotency_key", idempotencyKey)
            },
        ).decodeAs<CreatePersonalOrderRpcResult>()
        requireOwnSession()
        check(result.orderId.isNotBlank() && result.totalAmount > 0)
        return CreatedOrderResult(
            orderId = result.orderId,
            totalAmount = result.totalAmount,
            status = result.status,
            duplicate = result.duplicate,
        )
    }

    override suspend fun findPersonalOrder(storeId: String, idempotencyKey: String): CreatedOrderResult? {
        requireOwnSession()
        val rows = client.from("orders").select(columns = Columns.list(
            "id", "user_id", "store_id", "order_type", "idempotency_key", "total_amount", "status",
        )) {
            filter {
                eq("user_id", userId)
                eq("store_id", storeId)
                eq("order_type", "PERSONAL")
                eq("idempotency_key", idempotencyKey)
            }
        }.decodeList<ExistingPersonalOrder>()
        requireOwnSession()
        check(rows.size <= 1)
        val found = rows.singleOrNull() ?: return null
        check(found.userId == userId && found.storeId == storeId &&
            found.orderType == "PERSONAL" && found.idempotencyKey == idempotencyKey &&
            found.id.isNotBlank() && found.totalAmount > 0)
        return CreatedOrderResult(found.id, found.totalAmount, found.status, duplicate = true)
    }

    override suspend fun createSelectedPersonalOrder(
        storeId: String,
        pickupMode: String,
        requestNote: String?,
        idempotencyKey: String,
        cartItemIds: List<String>,
        expectedCartItems: kotlinx.serialization.json.JsonArray,
        userCouponId: String?,
    ): CreatedOrderResult {
        requireOwnSession()
        check(CafeSupabaseConfig.testOrdersEnabled) { "Development test orders disabled" }
        require(storeId.isNotBlank() && pickupMode in setOf("STORE", "PICKUP") && idempotencyKey.startsWith(TEST_ORDER_KEY_PREFIX))
        val result = client.postgrest.rpc(
            function = "create_selected_personal_order",
            parameters = buildJsonObject {
                put("p_user_id", userId)
                put("p_store_id", storeId)
                put("p_pickup_mode", pickupMode)
                if (requestNote.isNullOrBlank()) put("p_request_note", JsonNull)
                else put("p_request_note", requestNote.trim())
                put("p_idempotency_key", idempotencyKey)
                put("p_cart_item_ids", kotlinx.serialization.json.buildJsonArray {
                    cartItemIds.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
                })
                put("p_expected_cart_items", expectedCartItems)
                if (userCouponId.isNullOrBlank()) put("p_user_coupon_id", JsonNull)
                else put("p_user_coupon_id", userCouponId)
            },
        ).decodeAs<CreatePersonalOrderRpcResult>()
        requireOwnSession()
        check(result.orderId.isNotBlank() && result.totalAmount >= 0)
        return CreatedOrderResult(
            orderId = result.orderId,
            totalAmount = result.totalAmount,
            status = result.status,
            duplicate = result.duplicate,
            discountAmount = result.discountAmount,
        )
    }
}

