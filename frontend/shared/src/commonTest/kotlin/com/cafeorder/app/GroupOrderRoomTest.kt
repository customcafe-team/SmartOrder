package com.cafeorder.app

import com.cafeorder.app.model.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

class GroupOrderRoomTest {
    private val group = GroupDirectoryItem("group", "테스트", "a", "CODE", "WAITING", listOf(
        GroupDirectoryMember("a", "팀장", "LEADER", true),
        GroupDirectoryMember("b", "팀원", "MEMBER", false),
    ))
    private val draft = GroupOrderStartDraft("store", setOf("a", "b"), 5, null, 10000)

    @Test
    fun startRequiresCurrentMembershipPermissionStoreAndValidLimits() {
        assertTrue(draft.validFor(group, "a"))
        assertFalse(draft.validFor(group, "b"))
        assertFalse(draft.validFor(group, "other"))
        assertFalse(draft.copy(storeId = "").validFor(group, "a"))
        assertFalse(draft.copy(deadlineMinutes = 30).validFor(group, "a"))
        assertFalse(draft.copy(maxItems = 0).validFor(group, "a"))
        assertFalse(draft.copy(targetUserIds = setOf("a", "other")).validFor(group, "a"))
        assertFalse(draft.copy(targetUserIds = setOf("b")).validFor(group, "a"))
        assertFalse(draft.validFor(group.copy(status = "COLLECTING"), "a"))
        assertTrue(draft.validFor(group.copy(members = group.members.map {
            if (it.userId == "b") it.copy(canStartOrder = true) else it
        }), "b"))
    }

    private fun event(id: String, time: String) = GroupRoomEvent(
        id, "session", "SESSION_STARTED", "a", "팀장", time, "주문을 시작했어요.", emptyList(),
    )

    @Test
    fun snapshotOrdersByServerTimeAndRejectsDuplicateOrForeignRows() {
        val earlier = event("1", "2026-12-22T01:00:00Z")
        val later = event("2", "2026-12-22T01:01:00Z")
        val snapshot = GroupRoomSnapshot("group", true, null, listOf(later, earlier))
        assertEquals(listOf(earlier, later), snapshot.checked("group").events)
        assertFailsWith<IllegalArgumentException> { snapshot.checked("other") }
        assertFailsWith<IllegalArgumentException> { snapshot.copy(events = listOf(earlier, earlier)).checked("group") }
        assertFailsWith<IllegalArgumentException> {
            snapshot.copy(events = listOf(earlier.copy(actorNickname = null))).checked("group")
        }
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun countdownDoesNotGoBelowZero() {
        val session = GroupRoomSession("session", "매장", "2026-12-22T01:05:00Z", 2, 1, "INVITED", true)
        assertEquals(300L, session.remainingSeconds(Instant.parse("2026-12-22T01:00:00Z")))
        assertEquals(0L, session.remainingSeconds(Instant.parse("2026-12-22T01:06:00Z")))
        assertEquals("5:00", groupRoomCountdown(300L))
        assertEquals("0:07", groupRoomCountdown(7L))
        assertFailsWith<IllegalArgumentException> {
            GroupRoomSnapshot("group", true, session, emptyList()).checked("group")
        }
    }
}
