package com.cafeorder.app

import com.cafeorder.app.model.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GroupActivityTest {
    private fun event(id: String, actor: String?) =
        GroupRoomEvent(id, "session", "MENU_CONFIRMED", actor, actor, "2026-12-22T01:00:00Z", "선택 완료")

    @Test
    fun countsOnlyNewActivityFromOtherMembersAndSystem() {
        val events = listOf(event("1", "other"), event("2", "me"), event("3", null), event("4", "other"))
        assertEquals(3, unreadGroupActivityCount(events, null, "me"))
        assertEquals(2, unreadGroupActivityCount(events, "1", "me"))
        assertEquals(0, unreadGroupActivityCount(events, "4", "me"))
        assertEquals(3, unreadGroupActivityCount(events, "older-than-window", "me"))
    }

    @Test
    fun groupNotificationUsesSessionRatherThanPersonalOrderId() {
        val notification = InboxNotification("id", "주문", "참여", "지금", false,
            "GROUP_ORDER_STARTED", "ord", "session")
        assertEquals(NotificationKind.GROUP_ORDER_STARTED, notification.kind)
        assertEquals("session", notification.groupSessionTarget)
        assertNull(notification.personalOrderTarget)
        assertEquals("session", notification.copy(type = "ORDER_READY").groupSessionTarget)
        assertNull(notification.copy(type = "ORDER_READY").personalOrderTarget)
    }
}
