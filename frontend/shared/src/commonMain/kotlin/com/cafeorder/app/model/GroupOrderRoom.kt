package com.cafeorder.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Read-only server projection. Never synthesise history from the current cart. */
@Serializable
data class GroupRoomSnapshot(
    @SerialName("group_id") val groupId: String,
    @SerialName("can_start") val canStart: Boolean,
    @SerialName("active_session") val activeSession: GroupRoomSession?,
    val events: List<GroupRoomEvent>,
    // Confirmed order stores, newest first; optional for older RPC responses.
    @SerialName("recent_order_store_ids") val recentOrderStoreIds: List<String> = emptyList(),
)

@Serializable
data class GroupRoomSession(
    @SerialName("session_id") val id: String,
    @SerialName("store_name") val storeName: String,
    @SerialName("deadline_at") val deadlineAt: String,
    @SerialName("participant_count") val participantCount: Int,
    @SerialName("confirmed_count") val confirmedCount: Int,
    @SerialName("my_status") val myStatus: String?,
    @SerialName("can_cancel") val canCancel: Boolean,
)

@Serializable
data class GroupRoomEvent(
    val id: String,
    @SerialName("session_id") val sessionId: String,
    val type: String,
    @SerialName("actor_user_id") val actorUserId: String?,
    @SerialName("actor_nickname") val actorNickname: String?,
    @SerialName("created_at") val createdAt: String,
    val title: String,
    val details: List<String> = emptyList(),
)

data class GroupOrderStartDraft(
    val storeId: String,
    val targetUserIds: Set<String>,
    val deadlineMinutes: Int,
    val maxItems: Int?,
    val maxAmount: Int?,
) {
    fun validFor(group: GroupDirectoryItem, ownerId: String): Boolean {
        val self = group.members.firstOrNull { it.userId == ownerId } ?: return false
        val validMembers = group.members.map { it.userId }.toSet()
        return group.status == "WAITING" &&
            (group.leaderId == ownerId || self.canStartOrder) &&
            storeId.isNotBlank() && ownerId in targetUserIds && targetUserIds.all { it in validMembers } &&
            deadlineMinutes in listOf(5, 10) && (maxItems == null || maxItems > 0) &&
            (maxAmount == null || maxAmount > 0)
    }
}

@OptIn(ExperimentalTime::class)
internal fun GroupRoomSnapshot.checked(groupId: String): GroupRoomSnapshot {
    require(this.groupId == groupId)
    activeSession?.let {
        require(!canStart && it.id.isNotBlank() && it.storeName.isNotBlank())
        require(it.participantCount >= 0 && it.confirmedCount in 0..it.participantCount)
        require(parseTrackingInstant(it.deadlineAt) != null)
        require(it.myStatus == null || it.myStatus in setOf("INVITED", "JOINED", "DECLINED", "MENU_CONFIRMED", "PAID"))
    }
    require(events.size <= 100 && events.map { it.id }.distinct().size == events.size)
    require(events.all {
        it.id.isNotBlank() && it.sessionId.isNotBlank() && it.title.isNotBlank() &&
            parseTrackingInstant(it.createdAt) != null &&
            (it.actorUserId == null || !it.actorNickname.isNullOrBlank())
    })
    return copy(events = events.sortedWith(compareBy<GroupRoomEvent> { parseTrackingInstant(it.createdAt) }.thenBy { it.id }))
}

@OptIn(ExperimentalTime::class)
internal fun GroupRoomSession.remainingSeconds(now: Instant): Long? =
    parseTrackingInstant(deadlineAt)?.let { (it - now).inWholeSeconds.coerceAtLeast(0L) }

internal fun unreadGroupActivityCount(events: List<GroupRoomEvent>, lastRead: String?, ownerId: String): Int {
    val index = events.indexOfLast { it.id == lastRead }
    return events.drop(index + 1).count { it.actorUserId != ownerId }
}

internal fun groupRoomCountdown(seconds: Long): String =
    "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
