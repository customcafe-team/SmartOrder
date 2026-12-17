package com.cafeorder.app.ui.notification

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cafeorder.app.model.InboxNotification
import com.cafeorder.app.model.NotificationInbox
import com.cafeorder.app.ui.theme.*

@Composable
fun NotificationScreen(
    inbox: NotificationInbox,
    onRead: ((String) -> Unit)? = null,
    onReadAll: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
) {
    Column(Modifier.fillMaxSize().background(Paper)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("알림", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = Espresso)
            if (inbox is NotificationInbox.Ready && inbox.unreadCount > 0 && onReadAll != null) {
                TextButton(onClick = onReadAll) { Text("모두 읽음") }
            }
        }
        HorizontalDivider(color = Hairline)
        when (inbox) {
            NotificationInbox.NotConnected -> InboxMessage(
                "알림 기능 연동 준비 중이에요.",
                "주문 및 그룹 알림은 서버 연동 후 확인할 수 있어요.",
            )
            NotificationInbox.Loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            NotificationInbox.Error -> InboxMessage(
                "알림을 불러오지 못했어요.",
                "인터넷 연결을 확인해 주세요.",
                onRetry,
            )
            is NotificationInbox.Ready -> {
                if (inbox.items.isEmpty()) {
                    InboxMessage("아직 받은 알림이 없어요.", "주문 및 그룹 소식을 여기서 확인하세요.")
                } else {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                        items(inbox.items, key = { it.id }) { item ->
                            NotificationRow(item, onRead)
                            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = Hairline)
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

@Composable
private fun NotificationRow(item: InboxNotification, onRead: ((String) -> Unit)?) {
    val action = if (!item.isRead && onRead != null) Modifier.clickable { onRead(item.id) } else Modifier
    Row(
        Modifier.fillMaxWidth().background(if (item.isRead) Paper else Cream).then(action)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(item.title, color = Espresso, fontWeight = if (item.isRead) FontWeight.Normal else FontWeight.SemiBold)
            Text(item.message, style = MaterialTheme.typography.bodyMedium, color = Muted)
            Text(item.timeLabel, style = MaterialTheme.typography.bodySmall, color = Muted)
            if (!item.isRead) Text("읽지 않음", style = MaterialTheme.typography.labelSmall, color = Walnut)
        }
        if (!item.isRead) {
            Box(Modifier.padding(top = 6.dp).size(8.dp).background(Walnut, CircleShape))
        }
    }
}
