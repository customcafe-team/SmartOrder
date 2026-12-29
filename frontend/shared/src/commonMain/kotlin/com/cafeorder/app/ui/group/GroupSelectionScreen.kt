package com.cafeorder.app.ui.group

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.GroupRoomController
import com.cafeorder.app.model.*
import com.cafeorder.app.ui.components.*
import com.cafeorder.app.ui.main.CartMenuRow
import com.cafeorder.app.ui.menu.MenuDetailScreen
import com.cafeorder.app.ui.components.LoadingRingOverlay
import com.cafeorder.app.ui.components.CafeAlertDialog
import com.cafeorder.app.ui.components.CafeDialogButton
import com.cafeorder.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Group-only draft. Menu UI is shared with personal orders, but no personal-cart
 * read/write functions are used here. Only "메뉴 선택 완료" persists this draft.
 */
@Composable
internal fun GroupSelectionScreen(
    room: GroupRoomController,
    sessionId: String,
    state: AppState,
    session: GroupRoomSession?,
    seconds: Long?,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var selection by remember(sessionId) { mutableStateOf<GroupSelectionSnapshot?>(null) }
    var draft by remember(sessionId) { mutableStateOf<List<ConfiguredCartItem>>(emptyList()) }
    var initialDraft by remember(sessionId) { mutableStateOf(emptyList<ConfiguredCartItem>().groupSelectionJson()) }
    var categoryId by remember(sessionId) { mutableStateOf<String?>(null) }
    var detailId by remember(sessionId) { mutableStateOf<String?>(null) }
    var showCart by remember(sessionId) { mutableStateOf(false) }
    var direction by remember(sessionId) { mutableStateOf(PageMotionDirection.FORWARD) }
    var loading by remember(sessionId) { mutableStateOf(true) }
    var retry by remember(sessionId) { mutableStateOf(0) }
    var readError by remember(sessionId) { mutableStateOf<String?>(null) }
    var draftError by remember(sessionId) { mutableStateOf<String?>(null) }
    var pendingDelete by remember(sessionId) { mutableStateOf<ConfiguredCartItem?>(null) }
    var discard by remember(sessionId) { mutableStateOf(false) }

    val busy = loading || room.writing
    val editable = session != null && session.id == sessionId && session.myStatus in setOf("JOINED", "MENU_CONFIRMED") &&
        (seconds ?: 0L) > 0L
    val ready = selection != null && !loading && readError == null && room.writeError == null
    val canChange = editable && ready && !busy
    val changed = draft.groupSelectionJson() != initialDraft

    LaunchedEffect(sessionId, retry) {
        loading = true
        readError = null
        draftError = null
        try {
            if (room.writeError != null || room.readError != null) room.refresh()
            val loaded = room.loadSelection(sessionId)
            state.loadMenus()
            if (state.isLoadingMenus) snapshotFlow { state.isLoadingMenus }.first { !it }
            check(state.menuLoadError == null)
            selection = loaded
            draft = loaded.resolveDraft(state.menus)
            initialDraft = draft.groupSelectionJson()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            readError = "그룹 메뉴 정보를 불러오지 못했어요. 다시 확인해 주세요."
        } finally {
            loading = false
        }
    }

    fun back() {
        if (busy) return
        direction = PageMotionDirection.BACK
        when {
            detailId != null -> { detailId = null; draftError = null }
            showCart -> showCart = false
            changed -> discard = true
            else -> onBack()
        }
    }

    fun reload() {
        if (!busy) {
            detailId = null
            retry += 1
        }
    }

    fun change(next: List<ConfiguredCartItem>): Boolean {
        if (!canChange) return false
        val current = selection ?: return false
        val problem = groupSelectionError(next, current, requireItems = false)
        if (problem != null) {
            draftError = problem
            return false
        }
        draft = next
        draftError = null
        return true
    }

    fun remove(line: ConfiguredCartItem) {
        if (!canChange) return
        // Allow removing a broken/unknown menu even if some other row is also invalid.
        draft = draft.filterNot { it.key == line.key }
        draftError = null
    }

    val current = selection
    val branchMenus = current?.let { data ->
        state.menus.filter { it.storeId == data.storeId && it.visibleInCatalog }
    }.orEmpty()
    val detail = branchMenus.firstOrNull { it.id == detailId }
    val currentPage = Triple(sessionId, detail?.id, showCart)
    val previousPage = when {
        detail != null -> Triple(sessionId, null, showCart)
        showCart -> Triple(sessionId, null, false)
        !changed -> "group-room"
        else -> "confirm-discard" // Back asks for confirmation; it does not leave the draft yet.
    }
    RegisterBackPreviewPage(currentPage, previousPage)

    PageMotion(detailId ?: if (showCart) "group-cart" else "group-menu", direction, Modifier.fillMaxSize(),
        retainPageState = true, stateOwner = sessionId) {
        if (detail != null && current != null) {
            val leftByStock = detail.stockQuantity?.toLong()?.minus(draft.filter { it.menu.id == detail.id }.groupQuantity())
                ?: MAX_CART_QUANTITY.toLong()
            val leftByLimit = current.maxItems?.toLong()?.minus(draft.groupQuantity()) ?: MAX_CART_QUANTITY.toLong()
            val available = minOf(leftByStock, leftByLimit, MAX_CART_QUANTITY.toLong()).coerceAtLeast(0).toInt()
            MenuDetailScreen(
                menu = detail,
                isFavorite = state.isMenuFavorite(detail.id),
                syncLoading = state.favoritesBusy,
                onToggleFavorite = { state.toggleMenuFavorite(detail.id) },
                onBack = ::back,
                onConfirm = { options, quantity ->
                    val added = change(draft.groupAdd(detail, options, quantity))
                    if (added) {
                        state.showFeedback("그룹 장바구니에 추가되었습니다.")
                        direction = PageMotionDirection.BACK
                        detailId = null
                    }
                    added
                },
                orderingEnabled = canChange && available > 0,
                availableQuantity = available,
                confirmFailureMessage = { draftError },
                orderingBlockReason = when {
                    current.maxItems != null && leftByLimit <= 0L ->
                        "선택 가능한 메뉴 수를 초과해 담을 수 없습니다. (현재 ${draft.groupQuantity()}개/${current.maxItems}개)"
                    !editable -> "메뉴 선택 시간이 끝났거나 회차가 종료되었어요."
                    leftByStock <= 0L -> "이 메뉴의 남은 재고가 부족해요."
                    !ready -> "메뉴 정보를 다시 확인해 주세요."
                    else -> null
                },
            )
        } else {
            Box(Modifier.fillMaxSize().background(Paper)) {
            Column(Modifier.fillMaxSize()) {
                GroupTopBar(if (showCart) "그룹 장바구니" else "그룹 메뉴 선택", onBack = if (busy) null else ::back)
                if (readError != null) {
                    Box(Modifier.weight(1f).fillMaxWidth().padding(20.dp)) {
                        GroupReadError(readError.orEmpty(), ::reload)
                    }
                } else if (current == null) {
                    Spacer(Modifier.weight(1f))
                } else {
                    GroupSelectionSummary(
                        storeName = state.branches.firstOrNull { it.id == current.storeId }?.name
                            ?: session?.storeName.orEmpty(),
                        selection = current, lines = draft,
                        seconds = if (session?.id == sessionId) seconds else null,
                    )
                    if (!editable) Text("주문 선택 시간이 끝났거나 회차가 종료됐어요.",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        color = Muted, style = MaterialTheme.typography.bodySmall)
                    room.writeError?.let {
                        Column(Modifier.padding(horizontal = 16.dp)) {
                            GroupReadError(it, ::reload)
                        }
                    }
                    if (showCart) {
                        if (draft.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("아직 담은 메뉴가 없어요.", color = Muted, style = MaterialTheme.typography.bodyMedium)
                        } else LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp)) {
                            items(draft, key = { it.key }) { line ->
                                val increased = draft.map {
                                    if (it.key == line.key) it.copy(quantity = it.quantity + 1) else it
                                }
                                CartMenuRow(line, storeLabel = null, removeEligible = canChange,
                                    addEligible = canChange && groupSelectionError(increased, current, requireItems = false) == null,
                                    busy = room.writing, onRemove = {
                                        if (line.quantity <= 1) pendingDelete = line
                                        else if (canChange) {
                                            // Reducing a quantity must remain possible when the saved cart is over its limit.
                                            draft = draft.map { if (it.key == line.key) it.copy(quantity = it.quantity - 1) else it }
                                            draftError = null
                                        }
                                    },
                                    onAdd = { change(increased) }, onDelete = { pendingDelete = line })
                            }
                        }
                    } else {
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                GroupCategoryChip("전체", categoryId == null) { categoryId = null }
                            }
                            items(state.categories.filter { category -> branchMenus.any { it.categoryId == category.id } },
                                key = { it.id }) { category ->
                                GroupCategoryChip(category.name, categoryId == category.id) { categoryId = category.id }
                            }
                        }
                        HorizontalDivider(color = Hairline)
                        val visible = branchMenus.filter { categoryId == null || it.categoryId == categoryId }
                        if (visible.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("주문할 수 있는 메뉴가 없어요.", color = Muted)
                        } else LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp)) {
                            items(visible, key = { it.id }) { menu ->
                                val open = { direction = PageMotionDirection.FORWARD; detailId = menu.id }
                                Row(Modifier.fillMaxWidth().clickable(enabled = !busy, onClick = open).padding(vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    FavoriteMenuThumbnail(menu, Modifier.size(64.dp),
                                        isFavorite = state.isMenuFavorite(menu.id),
                                        onToggleFavorite = { state.toggleMenuFavorite(menu.id) },
                                        favoriteEnabled = !busy)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(menu.name, style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(menu.price.toWon(), style = MaterialTheme.typography.bodyMedium)
                                        menu.availabilityLabel?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodySmall) }
                                    }
                                    if (canChange && menu.canSupply(1))
                                        MenuAddIconButton(menu.name, onClick = open, inCart = draft.any { it.menu.id == menu.id })
                                }
                                HorizontalDivider(color = Hairline.copy(alpha = .7f))
                            }
                        }
                    }
                    HorizontalDivider(color = Hairline)
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        draftError?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        if (showCart) {
                            Text("메뉴 선택 완료를 누르면 그룹방에 반영돼요.",
                                color = Muted, style = MaterialTheme.typography.bodySmall)
                            val valid = groupSelectionError(draft, current) == null
                            Button(onClick = { scope.launch {
                                if (room.saveSelection(current, draft)) {
                                    state.showFeedback("그룹 메뉴 선택이 완료되었습니다.")
                                    onSaved()
                                }
                            } }, enabled = canChange && valid,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp), shape = RoundedCornerShape(50)) {
                                Text(if (room.writing) "저장 중…" else "메뉴 선택 완료")
                            }
                            if (!valid && draft.isNotEmpty() && draftError == null)
                                Text(groupSelectionError(draft, current).orEmpty(), color = Muted,
                                    style = MaterialTheme.typography.bodySmall)
                        } else {
                            Button(onClick = { direction = PageMotionDirection.FORWARD; showCart = true },
                                enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp), shape = RoundedCornerShape(50)) {
                                Text("그룹 장바구니 · ${draft.groupQuantity()}개")
                            }
                        }
                    }
                }
            }
                LoadingRingOverlay(
                    loading || (current == null && readError == null) || state.favoritesBusy || room.writing,
                    Modifier.matchParentSize(),
                )
            }
        }
    }

    pendingDelete?.let { line ->
        CafeAlertDialog(onDismissRequest = { pendingDelete = null }, title = { Text("메뉴를 삭제할까요?") },
            text = { Text(line.menu.name) },
            confirmButton = { CafeDialogButton(destructive = true, enabled = canChange, onClick = {
                pendingDelete = null; remove(line)
                state.showFeedback("그룹 장바구니에서 삭제되었습니다.")
            }) { Text("삭제하기") } },
            dismissButton = { CafeDialogButton(primary = false, onClick = { pendingDelete = null }) { Text("취소") } })
    }
    if (discard) CafeAlertDialog(onDismissRequest = { discard = false }, title = { Text("변경한 메뉴를 저장하지 않고 나갈까요?") },
        text = { Text("이미 선택 완료한 메뉴는 그대로 유지돼요.") },
        confirmButton = { CafeDialogButton(onClick = { discard = false; onBack() }) { Text("나가기") } },
        dismissButton = { CafeDialogButton(primary = false, onClick = { discard = false }) { Text("계속 선택하기") } })
}

private fun Long.groupWon(): String =
    if (this in 0L..Int.MAX_VALUE.toLong()) toInt().toWon() else "${this}원"

@Composable
private fun GroupSelectionSummary(
    storeName: String, selection: GroupSelectionSnapshot,
    lines: List<ConfiguredCartItem>, seconds: Long?,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
        .background(Cream, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(storeName, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(seconds?.let(::groupRoomCountdown) ?: "—", color = Walnut, style = MaterialTheme.typography.titleMedium)
        }
        Row(Modifier.fillMaxWidth()) {
            Text("${lines.groupQuantity()}개" + (selection.maxItems?.let { " / ${it}개" } ?: ""),
                modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Muted)
            val amount = lines.groupAmount()
            val amountLabel = selection.maxAmount?.let { "${amount.groupWon()} / ${it.toWon()}" }
                ?: if (amount == 0L) "금액 제한 없음" else "${amount.groupWon()} · 제한 없음"
            Text(amountLabel, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}

@Composable
private fun GroupCategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Walnut, selectedLabelColor = Paper),
        shape = RoundedCornerShape(8.dp))
}
