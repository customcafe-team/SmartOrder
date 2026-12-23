package com.cafeorder.app.ui.notification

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cafeorder.app.model.InboxNotification
import com.cafeorder.app.model.NotificationInbox
import com.cafeorder.app.model.NotificationKind
import com.cafeorder.app.model.kind
import com.cafeorder.app.model.personalOrderTarget
import com.cafeorder.app.model.isGroupNotification
import com.cafeorder.app.model.relativeTimeLabel
import com.cafeorder.app.ui.components.RefreshableContent
import com.cafeorder.app.ui.components.PageLoadingRing
import com.cafeorder.app.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(ExperimentalTime::class)
@Composable
fun NotificationScreen(
    inbox: NotificationInbox,
    onRead: ((String) -> Unit)? = null,
    onReadAll: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    refreshing: Boolean = false,
    writing: Boolean = false,
    notice: String? = null,
    onOpenOrder: ((String) -> Unit)? = null,
    onOpenGroupSession: ((InboxNotification) -> Unit)? = null,
    unreadOnly: Boolean = false,
    onSetUnreadOnly: ((Boolean) -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
) {
    var now by remember { mutableStateOf(Clock.System.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Clock.System.now()
            delay(60_000L)
        }
    }
    RefreshableContent(refreshing, { onRetry?.invoke() }, Modifier.fillMaxSize().background(Paper),
        backgroundLoading = writing) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 0.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (inbox is NotificationInbox.Ready && onSetUnreadOnly != null) {
                    FilterChip(selected = !unreadOnly, onClick = { onSetUnreadOnly(false) },
                        label = { Text("전체") }, modifier = Modifier.heightIn(min = 38.dp),
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Walnut, selectedLabelColor = Paper))
                    Spacer(Modifier.width(6.dp))
                    FilterChip(selected = unreadOnly, onClick = { onSetUnreadOnly(true) },
                        label = { Text("안 읽음 ${inbox.unreadCount}") }, modifier = Modifier.heightIn(min = 38.dp),
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Walnut, selectedLabelColor = Paper))
                }
                Spacer(Modifier.weight(1f))
                if (inbox is NotificationInbox.Ready && inbox.unreadCount > 0 && onReadAll != null)
                    TextButton(onClick = onReadAll, enabled = !writing,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                        Text("모두 읽음", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                if (onOpenSettings != null)
                    TextButton(onClick = onOpenSettings,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                        Text("알림 설정", color = Walnut, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
            }
            if (notice != null) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(notice, Modifier.weight(1f), color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                    if (onRetry != null) TextButton(onClick = onRetry, enabled = !refreshing && !writing) { Text("다시 확인") }
                }
            }
            when (inbox) {
                NotificationInbox.NotConnected -> InboxMessage("알림을 확인할 수 없어요.", "로그인 상태를 확인해 주세요.")
                NotificationInbox.Loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    PageLoadingRing()
                }
                NotificationInbox.Error -> InboxMessage("알림을 불러오지 못했어요.", "다시 시도해 주세요.", onRetry)
                is NotificationInbox.Ready -> {
                    val visible = if (unreadOnly) inbox.items.filterNot { it.isRead } else inbox.items
                    if (visible.isEmpty()) {
                        InboxMessage(if (unreadOnly) "안 읽은 알림이 없어요." else "아직 받은 알림이 없어요.",
                            if (unreadOnly) "전체 알림에서 지난 알림을 볼 수 있어요." else "주문 및 그룹 소식을 여기서 확인하세요.")
                    } else {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(vertical = 6.dp)) {
                            items(visible, key = { it.id }) { item ->
                                NotificationRow(item, now, if (writing) null else onRead,
                                    if (writing) null else onOpenOrder, if (writing) null else onOpenGroupSession)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.InboxMessage(title: String, detail: String, onRetry: (() -> Unit)? = null) {
    Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Espresso, textAlign = TextAlign.Center)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Muted, textAlign = TextAlign.Center)
            if (onRetry != null) TextButton(onClick = onRetry) { Text("다시 조회") }
        }
    }
}

@OptIn(ExperimentalTime::class)
@Composable
private fun NotificationRow(
    item: InboxNotification,
    now: Instant,
    onRead: ((String) -> Unit)?,
    onOpenOrder: ((String) -> Unit)?,
    onOpenGroupSession: ((InboxNotification) -> Unit)?,
) {
    val groupTarget = item.isGroupNotification && onOpenGroupSession != null
    val target = item.personalOrderTarget?.takeIf { onOpenOrder != null }
    val actionLabel = when {
        groupTarget -> "그룹방 열기"
        target != null -> "주문 상세 열기"
        else -> "읽음 처리"
    }
    // The full-width row (including icon, message, time and padding) is the
    // action target. Keep routing and read receipts independent of any visible label.
    val action = if ((!item.isRead && onRead != null) || target != null || groupTarget)
        Modifier.clickable(role = Role.Button, onClickLabel = actionLabel) {
            if (!item.isRead) onRead?.invoke(item.id)
            if (groupTarget) onOpenGroupSession?.invoke(item) else target?.let { onOpenOrder?.invoke(it) }
        }
    else Modifier
    val iconColor = when (item.kind) {
        NotificationKind.ORDER_READY, NotificationKind.GROUP_ALL_READY -> Color(0xFF4A7156)
        NotificationKind.ORDER_CANCELLED, NotificationKind.PAYMENT_REFUNDED -> Color(0xFF9C554A)
        NotificationKind.GROUP_DEADLINE_1M -> Color(0xFF9A692F)
        else -> Walnut
    }
    Row(
        Modifier.fillMaxWidth().then(action).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(42.dp).background(iconColor.copy(alpha = .11f), RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center) {
            Text(item.kind.symbol, color = iconColor, style = MaterialTheme.typography.titleLarge)
            if (!item.isRead) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(7.dp)
                .background(Walnut, CircleShape).semantics { contentDescription = "읽지 않음" })
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(item.title.ifBlank { item.kind.label }, Modifier.weight(1f), color = Espresso,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (item.isRead) FontWeight.Medium else FontWeight.SemiBold)
                Text(item.relativeTimeLabel(now), color = Muted, style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.End, modifier = Modifier.widthIn(max = 99.dp))
            }
            if (item.message.isNotBlank()) Text(item.message, style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
    }
}
