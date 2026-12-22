package com.cafeorder.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cafeorder.app.model.GroupCheckoutSnapshot
import com.cafeorder.app.model.GroupDirectoryItem
import com.cafeorder.app.model.GroupOrderStartDraft
import com.cafeorder.app.model.GroupRoomSnapshot
import com.cafeorder.app.model.GroupSelectionSnapshot
import com.cafeorder.app.model.ConfiguredCartItem
import com.cafeorder.app.model.canEditSelection
import com.cafeorder.app.model.groupSelectionError
import com.cafeorder.app.repository.GroupRoomRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

class GroupRoomController(
    private val repository: GroupRoomRepository,
    val ownerId: String,
    private val groupId: String,
) {
    var snapshot by mutableStateOf<GroupRoomSnapshot?>(null)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var writing by mutableStateOf(false)
        private set
    var readError by mutableStateOf<String?>(null)
        private set
    var writeError by mutableStateOf<String?>(null)
        private set
    var selectionSessionId by mutableStateOf<String?>(null)
        private set

    var checkoutSessionId by mutableStateOf<String?>(null)
        private set

    var checkoutActionPending by mutableStateOf(false)
        private set

    fun beginCheckoutAction(): Boolean {
        if (checkoutActionPending || writing || checkoutSessionId == null) return false
        checkoutActionPending = true
        return true
    }

    fun endCheckoutAction() { checkoutActionPending = false }

    fun openCheckout(sessionId: String) {
        if (!writing && writeError == null && selectionSessionId == null && snapshot?.activeSession?.id == sessionId)
            checkoutSessionId = sessionId
    }

    fun closeCheckout() {
        if (!writing) checkoutSessionId = null
    }

    suspend fun loadCheckout(sessionId: String): GroupCheckoutSnapshot =
        repository.loadCheckout(groupId, sessionId)

    suspend fun confirmCheckout(review: GroupCheckoutSnapshot): Boolean {
        if (review.groupId != groupId || review.leaderId != ownerId || !review.canConfirm) return false
        return mutate(
            allowed = { it.activeSession?.id == review.sessionId },
            action = { repository.confirmReviewed(review) },
            confirmed = { _, latest -> latest.activeSession?.id != review.sessionId &&
                latest.events.any { it.sessionId == review.sessionId && it.type == "ORDER_RECEIVED" } },
        )
    }

    suspend fun convertCheckout(review: GroupCheckoutSnapshot): Boolean {
        if (review.groupId != groupId || review.leaderId != ownerId || !review.canConvert) return false
        return mutate(
            allowed = { it.activeSession?.id == review.sessionId },
            action = { repository.convertReviewed(review) },
            confirmed = { _, latest -> latest.activeSession?.id != review.sessionId &&
                latest.events.any { it.sessionId == review.sessionId && it.type == "SESSION_CANCELLED" } },
        )
    }

    fun openSelection(sessionId: String) {
        if (!writing && writeError == null && checkoutSessionId == null && snapshot?.activeSession?.canEditSelection(sessionId) == true)
            selectionSessionId = sessionId
    }

    fun closeSelection() {
        if (!writing) selectionSessionId = null
    }

    private suspend fun fetch(): GroupRoomSnapshot? {
        return try {
            val data = repository.load(groupId)
            snapshot = data
            readError = null
            data
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            snapshot = null
            readError = "주문 활동을 불러오지 못했어요. 다시 확인해 주세요."
            null
        }
    }

    suspend fun refresh() {
        if (refreshing || writing) return
        refreshing = true
        try {
            fetch()
            writeError = null
        } finally {
            refreshing = false
        }
    }

    suspend fun start(group: GroupDirectoryItem, draft: GroupOrderStartDraft): Boolean {
        if (group.id != groupId || !draft.validFor(group, ownerId)) return false
        return mutate(
            allowed = { it.canStart && it.activeSession == null },
            action = { repository.start(groupId, draft) },
            confirmed = { result, latest -> latest.activeSession?.id == result ||
                latest.events.any { it.sessionId == result && it.type == "SESSION_STARTED" } },
        )
    }

    suspend fun respond(sessionId: String, accept: Boolean): Boolean = mutate(
        allowed = { it.activeSession?.id == sessionId && it.activeSession?.myStatus == "INVITED" },
        action = { repository.respond(sessionId, accept) },
        confirmed = { _, latest ->
            latest.activeSession?.id == sessionId &&
                latest.activeSession?.myStatus == (if (accept) "JOINED" else "DECLINED")
        },
    )

    suspend fun loadSelection(sessionId: String): GroupSelectionSnapshot =
        repository.loadSelection(groupId, sessionId)

    suspend fun saveSelection(selection: GroupSelectionSnapshot, lines: List<ConfiguredCartItem>): Boolean {
        if (selection.groupId != groupId || selection.userId != ownerId ||
            groupSelectionError(lines, selection) != null) return false
        return mutate(
            allowed = { it.activeSession?.canEditSelection(selection.sessionId) == true },
            action = { repository.saveSelection(selection, lines) },
            confirmed = { _, latest -> latest.activeSession?.id == selection.sessionId &&
                latest.activeSession?.myStatus == "MENU_CONFIRMED" },
        )
    }

    suspend fun cancel(sessionId: String): Boolean = mutate(
        allowed = { it.activeSession?.id == sessionId && it.activeSession?.canCancel == true },
        action = { repository.cancel(groupId, sessionId) },
        confirmed = { _, latest -> latest.activeSession?.id != sessionId &&
            latest.events.any { it.sessionId == sessionId && it.type == "SESSION_CANCELLED" } },
    )

    /** A lost RPC response must never trigger a blind retry or an optimistic history entry. */
    private suspend fun <T> mutate(
        allowed: (GroupRoomSnapshot) -> Boolean,
        action: suspend () -> T,
        confirmed: (T, GroupRoomSnapshot) -> Boolean,
    ): Boolean {
        // A foreground action can wait for an automatic read without blinking its button.
        while (refreshing && !writing) delay(25)
        if (writing || writeError != null) return false
        writing = true
        writeError = null
        try {
            val fresh = fetch() ?: return false
            if (!allowed(fresh)) {
                writeError = "주문 상태가 변경됐어요. 다시 확인해 주세요."
                return false
            }
            val result = try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                fetch()
                writeError = "처리 결과를 확인하지 못했어요. 새로고침한 뒤 확인해 주세요."
                return false
            }
            val latest = fetch()
            if (latest == null || !confirmed(result, latest)) {
                writeError = "변경 결과를 확인하지 못했어요. 새로고침한 뒤 확인해 주세요."
                return false
            }
            return true
        } finally {
            writing = false
        }
    }
}
