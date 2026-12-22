package com.cafeorder.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cafeorder.app.model.GroupDirectory
import com.cafeorder.app.model.GroupManagementAction
import com.cafeorder.app.model.confirmed
import com.cafeorder.app.repository.GroupDirectoryRepository
import kotlinx.coroutines.CancellationException

/** Created per verified account. Failed reads never reveal an older snapshot. */
class GroupDirectoryController(
    private val repository: GroupDirectoryRepository,
    val ownerId: String,
) {
    var directory by mutableStateOf<GroupDirectory?>(null)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var writing by mutableStateOf(false)
        private set
    var readError by mutableStateOf<String?>(null)
        private set
    var writeError by mutableStateOf<String?>(null)
        private set

    private suspend fun fetch() {
        readError = null
        try {
            val snapshot = repository.loadDirectory()
            check(snapshot.ownerId == ownerId)
            directory = snapshot
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            directory = null
            readError = "그룹 정보를 불러오지 못했어요. 다시 확인해 주세요."
        }
    }

    suspend fun refresh() {
        if (refreshing || writing) return
        refreshing = true
        try {
            fetch()
        } finally {
            refreshing = false
        }
    }

    fun clearWriteError() { if (!writing) writeError = null }

    suspend fun create(name: String, nickname: String): String? =
        mutate { repository.create(name, nickname) }

    suspend fun join(code: String, nickname: String): String? =
        mutate { repository.join(code, nickname) }

    suspend fun manage(groupId: String, action: GroupManagementAction): Boolean {
        if (writing || refreshing) return false
        writing = true
        writeError = null
        try {
            try {
                repository.manage(groupId, action)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                fetch()
                writeError = "변경 결과를 확인하지 못했어요. 새로고침한 후 다시 확인해 주세요."
                return false
            }
            fetch()
            val snapshot = directory
            if (snapshot == null || !action.confirmed(
                snapshot.forAccount(ownerId).firstOrNull { it.id == groupId }, ownerId,
            )) {
                writeError = "변경된 정보를 확인하지 못했어요. 그룹 목록을 다시 확인해 주세요."
                return false
            }
            return true
        } finally {
            writing = false
        }
    }

    private suspend fun mutate(action: suspend () -> String): String? {
        if (writing || refreshing) return null
        writing = true
        writeError = null
        try {
            val id = try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A lost response can still mean the server committed the RPC.
                writeError = "처리 결과를 확인하지 못했어요. 그룹 목록을 확인한 뒤 다시 시도해 주세요."
                fetch()
                return null
            }
            fetch()
            return id
        } finally {
            writing = false
        }
    }
}
