package com.cafeorder.app.ui.group

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.GroupRoomController
import com.cafeorder.app.model.*
import com.cafeorder.app.ui.components.toWon
import com.cafeorder.app.ui.components.RefreshableContent
import com.cafeorder.app.ui.components.PageLoadingRing
import com.cafeorder.app.ui.components.CafeAlertDialog
import com.cafeorder.app.ui.components.CafeDialogButton
import com.cafeorder.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class CheckoutAction { CONFIRM, CONVERT, CANCEL }

@Composable
internal fun GroupCheckoutPanel(
    room: GroupRoomController,
    sessionId: String,
    state: AppState,
    session: GroupRoomSession?,
    seconds: Long?,
    onBack: () -> Unit,
    onFinished: () -> Unit,
    onConverted: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var review by remember(sessionId) { mutableStateOf<GroupCheckoutSnapshot?>(null) }
    var loading by remember(sessionId) { mutableStateOf(true) }
    var error by remember(sessionId) { mutableStateOf<String?>(null) }
    var retry by remember(sessionId) { mutableStateOf(0) }
    var confirmation by remember(sessionId) { mutableStateOf<CheckoutAction?>(null) }
    var reviewedForAction by remember(sessionId) { mutableStateOf<GroupCheckoutSnapshot?>(null) }
    var submitting by remember(sessionId) { mutableStateOf(false) }
    val active = session?.id == sessionId
    val busy = loading || submitting || room.writing
    val expired = seconds != null && seconds <= 0L
    LaunchedEffect(sessionId, retry, active, session?.confirmedCount, expired, confirmation) {
        if (confirmation != null || submitting || room.writing || room.writeError != null) return@LaunchedEffect
        if (!active) {
            loading = false
            review = null
            return@LaunchedEffect
        }
        loading = true
        error = null
        // Keep the last review visible during a refresh; checkout remains disabled.
        try {
            review = room.loadCheckout(sessionId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            review = null
            error = "전체 주문을 불러오지 못했어요. 다시 확인해 주세요."
        } finally {
            loading = false
        }
    }
    fun reload() {
        scope.launch {
            if (!submitting && !room.writing) {
                if (room.writeError != null || room.snapshot == null) room.refresh()
                retry++
            }
        }
    }
    fun request(action: CheckoutAction, value: GroupCheckoutSnapshot) {
        reviewedForAction = value
        confirmation = action
    }
    val current = review
    val enabled = active && !busy && room.writeError == null && error == null
    RefreshableContent(loading || room.refreshing,
        { if (!busy && confirmation == null && !room.refreshing) reload() },
        Modifier.fillMaxSize().background(Paper)) {
        Column(Modifier.fillMaxSize()) {
            GroupTopBar("전체 주문 확인", onBack = if (submitting || room.writing) null else onBack)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    room.writeError != null -> Column(Modifier.padding(16.dp)) {
                        GroupReadError(room.writeError.orEmpty(), ::reload)
                    }
                    !active -> Column(Modifier.padding(16.dp)) {
                        Text(if (room.snapshot == null) "회차 정보를 다시 확인해 주세요." else "이번 주문 회차가 종료됐어요.", color = Muted)
                        if (room.snapshot == null) TextButton(onClick = ::reload) { Text("다시 확인") }
                    }
                    loading && current == null -> PageLoadingRing(Modifier.align(Alignment.Center))
                    error != null -> Column(Modifier.padding(16.dp)) {
                        GroupReadError(error.orEmpty(), ::reload)
                    }
                    current != null -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            Text(session?.storeName.orEmpty(), fontWeight = FontWeight.SemiBold, color = Espresso)
                            Text(if (expired) "선택 시간 종료" else "선택 완료 ${session?.confirmedCount ?: 0} / ${session?.participantCount ?: 0}명",
                                color = Muted, style = MaterialTheme.typography.labelMedium)
                        }
                        items(current.participants, key = { it.userId }) { member ->
                            Column(Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(14.dp))
                                .padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                    GroupAvatar(member.nickname, member = true, avatarSize = 28.dp)
                                    Text(member.nickname + if (member.userId == room.ownerId) " (나)" else "",
                                        modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyMedium)
                                    Text(when (member.status) {
                                        "DECLINED" -> "거절"
                                        "MENU_CONFIRMED", "PAID" -> "선택 완료"
                                        "JOINED" -> "선택 중"
                                        else -> "미응답"
                                    }, color = Muted, style = MaterialTheme.typography.labelMedium)
                                }
                                if (member.items.isEmpty()) Text("담은 메뉴 없음", color = Muted,
                                    style = MaterialTheme.typography.bodySmall)
                                member.items.forEach { line ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Column(Modifier.weight(1f)) {
                                            Text("${line.menuName} × ${line.quantity}", style = MaterialTheme.typography.bodyMedium)
                                            Text(historyOptionsLabel(line.selectedOptions), color = Muted,
                                                style = MaterialTheme.typography.bodySmall)
                                        }
                                        Text(line.amount.toInt().toWon(), style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (current != null && active) {
                HorizontalDivider(color = Hairline)
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("총 주문 금액", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(current.totalAmount.toWon(), color = Espresso, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium)
                    }
                    if (current.allOthersDeclined) {
                        Text(if (current.canConvert) "팀원들이 모두 거절했어요. 내 메뉴만 주문할까요?"
                            else "팀원들이 모두 거절했어요.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        if (current.canConvert) {
                            Button(onClick = { request(CheckoutAction.CONVERT, current) },
                                enabled = enabled && state.canEditCart && !state.testOrderBusy,
                                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                                Text("내 메뉴만 주문하기")
                            }
                            if (!state.canEditCart || state.testOrderBusy) Text("개인 장바구니 상태를 먼저 확인해 주세요.",
                                color = Muted, style = MaterialTheme.typography.labelSmall)
                        }
                    } else {
                        if (!current.canConfirm) Text("전원 선택 완료 또는 마감 후 주문할 수 있어요.",
                            color = Muted, style = MaterialTheme.typography.bodySmall)
                        if (!state.testOrdersEnabled) Text("현재 실제 결제는 연결되지 않았어요.",
                            color = Muted, style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { request(CheckoutAction.CONFIRM, current) },
                            enabled = enabled && current.canConfirm && state.testOrdersEnabled,
                            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                            Text("테스트 주문 확정")
                        }
                    }
                    if (session?.canCancel == true) TextButton(
                        onClick = { request(CheckoutAction.CANCEL, current) },
                        enabled = enabled, modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) { Text("이번 주문 종료", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    val action = confirmation
    val captured = reviewedForAction
    if (action != null && captured != null) {
        CafeAlertDialog(
            onDismissRequest = { if (!submitting && !room.writing) confirmation = null },
            title = { Text(when (action) {
                CheckoutAction.CONFIRM -> "그룹 주문을 확정할까요?"
                CheckoutAction.CONVERT -> "개인 주문으로 전환할까요?"
                CheckoutAction.CANCEL -> "이번 주문을 종료할까요?"
            }) },
            text = { Text(when (action) {
                CheckoutAction.CONFIRM -> "총 ${captured.totalAmount.toWon()}의 테스트 주문을 접수해요. 확정 후에는 메뉴를 변경할 수 없어요."
                CheckoutAction.CONVERT -> "기존 개인 장바구니가 내 그룹 메뉴로 교체돼요. 이번 회차는 종료되고 개인 장바구니에서 다시 주문할 수 있어요."
                CheckoutAction.CANCEL -> "그룹은 유지하고 이번 주문 회차만 종료해요."
            }) },
            confirmButton = {
                CafeDialogButton(destructive = action == CheckoutAction.CANCEL, enabled = enabled && !submitting && when (action) {
                    CheckoutAction.CONFIRM -> state.testOrdersEnabled && captured.canConfirm
                    CheckoutAction.CONVERT -> state.canEditCart && !state.testOrderBusy && captured.canConvert
                    CheckoutAction.CANCEL -> session?.canCancel == true
                }, onClick = {
                    if (!room.beginCheckoutAction()) return@CafeDialogButton
                    submitting = true
                    scope.launch {
                        try {
                            val done = when (action) {
                                CheckoutAction.CONFIRM -> room.confirmCheckout(captured)
                                CheckoutAction.CONVERT -> room.convertCheckout(captured)
                                CheckoutAction.CANCEL -> room.cancel(sessionId)
                            }
                            confirmation = null
                            if (done) {
                                if (action == CheckoutAction.CONVERT) {
                                    state.refreshCart()
                                    state.showFeedback(if (state.cartReady) "개인 장바구니로 이동되었습니다." else "변경 결과를 다시 확인해 주세요.")
                                    onConverted()
                                } else {
                                    state.showFeedback(if (action == CheckoutAction.CANCEL)
                                        "그룹 주문이 종료되었습니다." else "그룹 주문이 확정되었습니다.")
                                    onFinished()
                                }
                            }
                        } finally {
                            room.endCheckoutAction()
                            submitting = false
                        }
                    }
                }) { Text(if (submitting || room.writing) "처리 중" else "확인") }
            },
            dismissButton = {
                CafeDialogButton(primary = false, enabled = !submitting && !room.writing, onClick = { confirmation = null }) { Text("취소") }
            },
        )
    }
}
