package com.cafeorder.app.repository

import com.cafeorder.app.model.Group
import com.cafeorder.app.model.GroupDirectory
import com.cafeorder.app.model.GroupDirectoryItem
import com.cafeorder.app.model.GroupDirectoryMember
import com.cafeorder.app.model.GroupManagementAction
import com.cafeorder.app.model.allowed
import com.cafeorder.app.model.groupNameError
import com.cafeorder.app.model.groupNicknameError
import com.cafeorder.app.model.groupInviteCodeError
import io.github.jan.supabase.postgrest.query.Order
import com.cafeorder.app.model.GroupMember
import com.cafeorder.app.model.GroupOrderStatus
import com.cafeorder.app.model.MenuItem
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class CreatedGroupResult(
    val groupId: String,
    val inviteCode: String,
)

data class JoinedGroupResult(
    val groupId: String,
    val groupName: String,
)

interface GroupRepository {
    suspend fun loadGroups(menus: List<MenuItem>): List<Group>
    suspend fun createGroup(
        name: String,
        paymentMode: String = "LEADER_PAY",
        leaderNickname: String? = null,
    ): CreatedGroupResult

    suspend fun joinGroupByCode(
        inviteCode: String,
        nickname: String? = null,
    ): JoinedGroupResult

    suspend fun updateNickname(groupId: String, nickname: String)
    suspend fun startGroupOrder(
        groupId: String,
        targetUserIds: List<String>,
        paymentMode: String = "LEADER_PAY",
        deadlineMinutes: Int = 30,
        maxItemsPerUser: Int? = null,
        maxAmountPerUser: Int? = null,
    ): String

    suspend fun selectMenu(groupId: String, sessionId: String?, menu: MenuItem)
    suspend fun submitGroupOrder(groupId: String, sessionId: String?): String
    suspend fun leaveAsMember(groupId: String)
    suspend fun leaveAsLeader(groupId: String, action: String, nextLeaderId: String? = null)
    suspend fun setMemberOrderPermission(groupId: String, targetUserId: String, canStart: Boolean)
}

@Serializable
private data class OrderGroupRow(
    val id: String,
    val name: String,
    @SerialName("leader_id") val leaderId: String,
    @SerialName("invite_code") val inviteCode: String,
    @SerialName("payment_mode") val paymentMode: String,
    val status: String,
)

@Serializable
private data class ConfirmGroupOrderRpcResult(
    @SerialName("order_id") val orderId: String,
    @SerialName("total_amount") val totalAmount: Int,
    val status: String,
)

@Serializable
private data class GroupMemberRow(
    @SerialName("group_id") val groupId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("group_nickname") val groupNickname: String? = null,
    val role: String,
    val status: String,
    @SerialName("can_start_order") val canStartOrder: Boolean = false,
)

@Serializable
private data class GroupCartItemRow(
    @SerialName("group_id") val groupId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("menu_id") val menuId: String,
    @SerialName("session_id") val sessionId: String? = null,
)

@Serializable
internal data class CreateGroupRpcResult(
    @SerialName("group_id") val groupId: String,
    @SerialName("invite_code") val inviteCode: String,
    @SerialName("store_id") val storeId: String?,
    val status: String,
)

@Serializable
private data class RenameGroupRpcResult(
    @SerialName("group_id") val groupId: String,
    val name: String,
)

@Serializable
private data class DelegateGroupRpcResult(
    @SerialName("group_id") val groupId: String,
    @SerialName("previous_leader_id") val previousLeaderId: String,
    @SerialName("new_leader_id") val newLeaderId: String,
)

@Serializable
private data class JoinGroupRpcResult(
    @SerialName("group_id") val groupId: String,
    @SerialName("group_name") val groupName: String,
)

/** Uses the same authenticated client as Auth. RLS remains the server-side authority. */
class SupabaseGroupRepository(
    private val client: SupabaseClient,
    private val userId: String,
) : GroupRepository {

    private fun requireOwnSession() {
        check(client.auth.currentSessionOrNull()?.user?.id == userId) { "Account changed" }
    }

    override suspend fun loadGroups(menus: List<MenuItem>): List<Group> {
        requireOwnSession()
        val menuById = menus.associateBy { it.id }

        // 1. 내가 ACTIVE 멤버로 속한 그룹 ID 목록 조회
        val myMemberships = client.from("order_group_members")
            .select(columns = Columns.list("group_id", "user_id", "group_nickname", "role", "status", "can_start_order")) {
                filter {
                    eq("user_id", userId)
                    eq("status", "ACTIVE")
                }
            }.decodeList<GroupMemberRow>()

        val groupIds = myMemberships.map { it.groupId }.distinct()
        if (groupIds.isEmpty()) return emptyList()

        // 2. 그룹 정보 조회
        val groupRows = client.from("order_groups")
            .select(columns = Columns.list("id", "name", "leader_id", "invite_code", "payment_mode", "status")) {
                filter { isIn("id", groupIds) }
            }.decodeList<OrderGroupRow>()

        // 3. 해당 그룹들의 전체 ACTIVE 멤버 조회
        val allMembers = client.from("order_group_members")
            .select(columns = Columns.list("group_id", "user_id", "group_nickname", "role", "status", "can_start_order")) {
                filter {
                    isIn("group_id", groupIds)
                    eq("status", "ACTIVE")
                }
            }.decodeList<GroupMemberRow>()
            .groupBy { it.groupId }

        // 4. 그룹별 장바구니 선택 현황 조회
        val cartRows = client.from("group_cart_items")
            .select(columns = Columns.list("group_id", "user_id", "menu_id", "session_id")) {
                filter { isIn("group_id", groupIds) }
            }.decodeList<GroupCartItemRow>()
            .groupBy { it.groupId }

        requireOwnSession()

        return groupRows.map { row ->
            val members = allMembers[row.id].orEmpty().map { m ->
                GroupMember(
                    id = m.userId,
                    name = m.groupNickname ?: m.userId.take(6),
                )
            }
            val selections = cartRows[row.id].orEmpty()
                .mapNotNull { c ->
                    val menu = menuById[c.menuId] ?: return@mapNotNull null
                    c.userId to menu
                }.toMap()

            val status = when (row.status) {
                "COLLECTING" -> GroupOrderStatus.COLLECTING
                "ORDERED" -> GroupOrderStatus.ORDERED
                "CANCELLED" -> GroupOrderStatus.CANCELLED
                else -> GroupOrderStatus.WAITING
            }

            Group(
                id = row.id,
                name = row.name,
                leaderId = row.leaderId,
                members = members,
                status = status,
                selections = selections,
            )
        }
    }

    override suspend fun createGroup(
        name: String,
        paymentMode: String,
        leaderNickname: String?,
    ): CreatedGroupResult {
        requireOwnSession()
        val result = client.postgrest.rpc(
            function = "create_order_group",
            parameters = buildJsonObject {
                put("p_leader_id", userId)
                put("p_name", name.trim())
                put("p_payment_mode", paymentMode)
                if (!leaderNickname.isNullOrBlank()) put("p_leader_nickname", leaderNickname.trim())
            },
        ).decodeAs<CreateGroupRpcResult>()
        requireOwnSession()
        check(result.groupId.isNotBlank() && result.inviteCode.isNotBlank())
        check(result.storeId == null && result.status == "WAITING") { "Unexpected group creation result" }
        return CreatedGroupResult(result.groupId, result.inviteCode)
    }

    override suspend fun joinGroupByCode(
        inviteCode: String,
        nickname: String?,
    ): JoinedGroupResult {
        requireOwnSession()
        val result = client.postgrest.rpc(
            function = "join_group_by_code",
            parameters = buildJsonObject {
                put("p_user_id", userId)
                put("p_invite_code", inviteCode.trim().uppercase())
                if (!nickname.isNullOrBlank()) put("p_nickname", nickname.trim())
            },
        ).decodeAs<JoinGroupRpcResult>()
        requireOwnSession()
        return JoinedGroupResult(result.groupId, result.groupName)
    }

    override suspend fun updateNickname(groupId: String, nickname: String) {
        requireOwnSession()
        client.postgrest.rpc(
            function = "update_group_nickname",
            parameters = buildJsonObject {
                put("p_group_id", groupId)
                put("p_user_id", userId)
                put("p_new_nickname", nickname.trim())
            },
        )
        requireOwnSession()
    }

    override suspend fun startGroupOrder(
        groupId: String,
        targetUserIds: List<String>,
        paymentMode: String,
        deadlineMinutes: Int,
        maxItemsPerUser: Int?,
        maxAmountPerUser: Int?,
    ): String {
        requireOwnSession()
        val sessionId = client.postgrest.rpc(
            function = "create_group_order_session",
            parameters = buildJsonObject {
                put("p_group_id", groupId)
                put("p_requester_id", userId)
                put("p_target_user_ids", JsonArray(targetUserIds.map { JsonPrimitive(it) }))
                put("p_payment_mode", paymentMode)
                put("p_deadline_minutes", deadlineMinutes)
                if (maxItemsPerUser != null) put("p_max_items_per_user", maxItemsPerUser)
                if (maxAmountPerUser != null) put("p_max_amount_per_user", maxAmountPerUser)
            },
        ).decodeAs<String>()
        requireOwnSession()
        return sessionId
    }

    override suspend fun selectMenu(groupId: String, sessionId: String?, menu: MenuItem) {
        requireOwnSession()
        // 기존 선택 교체 (내 메뉴만 삭제 후 새로 INSERT)
        client.from("group_cart_items").delete {
            filter {
                eq("group_id", groupId)
                eq("user_id", userId)
            }
        }
        client.from("group_cart_items").insert(buildJsonObject {
            put("group_id", groupId)
            put("user_id", userId)
            put("menu_id", menu.id)
            put("selected_options", buildJsonObject {})
            put("quantity", 1)
            put("unit_price", menu.price)
            if (sessionId != null) put("session_id", sessionId)
        })
        requireOwnSession()
    }

    override suspend fun submitGroupOrder(groupId: String, sessionId: String?): String {
        requireOwnSession()
        val result = client.postgrest.rpc(
            function = "confirm_group_order",
            parameters = buildJsonObject {
                put("p_group_id", groupId)
                put("p_leader_id", userId)
                if (sessionId != null) put("p_session_id", sessionId)
            },
        ).decodeAs<ConfirmGroupOrderRpcResult>()
        requireOwnSession()
        return result.orderId
    }

    override suspend fun leaveAsMember(groupId: String) {
        requireOwnSession()
        client.postgrest.rpc(
            function = "leave_group_as_member",
            parameters = buildJsonObject {
                put("p_group_id", groupId)
                put("p_user_id", userId)
            },
        )
        requireOwnSession()
    }

    override suspend fun leaveAsLeader(groupId: String, action: String, nextLeaderId: String?) {
        requireOwnSession()
        client.postgrest.rpc(
            function = "leave_group_as_leader",
            parameters = buildJsonObject {
                put("p_group_id", groupId)
                put("p_leader_id", userId)
                put("p_action", action)
                if (nextLeaderId != null) put("p_next_leader_id", nextLeaderId)
            },
        )
        requireOwnSession()
    }

    override suspend fun setMemberOrderPermission(
        groupId: String,
        targetUserId: String,
        canStart: Boolean,
    ) {
        requireOwnSession()
        client.postgrest.rpc(
            function = "set_member_order_permission",
            parameters = buildJsonObject {
                put("p_group_id", groupId)
                put("p_leader_id", userId)
                put("p_target_user_id", targetUserId)
                put("p_can_start", canStart)
            },
        )
        requireOwnSession()
    }
}

/** Phase 1 API, independent of legacy demo selection/session methods. */
interface GroupDirectoryRepository {
    suspend fun loadDirectory(): GroupDirectory
    suspend fun create(name: String, nickname: String): String
    suspend fun join(code: String, nickname: String): String
    suspend fun manage(groupId: String, action: GroupManagementAction)
}

class SupabaseGroupDirectoryRepository internal constructor(
    private val client: SupabaseClient,
    private val userId: String,
    private val loadProfile: suspend (String) -> AccountProfile?,
) : GroupDirectoryRepository {
    private val mutations = SupabaseGroupRepository(client, userId)

    private fun requireSession() {
        check(client.auth.currentSessionOrNull()?.user?.id == userId) { "Account changed" }
    }

    private suspend fun requireCustomer() {
        requireSession()
        val profile = loadProfile(userId)
        check(profile?.id == userId && profile.isActiveCustomer) { "Customer access denied" }
        requireSession()
    }

    private suspend fun <T> pages(key: (T) -> String, fetch: suspend (LongRange) -> List<T>): List<T> {
        val result = mutableListOf<T>()
        val seen = mutableSetOf<String>()
        var offset = 0L
        while (true) {
            requireSession()
            val rows = fetch(offset..(offset + 99L))
            requireSession()
            rows.forEach { row ->
                check(seen.add(key(row))) { "Membership changed during refresh" }
                result.add(row)
            }
            if (rows.size < 100) return result
            offset += rows.size
        }
    }

    override suspend fun loadDirectory(): GroupDirectory {
        requireCustomer()
        val memberColumns = Columns.list("group_id", "user_id", "group_nickname", "role", "status", "can_start_order")
        val own = pages<GroupMemberRow>({ it.groupId }) { page ->
            client.from("order_group_members").select(columns = memberColumns) {
                filter { eq("user_id", userId); eq("status", "ACTIVE") }
                order("group_id", Order.ASCENDING)
                range(page)
            }.decodeList<GroupMemberRow>()
        }
        check(own.all { it.userId == userId && it.status == "ACTIVE" && it.groupId.isNotBlank() })
        val result = mutableListOf<GroupDirectoryItem>()
        for (ids in own.map { it.groupId }.chunked(50)) {
            val groups = pages<OrderGroupRow>({ it.id }) { page ->
                client.from("order_groups").select(columns = Columns.list(
                    "id", "name", "leader_id", "invite_code", "payment_mode", "status",
                )) {
                    filter { isIn("id", ids) }
                    order("id", Order.ASCENDING)
                    range(page)
                }.decodeList<OrderGroupRow>()
            }
            val members = pages<GroupMemberRow>({ "${it.groupId.length}:${it.groupId}${it.userId}" }) { page ->
                client.from("order_group_members").select(columns = memberColumns) {
                    filter { isIn("group_id", ids); eq("status", "ACTIVE") }
                    order("group_id", Order.ASCENDING)
                    order("user_id", Order.ASCENDING)
                    range(page)
                }.decodeList<GroupMemberRow>()
            }
            check(groups.all { it.id in ids })
            check(members.all { it.groupId in ids && it.status == "ACTIVE" })
            // Do not silently replace a permission/membership read failure with an empty group.
            check(groups.map { it.id }.toSet() == ids.toSet())
            for (group in groups) {
                val groupMembers = members.filter { it.groupId == group.id }
                check(groupMembers.any { it.userId == userId })
                result += GroupDirectoryItem(
                    group.id, group.name, group.leaderId, group.inviteCode, group.status,
                    groupMembers.map {
                        GroupDirectoryMember(it.userId, it.groupNickname, it.role, it.canStartOrder)
                    }.sortedBy { it.userId != group.leaderId },
                )
            }
        }
        requireCustomer()
        return GroupDirectory(userId, result.sortedBy { it.name })
    }

    override suspend fun create(name: String, nickname: String): String {
        require(groupNameError(name) == null && groupNicknameError(nickname) == null)
        requireCustomer()
        val result = mutations.createGroup(name, "LEADER_PAY", nickname)
        requireSession()
        check(result.groupId.isNotBlank())
        return result.groupId
    }

    override suspend fun manage(groupId: String, action: GroupManagementAction) {
        requireCustomer()
        val group = loadDirectory().forAccount(userId).firstOrNull { it.id == groupId }
            ?: error("Group membership not found")
        require(action.allowed(group, userId)) { "Group action not allowed" }
        requireSession()
        when (action) {
            is GroupManagementAction.Rename -> {
                val result = client.postgrest.rpc(
                    function = "rename_order_group",
                    parameters = buildJsonObject {
                        put("p_group_id", groupId)
                        put("p_leader_id", userId)
                        put("p_new_name", action.value.trim())
                    },
                ).decodeAs<RenameGroupRpcResult>()
                check(result.groupId == groupId && result.name == action.value.trim())
            }
            is GroupManagementAction.Delegate -> {
                val result = client.postgrest.rpc(
                    function = "delegate_group_leader",
                    parameters = buildJsonObject {
                        put("p_group_id", groupId)
                        put("p_leader_id", userId)
                        put("p_next_leader_id", action.memberId)
                    },
                ).decodeAs<DelegateGroupRpcResult>()
                check(result.groupId == groupId && result.previousLeaderId == userId &&
                    result.newLeaderId == action.memberId)
            }
            is GroupManagementAction.Nickname -> mutations.updateNickname(groupId, action.value)
            is GroupManagementAction.OrderPermission ->
                mutations.setMemberOrderPermission(groupId, action.memberId, action.allowed)
            GroupManagementAction.LeaveMember -> mutations.leaveAsMember(groupId)
            is GroupManagementAction.DelegateAndLeave ->
                mutations.leaveAsLeader(groupId, "DELEGATE", action.memberId)
            GroupManagementAction.Disband -> mutations.leaveAsLeader(groupId, "DISBAND")
        }
        requireSession()
    }

    override suspend fun join(code: String, nickname: String): String {
        require(groupInviteCodeError(code) == null && groupNicknameError(nickname) == null)
        requireCustomer()
        val result = mutations.joinGroupByCode(code, nickname)
        requireSession()
        check(result.groupId.isNotBlank())
        return result.groupId
    }
}
