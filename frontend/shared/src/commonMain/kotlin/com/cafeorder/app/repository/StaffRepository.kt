package com.cafeorder.app.repository

import com.cafeorder.app.data.MenuRepository
import com.cafeorder.app.data.SupabaseStoreRepository
import com.cafeorder.app.model.Branch
import com.cafeorder.app.model.MenuItem
import com.cafeorder.app.model.MenuSaleStatus
import com.cafeorder.app.model.StaffMenuChange
import com.cafeorder.app.model.nextStaffOrderStatus
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
private data class SavedStaffMenu(val id: String, val status: String,
    @SerialName("stock_quantity") val stock: Int?)

@Serializable
data class StaffOrder(
    val id: String,
    @SerialName("store_id") val storeId: String,
    @SerialName("order_type") val orderType: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("pickup_mode") val pickupMode: String,
    @SerialName("payment_status") val paymentStatus: String,
    val status: String,
    @SerialName("total_amount") val totalAmount: Int,
    @SerialName("request_note") val requestNote: String? = null,
    val previewItems: List<StaffOrderPreviewLine>? = null,
)

@Serializable
data class StaffOrderPreviewLine(
    val id: String,
    @SerialName("order_id") val orderId: String,
    @SerialName("menu_id") val menuId: String,
    val quantity: Int,
)

@Serializable
data class StaffOrderLine(
    val id: String,
    @SerialName("menu_id") val menuId: String,
    val quantity: Int,
    @SerialName("line_amount") val lineAmount: Int,
    @SerialName("selected_options") val options: JsonObject? = null,
)

class StaffRepository internal constructor(
    private val client: SupabaseClient,
    private val profile: AccountProfile,
    private val loadProfile: suspend (String) -> AccountProfile?,
) {
    val storeId: String? = profile.staffStoreId?.takeIf { it.isNotBlank() }

    private fun requireSession() {
        check(client.auth.currentSessionOrNull()?.user?.id == profile.id) { "Account changed" }
    }

    // Re-check the real profile before every staff operation. RLS/RPC remains authoritative.
    private suspend fun requireAssignedStore(): String {
        requireSession()
        val assigned = checkNotNull(storeId) { "No assigned store" }
        val current = loadProfile(profile.id)
        check(current?.id == profile.id && current.isActiveStaff && current.staffStoreId == assigned) { "Staff scope changed" }
        requireSession()
        return assigned
    }

    suspend fun loadStore(): Branch {
        val assigned = requireAssignedStore()
        val store = SupabaseStoreRepository(client).fetchStores().single { it.id == assigned }
        requireSession()
        return store
    }

    suspend fun loadMenus(): List<MenuItem> {
        val assigned = requireAssignedStore()
        val menus = MenuRepository(client).fetchMenus(assigned).filter { it.storeId == assigned }
        requireSession()
        return menus.sortedBy { it.name }
    }

    suspend fun saveMenu(previous: MenuItem, change: StaffMenuChange) {
        val assigned = requireAssignedStore()
        require(previous.storeId == assigned && previous.saleStatus != MenuSaleStatus.UNKNOWN)
        require(change.status != MenuSaleStatus.UNKNOWN && (change.stock == null || change.stock >= 0))
        require(change.status != MenuSaleStatus.AVAILABLE || change.stock != 0)
        val rows = client.from("menus").update(buildJsonObject {
            put("status", change.status.name)
            if (change.stock == null) put("stock_quantity", JsonNull) else put("stock_quantity", change.stock)
        }) {
            // Compare to the displayed version so an intervening order cannot be overwritten.
            filter {
                eq("id", previous.id)
                eq("store_id", assigned)
                eq("status", previous.saleStatus.name)
                if (previous.stockQuantity == null) exact("stock_quantity", null)
                else eq("stock_quantity", previous.stockQuantity)
            }
            select(Columns.list("id", "status", "stock_quantity"))
        }.decodeList<SavedStaffMenu>()
        requireSession()
        val saved = rows.singleOrNull()
        check(saved?.id == previous.id && saved.status == change.status.name && saved.stock == change.stock) {
            "Menu changed or update denied"
        }
    }

    private suspend fun readOrders(assigned: String, orderId: String? = null): List<StaffOrder> =
        client.from("orders").select(columns = Columns.list("id", "store_id", "order_type", "created_at",
            "pickup_mode", "payment_status", "status", "total_amount", "request_note")) {
            filter {
                eq("store_id", assigned)
                eq("payment_status", "PAID")
                if (orderId != null) eq("id", orderId)
            }
        }.decodeList<StaffOrder>().filter { it.storeId == assigned && it.paymentStatus == "PAID" }

    suspend fun loadOrders(): List<StaffOrder> {
        val assigned = requireAssignedStore()
        val orders = readOrders(assigned).filter { it.status !in setOf("COMPLETED", "CANCELLED", "REFUNDED") }
        requireSession()
        val sorted = orders.sortedByDescending { it.createdAt }
        if (sorted.isEmpty()) return sorted

        // Only read items for paid orders already verified for the assigned store.
        // Batch and page the requests instead of querying separately for each card.
        val previews = try {
            sorted.map { it.id }.chunked(50).flatMap { ids ->
                val lines = mutableListOf<StaffOrderPreviewLine>()
                val seen = mutableSetOf<String>()
                var offset = 0L
                while (true) {
                    requireSession()
                    val page = client.from("order_items").select(columns = Columns.list(
                        "id", "order_id", "menu_id", "quantity",
                    )) {
                        filter { isIn("order_id", ids) }
                        order("id", Order.ASCENDING)
                        range(offset..(offset + 99L))
                    }.decodeList<StaffOrderPreviewLine>()
                    requireSession()
                    for (line in page) {
                        check(line.orderId in ids && line.quantity > 0 && seen.add(line.id))
                        lines.add(line)
                    }
                    if (page.size < 100) break
                    offset += page.size
                }
                lines
            }.groupBy { it.orderId }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // An item lookup failure should not hide otherwise valid orders.
            null
        }
        requireAssignedStore()
        return sorted.map { it.copy(previewItems = previews?.let { grouped -> grouped[it.id].orEmpty() }) }
    }

    suspend fun loadOrderLines(order: StaffOrder): List<StaffOrderLine> {
        val assigned = requireAssignedStore()
        require(order.storeId == assigned)
        check(readOrders(assigned, order.id).singleOrNull()?.id == order.id)
        val lines = client.from("order_items").select(columns = Columns.list("id", "menu_id", "quantity", "line_amount", "selected_options")) {
            filter { eq("order_id", order.id) }
        }.decodeList<StaffOrderLine>()
        requireSession()
        return lines
    }

    suspend fun advanceOrder(order: StaffOrder) {
        val assigned = requireAssignedStore()
        require(order.storeId == assigned)
        val current = checkNotNull(readOrders(assigned, order.id).singleOrNull())
        check(current.status == order.status) { "Order changed" }
        val next = checkNotNull(nextStaffOrderStatus(current.status, current.paymentStatus))
        // Server verifies staff scope and transition, and creates the notification.
        client.postgrest.rpc(function = "admin_update_order_status", parameters = buildJsonObject {
            put("p_admin_id", profile.id)
            put("p_order_id", order.id)
            put("p_next_status", next)
        })
        requireSession()
        check(readOrders(assigned, order.id).singleOrNull()?.status == next) { "Order update not confirmed" }
    }
}
