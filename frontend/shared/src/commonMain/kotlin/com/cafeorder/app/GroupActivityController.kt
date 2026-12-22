package com.cafeorder.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cafeorder.app.model.GroupRoomSnapshot
import com.cafeorder.app.model.InboxNotification
import com.cafeorder.app.model.groupSessionTarget
import com.cafeorder.app.model.isGroupNotification
import com.cafeorder.app.model.unreadGroupActivityCount
import com.cafeorder.app.repository.GroupRoomRepository
import com.cafeorder.app.repository.LocalCafeRepository
import kotlinx.coroutines.CancellationException

/** Account-local read markers. Authoritative event data always comes from the room RPC. */
class GroupActivityController(
    private val repository: GroupRoomRepository,
    private val storage: LocalCafeRepository,
    private val ownerId: String,
) {
    private var snapshots by mutableStateOf<Map<String, GroupRoomSnapshot>>(emptyMap())
    private var readMarkers by mutableStateOf(storage.loadGroupReadMarkers())
    val unreadCounts: Map<String, Int>
        get() = snapshots.mapValues { (groupId, room) ->
            unreadGroupActivityCount(room.events, readMarkers[groupId], ownerId)
        }

    fun observe(snapshot: GroupRoomSnapshot) {
        snapshots = snapshots + (snapshot.groupId to snapshot)
    }

    fun markLatestSeen(groupId: String, eventId: String) {
        if (snapshots[groupId]?.events?.lastOrNull()?.id != eventId || readMarkers[groupId] == eventId) return
        val next = readMarkers + (groupId to eventId)
        // Preserve the current-session read marker even if local storage is temporarily unavailable.
        readMarkers = next
        runCatching { storage.saveGroupReadMarkers(next) }
    }

    suspend fun refresh(groupIds: Set<String>) {
        snapshots = snapshots.filterKeys { it in groupIds }
        for (id in groupIds) {
            try {
                observe(repository.load(id))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep the last verified count rather than inventing a successful empty room.
            }
        }
    }

    private fun cachedTarget(sessionId: String, groupIds: Set<String>): String? =
        snapshots.values.firstOrNull { room ->
            room.groupId in groupIds && (room.activeSession?.id == sessionId ||
                room.events.any { it.sessionId == sessionId })
        }?.groupId

    suspend fun resolveNotification(item: InboxNotification, groupIds: Set<String>): String? {
        if (!item.isGroupNotification || item.id.isBlank() || groupIds.isEmpty()) return null
        val sessionId = item.groupSessionTarget
        if (sessionId != null) resolveSession(sessionId, groupIds)?.let { return it }
        // Do not guess a group from its name, alert text, or number of joined groups.
        return try {
            repository.findGroupForNotification(item.id, sessionId)?.takeIf { it in groupIds }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun resolveSession(sessionId: String, groupIds: Set<String>): String? {
        if (sessionId.isBlank() || groupIds.isEmpty()) return null
        cachedTarget(sessionId, groupIds)?.let { return it }
        try {
            repository.findGroupForSession(sessionId)?.takeIf { it in groupIds }?.let { return it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Older deployments may not expose the session table. Fall back to the authorized room RPC.
        }
        refresh(groupIds)
        return cachedTarget(sessionId, groupIds)
    }
}
