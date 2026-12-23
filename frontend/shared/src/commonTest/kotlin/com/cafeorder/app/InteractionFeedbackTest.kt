package com.cafeorder.app

import com.cafeorder.app.data.CafeLocalStore
import com.cafeorder.app.repository.LocalCafeRepository
import com.cafeorder.app.ui.components.isEdgeBackDrag
import com.cafeorder.app.ui.components.shouldCommitEdgeBack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InteractionFeedbackTest {
    private class MemoryStore : CafeLocalStore {
        private val values = mutableMapOf<String, String>()
        override fun read(key: String): String? = values[key]
        override fun write(key: String, value: String) { values[key] = value }
    }

    @Test fun pushPreferencePersistsWithoutLeakingAcrossAccounts() {
        val store = MemoryStore()
        val first = AppState(LocalCafeRepository.forAccount(store, "user-a"))
        assertFalse(first.pushNotificationsEnabled)
        first.updatePushNotificationsEnabled(true)
        assertTrue(AppState(LocalCafeRepository.forAccount(store, "user-a")).pushNotificationsEnabled)
        assertFalse(AppState(LocalCafeRepository.forAccount(store, "user-b")).pushNotificationsEnabled)
        assertFalse(AppState(LocalCafeRepository.forAccount(store, null)).pushNotificationsEnabled)
        first.updatePushNotificationsEnabled(false)
        assertFalse(AppState(LocalCafeRepository.forAccount(store, "user-a")).pushNotificationsEnabled)
    }

    @Test fun oldToastTimeoutCannotDismissNewMessage() {
        val state = AppState()
        state.showFeedback("찜 목록에 추가되었습니다.")
        val first = assertNotNull(state.feedback)
        state.showFeedback(first.message)
        val next = assertNotNull(state.feedback)
        assertTrue(next.id > first.id)
        state.dismissFeedback(first.id)
        assertEquals(next, state.feedback)
        state.dismissFeedback(next.id)
        assertNull(state.feedback)
    }

    @Test fun favoriteFeedbackTracksSuccessfulLocalToggle() {
        val state = AppState()
        val menu = state.menus.first()
        state.toggleMenuFavorite(menu.id)
        assertEquals("찜 목록에 추가되었습니다.", state.feedback?.message)
        state.toggleMenuFavorite(menu.id)
        assertEquals("찜 목록에서 삭제되었습니다.", state.feedback?.message)
    }

    @Test fun edgeBackRequiresHorizontalRightDragAndSufficientDistance() {
        assertTrue(isEdgeBackDrag(30f, 5f, 10f))
        assertFalse(isEdgeBackDrag(-30f, 2f, 10f))
        assertFalse(isEdgeBackDrag(5f, 20f, 10f))
        assertFalse(isEdgeBackDrag(5f, 0f, 10f))
        assertFalse(shouldCommitEdgeBack(80f, 400f, 72f))
        assertTrue(shouldCommitEdgeBack(121f, 400f, 72f))
        assertFalse(shouldCommitEdgeBack(20f, 100f, 72f))
        assertTrue(shouldCommitEdgeBack(80f, 100f, 72f))
    }
}
