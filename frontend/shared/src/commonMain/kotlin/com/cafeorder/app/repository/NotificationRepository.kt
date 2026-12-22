package com.cafeorder.app.repository

import com.cafeorder.app.model.InboxNotification
import com.cafeorder.app.model.NotificationInbox
import com.cafeorder.app.model.historyTimeLabel
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

internal class NotificationAccessDenied : IllegalStateException("Notification access denied")

interface NotificationRepository {
    suspend fun load(): NotificationInbox.Ready
    suspend fun markRead(ids: List<String>)
    fun changes(): Flow<Unit>
}

/** Exact column names from the verified notifications schema. */
@Serializable
internal data class NotificationRow(
    val id: String,
    @SerialName("user_id") val userId: String,
    val type: String,
    val title: String,
    val body: String,
    @SerialName("related_order_id") val relatedOrderId: String? = null,
    @SerialName("related_session_id") val relatedSessionId: String? = null,
    @SerialName("is_read") val isRead: Boolean,
    @SerialName("created_at") val createdAt: String,
) {
    fun toInboxItem(): InboxNotification = InboxNotification(
        id = id,
        title = title,
        message = body,
        timeLabel = historyTimeLabel(createdAt),
        isRead = isRead,
        type = type,
        relatedOrderId = relatedOrderId,
        relatedSessionId = relatedSessionId,
        createdAt = createdAt,
    )
}

@Serializable
private data class UpdatedNotification(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("is_read") val isRead: Boolean,
)

internal fun notificationSnapshot(userId: String, rows: List<NotificationRow>): NotificationInbox.Ready {
    check(rows.all { it.userId == userId && it.id.isNotBlank() })
    check(rows.map { it.id }.distinct().size == rows.size)
    return NotificationInbox.Ready(userId, rows.map { it.toInboxItem() })
}

/** No client insertion/deletion. The server must enforce own-account SELECT and is_read-only UPDATE. */
class SupabaseNotificationRepository internal constructor(
    private val client: SupabaseClient,
    private val userId: String,
    private val loadProfile: suspend (String) -> AccountProfile?,
) : NotificationRepository {
    private fun requireSession() {
        if (client.auth.currentSessionOrNull()?.user?.id != userId) throw NotificationAccessDenied()
    }

    private suspend fun requireCustomer() {
        requireSession()
        val profile = loadProfile(userId)
        if (profile?.id != userId || !profile.isActiveCustomer) throw NotificationAccessDenied()
        requireSession()
    }

    override suspend fun load(): NotificationInbox.Ready {
        requireCustomer()
        val rows = mutableListOf<NotificationRow>()
        var offset = 0L
        val seen = mutableSetOf<String>()
        while (true) {
            requireSession()
            val page = client.from("notifications").select(columns = Columns.list(
                "id", "user_id", "type", "title", "body", "related_order_id",
                "related_session_id", "is_read", "created_at",
            )) {
                filter { eq("user_id", userId) }
                order("created_at", Order.DESCENDING)
                order("id", Order.DESCENDING)
                range(offset..(offset + 99L))
            }.decodeList<NotificationRow>()
            requireSession()
            check(page.all { it.userId == userId && seen.add(it.id) }) { "Notification snapshot changed" }
            rows.addAll(page)
            if (page.size < 100) break
            offset += page.size
        }
        return notificationSnapshot(userId, rows)
    }

    override suspend fun markRead(ids: List<String>) {
        require(ids.isNotEmpty() && ids.all { it.isNotBlank() })
        requireCustomer()
        // Only rows visible when the user tapped (new arrivals remain unread).
        for (batch in ids.distinct().chunked(50)) {
            requireSession()
            val updated = client.from("notifications").update(buildJsonObject {
                put("is_read", true)
            }) {
                filter {
                    eq("user_id", userId)
                    eq("is_read", false)
                    isIn("id", batch)
                }
                select(Columns.list("id", "user_id", "is_read"))
            }.decodeList<UpdatedNotification>()
            requireSession()
            check(updated.all { it.userId == userId && it.id in batch && it.isRead })
        }
        // The controller re-fetches and verifies that the requested rows are actually read.
    }

    @OptIn(ExperimentalUuidApi::class)
    override fun changes(): Flow<Unit> = channelFlow {
        requireCustomer()
        val channel = client.channel("notifications-${Uuid.random()}")
        try {
            // Listen only to this account's inserts/updates; never display raw websocket payloads.
            // DELETE events are not user-filterable on Postgres Changes.
            val inserts = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                table = "notifications"
                filter("user_id", FilterOperator.EQ, userId)
            }
            val updates = channel.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
                table = "notifications"
                filter("user_id", FilterOperator.EQ, userId)
            }
            launch(start = CoroutineStart.UNDISPATCHED) { inserts.collect { requireSession(); trySend(Unit) } }
            launch(start = CoroutineStart.UNDISPATCHED) { updates.collect { requireSession(); trySend(Unit) } }
            checkNotNull(withTimeoutOrNull(15_000L) {
                channel.subscribe(blockUntilSubscribed = true)
                true
            }) { "Notification subscription timed out" }
            // Re-read after subscribing to cover any event between initial SELECT and join.
            requireSession()
            trySend(Unit)
            awaitCancellation()
        } finally {
            withContext(NonCancellable) {
                try {
                    withTimeoutOrNull(3_000L) { client.realtime.removeChannel(channel) }
                } catch (_: Exception) {
                    // Best-effort websocket cleanup; the local collector is cancelled regardless.
                }
            }
        }
    }.conflate()
}
