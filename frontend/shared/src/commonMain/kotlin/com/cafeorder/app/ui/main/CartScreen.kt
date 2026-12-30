package com.cafeorder.app.ui.main

import com.cafeorder.app.ui.components.HaruAsset
import com.cafeorder.app.ui.components.HaruImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import com.cafeorder.app.ui.components.CafeAlertDialog
import com.cafeorder.app.ui.components.CafeDialogButton
import com.cafeorder.app.ui.theme.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import com.cafeorder.app.ui.components.RefreshableContent
import com.cafeorder.app.ui.components.MenuThumbnail
import com.cafeorder.app.model.ConfiguredCartItem
import com.cafeorder.app.model.MAX_CART_QUANTITY
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.cafeorder.app.AppState
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.components.toWon

private data class BulkCartDeletePrompt(val items: List<ConfiguredCartItem>, val unavailableOnly: Boolean)

@Composable
fun CartScreen(
    state: AppState, onBack: () -> Unit, onCheckout: () -> Unit,
    onEditItem: (ConfiguredCartItem) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var refreshing by remember(state) { mutableStateOf(false) }
    var pendingDelete by remember(state) { mutableStateOf<ConfiguredCartItem?>(null) }
    var pendingBulkDelete by remember(state) { mutableStateOf<BulkCartDeletePrompt?>(null) }
    // Quantity changes are not a page refresh. Keep the list on screen and the
    // controls in their normal visual state while serializing the server requests.
    val loading = refreshing || (state.cartBusy && !state.cartMutating) || state.isLoadingMenus || state.isLoadingBranches
    RefreshableContent(
        refreshing = loading,
        onRefresh = {
            if (!loading && !state.cartBusy) {
                refreshing = true
                scope.launch {
                    try {
                        state.loadBranches()
                        state.loadMenus()
                        state.refreshCart()
                    } finally { refreshing = false }
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
        backgroundLoading = state.hasRemoteCart && !state.cartReady && state.cartError == null,
    ) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("장바구니", if (state.cartMutating) null else onBack)
            CartSyncStatus(state, horizontalPadding = CompactListGutter)
            if (state.hasUnresolvedOrder) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("이전 주문 또는 결제 확인이 필요해요.")
                        Button(onClick = onCheckout, enabled = !state.testOrderBusy && !state.personalPayment.busy && !state.personalPayment.widgetOpen && !state.cartBusy) { Text("주문 결과 확인") }
                    }
                }
            } else if (!state.cartReady) {
                Spacer(Modifier.weight(1f))
            } else if (state.cart.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    HaruImage(
                        HaruAsset.CART_EMPTY,
                        Modifier.fillMaxWidth(.88f).widthIn(max = 320.dp).aspectRatio(1f),
                        "장바구니가 비었어요. 맛있는 메뉴를 담아보세요.",
                        ContentScale.Fit,
                    )
                }
            } else {
                val selected = state.selectedCartItems
                val selectedKeys = selected.map { it.key }.toSet()
                val unavailable = state.unavailableCartItems
                val controlsEnabled = !loading && state.canEditCart
                CartSelectionToolbar(
                    selectedCount = selected.size, totalCount = state.cart.size,
                    enabled = controlsEnabled, hasUnavailable = unavailable.isNotEmpty(),
                    onToggleAll = { state.setAllCartSelected(selected.size != state.cart.size) },
                    onDeleteUnavailable = { pendingBulkDelete = BulkCartDeletePrompt(unavailable, true) },
                    onDeleteSelected = { pendingBulkDelete = BulkCartDeletePrompt(selected, false) },
                )
                HorizontalDivider(Modifier.padding(horizontal = CompactListGutter), color = Hairline)
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = CompactListGutter, vertical = 2.dp),
                ) {
                    items(state.cart, key = { it.key }) { item ->
                        val checked = item.key in selectedKeys
                        CartMenuRow(
                            item = item,
                            storeLabel = null,
                            removeEligible = !loading && state.cartEditEligible,
                            addEligible = !loading && item.serverDataValid && item.cartStoreBlock == null &&
                                state.cartAddEligible(item.menu) && item.quantity < MAX_CART_QUANTITY,
                            exclusiveNotice = state.cartExclusiveNotice(item),
                            orderIssue = if (!loading) state.cartItemOrderProblem(item, if (checked) selected else listOf(item)) else null,
                            checked = checked,
                            selectionEnabled = controlsEnabled,
                            onCheckedChange = { state.setCartItemSelected(item.key, it) },
                            busy = state.cartBusy,
                            onRemove = {
                                if (!state.cartBusy) {
                                    if (item.quantity <= 1) pendingDelete = item
                                    else scope.launch { state.removeConfiguredFromCartSynced(item) }
                                }
                            },
                            onAdd = { if (!state.cartBusy) scope.launch { state.addConfiguredToCartSynced(item.menu, item.options, 1, item.serverId) } },
                            onDelete = { if (state.canEditCart) pendingDelete = item },
                            editEligible = !loading && state.cartOptionEditEligible(item),
                            onEdit = { if (state.canEditCart && state.cartOptionEditEligible(item)) onEditItem(item) },
                        )
                    }
                }
                if (!loading && selected.isEmpty()) {
                    Text("주문할 메뉴를 선택해 주세요.",
                        Modifier.fillMaxWidth().padding(horizontal = CompactListGutter),
                        color = Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                } else if (!loading && !state.cartOrderEligible) {
                    Text("선택한 메뉴에 주문 불가 항목이 포함되었습니다.",
                        Modifier.fillMaxWidth().padding(horizontal = CompactListGutter),
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center)
                }
                val checkoutEligible = !loading && state.cartOrderEligible && state.cartCheckoutBranch != null
                Button(
                    enabled = checkoutEligible && !state.cartBusy,
                    onClick = { if (!state.cartBusy) onCheckout() },
                    modifier = Modifier.fillMaxWidth().padding(start = CompactListGutter, end = CompactListGutter, top = 8.dp, bottom = 12.dp).heightIn(min = 50.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Walnut,
                        contentColor = Paper,
                        disabledContainerColor = if (checkoutEligible && state.cartMutating) Walnut else Espresso.copy(alpha = .12f),
                        disabledContentColor = if (checkoutEligible && state.cartMutating) Paper else Espresso.copy(alpha = .38f),
                    ),
                ) { Text(if (state.canUseMemberFeatures) "${state.selectedCartTotal.toWon()} 주문하기" else "로그인하고 주문하기") }
                if (!state.canUseMemberFeatures) {
                    Text("로그인하면 해당 계정에 저장된 장바구니를 불러와요.", Modifier.padding(start = CompactListGutter, end = CompactListGutter, bottom = 12.dp),
                        style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
        }
    }
    pendingBulkDelete?.let { prompt ->
        CafeAlertDialog(
            onDismissRequest = { pendingBulkDelete = null },
            title = { Text(if (prompt.unavailableOnly) "주문 불가 메뉴를 삭제하시겠어요?" else "선택한 메뉴를 삭제하시겠어요?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${prompt.items.size}개 항목이 장바구니에서 삭제돼요.", color = Muted)
                    Column(
                        modifier = Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(8.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        prompt.items.take(3).forEachIndexed { index, item ->
                            if (index > 0) HorizontalDivider(color = Hairline)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(item.menu.name, Modifier.weight(1f), color = Espresso,
                                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                if (item.serverDataValid) Text("${item.quantity}개",
                                    color = Muted, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (prompt.items.size > 3) Text("외 ${prompt.items.size - 3}개 항목",
                            color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                CafeDialogButton(destructive = true, enabled = state.canEditCart && !loading, onClick = {
                    pendingBulkDelete = null
                    scope.launch {
                        if (state.deleteCartItemsSynced(prompt.items, prompt.unavailableOnly))
                            state.showFeedback("${prompt.items.size}개 메뉴가 장바구니에서 삭제되었습니다.")
                        else state.showFeedback("삭제 결과를 다시 확인해 주세요.")
                    }
                }) { Text("삭제") }
            },
            dismissButton = {
                CafeDialogButton(primary = false, onClick = { pendingBulkDelete = null }) { Text("취소") }
            },
        )
    }
    pendingDelete?.let { item ->
        CafeAlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("메뉴를 삭제하시겠어요?") },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(8.dp)).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MenuThumbnail(item.menu, Modifier.size(44.dp), markSoldOut = false)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(item.menu.name, fontWeight = FontWeight.SemiBold, color = Espresso)
                        if (item.serverDataValid) {
                            val summary = listOfNotNull(
                                item.options.label.takeIf { it.isNotBlank() },
                                "수량 ${item.quantity}개",
                            ).joinToString(" · ")
                            Text(summary, color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                CafeDialogButton(
                    destructive = true,
                    enabled = state.canEditCart && !loading,
                    onClick = {
                        pendingDelete = null
                        scope.launch {
                            if (state.deleteConfiguredFromCartSynced(item))
                                state.showFeedback("장바구니에서 삭제되었습니다.")
                        }
                    },
                ) { Text("삭제") }
            },
            dismissButton = {
                CafeDialogButton(primary = false, onClick = { pendingDelete = null }) { Text("취소") }
            },
        )
    }
}

@Composable
private fun CartSelectionToolbar(
    selectedCount: Int, totalCount: Int, enabled: Boolean, hasUnavailable: Boolean,
    onToggleAll: () -> Unit, onDeleteUnavailable: () -> Unit, onDeleteSelected: () -> Unit,
) {
    val toggleState = when {
        selectedCount == 0 -> ToggleableState.Off
        selectedCount == totalCount -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = CompactListGutter), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).heightIn(min = 44.dp).triStateToggleable(state = toggleState, enabled = enabled,
                role = Role.Checkbox, onClick = onToggleAll).padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                CompactCartCheckMark(toggleState, enabled)
            }
            Text("전체선택 ($selectedCount/$totalCount)", Modifier.padding(start = 3.dp),
                style = MaterialTheme.typography.labelMedium, color = Espresso)
        }
        CartSelectionAction("주문 불가 삭제", enabled && hasUnavailable, onDeleteUnavailable)
        Box(Modifier.width(1.dp).height(12.dp).background(Hairline))
        CartSelectionAction("선택 삭제", enabled && selectedCount > 0, onDeleteSelected)
    }
}

@Composable
private fun CartSelectionAction(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 44.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (enabled) Walnut else Muted.copy(alpha = .5f),
            style = MaterialTheme.typography.labelMedium)
    }
}

/** A small visible glyph; the outer toggleable row supplies touch and accessibility semantics. */
@Composable
private fun CompactCartCheckMark(state: ToggleableState, enabled: Boolean) {
    Canvas(Modifier.size(14.dp)) {
        val ink = if (enabled) Walnut else Walnut.copy(alpha = .38f)
        val corner = CornerRadius(2.dp.toPx())
        if (state == ToggleableState.Off) {
            val stroke = 1.dp.toPx()
            drawRoundRect(ink, topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(size.width - stroke, size.height - stroke),
                cornerRadius = corner, style = Stroke(stroke))
        } else {
            drawRoundRect(ink, cornerRadius = corner)
            val stroke = 1.35.dp.toPx()
            if (state == ToggleableState.On) {
                val check = Path().apply {
                    moveTo(size.width * .24f, size.height * .51f)
                    lineTo(size.width * .43f, size.height * .70f)
                    lineTo(size.width * .77f, size.height * .31f)
                }
                drawPath(check, Paper, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            } else {
                drawLine(Paper, Offset(size.width * .26f, center.y), Offset(size.width * .74f, center.y),
                    strokeWidth = stroke, cap = StrokeCap.Round)
            }
        }
    }
}

/** The photo and menu information share one compact row; options are listed beneath. */
@Composable
internal fun CartMenuRow(
    item: ConfiguredCartItem,
    storeLabel: String?,
    removeEligible: Boolean,
    addEligible: Boolean,
    busy: Boolean,
    onRemove: () -> Unit,
    onAdd: () -> Unit,
    onDelete: () -> Unit,
    exclusiveNotice: String? = null,
    orderIssue: String? = null,
    checked: Boolean? = null,
    selectionEnabled: Boolean = false,
    onCheckedChange: (Boolean) -> Unit = {},
    editEligible: Boolean = false,
    onEdit: (() -> Unit)? = null,
) {
    val selectionWidth = 24.dp
    val rowSpacing = if (checked == null) 10.dp else 4.dp
    val warningIndent = if (checked == null) 0.dp else selectionWidth + rowSpacing
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(rowSpacing),
        verticalAlignment = Alignment.Top,
    ) {
        if (checked != null) {
            Box(
                Modifier.width(selectionWidth).heightIn(min = 60.dp)
                    .toggleable(value = checked, enabled = selectionEnabled, role = Role.Checkbox,
                        onValueChange = onCheckedChange)
                    .semantics { contentDescription = "${item.menu.name} 선택" },
                contentAlignment = Alignment.Center,
            ) {
                CompactCartCheckMark(
                    if (checked) ToggleableState.On else ToggleableState.Off,
                    selectionEnabled,
                )
            }
        }
        MenuThumbnail(item.menu, Modifier.size(if (checked == null) 68.dp else 60.dp))
        Column(Modifier.weight(1f).padding(start = if (checked == null) 0.dp else 5.dp)) {
            Text(
                item.menu.name,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
                fontWeight = FontWeight.Bold, color = Espresso,
            )
            storeLabel?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
            if (checked == null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    CartLinePrice(item, Modifier.weight(1f))
                    Spacer(Modifier.width(6.dp))
                    CartLineControls(item, removeEligible, addEligible, busy, onRemove, onAdd, onDelete, quantityEditable = onEdit == null || editEligible)
                }
            } else {
                // Keep the original compact price/quantity row on ordinary phones,
                // but give controls their own line when the checkbox leaves too little width.
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (maxWidth >= 196.dp) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            CartLinePrice(item, Modifier.weight(1f))
                            Spacer(Modifier.width(6.dp))
                            CartLineControls(item, removeEligible, addEligible, busy, onRemove, onAdd, onDelete, quantityEditable = onEdit == null || editEligible)
                        }
                    } else {
                        Column {
                            CartLinePrice(item)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically) {
                                CartLineControls(item, removeEligible, addEligible, busy, onRemove, onAdd, onDelete, quantityEditable = onEdit == null || editEligible)
                            }
                        }
                    }
                }
            }
            if (onEdit == null) {
                if (!item.serverDataValid) {
                    Text("메뉴 또는 옵션 정보를 확인해 주세요. 삭제 후 다시 담을 수 있어요.",
                        style = MaterialTheme.typography.bodySmall, color = Muted)
                } else if (item.options.label.isNotBlank()) {
                    Text(item.options.label, style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!item.serverDataValid) {
                        Text("메뉴 또는 옵션 정보를 확인해 주세요.", Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall, color = Muted)
                    } else if (item.options.label.isNotBlank()) {
                        Text(item.options.label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Muted)
                    } else Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.heightIn(min = 40.dp)
                            .clickable(enabled = editEligible && !busy, role = Role.Button, onClick = onEdit)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("옵션 변경", color = if (editEligible && !busy) Walnut else Muted.copy(alpha = .5f),
                            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            item.menu.availabilityLabel?.takeIf { orderIssue == null }?.let {
                Text(it, color = if (it == "품절") MaterialTheme.colorScheme.error else Muted, style = MaterialTheme.typography.bodySmall)
            }
            item.menu.remainingStockLabel?.takeIf { orderIssue == null && item.cartStoreBlock == null }?.let {
                Text(it, color = Walnut, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    listOfNotNull(exclusiveNotice, orderIssue).distinct().forEach { message ->
        Text(message, Modifier.fillMaxWidth().padding(start = warningIndent, bottom = 6.dp),
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
    HorizontalDivider(color = Hairline)
}

@Composable
private fun CartLinePrice(item: ConfiguredCartItem, modifier: Modifier = Modifier) {
    Text(if (item.serverDataValid) item.lineTotal.toWon() else "가격 확인 필요",
        modifier, style = MaterialTheme.typography.bodyMedium, color = Espresso, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun CartLineControls(
    item: ConfiguredCartItem, removeEligible: Boolean, addEligible: Boolean, busy: Boolean,
    onRemove: () -> Unit, onAdd: () -> Unit, onDelete: () -> Unit,
    quantityEditable: Boolean = true,
) {
    if (item.serverDataValid) {
        // One compact 28dp-high outline, with a larger 36dp-high interaction area.
        Box(contentAlignment = Alignment.Center) {
            Box(Modifier.matchParentSize().padding(vertical = 4.dp)
                .border(1.dp, Hairline, RoundedCornerShape(8.dp)))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CartQuantityButton(false, "${item.menu.name} 수량 줄이기", removeEligible && quantityEditable, busy, onRemove)
                Text("${item.quantity}", Modifier.widthIn(min = 24.dp), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall, color = Walnut, fontWeight = FontWeight.SemiBold)
                CartQuantityButton(true, "${item.menu.name} 수량 늘리기", addEligible && quantityEditable, busy, onAdd)
            }
        }
        Spacer(Modifier.width(4.dp))
    }
    CartTrashButton("${item.menu.name} 삭제", removeEligible, busy, onDelete)
}

/** Matching compact minus/plus glyphs, with independent labeled touch surfaces. */
@Composable
private fun CartQuantityButton(
    increase: Boolean,
    description: String,
    eligible: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier.size(width = 32.dp, height = 36.dp)
            .clickable(enabled = eligible && !busy, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(14.dp)) {
            val ink = if (eligible) Walnut else Walnut.copy(alpha = .35f)
            val arm = size.width * .33f
            val stroke = 1.5.dp.toPx()
            drawLine(ink, Offset(center.x - arm, center.y), Offset(center.x + arm, center.y),
                strokeWidth = stroke, cap = StrokeCap.Round)
            if (increase) {
                drawLine(ink, Offset(center.x, center.y - arm), Offset(center.x, center.y + arm),
                    strokeWidth = stroke, cap = StrokeCap.Round)
            }
        }
    }
}

/** Delete the entire selected option row, with confirmation handled by CartScreen. */
@Composable
private fun CartTrashButton(
    description: String,
    eligible: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = eligible && !busy,
        modifier = Modifier.size(width = 36.dp, height = 36.dp).semantics { contentDescription = description },
    ) {
        Canvas(Modifier.size(17.dp)) {
            val u = size.width / 24f
            val ink = if (eligible) Walnut else Walnut.copy(alpha = .35f)
            val stroke = Stroke(width = 1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val bucket = Path().apply {
                moveTo(6f*u, 7f*u)
                lineTo(7f*u, 21f*u)
                lineTo(17f*u, 21f*u)
                lineTo(18f*u, 7f*u)
                moveTo(3f*u, 7f*u)
                lineTo(21f*u, 7f*u)
                moveTo(9f*u, 7f*u)
                lineTo(9f*u, 3f*u)
                lineTo(15f*u, 3f*u)
                lineTo(15f*u, 7f*u)
                moveTo(10f*u, 10f*u)
                lineTo(10f*u, 17f*u)
                moveTo(14f*u, 10f*u)
                lineTo(14f*u, 17f*u)
            }
            drawPath(bucket, ink, style = stroke)
        }
    }
}

/** A failed request must not look like an empty cart or a successful mutation. */
@Composable
fun CartSyncStatus(state: AppState, horizontalPadding: Dp = 20.dp) {
    if (!state.hasRemoteCart || state.cartError == null || state.cartBusy) return
    val scope = rememberCoroutineScope()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = horizontalPadding, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(state.cartError.orEmpty(), Modifier.weight(1f),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall)
        if (state.cartError != null) {
            TextButton(onClick = { scope.launch { state.refreshCart() } }, enabled = !state.cartBusy) { Text("다시 확인") }
        }
    }
}
