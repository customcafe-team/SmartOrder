package com.cafeorder.app.ui.group

import androidx.compose.foundation.background
import com.cafeorder.app.ui.components.CafeSwitch
import com.cafeorder.app.ui.components.RegisterBackPreviewPage
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cafeorder.app.GroupDirectoryController
import com.cafeorder.app.model.*
import com.cafeorder.app.ui.components.PageMotion
import com.cafeorder.app.ui.components.PageMotionDirection
import com.cafeorder.app.ui.components.RefreshableContent
import com.cafeorder.app.ui.components.CafeAlertDialog
import com.cafeorder.app.ui.components.CafeDialogButton
import com.cafeorder.app.ui.theme.*
import com.cafeorder.app.ui.components.LocalCafeFeedback
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class SettingsPage(val title: String) {
    MAIN("그룹 관리"), MEMBERS("그룹원"), NAME("그룹 이름 변경"), NICKNAME("내 닉네임 변경"),
    LEAVE("팀장 위임 후 탈퇴"),
}

private data class Confirmation(
    val action: GroupManagementAction,
    val title: String,
    val message: String,
    val button: String,
    val exits: Boolean = false,
    val destructive: Boolean = false,
)

private fun GroupDirectoryMember.displayName() =
    nickname?.takeIf { it.isNotBlank() } ?: "닉네임 미설정"

@Composable
fun GroupSettingsScreen(
    controller: GroupDirectoryController,
    groupId: String,
    pinned: Boolean = false,
    onTogglePin: () -> Boolean = { false },
    onBack: () -> Unit,
    onExitGroup: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val feedback = LocalCafeFeedback.current
    val owner = controller.ownerId
    val group = controller.directory?.forAccount(owner)?.firstOrNull { it.id == groupId }
    val self = group?.members?.firstOrNull { it.userId == owner }
    val busy = controller.refreshing || controller.writing
    var page by remember { mutableStateOf(SettingsPage.MAIN) }
    RegisterBackPreviewPage(page, if (page != SettingsPage.MAIN) SettingsPage.MAIN else null)
    var direction by remember { mutableStateOf(PageMotionDirection.FORWARD) }
    var input by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var confirmation by remember { mutableStateOf<Confirmation?>(null) }
    var managedMemberId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(controller, groupId) {
        controller.clearWriteError()
        controller.refresh()
    }

    fun open(next: SettingsPage, initial: String = "") {
        if (busy) return
        controller.clearWriteError()
        notice = null
        input = initial
        selected = null
        managedMemberId = null
        direction = PageMotionDirection.FORWARD
        page = next
    }
    fun overview() {
        managedMemberId = null
        direction = PageMotionDirection.BACK
        page = SettingsPage.MAIN
        controller.clearWriteError()
    }
    fun submit(action: GroupManagementAction, exits: Boolean = false) {
        val current = group ?: return
        if (busy || !action.allowed(current, owner)) return
        notice = null
        scope.launch {
            if (controller.manage(groupId, action)) {
                feedback(if (exits) "그룹 설정이 완료되었습니다." else "변경사항이 저장되었습니다.")
                if (exits) onExitGroup()
                else {
                    if (action !is GroupManagementAction.OrderPermission &&
                        action !is GroupManagementAction.Delegate) overview()
                    notice = null
                }
            }
        }
    }

    val scroll = key(page) { rememberScrollState() }
    PageMotion(page, direction, Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            GroupTopBar(if (page == SettingsPage.MAIN) "" else page.title,
                onBack = if (controller.writing) null else ({
                    if (page == SettingsPage.MAIN) onBack() else overview()
                })) {
                if (page == SettingsPage.MAIN && group != null && self != null && group.status != "CANCELLED") {
                    GroupIconButton(GroupGlyph.STAR, if (pinned) "그룹 고정 해제" else "그룹 고정",
                        filled = pinned, enabled = !busy) {
                        if (!onTogglePin()) notice = "그룹 고정 상태를 저장하지 못했어요."
                        else notice = null
                    }
                }
            }
            RefreshableContent(controller.refreshing, { scope.launch {
                if (!controller.writing) {
                    controller.clearWriteError()
                    notice = null
                    controller.refresh()
                }
            } }, Modifier.weight(1f).fillMaxWidth(), backgroundLoading = busy) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 20.dp),
                ) {
                    Spacer(Modifier.height(16.dp))
                    controller.writeError?.let {
                        GroupReadError(it) { scope.launch {
                            controller.clearWriteError()
                            controller.refresh()
                        } }
                        Spacer(Modifier.height(12.dp))
                    }
                    if (controller.readError != null) {
                        GroupReadError(controller.readError.orEmpty()) { scope.launch { controller.refresh() } }
                    } else if (group == null || self == null) {
                        if (!busy) {
                            Text("그룹을 찾을 수 없어요.", color = Muted)
                            TextButton(onClick = onExitGroup) { Text("내 그룹으로 돌아가기") }
                        }
                    } else {
                        val leader = group.leaderId == owner && self.role == "LEADER"
                        val others = group.members.filter { it.userId != owner && it.role == "MEMBER" }
                        when (page) {
                            SettingsPage.MAIN -> {
                                Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    GroupAvatar(group.name, avatarSize = 76.dp)
                                    Text(group.name, style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                }
                                Surface(shape = RoundedCornerShape(18.dp), color = Paper,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Hairline),
                                    modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(horizontal = 16.dp, vertical = 3.dp)) {
                                        if (leader) {
                                            SettingsRow("그룹 이름", group.name, !busy &&
                                                GroupManagementAction.Rename(group.name).allowed(group, owner), valueOnRight = true) {
                                                open(SettingsPage.NAME, group.name)
                                            }
                                        } else {
                                            SettingsRow("그룹 이름", group.name, false, showArrow = false, valueOnRight = true) {}
                                        }
                                        SettingsRow("내 닉네임", self.displayName(), !busy &&
                                            group.status != "CANCELLED", valueOnRight = true) {
                                            open(SettingsPage.NICKNAME, self.nickname.orEmpty())
                                        }
                                        SettingsRow("그룹원", "${group.members.size}명", !busy, valueOnRight = true, divider = false) {
                                            open(SettingsPage.MEMBERS)
                                        }
                                    }
                                }
                                notice?.let {
                                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(top = 16.dp))
                                }
                            }
                            SettingsPage.MEMBERS -> {
                                val sections = group.memberSections()
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    notice?.let {
                                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                    }
                                    MemberRoleCard("팀장", sections.leaders, owner,
                                        emptyLabel = "팀장 정보를 확인해 주세요.")
                                    val canManageMember: (GroupDirectoryMember) -> Boolean = { member ->
                                        !busy && controller.writeError == null &&
                                            GroupManagementAction.OrderPermission(member.userId, !member.canStartOrder)
                                                .allowed(group, owner)
                                    }
                                    MemberRoleCard("주문 권한 팀원", sections.orderAuthorized, owner,
                                        emptyLabel = "주문 권한이 있는 팀원이 없어요.",
                                        canManage = canManageMember,
                                        onManage = { managedMemberId = it.userId })
                                    MemberRoleCard("일반 팀원", sections.regular, owner,
                                        emptyLabel = "일반 팀원이 없어요.",
                                        canManage = canManageMember,
                                        onManage = { managedMemberId = it.userId })
                                }
                            }
                            SettingsPage.NAME, SettingsPage.NICKNAME -> {
                                val name = page == SettingsPage.NAME
                                val error = if (name) groupNameError(input) else groupNicknameError(input)
                                val changed = input.trim() != (if (name) group.name else self.nickname.orEmpty())
                                val action = if (name) GroupManagementAction.Rename(input)
                                    else GroupManagementAction.Nickname(input)
                                OutlinedTextField(
                                    value = input,
                                    onValueChange = { input = it; controller.clearWriteError() },
                                    label = { Text(if (name) "그룹 이름" else "내 닉네임") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    enabled = !busy && (!name || leader),
                                    modifier = Modifier.fillMaxWidth(),
                                    supportingText = { if (!name) Text("2~20자") },
                                )
                                if (input.isNotBlank() && error != null) {
                                    Text(error, color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall)
                                }
                                Spacer(Modifier.height(20.dp))
                                Button(onClick = { submit(action) },
                                    enabled = !busy && changed && error == null &&
                                        controller.writeError == null && action.allowed(group, owner),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(14.dp)) {
                                    Text("저장하기")
                                }
                            }
                            SettingsPage.LEAVE -> {
                                SettingsSection("새 팀장을 선택해 주세요")
                                val candidates = others.filter {
                                    GroupManagementAction.DelegateAndLeave(it.userId).allowed(group, owner)
                                }
                                if (candidates.isEmpty()) {
                                    Text("현재 위임 가능한 팀원이 없어요.", color = Muted,
                                        modifier = Modifier.padding(vertical = 16.dp))
                                }
                                candidates.forEach { member ->
                                    Row(
                                        Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(
                                            selected = selected == member.userId, enabled = !busy,
                                            role = Role.RadioButton,
                                            onClick = { selected = member.userId; controller.clearWriteError() },
                                        ),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        GroupAvatar(member.displayName(), member = true)
                                        Text(member.displayName(), Modifier.weight(1f))
                                        RadioButton(selected = selected == member.userId, onClick = null, enabled = !busy)
                                    }
                                    HorizontalDivider(Modifier.padding(start = 52.dp), color = Hairline.copy(alpha = .65f))
                                }
                                val target = candidates.firstOrNull { it.userId == selected }
                                Spacer(Modifier.height(20.dp))
                                Button(
                                    onClick = {
                                        if (target != null) {
                                            confirmation = Confirmation(
                                                GroupManagementAction.DelegateAndLeave(target.userId),
                                                "팀장 권한을 넘기고 탈퇴할까요?",
                                                "${target.displayName()}님이 새 팀장이 되고 나는 그룹에서 탈퇴해요.",
                                                "위임 후 탈퇴",
                                                exits = true, destructive = true,
                                            )
                                        }
                                    },
                                    enabled = !busy && target != null && controller.writeError == null,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(14.dp),
                                ) { Text("위임 후 탈퇴") }
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
            if (page == SettingsPage.MAIN && group != null && self != null) {
                val leader = group.leaderId == owner && self.role == "LEADER"
                val canLeave = if (leader) group.members.any {
                    it.userId != owner && GroupManagementAction.DelegateAndLeave(it.userId).allowed(group, owner)
                } else GroupManagementAction.LeaveMember.allowed(group, owner)
                Column(Modifier.fillMaxWidth().background(Paper).padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (group.status != "CANCELLED" && group.inviteCode.isNotBlank()) {
                        InviteCodePanel(group.inviteCode, enabled = !busy)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically) {
                        TextButton(enabled = !busy && canLeave, onClick = {
                            if (leader) open(SettingsPage.LEAVE)
                            else confirmation = Confirmation(GroupManagementAction.LeaveMember,
                                "그룹에서 탈퇴할까요?", "그룹에서 나가고 내 그룹 장바구니가 삭제돼요.",
                                "탈퇴하기", exits = true, destructive = true)
                        }) { Text("그룹 탈퇴", color = if (canLeave && !busy) MaterialTheme.colorScheme.error else Muted) }
                        if (leader) {
                            Box(Modifier.width(1.dp).height(18.dp).background(Hairline))
                            TextButton(enabled = !busy && GroupManagementAction.Disband.allowed(group, owner), onClick = {
                                confirmation = Confirmation(GroupManagementAction.Disband, "그룹을 삭제할까요?",
                                    if (group.status == "COLLECTING")
                                        "진행 중인 주문 회차와 장바구니가 정리되고 모든 그룹원이 탈퇴 처리돼요."
                                    else "모든 그룹원이 탈퇴 처리돼요. 이 작업은 되돌릴 수 없어요.",
                                    "삭제하기", exits = true, destructive = true)
                            }) { Text("그룹 삭제", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                    if (group.status == "COLLECTING") {
                        Text("주문 회차가 진행 중에는 팀장 위임과 탈퇴를 할 수 없어요.",
                            color = Muted, style = MaterialTheme.typography.bodySmall)
                    } else if (leader && !canLeave && group.members.size == 1) {
                        Text("혼자 있는 그룹은 그룹 삭제를 이용해 주세요.",
                            color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    // Resolve the selected member against the latest server snapshot rather than
    // keeping a stale copy of their role or order permission in the dialog.
    val managedMember = group?.members?.firstOrNull { it.userId == managedMemberId }
    if (page == SettingsPage.MEMBERS && confirmation == null && group != null && managedMember != null &&
        GroupManagementAction.OrderPermission(managedMember.userId, !managedMember.canStartOrder)
            .allowed(group, owner)) {
        val permissionAction = GroupManagementAction.OrderPermission(
            managedMember.userId, !managedMember.canStartOrder)
        val delegateAction = GroupManagementAction.Delegate(managedMember.userId)
        CafeAlertDialog(
            onDismissRequest = { managedMemberId = null },
            title = { Text("${managedMember.displayName()} 관리") },
            text = {
                Column(
                    Modifier.fillMaxWidth()
                        .background(Cream, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                ) {
                    val canChangePermission = !busy && controller.writeError == null &&
                        permissionAction.allowed(group, owner)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .toggleable(value = managedMember.canStartOrder,
                                enabled = canChangePermission, role = Role.Switch, onValueChange = {
                                    confirmation = Confirmation(permissionAction,
                                        if (permissionAction.allowed) "주문 시작 권한을 부여할까요?" else "주문 시작 권한을 해제할까요?",
                                        if (permissionAction.allowed)
                                            "${managedMember.displayName()}님도 그룹 주문을 시작할 수 있어요."
                                        else "${managedMember.displayName()}님의 주문 시작 권한을 해제해요.",
                                        "확인")
                                }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("주문 시작 권한", modifier = Modifier.weight(1f).padding(end = 8.dp),
                            style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                            color = if (canChangePermission) Espresso else Muted)
                        CafeSwitch(
                            checked = managedMember.canStartOrder,
                            onCheckedChange = null,
                            enabled = canChangePermission,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Paper,
                                checkedTrackColor = Walnut,
                                uncheckedThumbColor = Muted,
                                uncheckedTrackColor = Paper,
                                uncheckedBorderColor = Hairline,
                            ),
                        )
                    }
                    HorizontalDivider(color = Hairline.copy(alpha = .65f))
                    val canDelegate = delegateAction.allowed(group, owner)
                    SettingsRow("팀장 위임",
                        detail = if (!canDelegate && group.status == "COLLECTING")
                            "주문 회차가 끝나면 위임할 수 있어요." else null,
                        enabled = !busy && controller.writeError == null && canDelegate,
                        divider = false,
                    ) {
                        managedMemberId = null
                        confirmation = Confirmation(delegateAction, "팀장 권한을 넘길까요?",
                            "${managedMember.displayName()}님이 새 팀장이 되고 나는 팀원으로 남아요.",
                            "위임하기")
                    }
                }
            },
            confirmButton = { CafeDialogButton(onClick = { managedMemberId = null }) { Text("닫기") } },
        )
    }
    confirmation?.let { request ->
        CafeAlertDialog(
            onDismissRequest = { if (!busy) confirmation = null },
            title = { Text(request.title) },
            text = { Text(request.message) },
            confirmButton = {
                CafeDialogButton(
                    destructive = request.destructive,
                    enabled = !busy && group != null && request.action.allowed(group, owner),
                    onClick = {
                        confirmation = null
                        if (request.action is GroupManagementAction.OrderPermission) managedMemberId = null
                        submit(request.action, request.exits)
                    },
                ) { Text(request.button) }
            },
            dismissButton = { CafeDialogButton(primary = false, onClick = { confirmation = null }) { Text("취소") } },
        )
    }
}

/** Compact role sections: permissions are managed only after a leader taps a row. */
@Composable
private fun MemberRoleCard(
    title: String,
    members: List<GroupDirectoryMember>,
    owner: String,
    emptyLabel: String,
    canManage: (GroupDirectoryMember) -> Boolean = { false },
    onManage: (GroupDirectoryMember) -> Unit = {},
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Paper,
        border = androidx.compose.foundation.BorderStroke(1.dp, Hairline),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.labelLarge,
                    color = Espresso, fontWeight = FontWeight.SemiBold)
                Text("${members.size}명", style = MaterialTheme.typography.labelSmall, color = Muted)
            }
            if (members.isEmpty()) {
                Text(emptyLabel, style = MaterialTheme.typography.bodySmall, color = Muted,
                    modifier = Modifier.padding(vertical = 10.dp))
            } else {
                members.forEachIndexed { index, member ->
                    key(member.userId) {
                        val manageable = canManage(member)
                        val clickModifier = if (manageable) Modifier
                            .clickable(role = Role.Button) { onManage(member) }
                            .semantics { contentDescription = "${member.displayName()} 권한 관리" }
                        else Modifier
                        Row(Modifier.fillMaxWidth().then(clickModifier).heightIn(min = 48.dp)
                            .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GroupAvatar(member.displayName(), member = true, avatarSize = 34.dp)
                            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(member.displayName(), style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f, fill = false),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (member.userId == owner) Text("나", color = Muted,
                                    style = MaterialTheme.typography.labelSmall)
                            }
                            if (manageable) GroupChevron()
                        }
                        if (index < members.lastIndex) HorizontalDivider(
                            Modifier.padding(start = 42.dp), color = Hairline.copy(alpha = .55f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(title: String) {
    Text(title, color = Muted, style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun SettingsRow(
    title: String,
    detail: String?,
    enabled: Boolean,
    showArrow: Boolean = true,
    destructive: Boolean = false,
    valueOnRight: Boolean = false,
    divider: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = when {
                !enabled && showArrow -> Muted
                destructive -> MaterialTheme.colorScheme.error
                else -> Espresso
            })
            if (!valueOnRight) detail?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodySmall) }
        }
        if (valueOnRight && detail != null) {
            Text(detail, color = Muted, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        if (showArrow) GroupChevron()
    }
    if (divider) HorizontalDivider(color = Hairline.copy(alpha = .65f))
}

@Composable
private fun InviteCodePanel(code: String, enabled: Boolean) {
    val copyCode = rememberInviteCodeCopier()
    val feedback = LocalCafeFeedback.current
    var result by remember(code) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(result) {
        if (result != null) {
            delay(2500)
            result = null
        }
    }
    Surface(shape = RoundedCornerShape(14.dp), color = Cream, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(when (result) {
                true -> "초대 코드"
                false -> "복사 실패"
                null -> "초대 코드"
            }, color = if (result == false) MaterialTheme.colorScheme.error else Muted,
                style = MaterialTheme.typography.bodyMedium)
            Text(code, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.End)
            IconButton(onClick = {
                result = copyCode(code)
                if (result == true) feedback("초대 코드가 복사되었습니다.")
            }, enabled = enabled,
                modifier = Modifier.size(48.dp).semantics {
                    contentDescription = if (result == true) "초대 코드 복사됨" else "초대 코드 복사"
                }) {
                InviteCopyIcon(result == true)
            }
        }
    }
}
