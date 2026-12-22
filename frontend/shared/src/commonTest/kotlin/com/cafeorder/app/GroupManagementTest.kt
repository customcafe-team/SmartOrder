package com.cafeorder.app

import com.cafeorder.app.model.*
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GroupManagementTest {
    private val group = GroupDirectoryItem(
        "group", "테스트", "leader", "ABCDEF", "WAITING", listOf(
            GroupDirectoryMember("leader", "팀장", "LEADER", true),
            GroupDirectoryMember("member", "팀원", "MEMBER", false),
        ),
    )

    @Test
    fun managementMatchesMembershipAndLeaderRole() {
        assertTrue(GroupManagementAction.Rename("새 이름").allowed(group, "leader"))
        assertFalse(GroupManagementAction.Rename("새 이름").allowed(group, "member"))
        assertFalse(GroupManagementAction.Rename(" ").allowed(group, "leader"))
        assertTrue(GroupManagementAction.Nickname("새 별명").allowed(group, "member"))
        assertFalse(GroupManagementAction.Nickname("나").allowed(group, "member"))
        assertFalse(GroupManagementAction.Nickname("새 별명").allowed(group, "outsider"))
        assertTrue(GroupManagementAction.OrderPermission("member", true).allowed(group, "leader"))
        assertFalse(GroupManagementAction.OrderPermission("leader", true).allowed(group, "leader"))
        assertFalse(GroupManagementAction.OrderPermission("member", true).allowed(group, "member"))
        assertTrue(GroupManagementAction.Delegate("member").allowed(group, "leader"))
        assertFalse(GroupManagementAction.Delegate("outsider").allowed(group, "leader"))
        assertFalse(GroupManagementAction.DelegateAndLeave("leader").allowed(group, "leader"))
        assertTrue(GroupManagementAction.DelegateAndLeave("member").allowed(group, "leader"))
        assertTrue(GroupManagementAction.LeaveMember.allowed(group, "member"))
        assertFalse(GroupManagementAction.LeaveMember.allowed(group, "leader"))
        assertTrue(GroupManagementAction.Disband.allowed(group, "leader"))
        assertFalse(GroupManagementAction.Disband.allowed(group, "member"))
    }

    @Test
    fun collectingAllowsDisbandButNotLeaveOrTransfer() {
        val collecting = group.copy(status = "COLLECTING")
        assertTrue(GroupManagementAction.Disband.allowed(collecting, "leader"))
        assertFalse(GroupManagementAction.Delegate("member").allowed(collecting, "leader"))
        assertFalse(GroupManagementAction.DelegateAndLeave("member").allowed(collecting, "leader"))
        assertFalse(GroupManagementAction.LeaveMember.allowed(collecting, "member"))
        assertFalse(GroupManagementAction.Disband.allowed(group.copy(status = "CANCELLED"), "leader"))
    }

    @Test
    fun postconditionsVerifyFreshState() {
        assertTrue(GroupManagementAction.Rename(" 새 이름 ").confirmed(group.copy(name = "새 이름"), "leader"))
        assertFalse(GroupManagementAction.Rename("새 이름").confirmed(group, "leader"))
        assertTrue(GroupManagementAction.Nickname("팀원").confirmed(group, "member"))
        assertFalse(GroupManagementAction.OrderPermission("member", true).confirmed(group, "leader"))
        val delegated = group.copy(leaderId = "member", members = group.members.map {
            it.copy(role = if (it.userId == "member") "LEADER" else "MEMBER")
        })
        assertTrue(GroupManagementAction.Delegate("member").confirmed(delegated, "leader"))
        assertFalse(GroupManagementAction.Delegate("member").confirmed(group, "leader"))
        assertFalse(GroupManagementAction.Delegate("member").confirmed(delegated.copy(
            members = delegated.members.filter { it.userId != "leader" }), "leader"))
        assertTrue(GroupManagementAction.DelegateAndLeave("member").confirmed(null, "leader"))
        assertFalse(GroupManagementAction.LeaveMember.confirmed(group, "member"))
        assertTrue(GroupManagementAction.Disband.confirmed(null, "leader"))
    }
}
