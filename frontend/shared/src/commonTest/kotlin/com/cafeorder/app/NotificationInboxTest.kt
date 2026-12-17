package com.cafeorder.app

import com.cafeorder.app.model.InboxNotification
import com.cafeorder.app.model.NotificationInbox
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
}
