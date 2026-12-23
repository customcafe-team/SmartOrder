package com.cafeorder.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cafeorder.app.model.NotificationInbox
import com.cafeorder.app.model.unreadIds
import com.cafeorder.app.repository.NotificationRepository
import com.cafeorder.app.repository.NotificationAccessDenied
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** One instance per active customer account. All server operations execute serially. */
class NotificationController(
    private val repository: NotificationRepository,
    private val ownerId: String,
    private val onReadAllConfirmed: () -> Unit = {},
) {
    private sealed interface Request {
        data object Refresh : Request
        data class Read(val ids: List<String>, val announceAll: Boolean) : Request
    }

    private val requests = Channel<Request>(Channel.BUFFERED)
    private var refreshQueued = false
    var inbox by mutableStateOf<NotificationInbox>(NotificationInbox.Loading)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var writing by mutableStateOf(false)
        private set
    var refreshError by mutableStateOf<String?>(null)
        private set
    var writeError by mutableStateOf<String?>(null)
        private set

    fun requestRefresh() {
        if (!refreshQueued && requests.trySend(Request.Refresh).isSuccess) refreshQueued = true
    }

    fun read(id: String) = enqueueRead(inbox.unreadIds(ownerId).filter { it == id })
    fun readAll() = enqueueRead(inbox.unreadIds(ownerId), announceAll = true)

    private fun enqueueRead(ids: List<String>, announceAll: Boolean = false) {
        if (writing || ids.isEmpty()) return
        if (requests.trySend(Request.Read(ids, announceAll)).isSuccess) {
            writing = true
            writeError = null
        }
    }

    private suspend fun refresh(): NotificationInbox.Ready? {
        refreshing = true
        refreshError = null
        if (inbox !is NotificationInbox.Ready) inbox = NotificationInbox.Loading
        return try {
            repository.load().also {
                check(it.ownerId == ownerId)
                inbox = it
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: NotificationAccessDenied) {
            inbox = NotificationInbox.Error
            null
        } catch (_: Exception) {
            if (inbox !is NotificationInbox.Ready) inbox = NotificationInbox.Error
            else refreshError = "알림을 새로 불러오지 못했어요. 다시 시도해 주세요."
            null
        } finally {
            refreshing = false
        }
    }

    private suspend fun applyRead(ids: List<String>, announceAll: Boolean) {
        try {
            repository.markRead(ids)
            val latest = refresh()
            if (latest == null || latest.items.any { it.id in ids && !it.isRead }) {
                writeError = "읽음 처리를 확인하지 못했어요. 다시 시도해 주세요."
            } else if (announceAll) onReadAllConfirmed()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A request can fail after the server committed; reload without assuming success.
            refresh()
            writeError = "읽음 처리 결과를 확인하지 못했어요. 다시 시도해 주세요."
        } finally {
            writing = false
        }
    }

    // Run only while the app is started; the account-scoped lifecycle effect handles cancellation.
    suspend fun run() = coroutineScope {
        try {
            launch {
                while (isActive) {
                    try {
                        repository.changes().collect { requestRefresh() }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // REST refresh remains available when a websocket cannot be opened.
                    }
                    delay(15_000L)
                }
            }
            launch {
                while (isActive) {
                    delay(60_000L)
                    requestRefresh()
                }
            }
            refresh()
            for (request in requests) {
                when (request) {
                    Request.Refresh -> {
                        refreshQueued = false
                        refresh()
                    }
                    is Request.Read -> applyRead(request.ids, request.announceAll)
                }
            }
        } finally {
            // Any cancelled in-flight write is rechecked from the server on the next foreground run.
            refreshing = false
            writing = false
            refreshQueued = false
            while (requests.tryReceive().isSuccess) { /* drop inactive-account or background work */ }
        }
    }
}
