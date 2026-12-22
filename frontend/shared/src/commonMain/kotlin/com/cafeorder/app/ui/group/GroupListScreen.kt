package com.cafeorder.app.ui.group

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.cafeorder.app.GroupDirectoryController
import com.cafeorder.app.ui.components.RefreshableContent
import com.cafeorder.app.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun GroupListScreen(
    controller: GroupDirectoryController,
    onOpenGroup: (String) -> Unit,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(controller) { controller.refresh() }
    val groups = controller.directory?.forAccount(controller.ownerId)
    var actionsExpanded by remember(controller) { mutableStateOf(false) }
    val actionsEnabled = !controller.writing && !controller.refreshing
    LaunchedEffect(actionsEnabled) {
        if (!actionsEnabled) actionsExpanded = false
    }
    Box(Modifier.fillMaxSize()) {
        RefreshableContent(
            refreshing = controller.refreshing,
            onRefresh = { scope.launch { controller.refresh() } },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item { Text("내 그룹", style = MaterialTheme.typography.titleMedium) }
                when {
                    controller.readError != null -> item {
                        GroupReadError(controller.readError.orEmpty()) { scope.launch { controller.refresh() } }
                    }
                    groups == null -> item {
                        if (controller.refreshing) CircularProgressIndicator(Modifier.size(24.dp))
                        else Text("그룹 정보를 확인 중이에요.", color = Muted)
                    }
                    groups.isEmpty() -> item {
                        Text("가입한 그룹이 없어요.", color = Muted)
                    }
                    else -> items(groups, key = { it.id }) { group ->
                        Column {
                            Row(
                                Modifier.fillMaxWidth().clickable(enabled = !controller.refreshing) {
                                    onOpenGroup(group.id)
                                }.padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(44.dp).background(Cream, RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center) {
                                    Text(group.name.take(1), fontWeight = FontWeight.SemiBold)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(group.name, fontWeight = FontWeight.SemiBold)
                                    Text("${group.members.size}명 · ${if (group.leaderId == controller.ownerId) "팀장" else "팀원"}",
                                        style = MaterialTheme.typography.bodySmall, color = Muted)
                                }
                                Text("›", style = MaterialTheme.typography.titleLarge, color = Walnut)
                            }
                            HorizontalDivider(color = Hairline)
                        }
                    }
                }
            }
        }
        Column(
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (actionsExpanded) {
                Button(
                    onClick = { actionsExpanded = false; onCreate() },
                    enabled = actionsEnabled,
                    shape = RoundedCornerShape(24.dp),
                ) { Text("새 그룹 생성") }
                Button(
                    onClick = { actionsExpanded = false; onJoin() },
                    enabled = actionsEnabled,
                    shape = RoundedCornerShape(24.dp),
                ) { Text("그룹 참여") }
            }
            FloatingActionButton(
                onClick = {
                    if (actionsEnabled) actionsExpanded = !actionsExpanded
                },
                modifier = Modifier.size(56.dp).semantics {
                    contentDescription = if (actionsExpanded) "그룹 메뉴 닫기" else "그룹 메뉴 열기"
                },
                shape = CircleShape,
                containerColor = Espresso,
                contentColor = Paper,
            ) {
                Text(if (actionsExpanded) "×" else "+", fontSize = 30.sp, fontWeight = FontWeight.Normal)
            }
        }
    }
}

@Composable
internal fun GroupReadError(message: String, onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onRetry) { Text("다시 확인") }
    }
}
