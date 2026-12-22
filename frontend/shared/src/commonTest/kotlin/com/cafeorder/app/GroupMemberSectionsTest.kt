package com.cafeorder.app

import com.cafeorder.app.model.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GroupMemberSectionsTest {
    private val group = GroupDirectoryItem("group", "그룹", "leader", "CODE", "WAITING", listOf(
        GroupDirectoryMember("regular", "일반", "MEMBER", false),
        GroupDirectoryMember("leader", "팀장", "LEADER", true),
        GroupDirectoryMember("authorized", "권한", "MEMBER", true),
        GroupDirectoryMember("regular2", "일반2", "MEMBER", false),
    ))

    @Test
    fun leaderAppearsOnlyInLeaderSectionAndAllMembersAreIncluded() {
        val sections = group.memberSections()
        assertEquals(listOf("leader"), sections.leaders.map { it.userId })
        assertEquals(listOf("authorized"), sections.orderAuthorized.map { it.userId })
        assertEquals(listOf("regular", "regular2"), sections.regular.map { it.userId })
        assertEquals(group.members.toSet(),
            (sections.leaders + sections.orderAuthorized + sections.regular).toSet())
    }

    @Test
    fun permissionUpdatesMoveMembersBetweenSections() {
        val granted = group.copy(members = group.members.map {
            if (it.userId == "regular") it.copy(canStartOrder = true) else it
        }).memberSections()
        assertEquals(listOf("regular", "authorized"), granted.orderAuthorized.map { it.userId })
        assertEquals(listOf("regular2"), granted.regular.map { it.userId })
        val revoked = group.copy(members = group.members.map {
            if (it.userId == "authorized") it.copy(canStartOrder = false) else it
        }).memberSections()
        assertTrue(revoked.orderAuthorized.isEmpty())
        assertEquals(3, revoked.regular.size)
    }

    @Test
    fun delegationUsesNewLeaderEvenWhenTheirOrderPermissionWasFalse() {
        val delegated = group.copy(leaderId = "regular", members = group.members.map {
            when (it.userId) {
                "regular" -> it.copy(role = "LEADER")
                "leader" -> it.copy(role = "MEMBER", canStartOrder = false)
                else -> it
            }
        }).memberSections()
        assertEquals(listOf("regular"), delegated.leaders.map { it.userId })
        assertEquals(listOf("authorized"), delegated.orderAuthorized.map { it.userId })
        assertEquals(listOf("leader", "regular2"), delegated.regular.map { it.userId })
    }
}
