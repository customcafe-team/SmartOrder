package com.cafeorder.app.ui.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import com.cafeorder.app.model.*
import com.cafeorder.app.ui.components.MenuFavoriteButton
import com.cafeorder.app.ui.components.BackNavigationButton
import com.cafeorder.app.ui.components.MenuThumbnail
import com.cafeorder.app.ui.components.toWon
import com.cafeorder.app.ui.components.LoadingRingOverlay
import com.cafeorder.app.ui.theme.*
import kotlinx.coroutines.launch

/** 공통 옵션 UI: 주문 저장 방식은 onConfirm을 통해 호출자가 결정한다. */
@Composable
fun MenuDetailScreen(
    menu: MenuItem,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    onConfirm: suspend (MenuOptions, Int) -> Boolean,
    orderingEnabled: Boolean = true,
    availableQuantity: Int = MAX_CART_QUANTITY,
    confirmFailureMessage: () -> String? = { null },
    orderingBlockReason: String? = null,
    syncLoading: Boolean = false,
    editingCartItem: Boolean = false,
    initialOptions: MenuOptions = defaultMenuOptions(menu),
    initialQuantity: Int = 1,
    editQuantityLimit: ((MenuOptions) -> Int)? = null,
) {
    val detailWindow = LocalMenuDetailWindow.current
    val detailHost = LocalMenuDetailHost.current
    val detailToken = remember { Any() }
    DisposableEffect(detailWindow, detailHost, detailToken) {
        if (detailHost != null) detailWindow?.show(detailHost, detailToken)
        onDispose { detailWindow?.hide(detailToken) }
    }
    var options by remember(menu.id) { mutableStateOf(initialOptions) }
    var quantity by remember(menu.id) { mutableStateOf(initialQuantity) }
    var error by remember(menu.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var submitting by remember(menu.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    val temperatures = availableTemperatures(menu)
    val quantityLimit = editQuantityLimit?.invoke(options) ?: availableQuantity
    val total = (menu.price + options.extraPrice) * quantity
    val soldOut = menu.availabilityLabel == "품절"
    val showSoldOut = soldOut && !submitting
    Box(Modifier.fillMaxSize().background(Paper)) {
    Column(Modifier.fillMaxSize()) {
        MenuDetailScroll(
            menu = menu,
            onBack = onBack,
            backEnabled = !submitting,
            modifier = Modifier.weight(1f),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(menu.name, style = MaterialTheme.typography.headlineSmall, color = Espresso)
                Text(menu.description, style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            Text(menu.price.toWon(), style = MaterialTheme.typography.titleLarge, color = Espresso)
            menu.remainingStockLabel?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Walnut) }
            if (temperatures.isNotEmpty()) {
                HorizontalDivider(color = Hairline)
                Text("온도", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    temperatures.forEach { temp ->
                        val selected = options.temperature == temp
                        val hot = temp == DrinkTemperature.HOT
                        val temperatureColor = if (hot) HotInk else IceInk
                        val temperatureBackground = if (hot) HotSurface else IceSurface
                        FilterChip(
                            enabled = !submitting,
                            selected = selected,
                            onClick = { options = options.copy(temperature = temp); error = false },
                            label = {
                                Text(
                                    if (selected) "${temp.name} · 선택됨" else temp.name,
                                    Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = shape,
                            colors = FilterChipDefaults.filterChipColors(
                                labelColor = Muted,
                                selectedContainerColor = temperatureBackground,
                                selectedLabelColor = temperatureColor,
                            ),
                        )
                    }
                }
            }
            if (supportsSize(menu)) {
                HorizontalDivider(color = Hairline)
                Text("사이즈", style = MaterialTheme.typography.titleMedium)
                Column(Modifier.selectableGroup()) {
                    DrinkSize.entries.forEach { size ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .selectable(selected = options.size == size, enabled = !submitting,
                                    role = Role.RadioButton, onClick = { options = options.copy(size = size); error = false }),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(enabled = !submitting, selected = options.size == size, onClick = null,
                                modifier = Modifier.padding(horizontal = 12.dp))
                            Text(size.label, Modifier.weight(1f))
                            Text(if (size.extraPrice == 0) "기본" else "+${size.extraPrice.toWon()}", color = Muted)
                        }
                    }
                }
            }
            if (supportsCoffeeExtras(menu)) {
                HorizontalDivider(color = Hairline)
                Text("추가 옵션", style = MaterialTheme.typography.titleMedium)
                Column {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(value = options.extraShot, enabled = !submitting, role = Role.Checkbox,
                                onValueChange = { options = options.copy(extraShot = it); error = false }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(enabled = !submitting, checked = options.extraShot, onCheckedChange = null,
                            modifier = Modifier.padding(horizontal = 12.dp))
                        Text("샷 추가", Modifier.weight(1f)); Text("+500원", color = Muted)
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(value = options.vanillaSyrup, enabled = !submitting, role = Role.Checkbox,
                                onValueChange = { options = options.copy(vanillaSyrup = it); error = false }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(enabled = !submitting, checked = options.vanillaSyrup, onCheckedChange = null,
                            modifier = Modifier.padding(horizontal = 12.dp))
                        Text("바닐라 시럽", Modifier.weight(1f)); Text("+500원", color = Muted)
                    }
                }
            }
            if (supportsFork(menu)) {
                HorizontalDivider(color = Hairline)
                Text("포크", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(true, false).forEach { needed ->
                        FilterChip(enabled = !submitting, selected = options.fork == needed,
                            onClick = { options = options.copy(fork = needed); error = false },
                            label = { Text(if (needed) "필요" else "불필요") },
                            modifier = Modifier.weight(1f), shape = shape,
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Walnut, selectedLabelColor = Paper))
                    }
                }
            }
            HorizontalDivider(color = Hairline)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("수량", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { quantity--; error = false }, enabled = !submitting && quantity > 1,
                    shape = shape, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(44.dp)) { Text("−") }
                Text(quantity.toString(), Modifier.padding(horizontal = 16.dp))
                OutlinedButton(onClick = { quantity++; error = false }, enabled = !submitting && quantity < quantityLimit.coerceAtMost(MAX_CART_QUANTITY),
                    shape = shape, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(44.dp)) { Text("+") }
            }
            Spacer(Modifier.height(8.dp))
        }
        HorizontalDivider(color = Hairline)
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Sold out is already communicated by the disabled action itself.
            if (!showSoldOut) {
                if (error && !submitting) Text(confirmFailureMessage() ?: if (editingCartItem) "수정하지 못했어요. 재고, 옵션 및 장바구니 상태를 확인해 주세요." else "담지 못했어요. 재고, 옵션 및 장바구니 상태를 확인해 주세요.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                if (!submitting && (!orderingEnabled || !menu.isAvailable)) Text(orderingBlockReason ?: menu.availabilityLabel ?: "현재 더 담을 수 없는 메뉴예요.", color = Muted, style = MaterialTheme.typography.bodySmall)
                else if (quantity > quantityLimit) Text(orderingBlockReason ?: if (editingCartItem) "재고 또는 동일 옵션의 최대 수량(99개)을 확인해 주세요." else "장바구니에 담을 수 있는 재고가 부족해요.", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!editingCartItem) MenuFavoriteButton(isFavorite, onToggleFavorite, menu.name, enabled = !submitting)
                Button(onClick = {
                    if (!submitting) {
                        submitting = true
                        error = false
                        val selectedOptions = options
                        val selectedQuantity = quantity
                        scope.launch {
                            try { if (!onConfirm(selectedOptions, selectedQuantity)) error = true }
                            finally { submitting = false }
                        }
                    }
                },
                    enabled = !submitting && !soldOut && orderingEnabled && menu.isAvailable && quantity <= quantityLimit && validMenuOptions(menu, options),
                    modifier = Modifier.weight(1f).height(42.dp),
                    shape = shape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        when {
                            submitting -> if (editingCartItem) "변경 중…" else "담는 중…"
                            showSoldOut -> "품절"
                            editingCartItem -> "변경 완료"
                            else -> "${total.toWon()} 담기"
                        },
                        color = if (showSoldOut) MaterialTheme.colorScheme.error else Color.Unspecified,
                    )
                }
            }
        }
    }
        LoadingRingOverlay(syncLoading || submitting, Modifier.matchParentSize())
    }
}

/** Edge-to-edge image above the padded options, with a slim, always available back control. */
@Composable
private fun MenuDetailScroll(
    menu: MenuItem,
    onBack: () -> Unit,
    backEnabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val statusInset = LocalMenuDetailTopInset.current
        val darkSystem = isSystemInDarkTheme()
        val headerHeight = statusInset + 48.dp
        val shadeHeight = statusInset + 64.dp
        val heroHeight = (maxWidth * .75f).coerceAtMost(420.dp) + statusInset
        val scrollState = rememberScrollState()
        val photoThreshold = with(LocalDensity.current) {
            (heroHeight - headerHeight).coerceAtLeast(0.dp).toPx()
        }
        val photoBehindHeader by remember(scrollState, photoThreshold) {
            derivedStateOf { scrollState.value < photoThreshold }
        }
        Column(Modifier.fillMaxSize().verticalScroll(scrollState)) {
            MenuDetailHero(menu, Modifier.fillMaxWidth().height(heroHeight))
            Column(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content,
            )
        }
        // Keep the existing OS status icon contrast while allowing the image behind the status bar.
        val lightPhotoHeader = statusInset > 0.dp && !darkSystem
        if (photoBehindHeader) {
            val gradient = if (lightPhotoHeader) {
                val safeEnd = (statusInset.value / shadeHeight.value).coerceIn(0f, .9f)
                Brush.verticalGradient(
                    0f to Paper.copy(alpha = .66f),
                    safeEnd to Paper.copy(alpha = .60f),
                    ((statusInset + 24.dp).value / shadeHeight.value) to Paper.copy(alpha = .54f),
                    1f to Color.Transparent,
                )
            } else {
                Brush.verticalGradient(
                    0f to PhotoShade.copy(alpha = .58f),
                    .5f to PhotoShade.copy(alpha = .46f),
                    1f to Color.Transparent,
                )
            }
            Box(
                Modifier.align(Alignment.TopStart).fillMaxWidth().height(shadeHeight)
                    .background(gradient),
            )
        } else {
            Box(Modifier.align(Alignment.TopStart).fillMaxWidth().height(headerHeight).background(Paper))
            if (statusInset > 0.dp && darkSystem) {
                Box(Modifier.align(Alignment.TopStart).fillMaxWidth().height(statusInset).background(Espresso))
            }
        }
        Row(
            Modifier.align(Alignment.TopStart).fillMaxWidth().height(headerHeight).padding(top = statusInset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackNavigationButton(onClick = onBack, enabled = backEnabled,
                tint = if (photoBehindHeader && !lightPhotoHeader) PhotoOutline else Walnut)
        }
    }
}

/** Full-bleed detail image using the shared image/fallback renderer without the sold-out photo overlay. */
@Composable
private fun MenuDetailHero(menu: MenuItem, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        // Overscan the shared thumbnail's small rounded corners and clip at the screen edges.
        val bleed = 8.dp
        MenuThumbnail(
            menu,
            Modifier.requiredSize(maxWidth + bleed * 2, maxHeight + bleed * 2),
            markSoldOut = false,
        )
    }
}
