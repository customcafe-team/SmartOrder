package com.cafeorder.app.ui.group

import androidx.compose.animation.AnimatedVisibility
import com.cafeorder.app.ui.components.RegisterBackPreviewPage
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.cafeorder.app.AppState
import com.cafeorder.app.GroupActivityController
import com.cafeorder.app.GroupDirectoryController
import com.cafeorder.app.GroupRoomController
import com.cafeorder.app.model.*
import com.cafeorder.app.ui.components.RefreshableContent
import com.cafeorder.app.ui.components.PageLoadingRing
import com.cafeorder.app.ui.components.CafeAlertDialog
import com.cafeorder.app.ui.components.CafeDialogButton
import com.cafeorder.app.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
@Composable
fun GroupDetailScreen(
    controller: GroupDirectoryController,
    room: GroupRoomController,
    groupId: String,
    branches: List<Branch>,
    branchesLoading: Boolean,
    location: GeoPoint?,
    catalogState: AppState,
    activity: GroupActivityController?,
    onReloadBranches: suspend () -> Unit,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onOpenPersonalCart: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val group = controller.directory?.forAccount(controller.ownerId)?.firstOrNull { it.id == groupId }
    val snapshot = room.snapshot
    val session = snapshot?.activeSession
    val busy = room.writing || (room.refreshing && snapshot == null)
    val self = group?.members?.firstOrNull { it.userId == room.ownerId }
    val locallyCanStart = group != null && group.status == "WAITING" &&
        (group.leaderId == room.ownerId || self?.canStartOrder == true)
    // Users may configure the UI while the new read RPC is being deployed,
    // but starting a real order requires a fresh positive server permission.
    val showStart = locallyCanStart && session == null && (snapshot == null || snapshot.canStart)

    var startPage by remember { mutableStateOf(false) }
    var cancelDialog by remember { mutableStateOf(false) }
    val selectionSessionId = room.selectionSessionId
    var widgetHeightPx by remember(session?.id) { mutableStateOf(0) }
    val density = LocalDensity.current
    val listState = rememberLazyListState()
    val events = snapshot?.events.orEmpty()
    var lastSeenEvent by remember { mutableStateOf<String?>(null) }
    var seconds by remember(session?.id, session?.deadlineAt) {
        mutableStateOf(session?.remainingSeconds(Clock.System.now()))
    }

    LaunchedEffect(controller, groupId) { controller.refresh() }
    LaunchedEffect(room, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            room.refresh()
            while (true) {
                delay(10_000)
                // Do not keep calling an unavailable RPC or clear an uncertain write automatically.
                if (room.snapshot != null && room.writeError == null && !startPage) room.refresh()
            }
        }
    }
    LaunchedEffect(snapshot?.canStart, session?.id) {
        if (snapshot != null) controller.refresh()
    }
    LaunchedEffect(session?.id, session?.deadlineAt) {
        if (session != null) {
            while (true) {
                seconds = session.remainingSeconds(Clock.System.now())
                delay(1_000)
            }
        }
    }
    val latestEventId = events.lastOrNull()?.id
    LaunchedEffect(snapshot, activity) {
        if (snapshot != null) activity?.observe(snapshot)
    }
    LaunchedEffect(latestEventId, selectionSessionId) {
        if (latestEventId != null && selectionSessionId == null) {
            val previousVisible = listState.layoutInfo.visibleItemsInfo.any { it.key == lastSeenEvent }
            // Only follow new activity if the previous latest entry was still on screen.
            if (lastSeenEvent == null || previousVisible) listState.scrollToItem(events.lastIndex)
            lastSeenEvent = latestEventId
        }
    }
    LaunchedEffect(latestEventId, lifecycle, activity, selectionSessionId) {
        if (latestEventId != null && activity != null && selectionSessionId == null) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            snapshotFlow {
                !listState.canScrollForward &&
                    listState.layoutInfo.visibleItemsInfo.any { it.key == latestEventId }
            }.collect { atLatest ->
                if (atLatest) {
                    room.snapshot?.let(activity::observe)
                    activity.markLatestSeen(groupId, latestEventId)
                }
            }
        }
    }

    LaunchedEffect(showStart, room.writing) {
        if (!showStart && !room.writing) startPage = false
    }
    val editingSessionId = selectionSessionId
    // Restore the original full-screen menu/detail/cart flow, not a chat bottom panel.
    if (editingSessionId != null) {
        key(editingSessionId) {
            GroupSelectionScreen(room, editingSessionId, catalogState, session, seconds,
                onBack = room::closeSelection, onSaved = room::closeSelection)
        }
        return
    }
    val checkoutSessionId = room.checkoutSessionId
    val panelOpen = checkoutSessionId != null
    val previewPage = when {
        panelOpen -> "group-checkout"
        showStart && startPage -> "group-start"
        else -> "group-room"
    }
    RegisterBackPreviewPage(previewPage, if (previewPage != "group-room") "group-room" else null)
    val showWidget = group != null && session != null && !panelOpen
    val widgetTopPadding = if (showWidget) {
        if (widgetHeightPx > 0) with(density) { widgetHeightPx.toDp() } + 8.dp else 116.dp
    } else 0.dp
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val roomHeight = maxHeight
        val panelHeight = roomHeight * .74f
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.fillMaxSize()) {
                    GroupTopBar(group?.name ?: "그룹",
                        onBack = if (room.writing || panelOpen) null else ({ if (startPage) startPage = false else onBack() })) {
                        if (group != null && !room.writing && !panelOpen)
                            GroupIconButton(GroupGlyph.MENU, "그룹 설정", onClick = onSettings)
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        RefreshableContent(room.refreshing || controller.refreshing,
                            { scope.launch { controller.refresh(); room.refresh() } },
                            Modifier.fillMaxSize(), showAutomaticLoading = group == null || snapshot == null) {
                            when {
                                controller.readError != null -> Box(Modifier.fillMaxSize().padding(top = widgetTopPadding).padding(20.dp)) {
                                    GroupReadError(controller.readError.orEmpty()) { scope.launch { controller.refresh(); room.refresh() } }
                                }
                                group == null -> Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                                    if (controller.refreshing) PageLoadingRing()
                                    else Text("그룹을 찾을 수 없어요.", color = Muted)
                                }
                                room.readError != null -> Box(Modifier.fillMaxSize().padding(top = widgetTopPadding).padding(20.dp)) {
                                    if (!startPage) GroupReadError(room.readError.orEmpty()) { scope.launch { room.refresh() } }
                                }
                                snapshot == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    PageLoadingRing()
                                }
                                events.isEmpty() -> Box(Modifier.fillMaxSize().padding(top = widgetTopPadding).padding(28.dp), contentAlignment = Alignment.Center) {
                                    Text(if (session == null) "그룹 주문을 시작하면 여기에 주문 소식이 표시돼요."
                                        else "주문 소식을 기다리고 있어요.",
                                        color = Muted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                                }
                                else -> LazyColumn(
                                    state = listState, modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = 16.dp, end = 16.dp, top = widgetTopPadding + 16.dp, bottom = if (showStart && !startPage) 76.dp else 16.dp,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    itemsIndexed(events, key = { _, event -> event.id }) { index, event ->
                                        val date = historyTimeLabel(event.createdAt).substringBefore(' ')
                                        val previous = events.getOrNull(index - 1)?.let { historyTimeLabel(it.createdAt).substringBefore(' ') }
                                        if (date != previous) {
                                            Text(date, color = Muted, style = MaterialTheme.typography.labelMedium,
                                                modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                                                textAlign = TextAlign.Center)
                                        }
                                        GroupEventBubble(event, room.ownerId)
                                    }
                                }
                            }
                        }
                        if (showWidget && session != null) {
                            GroupSessionBanner(
                                session, seconds,
                                modifier = Modifier.align(Alignment.TopCenter)
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                                    .onSizeChanged { widgetHeightPx = it.height },
                            )
                        }
                        if (showStart && group != null && !startPage) {
                            Button(onClick = { startPage = true }, enabled = !room.writing,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
                                    .widthIn(min = 156.dp).heightIn(min = 40.dp),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(50)) { Text("주문 시작") }
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = !startPage && events.isNotEmpty() && listState.canScrollForward,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                            enter = fadeIn(), exit = fadeOut(),
                        ) {
                            SmallFloatingActionButton(
                                onClick = { scope.launch {
                                    if (events.isNotEmpty()) {
                                        listState.animateScrollToItem(events.lastIndex)
                                        val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()
                                        val remaining = last?.let {
                                            (it.offset + it.size - listState.layoutInfo.viewportEndOffset).coerceAtLeast(0)
                                        } ?: 0
                                        if (remaining > 0) listState.animateScrollBy(remaining.toFloat())
                                    }
                                } },
                                shape = CircleShape,
                                containerColor = Paper, contentColor = Walnut,
                                modifier = Modifier.semantics { contentDescription = "최신 채팅으로 이동" },
                            ) { GroupIcon(GroupGlyph.DOWN) }
                        }
                    }
                }
                if (showStart && startPage) {
                    // Dim only the room, not the editable start panel or bottom navigation.
                    // The scrim intercepts room taps while the start form is open.
                    Box(Modifier.matchParentSize()
                        .background(Espresso.copy(alpha = .24f))
                        .clickable {
                            if (!room.writing) startPage = false
                        }
                        .semantics { contentDescription = "주문 설정 닫기" })
                }
            }
            if (!startPage && !panelOpen) room.writeError?.let {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    GroupReadError(it) { scope.launch { room.refresh(); controller.refresh() } }
                }
            }
            if (checkoutSessionId != null) {
                key(checkoutSessionId) {
                    Surface(
                        Modifier.fillMaxWidth().height(roomHeight * .72f)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(18.dp), color = Paper,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Hairline),
                        shadowElevation = 2.dp,
                    ) {
                        GroupCheckoutPanel(room, checkoutSessionId, catalogState, session, seconds,
                            onBack = room::closeCheckout,
                            onFinished = {
                                room.closeCheckout()
                                scope.launch { controller.refresh() }
                            },
                            onConverted = {
                                room.closeCheckout()
                                onOpenPersonalCart()
                            })
                    }
                }
            } else if (showStart && group != null) {
                AnimatedVisibility(visible = startPage,
                    enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut()) {
                    GroupOrderStartPanel(
                        group = group, ownerId = controller.ownerId, branches = branches,
                        branchesLoading = branchesLoading, busy = room.writing,
                        location = location, recentOrderStoreIds = snapshot?.recentOrderStoreIds.orEmpty(),
                        error = room.writeError ?: room.readError,
                        canSubmit = snapshot?.canStart == true && session == null && room.writeError == null,
                        maxHeight = panelHeight,
                        onReloadBranches = { scope.launch { onReloadBranches() } },
                        onBack = { if (!room.writing) startPage = false },
                        onRetry = { scope.launch { room.refresh(); controller.refresh() } },
                        onStart = { draft -> scope.launch {
                            if (room.start(group, draft)) {
                                catalogState.showFeedback("그룹 주문이 시작되었습니다.")
                                startPage = false
                                controller.refresh()
                            }
                        } },
                    )
                }
            } else if (group != null && session != null) {
                CompactGroupActions(
                    session = session, seconds = seconds,
                    isLeader = group.leaderId == room.ownerId,
                    enabled = !busy && room.writeError == null,
                    onAccept = { scope.launch {
                        if (room.respond(session.id, true)) {
                            catalogState.showFeedback("그룹 주문에 참여했습니다.")
                            room.openSelection(session.id)
                        }
                    } },
                    onDecline = { scope.launch { if (room.respond(session.id, false)) catalogState.showFeedback("주문 참여를 거절했습니다.") } },
                    onSelect = { room.openSelection(session.id) },
                    onCheckout = { room.openCheckout(session.id) },
                    onCancel = { cancelDialog = true },
                )
            }
        }
    }
    if (cancelDialog && session != null) {
        CafeAlertDialog(onDismissRequest = { cancelDialog = false },
            title = { Text("이번 주문을 종료할까요?") },
            text = { Text("그룹은 그대로 유지하고 진행 중인 주문 회차를 취소해요.") },
            confirmButton = {
                CafeDialogButton(destructive = true, enabled = !busy, onClick = {
                    cancelDialog = false
                    scope.launch {
                        if (room.cancel(session.id)) { catalogState.showFeedback("그룹 주문이 종료되었습니다."); controller.refresh() }
                    }
                }) { Text("종료하기") }
            },
            dismissButton = { CafeDialogButton(primary = false, onClick = { cancelDialog = false }) { Text("계속하기") } })
    }
}

@Composable
private fun CompactGroupActions(
    session: GroupRoomSession,
    seconds: Long?,
    isLeader: Boolean,
    enabled: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onSelect: () -> Unit,
    onCheckout: () -> Unit,
    onCancel: () -> Unit,
) {
    val beforeDeadline = (seconds ?: 0L) > 0L
    val canRespond = session.myStatus == "INVITED" && beforeDeadline
    val canSelect = session.myStatus in setOf("JOINED", "MENU_CONFIRMED") && beforeDeadline
    val status = when {
        !beforeDeadline -> "선택 시간이 끝났어요."
        session.myStatus == "DECLINED" -> "이번 주문에 참여하지 않아요."
        session.myStatus in setOf("MENU_CONFIRMED", "PAID") -> "메뉴 선택 완료"
        session.myStatus == "JOINED" -> "주문 참여 완료"
        else -> "그룹 주문 진행 중"
    }
    val compactPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
    HorizontalDivider(color = Hairline.copy(alpha = .65f))
    Column(Modifier.fillMaxWidth().background(Paper).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (canRespond) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = onDecline, enabled = enabled,
                    modifier = Modifier.weight(1f).heightIn(min = 38.dp),
                    shape = RoundedCornerShape(12.dp), contentPadding = compactPadding) {
                    Text("이번 주문 거절", style = MaterialTheme.typography.bodySmall)
                }
                Button(onClick = onAccept, enabled = enabled,
                    modifier = Modifier.weight(1f).heightIn(min = 38.dp),
                    shape = RoundedCornerShape(12.dp), contentPadding = compactPadding) {
                    Text("참여하기", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (canSelect || isLeader) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (canSelect) Button(onClick = onSelect, enabled = enabled,
                    modifier = Modifier.weight(1f).heightIn(min = 38.dp),
                    shape = RoundedCornerShape(12.dp), contentPadding = compactPadding) {
                    Text(if (session.myStatus == "MENU_CONFIRMED") "내 메뉴 수정" else "메뉴 선택하기",
                        style = MaterialTheme.typography.bodySmall)
                }
                if (isLeader) {
                    OutlinedButton(onClick = onCheckout, enabled = enabled,
                        modifier = Modifier.weight(1f).heightIn(min = 38.dp),
                        shape = RoundedCornerShape(12.dp), contentPadding = compactPadding) {
                        Text("전체 주문 확인", style = MaterialTheme.typography.bodySmall)
                    }
                    if (session.canCancel) TextButton(onClick = onCancel, enabled = enabled,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)) {
                        Text("종료", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        } else if (!canRespond) {
            Text(status, color = Muted, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 4.dp))
        }
    }
}

@Composable
private fun GroupSessionBanner(session: GroupRoomSession, seconds: Long?, modifier: Modifier) {
    Surface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = Cream, shadowElevation = 3.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (seconds == 0L) "선택 시간 종료" else "메뉴 선택 중",
                    modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium)
                Text(seconds?.let(::groupRoomCountdown) ?: "—", color = Walnut,
                    style = MaterialTheme.typography.titleMedium)
            }
            Text(session.storeName, color = Muted, style = MaterialTheme.typography.bodySmall)
            Text("${session.confirmedCount}/${session.participantCount}명 선택 완료",
                color = Muted, style = MaterialTheme.typography.bodySmall)
            val fraction = if (session.participantCount > 0)
                session.confirmedCount.toFloat() / session.participantCount else 0f
            LinearProgressIndicator(progress = { fraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(4.dp), color = Walnut, trackColor = Hairline)
        }
    }
}

@Composable
private fun GroupEventBubble(event: GroupRoomEvent, ownerId: String) {
    val system = event.actorUserId == null
    val mine = event.actorUserId == ownerId
    val time = historyTimeLabel(event.createdAt).substringAfter(' ').substringBefore(" (KST)")
    if (system) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Column(Modifier.widthIn(max = 300.dp).background(Cream, RoundedCornerShape(14.dp)).padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(event.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center)
                event.details.forEach {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = Muted, textAlign = TextAlign.Center)
                }
            }
            Text(time, color = Muted, style = MaterialTheme.typography.labelSmall)
        }
    } else {
        val bubbleColor = if (mine) Walnut else Cream
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Top) {
            if (!mine) GroupAvatar(event.actorNickname.orEmpty(), member = true)
            Column(Modifier.weight(1f),
                horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!mine) Text(event.actorNickname.orEmpty(), color = Muted,
                    style = MaterialTheme.typography.labelMedium)
                Row(verticalAlignment = Alignment.Top) {
                    if (!mine) BubbleTail(bubbleColor, mine = false)
                    Column(Modifier.widthIn(max = 264.dp).weight(1f, fill = false)
                        .background(bubbleColor, RoundedCornerShape(
                            topStart = if (mine) 16.dp else 5.dp, topEnd = if (mine) 5.dp else 16.dp,
                            bottomStart = 16.dp, bottomEnd = 16.dp))
                        .padding(horizontal = 13.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(event.title, color = if (mine) Paper else Espresso,
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        if (event.details.isNotEmpty()) {
                            HorizontalDivider(color = if (mine) Paper.copy(alpha = .25f) else Hairline)
                            event.details.forEach {
                                Text(it, style = MaterialTheme.typography.bodySmall,
                                    color = if (mine) Paper.copy(alpha = .90f) else Muted)
                            }
                        }
                    }
                    if (mine) BubbleTail(bubbleColor, mine = true)
                }
                Text(time, color = Muted, style = MaterialTheme.typography.labelSmall)
            }
            if (mine) GroupAvatar(event.actorNickname.orEmpty(), member = true)
        }
    }
}

@Composable
private fun BubbleTail(color: androidx.compose.ui.graphics.Color, mine: Boolean) {
    Canvas(Modifier.padding(top = 7.dp).size(width = 7.dp, height = 11.dp)) {
        drawPath(Path().apply {
            if (mine) {
                moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(0f, size.height)
            } else {
                moveTo(size.width, 0f); lineTo(0f, 0f); lineTo(size.width, size.height)
            }
            close()
        }, color)
    }
}
