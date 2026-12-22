package com.cafeorder.app.model

/** Membership information only; never represents a live ordering session. */
data class GroupDirectoryMember(
    val userId: String,
    val nickname: String?,
    val role: String,
    val canStartOrder: Boolean,
)

data class GroupDirectoryItem(
    val id: String,
    val name: String,
    val leaderId: String,
    val inviteCode: String,
    val status: String,
    val members: List<GroupDirectoryMember>,
) {
    fun belongsTo(userId: String): Boolean = members.any { it.userId == userId }
}

data class GroupDirectory(val ownerId: String, val groups: List<GroupDirectoryItem>) {
    fun forAccount(userId: String?): List<GroupDirectoryItem> =
        if (ownerId == userId) groups.filter { it.belongsTo(ownerId) } else emptyList()
}

internal fun groupNameError(value: String): String? = when {
    value.isBlank() -> "그룹 이름을 입력해 주세요."
    value.any { it.isISOControl() } -> "그룹 이름에 줄바꿈을 사용할 수 없어요."
    else -> null
}

internal fun groupInviteCodeError(value: String): String? = when {
    value.isBlank() -> "초대 코드를 입력해 주세요."
    value.trim().any { it.isWhitespace() || it.isISOControl() } -> "초대 코드에 공백을 사용할 수 없어요."
    else -> null
}

/** Roles and permissions come from the refreshed group membership, not local switches. */
internal data class GroupMemberSections(
    val leaders: List<GroupDirectoryMember>,
    val orderAuthorized: List<GroupDirectoryMember>,
    val regular: List<GroupDirectoryMember>,
)

internal fun GroupDirectoryItem.memberSections(): GroupMemberSections {
    val (leaders, teammates) = members.partition { it.userId == leaderId }
    val (authorized, regular) = teammates.partition { it.canStartOrder }
    return GroupMemberSections(leaders, authorized, regular)
}
