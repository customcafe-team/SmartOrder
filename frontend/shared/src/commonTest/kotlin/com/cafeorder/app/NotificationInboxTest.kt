package com.cafeorder.app

import com.cafeorder.app.model.InboxNotification
import com.cafeorder.app.model.NotificationInbox
import com.cafeorder.app.model.unreadIds
import com.cafeorder.app.model.NotificationKind
import com.cafeorder.app.model.kind
import com.cafeorder.app.model.isGroupNotification
import com.cafeorder.app.model.groupSessionTarget
import com.cafeorder.app.model.personalOrderTarget
import com.cafeorder.app.repository.NotificationRow
import com.cafeorder.app.repository.notificationSnapshot
import kotlinx.serialization.json.Json
import kotlin.test.assertFailsWith
import kotlin.test.Test
import kotlin.test.assertEquals

class NotificationInboxTest {
    private val unread = InboxNotification("1", "주문 접수", "테스트", "10:00", false)
    private val ready = NotificationInbox.Ready("user-a", listOf(unread, unread.copy(id = "2", isRead = true)))

    @Test fun countsOnlyUnreadItems() {
        assertEquals(1, ready.unreadCount)
        assertEquals(0, NotificationInbox.Ready("user-a", emptyList()).unreadCount)
        assertEquals(0, NotificationInbox.NotConnected.unreadCount)
        assertEquals(0, NotificationInbox.Error.unreadCount)
        assertEquals(0, NotificationInbox.Loading.unreadCount)
    }

    @Test fun inboxIsOnlyVisibleToItsOwner() {
        assertEquals(ready, ready.forAccount("user-a"))
        assertEquals(NotificationInbox.NotConnected, ready.forAccount("user-b"))
        assertEquals(NotificationInbox.NotConnected, ready.forAccount(null))
        assertEquals(0, ready.forAccount("user-b").unreadCount)
    }

    @Test fun snapshotsUnreadIdsForOnlyTheSignedInAccount() {
        assertEquals(listOf("1"), ready.unreadIds("user-a"))
        assertEquals(emptyList(), ready.unreadIds("user-b"))
    }

    @Test fun allSevenTypesAreRecognized() {
        listOf("ORDER_RECEIVED", "ORDER_READY", "ORDER_CANCELLED", "PAYMENT_REFUNDED",
            "GROUP_ORDER_CONFIRMED", "GROUP_DEADLINE_1M", "GROUP_ALL_READY").forEach {
            assertEquals(it, unread.copy(type = it).kind.name)
        }
        assertEquals(NotificationKind.UNKNOWN, unread.copy(type = "OTHER").kind)
    }

    @Test fun onlyOrderEventsWithoutKnownGroupSessionCanOpenPersonalDetail() {
        listOf("ORDER_RECEIVED", "ORDER_READY", "ORDER_CANCELLED", "PAYMENT_REFUNDED").forEach {
            val item = unread.copy(type = it, relatedOrderId = "ord-1")
            assertEquals("ord-1", item.personalOrderTarget)
            assertEquals(null, item.copy(relatedSessionId = "session-1").personalOrderTarget)
            assertEquals(null, item.copy(relatedOrderId = "").personalOrderTarget)
        }
        listOf("GROUP_ORDER_CONFIRMED", "GROUP_DEADLINE_1M", "GROUP_ALL_READY", "OTHER").forEach {
            assertEquals(null, unread.copy(type = it, relatedOrderId = "ord-1").personalOrderTarget)
        }
    }
    @Test fun decodesVerifiedServerColumnsWithoutInventingContent() {
        val row = Json.decodeFromString<NotificationRow>(
            """{"id":"ntf-1","user_id":"user-a","type":"ORDER_READY","title":"준비 완료","body":"메뉴를 찾아가세요.","related_order_id":"ord-1","related_session_id":null,"is_read":false,"created_at":"2026-12-21T01:30:00+00:00"}"""
        )
        val item = notificationSnapshot("user-a", listOf(row)).items.single()
        assertEquals("메뉴를 찾아가세요.", item.message)
        assertEquals("2026.12.21 10:30 (KST)", item.timeLabel)
        assertEquals("ORDER_READY", item.type)
        assertEquals("ord-1", item.relatedOrderId)
        assertEquals(false, item.isRead)
        assertFailsWith<IllegalStateException> { notificationSnapshot("user-b", listOf(row)) }
        assertFailsWith<IllegalStateException> { notificationSnapshot("user-a", listOf(row, row)) }
    }

    @Test fun groupAlertsWithoutSessionRemainNavigationCandidates() {
        listOf("GROUP_ORDER_STARTED", "GROUP_ORDER_CONFIRMED", "GROUP_DEADLINE_1M", "GROUP_ALL_READY").forEach { type ->
            val item = unread.copy(type = type, relatedOrderId = "ord-1", relatedSessionId = null, isRead = true)
            assertEquals(true, item.isGroupNotification)
            assertEquals(null, item.groupSessionTarget)
            assertEquals(null, item.personalOrderTarget)
        }
        assertEquals(false, unread.copy(type = "ORDER_RECEIVED").isGroupNotification)
        assertEquals(true, unread.copy(type = "ORDER_READY", relatedSessionId = "gos-1").isGroupNotification)
    }
}
