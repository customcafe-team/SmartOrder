package com.cafeorder.app.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cafeorder.app.model.HistoryOrder
import com.cafeorder.app.model.OrderHistory
import com.cafeorder.app.model.OrderHistoryFilter
import com.cafeorder.app.model.progressStage
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.components.OrderProgressSteps
import com.cafeorder.app.ui.components.toWon
import com.cafeorder.app.ui.theme.*

@Composable
fun OrderHistoryScreen(
    userId: String,
    history: OrderHistory,
    onBack: () -> Unit,
    onOpenOrder: (String) -> Unit,
    onRetry: (() -> Unit)? = null,
    refreshing: Boolean = false,
) {
    var filter by remember(userId) { mutableStateOf(OrderHistoryFilter.PERSONAL) }
    val visible = history.forAccount(userId)
    Column(Modifier.fillMaxSize().background(Paper)) {
        ScreenHeader("주문 내역", onBack)
        if (refreshing && visible is OrderHistory.Ready) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OrderHistoryFilter.entries.forEach { option ->
                FilterChip(selected = filter == option, onClick = { filter = option },
                    label = { Text(option.label) }, shape = RoundedCornerShape(8.dp),
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Espresso, selectedLabelColor = Paper))
            }
        }
        HorizontalDivider(color = Hairline)
        if (filter == OrderHistoryFilter.GROUP) {
            HistoryMessage("그룹 주문 내역 연동 준비 중이에요.", "그룹 주문 기능이 연결되면 확인할 수 있어요.")
        } else {
            if (filter == OrderHistoryFilter.ALL) {
                Text("현재는 개인 주문 내역만 제공돼요.", Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            when (visible) {
                OrderHistory.NotConnected -> HistoryMessage("주문 내역 연동 준비 중이에요.", "서버 연동 후 실제 주문 내역을 확인할 수 있어요.")
                OrderHistory.Loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                OrderHistory.Error -> HistoryMessage("주문 내역을 불러오지 못했어요.", "다시 시도해 주세요.", onRetry)
                is OrderHistory.Ready -> {
                    val orders = visible.filtered(userId, filter)
                    if (orders.isEmpty()) {
                        HistoryMessage("주문 내역이 없어요.", "아직 조회할 개인 주문이 없어요.")
                    } else {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(orders, key = { it.id }) { order ->
                                HistoryOrderCard(order) { onOpenOrder(order.id) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.HistoryMessage(title: String, message: String, onRetry: (() -> Unit)? = null) {
    Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Espresso, textAlign = TextAlign.Center)
            Text(message, style = MaterialTheme.typography.bodySmall, color = Muted, textAlign = TextAlign.Center)
            if (onRetry != null) TextButton(onClick = onRetry) { Text("다시 조회") }
        }
    }
}

@Composable
private fun HistoryOrderCard(order: HistoryOrder, onOpen: () -> Unit) {
    OutlinedCard(shape = RoundedCornerShape(8.dp), colors = CardDefaults.outlinedCardColors(containerColor = Paper)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(order.orderedAtLabel, color = Muted, style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(order.storeName, Modifier.weight(1f), color = Espresso, style = MaterialTheme.typography.titleMedium)
                Text(order.statusLabel, color = Walnut, style = MaterialTheme.typography.labelMedium)
            }
            Text("${order.typeLabel} · ${order.pickupLabel}", color = Muted, style = MaterialTheme.typography.bodySmall)
            HorizontalDivider(color = Hairline)
            Text(order.menuSummary, style = MaterialTheme.typography.titleMedium)
            Text("${order.paymentModeLabel} · ${order.paymentStatusLabel}", color = Muted, style = MaterialTheme.typography.bodySmall)
            HistoryField("주문 총액", order.totalAmount?.toWon() ?: "확인 필요")
            HorizontalDivider(color = Hairline)
            TextButton(onClick = onOpen, modifier = Modifier.fillMaxWidth()) { Text("주문 상세 보기") }
        }
    }
}

@Composable
fun OrderDetailScreen(
    userId: String,
    orderId: String,
    history: OrderHistory,
    onBack: () -> Unit,
    onRetry: (() -> Unit)? = null,
    refreshing: Boolean = false,
) {
    val visible = history.forAccount(userId)
    val order = visible.find(userId, orderId)
    Column(Modifier.fillMaxSize().background(Paper)) {
        ScreenHeader("주문 상세", onBack)
        if (refreshing && visible is OrderHistory.Ready) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (visible == OrderHistory.Loading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (visible == OrderHistory.Error) {
            HistoryMessage("주문 정보를 불러오지 못했어요.", "다시 시도해 주세요.", onRetry)
        } else if (order == null) {
            HistoryMessage("주문 정보를 확인할 수 없어요.", "다시 시도하거나 이전 화면으로 돌아가 주세요.", onRetry)
        } else {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OrderProgressTimeline(order)
                HorizontalDivider(color = Hairline)
                Text(order.storeName, style = MaterialTheme.typography.titleLarge, color = Espresso)
                HistoryField("주문 번호", order.id)
                HistoryField("주문 일시", order.orderedAtLabel)
                HistoryField("주문 유형", order.typeLabel)
                HistoryField("이용 방법", order.pickupLabel)
                HorizontalDivider(color = Hairline)
                Text("주문 메뉴", style = MaterialTheme.typography.titleMedium)
                if (order.items.isEmpty()) Text("상세 메뉴 정보 확인 필요", color = Muted)
                order.items.forEach { item ->
                    HistoryField("${item.menuName} × ${item.quantity}", item.lineAmount?.toWon() ?: "금액 확인 필요")
                    if (item.optionLabel.isNotBlank()) Text(item.optionLabel, color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider(color = Hairline)
                Text("요청사항", style = MaterialTheme.typography.titleMedium)
                Text(order.requestNote?.takeIf { it.isNotBlank() } ?: "요청사항 없음", color = Muted)
                HorizontalDivider(color = Hairline)
                HistoryField("결제 방식", order.paymentModeLabel)
                HistoryField("결제 상태", order.paymentStatusLabel)
                HistoryField("주문 총액", order.totalAmount?.toWon() ?: "확인 필요")
                if (order.orderType == "GROUP") Text("주문 총액은 개인 결제액과 다를 수 있어요.", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Compact status stepper; no per-stage timestamps are implied. */
@Composable
private fun OrderProgressTimeline(order: HistoryOrder) {
    val stage = order.progressStage
    Column(
        Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(12.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(order.statusLabel, style = MaterialTheme.typography.titleLarge, color = Espresso)
        if (stage != null) {
            OrderProgressSteps(stage, foreground = Espresso, background = Cream,
                pendingLine = Hairline, pendingText = Muted, allFinished = order.status == "COMPLETED")
        } else {
            // Cancellation/refund or an unverified payment is not a normal progress sequence.
            if (order.status != "CANCELLED" && order.status != "REFUNDED") {
                Text(order.paymentStatusLabel, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun HistoryField(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodyMedium)
        Text(value, Modifier.weight(1f), textAlign = TextAlign.End, color = Espresso, style = MaterialTheme.typography.bodyMedium)
    }
}
