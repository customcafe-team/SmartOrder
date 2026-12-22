package com.cafeorder.app

import com.cafeorder.app.model.GroupDirectory
import com.cafeorder.app.model.GroupDirectoryItem
import com.cafeorder.app.model.GroupDirectoryMember
import com.cafeorder.app.model.groupInviteCodeError
import com.cafeorder.app.model.groupNameError
import com.cafeorder.app.model.groupNicknameError
import com.cafeorder.app.repository.CreateGroupRpcResult
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroupDirectoryTest {
    private fun group(id: String, member: String) = GroupDirectoryItem(
        id, "스터디", member, "ABCD", "WAITING",
        listOf(GroupDirectoryMember(member, "별명", "LEADER", true)),
    )

    @Test
    fun onlyOwnGroupsAreVisible() {
        val mine = group("own", "a")
        val unrelated = group("other", "b")
        val directory = GroupDirectory("a", listOf(mine, unrelated))
        assertEquals(listOf(mine), directory.forAccount("a"))
        assertTrue(directory.forAccount("b").isEmpty())
        assertTrue(directory.forAccount(null).isEmpty())
    }

    @Test
    fun newGroupResponseAllowsNullStore() {
        val result = Json.decodeFromString<CreateGroupRpcResult>(
            """{"group_id":"grp-test","invite_code":"A1B2C3","store_id":null,"status":"WAITING"}"""
        )
        assertEquals("grp-test", result.groupId)
        assertEquals("A1B2C3", result.inviteCode)
        assertNull(result.storeId)
        assertEquals("WAITING", result.status)
    }

    @Test
    fun groupFormValidatesBeforeRpc() {
        assertNotNull(groupNameError("  "))
        assertNotNull(groupNameError("이름\n두번째"))
        assertNull(groupNameError("스터디"))
        assertNotNull(groupInviteCodeError(""))
        assertNotNull(groupInviteCodeError("AB 12"))
        assertNull(groupInviteCodeError(" ab12 "))
        assertNotNull(groupNicknameError("나"))
        assertNull(groupNicknameError("서현"))
    }
}
