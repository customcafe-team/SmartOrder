package com.cafeorder.app.repository

import com.cafeorder.app.data.remote.CafeSupabaseConfig
import com.cafeorder.app.model.GroupCheckoutSnapshot
import com.cafeorder.app.model.GroupConfirmedOrder
import com.cafeorder.app.model.GroupConvertedCart
import com.cafeorder.app.model.matchesReview
import com.cafeorder.app.model.GroupOrderStartDraft
import com.cafeorder.app.model.GroupRoomSnapshot
import com.cafeorder.app.model.GroupSelectionSnapshot
import com.cafeorder.app.model.ConfiguredCartItem
import com.cafeorder.app.model.groupSelectionJson
import com.cafeorder.app.model.matchesSaved
import com.cafeorder.app.model.groupSelectionError
import com.cafeorder.app.model.checked
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Group room operations use only the authenticated Supabase client, with server-side checks. */
class GroupRoomRepository internal constructor(
    private val client: SupabaseClient,
    private val ownerId: String,
    private val loadProfile: suspend (String) -> AccountProfile?,
) {
    private fun requireSession() {
        check(client.auth.currentSessionOrNull()?.user?.id == ownerId)
    }

    private suspend fun requireCustomer() {
        requireSession()
        val profile = loadProfile(ownerId)
        check(profile?.id == ownerId && profile.isActiveCustomer)
        requireSession()
    }

    suspend fun load(groupId: String): GroupRoomSnapshot {
        requireCustomer()
        val result = client.postgrest.rpc(
            function = "get_group_order_room",
            parameters = buildJsonObject { put("p_group_id", groupId) },
        ).decodeAs<GroupRoomSnapshot>()
        requireSession()
        return result.checked(groupId)
    }

    @Serializable
    private data class SessionGroupRow(val id: String, @SerialName("group_id") val groupId: String)

    suspend fun findGroupForSession(sessionId: String): String? {
        requireCustomer()
        val rows = client.from("group_order_sessions").select(columns = Columns.list("id", "group_id")) {
            filter { eq("id", sessionId) }
        }.decodeList<SessionGroupRow>()
        requireSession()
        return rows.singleOrNull()?.takeIf { it.id == sessionId }?.groupId
    }

    @Serializable
    private data class NotificationGroupRow(
        @SerialName("group_id") val groupId: String?,
        @SerialName("session_id") val sessionId: String?,
    )

    /** Legacy alerts may lack a related session ID. Resolve only from an owned server alert. */
    suspend fun findGroupForNotification(notificationId: String, expectedSessionId: String?): String? {
        requireCustomer()
        require(notificationId.isNotBlank())
        val target = client.postgrest.rpc(
            function = "resolve_group_notification",
            parameters = buildJsonObject { put("p_notification_id", notificationId) },
        ).decodeAs<NotificationGroupRow?>()
        requireSession()
        if (target == null) return null
        return target.groupId?.takeIf {
            it.isNotBlank() && !target.sessionId.isNullOrBlank() &&
                (expectedSessionId == null || target.sessionId == expectedSessionId)
        }
    }

    suspend fun start(groupId: String, draft: GroupOrderStartDraft): String {
        requireCustomer()
        val result = client.postgrest.rpc(
            function = "create_group_order_session",
            parameters = buildJsonObject {
                put("p_group_id", groupId)
                put("p_requester_id", ownerId)
                put("p_target_user_ids", JsonArray(draft.targetUserIds.sorted().map { JsonPrimitive(it) }))
                put("p_store_id", draft.storeId)
                put("p_payment_mode", "LEADER_PAY")
                put("p_deadline_minutes", draft.deadlineMinutes)
                draft.maxItems?.let { put("p_max_items_per_user", it) }
                draft.maxAmount?.let { put("p_max_amount_per_user", it) }
            },
        ).decodeAs<String>()
        requireSession()
        check(result.isNotBlank())
        return result
    }

    suspend fun respond(sessionId: String, accept: Boolean) {
        requireCustomer()
        client.postgrest.rpc(
            function = "respond_group_session_participant",
            parameters = buildJsonObject {
                put("p_session_id", sessionId)
                put("p_user_id", ownerId)
                put("p_status", if (accept) "JOINED" else "DECLINED")
            },
        )
        requireSession()
    }

    suspend fun loadSelection(groupId: String, sessionId: String): GroupSelectionSnapshot {
        requireCustomer()
        val selection = client.postgrest.rpc(
            function = "get_group_order_selection",
            parameters = buildJsonObject {
                put("p_group_id", groupId)
                put("p_session_id", sessionId)
            },
        ).decodeAs<GroupSelectionSnapshot>()
        requireSession()
        return selection.checked(groupId, sessionId, ownerId)
    }

    suspend fun saveSelection(
        selection: GroupSelectionSnapshot,
        lines: List<ConfiguredCartItem>,
    ): GroupSelectionSnapshot {
        requireCustomer()
        selection.checked(selection.groupId, selection.sessionId, ownerId)
        require(groupSelectionError(lines, selection) == null)
        val saved = client.postgrest.rpc(
            function = "save_group_order_selection",
            parameters = buildJsonObject {
                put("p_group_id", selection.groupId)
                put("p_session_id", selection.sessionId)
                put("p_expected_revision", selection.revision)
                put("p_items", lines.groupSelectionJson())
            },
        ).decodeAs<GroupSelectionSnapshot>()
        requireSession()
        saved.checked(selection.groupId, selection.sessionId, ownerId)
        check(saved.storeId == selection.storeId && saved.matchesSaved(lines))
        return saved
    }

    suspend fun loadCheckout(groupId: String, sessionId: String): GroupCheckoutSnapshot {
        requireCustomer()
        val review = client.postgrest.rpc(
            function = "get_group_order_checkout",
            parameters = buildJsonObject {
                put("p_group_id", groupId)
                put("p_session_id", sessionId)
            },
        ).decodeAs<GroupCheckoutSnapshot>()
        requireSession()
        return review.checked(groupId, sessionId, ownerId)
    }

    private fun reviewParameters(review: GroupCheckoutSnapshot) = buildJsonObject {
        put("p_group_id", review.groupId)
        put("p_session_id", review.sessionId)
        put("p_leader_id", ownerId)
        put("p_expected_revision", review.revision)
    }

    suspend fun confirmReviewed(review: GroupCheckoutSnapshot): GroupConfirmedOrder {
        requireCustomer()
        check(CafeSupabaseConfig.testOrdersEnabled) { "Development test orders disabled" }
        review.checked(review.groupId, review.sessionId, ownerId)
        require(review.canConfirm)
        val result = client.postgrest.rpc(
            function = "confirm_group_order_reviewed",
            parameters = reviewParameters(review),
        ).decodeAs<GroupConfirmedOrder>()
        requireSession()
        check(result.matchesReview(review))
        return result
    }

    suspend fun convertReviewed(review: GroupCheckoutSnapshot): GroupConvertedCart {
        requireCustomer()
        review.checked(review.groupId, review.sessionId, ownerId)
        require(review.canConvert)
        val result = client.postgrest.rpc(
            function = "convert_group_session_to_personal_cart_reviewed",
            parameters = reviewParameters(review),
        ).decodeAs<GroupConvertedCart>()
        requireSession()
        check(result.matchesReview(review))
        return result
    }

    suspend fun cancel(groupId: String, sessionId: String) {
        requireCustomer()
        client.postgrest.rpc(
            function = "cancel_group_order_session",
            parameters = buildJsonObject {
                put("p_group_id", groupId)
                put("p_session_id", sessionId)
                put("p_leader_id", ownerId)
            },
        )
        requireSession()
    }
}
