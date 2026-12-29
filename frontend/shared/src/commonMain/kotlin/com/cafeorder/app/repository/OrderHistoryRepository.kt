package com.cafeorder.app.repository

import com.cafeorder.app.data.MenuRepository
import com.cafeorder.app.data.SupabaseStoreRepository
import com.cafeorder.app.model.HistoryOrder
import com.cafeorder.app.model.GroupHistoryOrderRow
import com.cafeorder.app.model.GroupHistoryStatus
import com.cafeorder.app.model.GroupOrderHistoryPage
import com.cafeorder.app.model.RecentOrderStoreIds
import com.cafeorder.app.model.RECENT_ORDER_STORE_LIMIT
import com.cafeorder.app.model.checked
import com.cafeorder.app.model.newestHistoryOrders
import com.cafeorder.app.model.toHistoryOrder
import com.cafeorder.app.model.HistoryOrderLine
import com.cafeorder.app.model.OrderHistory
import com.cafeorder.app.model.TrackedOrder
import com.cafeorder.app.model.TrackedOrders
import com.cafeorder.app.model.isTrackedPersonalOrder
import com.cafeorder.app.model.personalOrderHistoryPaymentStatuses
import com.cafeorder.app.model.isVisiblePersonalHistoryOrder
import com.cafeorder.app.model.trackingOrderStatuses
import com.cafeorder.app.model.isWithinTrackingHour
import com.cafeorder.app.model.isWithinReadyWindow
import com.cafeorder.app.model.parseTrackingInstant
import com.cafeorder.app.model.orderProgressStage
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import com.cafeorder.app.model.TEST_ORDER_KEY_PREFIX
import com.cafeorder.app.model.historyOptionsLabel
import com.cafeorder.app.model.historyTimeLabel
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
private data class HistoryOrderRow(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("store_id") val storeId: String,
    @SerialName("order_type") val orderType: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("pickup_mode") val pickupMode: String,
    @SerialName("payment_mode") val paymentMode: String? = null,
    @SerialName("payment_status") val paymentStatus: String,
    val status: String,
    @SerialName("total_amount") val totalAmount: Int,
    @SerialName("request_note") val requestNote: String? = null,
    @SerialName("idempotency_key") val idempotencyKey: String? = null,
)

@Serializable
private data class TrackedOrderRow(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("store_id") val storeId: String,
    @SerialName("order_type") val orderType: String,
    @SerialName("payment_status") val paymentStatus: String,
    val status: String,
    @SerialName("idempotency_key") val idempotencyKey: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("ready_at") val readyAt: String? = null,
)

@Serializable
private data class HistoryLineRow(
    val id: String,
    @SerialName("order_id") val orderId: String,
    @SerialName("menu_id") val menuId: String,
    val quantity: Int,
    @SerialName("line_amount") val lineAmount: Int,
    @SerialName("selected_options") val selectedOptions: JsonElement? = null,
)

/** Read-only history. Personal RLS and the authenticated historical group RPC remain the authorization boundaries. */
class OrderHistoryRepository internal constructor(
    private val client: SupabaseClient,
    private val userId: String,
    private val loadProfile: suspend (String) -> AccountProfile?,
) {
    private fun requireSession() {
        check(client.auth.currentSessionOrNull()?.user?.id == userId) { "Account changed" }
    }

    private suspend fun requireCustomer() {
        requireSession()
        val profile = loadProfile(userId)
        check(profile?.id == userId && profile.isActiveCustomer) { "Customer access denied" }
        requireSession()
    }

    private suspend fun <T> readPages(idOf: (T) -> String, read: suspend (LongRange) -> List<T>): List<T> {
        val result = mutableListOf<T>()
        val seen = mutableSetOf<String>()
        var offset = 0L
        while (true) {
            requireSession()
            val rows = read(offset..(offset + 99L))
            requireSession()
            for (row in rows) {
                check(seen.add(idOf(row))) { "Order history changed during refresh" }
                result.add(row)
            }
            if (rows.size < 100) return result
            offset += rows.size
        }
    }

    /** Preparing: one hour from creation. Ready: five minutes from the recorded ready_at. */
    @OptIn(ExperimentalTime::class)
    suspend fun loadTrackedOrders(): TrackedOrders {
        requireCustomer()
        val queryTime = Clock.System.now()

        suspend fun readTrackedRows(statuses: List<String>, timeColumn: String, cutoff: String): List<TrackedOrderRow> =
            readPages<TrackedOrderRow>({ it.id }) { page ->
                client.from("orders").select(columns = Columns.list(
                    "id", "user_id", "store_id", "order_type", "payment_status", "status",
                    "idempotency_key", "created_at", "ready_at",
                )) {
                    filter {
                        eq("user_id", userId)
                        eq("order_type", "PERSONAL")
                        eq("payment_status", "PAID")
                        isIn("status", statuses)
                        gte(timeColumn, cutoff)
                    }
                    order("created_at", Order.DESCENDING)
                    order("id", Order.DESCENDING)
                    range(page)
                }.decodeList<TrackedOrderRow>().also { rows ->
                    check(rows.all { it.userId == userId && it.id.isNotBlank() &&
                        it.status in statuses && isTrackedPersonalOrder(it.orderType, it.paymentStatus, it.status) })
                }
            }

        val preparing = readTrackedRows(
            trackingOrderStatuses.filter { it != "READY" }, "created_at", (queryTime - 1.hours).toString(),
        )
        // Use the actual ready timestamp, even if preparation began more than an hour ago.
        val ready = readTrackedRows(listOf("READY"), "ready_at", (queryTime - 5.minutes).toString())
        requireCustomer()
        val now = Clock.System.now()
        // A row that becomes ready between the two reads may appear in both results. Prefer READY.
        val rows = (preparing + ready).associateBy { it.id }.values.filter {
            if (it.status == "READY") isWithinReadyWindow(it.readyAt, now)
            else isWithinTrackingHour(it.createdAt, now)
        }.sortedWith(compareByDescending<TrackedOrderRow> { parseTrackingInstant(it.createdAt) }
            .thenByDescending { it.id })
        return TrackedOrders(userId, rows.map {
            TrackedOrder(
                it.id, it.storeId, it.idempotencyKey?.startsWith(TEST_ORDER_KEY_PREFIX) == true,
                checkNotNull(orderProgressStage(it.paymentStatus, it.status)),
            )
        })
    }

    /** Account-wide recent paid, confirmed order stores (personal and group). */
    suspend fun loadRecentOrderStoreIds(): List<String> {
        requireCustomer()
        val result = client.postgrest.rpc(
            function = "get_my_recent_order_store_ids",
            parameters = buildJsonObject { put("p_limit", RECENT_ORDER_STORE_LIMIT) },
        ).decodeAs<RecentOrderStoreIds>()
        requireCustomer()
        return result.checked(userId)
    }

    suspend fun load(): OrderHistory.Ready {
        requireCustomer()
        val personal = loadPersonalOrders()
        var groupStatus = GroupHistoryStatus.AVAILABLE
        val groups = try {
            val rows = readPages<GroupHistoryOrderRow>({ it.orderId }) { page ->
                val result = client.postgrest.rpc(
                    function = "get_my_group_order_history",
                    parameters = buildJsonObject {
                        put("p_offset", page.first)
                        put("p_limit", 100)
                    },
                ).decodeAs<GroupOrderHistoryPage>()
                val checked = result.checked(userId, 100)
                if (result.hasUnavailableHistory) groupStatus = GroupHistoryStatus.PARTIAL
                checked
            }
            val personalIds = personal.map { it.id }.toSet()
            check(rows.none { it.orderId in personalIds })
            rows.map { it.toHistoryOrder() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: PostgrestRestException) {
            groupStatus = if (e.code == "PGRST202" || e.code == "42883")
                GroupHistoryStatus.NOT_CONNECTED else GroupHistoryStatus.ERROR
            emptyList()
        } catch (_: Exception) {
            groupStatus = GroupHistoryStatus.ERROR
            emptyList()
        }
        requireCustomer()
        return OrderHistory.Ready(userId, newestHistoryOrders(personal + groups), groupStatus)
    }

    private suspend fun loadPersonalOrders(): List<HistoryOrder> {
        requireCustomer()
        val rows = readPages<HistoryOrderRow>({ it.id }) { page ->
            client.from("orders").select(columns = Columns.list(
                "id", "user_id", "store_id", "order_type", "created_at",
                "pickup_mode", "payment_mode", "payment_status", "status", "total_amount", "request_note", "idempotency_key",
            )) {
                filter {
                    eq("user_id", userId)
                    eq("order_type", "PERSONAL")
                    // Filter before pagination and order-item lookup. Reservations stay in the DB for recovery.
                    isIn("payment_status", personalOrderHistoryPaymentStatuses)
                }
                order("created_at", Order.DESCENDING)
                order("id", Order.DESCENDING)
                range(page)
            }.decodeList<HistoryOrderRow>()
        }
        check(rows.all { it.userId == userId && isVisiblePersonalHistoryOrder(it.orderType, it.paymentStatus) })
        if (rows.isEmpty()) return emptyList()

        // Fetch only lines belonging to this account's verified personal orders.
        val lines = rows.map { it.id }.chunked(50).flatMap { ids ->
            readPages<HistoryLineRow>({ it.id }) { page ->
                client.from("order_items").select(columns = Columns.list(
                    "id", "order_id", "menu_id", "quantity", "line_amount", "selected_options",
                )) {
                    filter { isIn("order_id", ids) }
                    order("id", Order.ASCENDING)
                    range(page)
                }.decodeList<HistoryLineRow>().also { pageRows ->
                    check(pageRows.all { it.orderId in ids })
                }
            }
        }.groupBy { it.orderId }
        requireSession()

        // Store and menu names are current catalog labels, not recorded historical snapshots.
        // If lookup fails, retain the real order totals and show an explicit missing-name label.
        val stores = try {
            SupabaseStoreRepository(client).fetchStores().associate { it.id to it.name }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyMap()
        }
        requireSession()
        val menus = try {
            MenuRepository(client).fetchMenus().associate { it.id to it.name }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyMap()
        }
        requireCustomer()

        return rows.map { row ->
            HistoryOrder(
                id = row.id,
                orderType = row.orderType,
                orderedAtLabel = historyTimeLabel(row.createdAt),
                createdAt = row.createdAt,
                storeName = stores[row.storeId] ?: "매장 정보 확인 필요",
                pickupMode = row.pickupMode,
                paymentMode = row.paymentMode,
                paymentStatus = row.paymentStatus,
                status = row.status,
                totalAmount = row.totalAmount.takeIf { it >= 0 },
                requestNote = row.requestNote,
                isTestOrder = row.idempotencyKey?.startsWith(TEST_ORDER_KEY_PREFIX) == true,
                items = lines[row.id].orEmpty().map { line ->
                    HistoryOrderLine(
                        id = line.id,
                        menuName = menus[line.menuId] ?: "메뉴 정보 확인 필요",
                        optionLabel = historyOptionsLabel(line.selectedOptions),
                        quantity = line.quantity,
                        lineAmount = line.lineAmount.takeIf { it >= 0 },
                        menuId = line.menuId,
                        selectedOptions = line.selectedOptions,
                    )
                },
            )
        }
    }
}
