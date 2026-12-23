package com.cafeorder.app.ui.main

import com.cafeorder.app.ui.components.HaruAsset
import com.cafeorder.app.ui.components.HaruImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.cafeorder.app.AppState
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.components.toWon

@Composable
fun CartScreen(state: AppState, onBack: () -> Unit, onCheckout: () -> Unit) {
    val scope = rememberCoroutineScope()
    var refreshing by remember(state) { mutableStateOf(false) }
    var pendingDelete by remember(state) { mutableStateOf<ConfiguredCartItem?>(null) }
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
            ScreenHeader("장바구니", onBack)
            CartSyncStatus(state)
            if (state.hasUnresolvedTestOrder) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("이전 테스트 주문 확인이 필요해요.")
                        Button(onClick = onCheckout, enabled = !state.testOrderBusy && !state.cartBusy) { Text("주문 결과 확인") }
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
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                ) {
                    items(state.cart, key = { it.key }) { item ->
                        CartMenuRow(
                            item = item,
                            storeLabel = null,
                            removeEligible = !loading && state.cartEditEligible,
                            addEligible = !loading && item.serverDataValid && item.cartStoreBlock == null &&
                                state.cartAddEligible(item.menu) && item.quantity < MAX_CART_QUANTITY,
                            exclusiveNotice = state.cartExclusiveNotice(item),
                            orderIssue = if (!loading) state.cartItemOrderProblem(item) else null,
                            busy = state.cartBusy,
                            onRemove = {
                                if (!state.cartBusy) {
                                    if (item.quantity <= 1) pendingDelete = item
                                    else scope.launch { state.removeConfiguredFromCartSynced(item) }
                                }
                            },
                            onAdd = { if (!state.cartBusy) scope.launch { state.addConfiguredToCartSynced(item.menu, item.options, 1, item.serverId) } },
                            onDelete = { if (state.canEditCart) pendingDelete = item },
                        )
                    }
                }
                if (!loading && !state.cartOrderEligible) {
                    Text("주문 불가 메뉴가 포함되었습니다.",
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center)
                }
                val checkoutEligible = !loading && state.cartOrderEligible && state.checkoutBranch != null
                Button(
                    enabled = checkoutEligible && !state.cartBusy,
                    onClick = { if (!state.cartBusy) onCheckout() },
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp).heightIn(min = 50.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Walnut,
                        contentColor = Paper,
                        disabledContainerColor = if (checkoutEligible && state.cartMutating) Walnut else Espresso.copy(alpha = .12f),
                        disabledContentColor = if (checkoutEligible && state.cartMutating) Paper else Espresso.copy(alpha = .38f),
                    ),
                ) { Text(if (state.canUseMemberFeatures) "${state.cartTotal.toWon()} 주문하기" else "로그인하고 주문하기") }
                if (!state.canUseMemberFeatures) {
                    Text("로그인하면 해당 계정에 저장된 장바구니를 불러와요.", Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                        style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
        }
    }
    pendingDelete?.let { item ->
        CafeAlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("메뉴를 삭제하시겠어요?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(item.menu.name, fontWeight = FontWeight.SemiBold, color = Espresso)
                    if (item.serverDataValid && item.options.label.isNotBlank()) {
                        Text(item.options.label, color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    if (item.serverDataValid) Text("수량 ${item.quantity}개", color = Muted, style = MaterialTheme.typography.bodySmall)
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
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        MenuThumbnail(item.menu, Modifier.size(68.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.menu.name,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
                fontWeight = FontWeight.Bold, color = Espresso,
            )
            storeLabel?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (item.serverDataValid) item.lineTotal.toWon() else "가격 확인 필요",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium, color = Espresso,
                    fontWeight = FontWeight.SemiBold,
                )
                if (item.serverDataValid) {
                    // Small visible controls retain a larger hit area for mobile use.
                    CartQuantityButton(
                        increase = false,
                        description = "${item.menu.name} 수량 줄이기",
                        eligible = removeEligible, busy = busy, onClick = onRemove,
                    )
                    Text(
                        "${item.quantity}",
                        Modifier.widthIn(min = 20.dp),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    CartQuantityButton(
                        increase = true,
                        description = "${item.menu.name} 수량 늘리기",
                        eligible = addEligible, busy = busy, onClick = onAdd,
                    )
                }
                CartTrashButton(
                    description = "${item.menu.name} 삭제",
                    eligible = removeEligible, busy = busy, onClick = onDelete,
                )
            }
            if (!item.serverDataValid) {
                Text("메뉴 또는 옵션 정보를 확인해 주세요. 삭제 후 다시 담을 수 있어요.",
                    style = MaterialTheme.typography.bodySmall, color = Muted)
            } else if (item.options.label.isNotBlank()) {
                Text(item.options.label, style = MaterialTheme.typography.bodySmall, color = Muted)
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
        Text(message, Modifier.fillMaxWidth().padding(bottom = 6.dp),
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
    HorizontalDivider(color = Hairline)
}

/** Keep the visible 25dp glyph, with a wider touch target and a compact row. */
@Composable
private fun CartQuantityButton(
    increase: Boolean,
    description: String,
    eligible: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = eligible && !busy,
        modifier = Modifier.size(width = 44.dp, height = 36.dp).semantics { contentDescription = description },
    ) {
        Canvas(Modifier.size(25.dp)) {
            val stroke = 1.4.dp.toPx()
            val radius = size.minDimension / 2 - stroke / 2
            val ink = if (eligible) Walnut else Walnut.copy(alpha = .35f)
            if (increase) drawCircle(ink, radius = radius)
            else {
                drawCircle(Paper, radius = radius)
                drawCircle(ink, radius = radius, style = Stroke(stroke))
            }
            val symbol = if (increase) Paper else ink
            val arm = size.width * .17f
            drawLine(symbol, Offset(center.x - arm, center.y), Offset(center.x + arm, center.y),
                strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
            if (increase) {
                drawLine(symbol, Offset(center.x, center.y - arm), Offset(center.x, center.y + arm),
                    strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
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
        modifier = Modifier.size(width = 44.dp, height = 36.dp).semantics { contentDescription = description },
    ) {
        Canvas(Modifier.size(20.dp)) {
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
fun CartSyncStatus(state: AppState) {
    if (!state.hasRemoteCart || state.cartError == null || state.cartBusy) return
    val scope = rememberCoroutineScope()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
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
