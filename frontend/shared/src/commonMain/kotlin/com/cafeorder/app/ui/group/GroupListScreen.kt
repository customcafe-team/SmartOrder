package com.cafeorder.app.ui.group

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.cafeorder.app.GroupActivityController
import kotlinx.coroutines.delay
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cafeorder.app.GroupDirectoryController
import com.cafeorder.app.ui.components.RefreshableContent
import com.cafeorder.app.ui.components.PageLoadingRing
import com.cafeorder.app.ui.components.CafeDropdownMenu
import com.cafeorder.app.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun GroupListScreen(
    controller: GroupDirectoryController,
    onOpenGroup: (String) -> Unit,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    pinnedGroupIds: Set<String> = emptySet(),
    activity: GroupActivityController? = null,
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(controller) { controller.refresh() }
    val groups = controller.directory?.forAccount(controller.ownerId)
        ?.sortedByDescending { it.id in pinnedGroupIds }
    val ids = groups.orEmpty().map { it.id }.toSet()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(activity, ids, lifecycle) {
        if (activity != null && ids.isNotEmpty()) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { activity.refresh(ids); delay(20_000) }
        }
    }
    var actionsExpanded by remember(controller) { mutableStateOf(false) }
    val actionsEnabled = !controller.writing && !controller.refreshing
    LaunchedEffect(actionsEnabled) { if (!actionsEnabled) actionsExpanded = false }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("그룹", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f))
            Box {
                GroupIconButton(if (actionsExpanded) GroupGlyph.CLOSE else GroupGlyph.PLUS,
                    if (actionsExpanded) "그룹 메뉴 닫기" else "그룹 추가", enabled = actionsEnabled) {
                    actionsExpanded = !actionsExpanded
                }
                // The original expanding pill actions, now attached to the top-right plus.
                CafeDropdownMenu(expanded = actionsExpanded, onDismissRequest = { actionsExpanded = false },
                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    shadowElevation = 0.dp) {
                    Column(Modifier.padding(horizontal = 8.dp), horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Button(onClick = { actionsExpanded = false; onCreate() },
                            shape = RoundedCornerShape(50), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Walnut, contentColor = Paper),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)) {
                            Text("새 그룹 생성", style = MaterialTheme.typography.labelLarge)
                        }
                        Button(onClick = { actionsExpanded = false; onJoin() },
                            shape = RoundedCornerShape(50), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Walnut, contentColor = Paper),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)) {
                            Text("그룹 참여", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
        RefreshableContent(controller.refreshing, { scope.launch { controller.refresh() } },
            Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when {
                    controller.readError != null -> item {
                        GroupReadError(controller.readError.orEmpty()) { scope.launch { controller.refresh() } }
                    }
                    groups == null -> item {
                        Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                            PageLoadingRing()
                        }
                    }
                    groups.isEmpty() -> item { Text("가입한 그룹이 없어요.", color = Muted) }
                    else -> items(groups, key = { it.id }) { group ->
                        Column {
                            Row(Modifier.fillMaxWidth().clickable(enabled = actionsEnabled) { onOpenGroup(group.id) }
                                .heightIn(min = 66.dp).padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box {
                                    GroupAvatar(group.name)
                                    val count = activity?.unreadCounts?.get(group.id) ?: 0
                                    if (count > 0) {
                                        Box(Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-4).dp)
                                            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                                            .background(MaterialTheme.colorScheme.error, CircleShape)
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                            .semantics { contentDescription = "읽지 않은 주문 활동 ${count}개" },
                                            contentAlignment = Alignment.Center) {
                                            Text(if (count > 99) "99+" else count.toString(),
                                                color = Paper, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                                Text(group.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("· ${group.members.size}명", color = Muted, style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1)
                                val leader = group.leaderId == controller.ownerId
                                Text(if (leader) "팀장" else "팀원", color = Walnut,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.background(Cream, RoundedCornerShape(50))
                                        .padding(horizontal = 9.dp, vertical = 4.dp))
                                if (group.id in pinnedGroupIds) GroupIcon(GroupGlyph.STAR, filled = true)
                            }
                            if (group.id != groups.lastOrNull()?.id)
                                HorizontalDivider(Modifier.padding(start = 58.dp), color = Hairline.copy(alpha = .5f))
                        }
                    }
                }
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
