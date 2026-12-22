package com.cafeorder.app.ui.group

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cafeorder.app.GroupDirectoryController
import com.cafeorder.app.model.groupInviteCodeError
import com.cafeorder.app.model.groupNameError
import com.cafeorder.app.model.groupNicknameError
import com.cafeorder.app.ui.components.ScreenHeader
import kotlinx.coroutines.launch

@Composable
fun GroupMembershipFormScreen(
    controller: GroupDirectoryController,
    creating: Boolean,
    initialNickname: String,
    onBack: () -> Unit,
    onSuccess: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var nameOrCode by remember { mutableStateOf("") }
    var nickname by remember { mutableStateOf(initialNickname) }
    var attempted by remember { mutableStateOf(false) }
    LaunchedEffect(controller) { controller.clearWriteError() }
    val firstError = if (creating) groupNameError(nameOrCode) else groupInviteCodeError(nameOrCode)
    val nicknameError = groupNicknameError(nickname)
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(if (creating) "그룹 만들기" else "초대 코드 참여",
            onBack = if (controller.writing) null else onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = nameOrCode,
                onValueChange = { nameOrCode = it; controller.clearWriteError() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(if (creating) "그룹 이름" else "초대 코드") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                enabled = !controller.writing,
                isError = attempted && firstError != null,
                supportingText = { if (attempted && firstError != null) Text(firstError) },
            )
            OutlinedTextField(
                value = nickname,
                onValueChange = { nickname = it; controller.clearWriteError() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("그룹 내 닉네임") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                enabled = !controller.writing,
                isError = attempted && nicknameError != null,
                supportingText = { Text(if (attempted && nicknameError != null) nicknameError else "2~20자") },
            )
            controller.writeError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Button(
            onClick = {
                attempted = true
                if (firstError == null && nicknameError == null) {
                    scope.launch {
                        val id = if (creating) controller.create(nameOrCode, nickname)
                            else controller.join(nameOrCode, nickname)
                        if (id != null) onSuccess(id)
                    }
                }
            },
            enabled = !controller.writing && !controller.refreshing && controller.writeError == null,
            modifier = Modifier.fillMaxWidth().padding(20.dp).heightIn(min = 48.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Text(if (controller.writing) "처리 중…" else if (creating) "그룹 만들기" else "참여하기")
        }
    }
}
