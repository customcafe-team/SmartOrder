package com.cafeorder.app.ui.group

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.GroupDirectoryController
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.components.RefreshableContent
import com.cafeorder.app.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun GroupDetailScreen(
    controller: GroupDirectoryController,
    groupId: String,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(controller, groupId) { controller.refresh() }
    val group = controller.directory?.forAccount(controller.ownerId)?.firstOrNull { it.id == groupId }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(group?.name ?: "그룹", onBack)
        RefreshableContent(controller.refreshing, { scope.launch { controller.refresh() } },
            Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    controller.readError != null -> item {
                        GroupReadError(controller.readError.orEmpty()) { scope.launch { controller.refresh() } }
                    }
                    controller.refreshing -> item { CircularProgressIndicator(Modifier.size(24.dp)) }
                    group == null -> item {
                        Text("그룹을 찾을 수 없어요. 가입 여부를 확인해 주세요.", color = Muted)
                    }
                    else -> {
                        item {
                            Text("초대 코드", style = MaterialTheme.typography.labelMedium, color = Muted)
                            SelectionContainer {
                                Text(group.inviteCode, style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold)
                            }
                            Text("코드를 길게 눌러 복사할 수 있어요.", color = Muted,
                                style = MaterialTheme.typography.bodySmall)
                        }
                        item {
                            HorizontalDivider(color = Hairline)
                            Spacer(Modifier.height(12.dp))
                            Text("그룹원 ${group.members.size}명", style = MaterialTheme.typography.titleMedium)
                        }
                        items(group.members, key = { it.userId }) { member ->
                            Column {
                                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(member.nickname?.takeIf { it.isNotBlank() } ?: "닉네임 미설정",
                                        modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                                    if (member.userId == controller.ownerId) Text("나", color = Muted,
                                        modifier = Modifier.padding(end = 12.dp))
                                    Text(if (member.userId == group.leaderId) "팀장" else "팀원", color = Walnut)
                                }
                                HorizontalDivider(color = Hairline)
                            }
                        }
                    }
                }
            }
        }
    }
}
