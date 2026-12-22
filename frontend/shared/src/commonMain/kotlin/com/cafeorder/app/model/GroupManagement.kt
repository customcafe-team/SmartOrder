package com.cafeorder.app.model

/** Client-side checks supplement, never replace, the RPC authorization checks. */
sealed interface GroupManagementAction {
    data class Rename(val value: String) : GroupManagementAction
    data class Delegate(val memberId: String) : GroupManagementAction
    data class Nickname(val value: String) : GroupManagementAction
    data class OrderPermission(val memberId: String, val allowed: Boolean) : GroupManagementAction
    data object LeaveMember : GroupManagementAction
    data class DelegateAndLeave(val memberId: String) : GroupManagementAction
    data object Disband : GroupManagementAction
}

internal fun GroupManagementAction.allowed(group: GroupDirectoryItem, ownerId: String): Boolean {
    if (!group.belongsTo(ownerId) || group.status == "CANCELLED") return false
    val leader = group.leaderId == ownerId && group.members.any { it.userId == ownerId && it.role == "LEADER" }
    val member = group.leaderId != ownerId && group.members.any { it.userId == ownerId && it.role == "MEMBER" }
    val idle = group.status != "COLLECTING" && group.status != "CANCELLED"
    fun otherMember(id: String) = group.members.any { it.userId == id && id != ownerId && it.role == "MEMBER" }
    return when (this) {
        is GroupManagementAction.Rename -> leader && groupNameError(value) == null
        is GroupManagementAction.Delegate -> leader && idle && otherMember(memberId)
        is GroupManagementAction.Nickname -> (leader || member) && groupNicknameError(value) == null
        is GroupManagementAction.OrderPermission -> leader && otherMember(memberId)
        GroupManagementAction.LeaveMember -> member && idle
        is GroupManagementAction.DelegateAndLeave -> leader && idle && otherMember(memberId)
        GroupManagementAction.Disband -> leader
    }
}

internal fun GroupManagementAction.confirmed(group: GroupDirectoryItem?, ownerId: String): Boolean = when (this) {
    is GroupManagementAction.Rename -> group?.name == value.trim()
    is GroupManagementAction.Delegate -> group != null && group.leaderId == memberId &&
        group.members.any { it.userId == memberId && it.role == "LEADER" } &&
        group.members.any { it.userId == ownerId && it.role == "MEMBER" }
    is GroupManagementAction.Nickname ->
        group?.members?.firstOrNull { it.userId == ownerId }?.nickname == value.trim()
    is GroupManagementAction.OrderPermission ->
        group?.members?.firstOrNull { it.userId == memberId }?.canStartOrder == allowed
    GroupManagementAction.LeaveMember, is GroupManagementAction.DelegateAndLeave,
    GroupManagementAction.Disband -> group == null
}
