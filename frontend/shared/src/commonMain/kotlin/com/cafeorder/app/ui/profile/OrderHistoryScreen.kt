package com.cafeorder.app.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.model.HistoryOrder
import com.cafeorder.app.model.PersonalReorderPlan
import com.cafeorder.app.model.PersonalReorderResult
import com.cafeorder.app.model.canReorderPersonal
import com.cafeorder.app.ui.components.CafeAlertDialog
import com.cafeorder.app.ui.components.CafeDialogButton
import kotlinx.coroutines.launch
import com.cafeorder.app.model.GroupHistoryStatus
import com.cafeorder.app.model.OrderHistory
import com.cafeorder.app.model.OrderHistoryFilter
import com.cafeorder.app.model.progressStage
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.components.RefreshableContent
import com.cafeorder.app.ui.components.OrderProgressSteps
import com.cafeorder.app.ui.components.toWon
import com.cafeorder.app.ui.components.PageLoadingRing
import com.cafeorder.app.ui.theme.*

@Composable
fun OrderHistoryScreen(
    userId: String,
    history: OrderHistory,
    onBack: () -> Unit,
    onOpenOrder: (String) -> Unit,
    onRetry: (() -> Unit)? = null,
    refreshing: Boolean = false,
    filter: OrderHistoryFilter = OrderHistoryFilter.ALL,
    onFilterChange: (OrderHistoryFilter) -> Unit,
) {
    val visible = history.forAccount(userId)
    RefreshableContent(refreshing, { onRetry?.invoke() }, Modifier.fillMaxSize().background(Paper)) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("주문 내역", onBack)
            Row(Modifier.fillMaxWidth().padding(horizontal = CardListGutter, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OrderHistoryFilter.entries.forEach { option ->
                    FilterChip(selected = filter == option, onClick = { onFilterChange(option) },
                        label = { Text(option.label) }, shape = RoundedCornerShape(16.dp),
                        colors = FilterChipDefaults.filterChipColors(containerColor = Paper,
                            selectedContainerColor = Walnut, selectedLabelColor = Paper))
                }
            }
            when (visible) {
                OrderHistory.NotConnected -> HistoryMessage("주문 내역을 확인할 수 없어요.", "로그인 상태를 확인해 주세요.")
                OrderHistory.Loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    PageLoadingRing()
                }
                OrderHistory.Error -> HistoryMessage("주문 내역을 불러오지 못했어요.", "다시 시도해 주세요.", onRetry)
                is OrderHistory.Ready -> {
                    val groupBlocked = visible.groupStatus == GroupHistoryStatus.NOT_CONNECTED ||
                        visible.groupStatus == GroupHistoryStatus.ERROR
                    val groupNotice = visible.groupStatus != GroupHistoryStatus.AVAILABLE
                    val groupMessage = when (visible.groupStatus) {
                        GroupHistoryStatus.NOT_CONNECTED -> "그룹 주문 내역 연동을 기다리고 있어요."
                        GroupHistoryStatus.ERROR -> "그룹 주문 내역을 불러오지 못했어요."
                        GroupHistoryStatus.PARTIAL -> "일부 이전 그룹 주문은 상세 기록을 확인할 수 없어요."
                        GroupHistoryStatus.AVAILABLE -> ""
                    }
                    val orders = visible.filtered(userId, filter)
                    if (filter == OrderHistoryFilter.GROUP && groupBlocked) {
                        HistoryMessage(groupMessage, "개인 주문 내역은 별도로 확인할 수 있어요.", onRetry)
                    } else if (orders.isEmpty()) {
                        if (filter != OrderHistoryFilter.PERSONAL && groupNotice) {
                            HistoryMessage(groupMessage, "현재 확인 가능한 주문 내역은 없어요.", onRetry)
                        } else {
                            HistoryMessage("주문 내역이 없어요.", when (filter) {
                                OrderHistoryFilter.ALL -> "주문하면 이곳에 내역이 표시돼요."
                                OrderHistoryFilter.PERSONAL -> "아직 개인 주문 내역이 없어요."
                                OrderHistoryFilter.GROUP -> "아직 그룹 주문 내역이 없어요."
                            })
                        }
                    } else {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = CardListGutter, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (filter != OrderHistoryFilter.PERSONAL && groupNotice) {
                                item(key = "group-history-notice") {
                                    Text(groupMessage, Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(10.dp)).padding(12.dp),
                                        style = MaterialTheme.typography.bodySmall, color = Walnut)
                                }
                            }
                            orders.groupBy { it.dateLabel }.forEach { (date, dayOrders) ->
                                item(key = "history-date:$date") {
                                    Text(date, Modifier.padding(top = 8.dp, bottom = 2.dp),
                                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Muted)
                                }
                                items(dayOrders, key = { "history-order:${it.id}" }) { order ->
                                    HistoryOrderCard(order) { onOpenOrder(order.id) }
                                }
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
    OutlinedCard(onClick = onOpen, shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Hairline), colors = CardDefaults.outlinedCardColors(containerColor = Paper)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(order.typeLabel, Modifier.background(Cream, RoundedCornerShape(8.dp)).padding(horizontal = 7.dp, vertical = 3.dp),
                    color = Walnut, style = MaterialTheme.typography.labelSmall)
                if (order.clockLabel.isNotEmpty()) Text(order.clockLabel, color = Muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.weight(1f))
                Text(order.statusLabel, color = order.statusColor(), style = MaterialTheme.typography.labelMedium)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(order.storeName, Modifier.weight(1f), color = Espresso, style = MaterialTheme.typography.titleMedium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("›", color = Walnut, style = MaterialTheme.typography.titleLarge)
            }
            order.groupName?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Text(order.menuSummary, color = Espresso, style = MaterialTheme.typography.bodyMedium, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (order.isGroupOrder) "내 메뉴 금액" else order.pickupLabel,
                    Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall)
                Text((if (order.isGroupOrder) order.myItemsAmount else order.totalAmount)?.toWon() ?: "확인 필요",
                    color = Espresso, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
fun OrderDetailScreen(
    userId: String,
    orderId: String,
    history: OrderHistory,
    onBack: () -> Unit,
    state: AppState,
    onOpenCart: () -> Unit,
    onRetry: (() -> Unit)? = null,
    refreshing: Boolean = false,
) {
    val visible = history.forAccount(userId)
    val order = visible.find(userId, orderId)
    val scope = rememberCoroutineScope()
    var reviewed by remember(state, orderId) { mutableStateOf<PersonalReorderPlan?>(null) }
    var reviewNotice by remember(state, orderId) { mutableStateOf<String?>(null) }
    var reorderBusy by remember(state, orderId) { mutableStateOf(false) }
    RefreshableContent(refreshing || reorderBusy, { if (!reorderBusy) onRetry?.invoke() }, Modifier.fillMaxSize().background(Paper)) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("주문 상세", if (reorderBusy) null else onBack)
            if (visible == OrderHistory.Loading) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { PageLoadingRing() }
            } else if (visible == OrderHistory.Error) {
                HistoryMessage("주문 정보를 불러오지 못했어요.", "다시 시도해 주세요.", onRetry)
            } else if (order == null) {
                val message = if (visible is OrderHistory.Ready && visible.groupStatus != GroupHistoryStatus.AVAILABLE)
                    "그룹 주문 조회를 완료하지 못했어요. 다시 시도해 주세요." else "다시 시도하거나 이전 화면으로 돌아가 주세요."
                HistoryMessage("주문 정보를 확인할 수 없어요.", message, onRetry)
            } else {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OrderProgressTimeline(order)
                    Text(order.storeName, style = MaterialTheme.typography.titleLarge, color = Espresso)
                    order.groupName?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodyMedium) }
                    HistoryField("주문 번호", order.id)
                    HistoryField("주문 일시", order.orderedAtLabel)
                    HistoryField("주문 유형", order.typeLabel)
                    if (!order.isGroupOrder || order.pickupMode.isNotBlank()) HistoryField("이용 방법", order.pickupLabel)
                    HorizontalDivider(color = Hairline)
                    Text(if (order.isGroupOrder) "내가 주문한 메뉴" else "주문 메뉴", style = MaterialTheme.typography.titleMedium)
                    if (order.items.isEmpty()) Text(
                        if (order.isGroupOrder && order.isGroupPayer) "내가 선택한 메뉴가 없어요." else "상세 메뉴 정보 확인 필요",
                        color = Muted)
                    order.items.forEach { item ->
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("${item.menuName} × ${item.quantity}", Modifier.weight(1f), color = Espresso,
                                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(item.lineAmount?.toWon() ?: "금액 확인 필요", color = Espresso)
                            }
                            if (item.optionLabel.isNotBlank()) Text(item.optionLabel, color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (!order.isGroupOrder || !order.requestNote.isNullOrBlank()) {
                        HorizontalDivider(color = Hairline)
                        Text("요청사항", style = MaterialTheme.typography.titleMedium)
                        Text(order.requestNote?.takeIf { it.isNotBlank() } ?: "요청사항 없음", color = Muted)
                    }
                    HorizontalDivider(color = Hairline)
                    Column(Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(14.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("결제 정보", style = MaterialTheme.typography.titleMedium, color = Espresso)
                        HistoryField("결제 방식", order.paymentModeLabel)
                        HistoryField(if (order.isGroupOrder) "그룹 결제 상태" else "결제 상태", order.paymentStatusLabel)
                        if (order.isGroupOrder) {
                            HistoryField("내 메뉴 금액", order.myItemsAmount?.toWon() ?: "확인 필요")
                            HistoryField("그룹 주문 총액", order.totalAmount?.toWon() ?: "확인 필요")
                            Text("내 메뉴 금액은 실제 개인 결제액과 다를 수 있어요.",
                                color = Muted, style = MaterialTheme.typography.bodySmall)
                        } else {
                            HistoryField("주문 총액", order.totalAmount?.toWon() ?: "확인 필요")
                        }
                    }
                }
                if (order.canReorderPersonal && state.hasRemoteCart) {
                    HorizontalDivider(color = Hairline)
                    Button(
                        onClick = {
                            if (!reorderBusy) {
                                reorderBusy = true
                                scope.launch {
                                    try {
                                        reviewNotice = null
                                        val plan = state.preparePersonalReorder(order)
                                        if (plan != null) reviewed = plan
                                        else state.showFeedback("현재 매장과 장바구니 정보를 확인해 주세요.")
                                    } finally { reorderBusy = false }
                                }
                            }
                        },
                        enabled = !reorderBusy && !refreshing && state.canPreparePersonalReorder,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).heightIn(min = 46.dp),
                        shape = RoundedCornerShape(8.dp),
                    ) { Text("다시 담기") }
                }
            }
        }
    }
    val plan = reviewed
    if (plan != null && order != null) {
        PersonalReorderDialog(
            plan = plan, notice = reviewNotice, busy = reorderBusy,
            canConfirm = state.canPreparePersonalReorder && order.canReorderPersonal && !refreshing,
            onDismiss = { if (!reorderBusy) reviewed = null },
            onConfirm = {
                if (!reorderBusy && plan.availableLines.isNotEmpty()) {
                    reorderBusy = true
                    scope.launch {
                        try {
                            when (val result = state.confirmPersonalReorder(order, plan)) {
                                is PersonalReorderResult.Added -> {
                                    reviewed = null
                                    state.showFeedback(if (result.skipped > 0)
                                        "가능한 메뉴 ${result.quantity}개가 장바구니에 추가되었습니다."
                                        else "장바구니에 추가되었습니다.")
                                    onOpenCart()
                                }
                                is PersonalReorderResult.Changed -> {
                                    reviewed = result.plan
                                    reviewNotice = "매장 또는 메뉴 정보가 변경되었어요. 다시 확인해 주세요."
                                }
                                is PersonalReorderResult.Failed -> {
                                    if (result.mayHaveChangedCart) {
                                        reviewed = null
                                        state.showFeedback(result.message)
                                        onOpenCart()
                                    } else reviewNotice = result.message
                                }
                            }
                        } finally { reorderBusy = false }
                    }
                }
            },
        )
    }
}

@Composable
private fun PersonalReorderDialog(
    plan: PersonalReorderPlan,
    notice: String?,
    busy: Boolean,
    canConfirm: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val available = plan.availableLines
    CafeAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("이전 주문 다시 담기") },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("현재 주문 매장", color = Muted, style = MaterialTheme.typography.labelSmall)
                Text(plan.storeName, color = Espresso, style = MaterialTheme.typography.titleMedium)
                notice?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (available.isNotEmpty()) {
                    HorizontalDivider(color = Hairline)
                    Text("담을 메뉴", color = Espresso, style = MaterialTheme.typography.titleMedium)
                    available.forEach { line ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("${line.menuName} × ${line.quantity}", Modifier.weight(1f), color = Espresso,
                                    style = MaterialTheme.typography.bodyMedium)
                                Text(line.lineAmount?.toWon().orEmpty(), color = Espresso, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (line.optionLabel.isNotBlank())
                                Text(line.optionLabel, style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("추가 금액 (현재 가격)", Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall)
                        Text(plan.totalAmount.toWon(), color = Walnut, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (plan.unavailableLines.isNotEmpty()) {
                    HorizontalDivider(color = Hairline)
                    Text("담을 수 없는 메뉴", color = Danger, style = MaterialTheme.typography.titleMedium)
                    plan.unavailableLines.forEach { line ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${line.menuName} × ${line.quantity}", color = Espresso)
                            Text(line.unavailableReason.orEmpty(), color = Danger, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text(if (available.isEmpty()) "현재 담을 수 있는 메뉴가 없어요."
                        else "위 메뉴는 제외하고 나머지 메뉴만 담아요.", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
        },
        confirmButton = {
            if (available.isEmpty()) CafeDialogButton(onClick = onDismiss, enabled = !busy) { Text("확인") }
            else CafeDialogButton(onClick = onConfirm, enabled = !busy && canConfirm) {
                Text(if (busy) "담는 중…" else if (plan.unavailableLines.isEmpty()) "장바구니 담기" else "가능한 메뉴 담기")
            }
        },
        dismissButton = if (available.isEmpty()) null else ({
            CafeDialogButton(primary = false, onClick = onDismiss, enabled = !busy) { Text("취소") }
        }),
    )
}

/** Use the same semantic colors in history cards and the order detail header. */
private fun HistoryOrder.statusColor() = when (status) {
    "PENDING_PAYMENT" -> if (paymentStatus == "PENDING") Muted else Danger
    "EXPIRED", "CANCELLED" -> Danger
    else -> Walnut
}

/** Compact status stepper; no per-stage timestamps are implied. */
@Composable
private fun OrderProgressTimeline(order: HistoryOrder) {
    val stage = order.progressStage
    Column(
        Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(12.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(order.statusLabel, style = MaterialTheme.typography.titleLarge, color = order.statusColor())
        if (stage != null) {
            OrderProgressSteps(stage, foreground = Walnut, background = Cream,
                pendingLine = Hairline, pendingText = Muted, allFinished = order.status == "COMPLETED")
        } else {
            // Cancellation/refund or an unverified payment is not a normal progress sequence.
            if (order.status != "CANCELLED" && order.status != "REFUNDED" &&
                order.statusLabel != order.paymentStatusLabel) {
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
