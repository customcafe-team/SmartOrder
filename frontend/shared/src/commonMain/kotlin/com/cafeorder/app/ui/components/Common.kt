package com.cafeorder.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import coil3.compose.AsyncImage
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.model.MenuItem
import com.cafeorder.app.model.MenuSaleStatus
import com.cafeorder.app.model.rememberMenuDrawable
import com.cafeorder.app.ui.theme.Cream
import com.cafeorder.app.ui.theme.Espresso
import com.cafeorder.app.ui.theme.Hairline
import com.cafeorder.app.ui.theme.Muted
import com.cafeorder.app.ui.theme.Paper
import com.cafeorder.app.ui.theme.Sand
import com.cafeorder.app.ui.theme.Walnut
import com.cafeorder.app.ui.theme.SoldOutLine
import com.cafeorder.app.ui.theme.PhotoShade
import com.cafeorder.app.ui.theme.PlaceholderLatte
import com.cafeorder.app.ui.theme.BarcodeInk
import org.jetbrains.compose.resources.painterResource
import kotlinx.coroutines.delay

fun Int.toWon(): String {
    val s = this.toString()
    val sb = StringBuilder()
    s.forEachIndexed { i, c ->
        if (i > 0 && (s.length - i) % 3 == 0) sb.append(',')
        sb.append(c)
    }
    return "${sb}원"
}

/** A simple chevron with its original 48dp touch target; tint may adapt to a photo. */
@Composable
fun BackNavigationButton(onClick: () -> Unit, enabled: Boolean = true, tint: Color = Walnut) {
    RegisterSwipeBackAction(enabled, onClick)
    IconButton(onClick = onClick, enabled = enabled,
        modifier = Modifier.size(48.dp).semantics { contentDescription = "뒤로 가기" }) {
        Canvas(Modifier.size(24.dp).offset(x = (-6).dp)) {
            val chevron = Path().apply {
                moveTo(size.width * .64f, size.height * .23f)
                lineTo(size.width * .34f, size.height * .50f)
                lineTo(size.width * .64f, size.height * .77f)
            }
            val arrowColor = if (enabled) tint else (if (tint == Walnut) Muted else tint).copy(alpha = .5f)
            drawPath(chevron, arrowColor,
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}

@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)? = null, backEnabled: Boolean = true) =
    ScreenHeader(title, onBack, backEnabled = backEnabled, trailing = {})

@Composable
fun ScreenHeader(
    title: String,
    onBack: (() -> Unit)?,
    backEnabled: Boolean = true,
    trailing: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = if (onBack == null) 16.dp else 0.dp, end = 16.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) BackNavigationButton(onClick = onBack, enabled = backEnabled)
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier
                .weight(1f)
                .padding(start = if (onBack == null) 4.dp else 0.dp, end = 4.dp),
        )
        trailing()
    }
    HorizontalDivider(color = Hairline)
}

/** A single thin cafe-colored ring; no arrows, text banner, or touch interception. */
@Composable
private fun CafeLoadingRing(modifier: Modifier = Modifier) {
    val rotation by rememberInfiniteTransition(label = "page-loading-ring").animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(850, easing = LinearEasing)),
        label = "page-loading-ring-rotation",
    )
    Canvas(modifier.size(28.dp).progressSemantics()) {
        val stroke = 2.5.dp.toPx()
        val radius = (size.minDimension - stroke) / 2f
        if (radius <= 0f) return@Canvas
        val style = Stroke(width = stroke, cap = StrokeCap.Round)
        drawCircle(Sand.copy(alpha = .75f), radius, center, style = style)
        drawArc(Walnut, -90f + rotation, 260f, useCenter = false,
            topLeft = Offset(center.x - radius, center.y - radius),
            size = Size(radius * 2f, radius * 2f), style = style)
    }
}

// Explicit empty/loading bodies share the same ring, but never duplicate the
// pull-to-refresh gap ring or a page-level background request indicator.
private val LocalPageRingActive = compositionLocalOf { false }

@Composable
fun PageLoadingRing(modifier: Modifier = Modifier) {
    if (!LocalPageRingActive.current) CafeLoadingRing(modifier)
}

/** Delayed, non-modal overlay avoids flashing for very fast sync requests. */
@Composable
fun LoadingRingOverlay(loading: Boolean, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(loading) {
        if (loading) {
            delay(180L)
            visible = true
        } else visible = false
    }
    if (loading && visible && !LocalPageRingActive.current) {
        Box(modifier, contentAlignment = Alignment.Center) {
            CafeLoadingRing()
        }
    }
}

/** Shared pull-to-refresh for scrollable lists, including empty/error list items. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefreshableContent(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    contentScrollConnection: NestedScrollConnection? = null,
    backgroundLoading: Boolean = false,
    showAutomaticLoading: Boolean = true,
    content: @Composable () -> Unit,
) {
    val pullState = rememberPullToRefreshState()
    // Fixed headers and blank space also need to emit nested vertical scroll events.
    // Consume zero pixels: lists scroll normally first, and PullToRefreshBox handles
    // the unused downward drag rather than introducing another moving scroll container.
    val pageDragState = rememberScrollableState { 0f }
    var gestureRefresh by remember { mutableStateOf(false) }
    val thresholdPx = with(LocalDensity.current) { PullToRefreshDefaults.PositionalThreshold.toPx() }
    // Automatic loads and favorite mutations must not move the whole screen.
    // Keep the ring open across the short delay before an async refresh reports loading.
    // A quick/no-op refresh still settles naturally after the grace period.
    LaunchedEffect(refreshing, gestureRefresh) {
        if (!refreshing && gestureRefresh) {
            delay(240L)
            gestureRefresh = false
        }
    }
    PullToRefreshBox(
        isRefreshing = gestureRefresh,
        onRefresh = {
            if (!refreshing && !gestureRefresh) {
                gestureRefresh = true
                onRefresh()
            }
        },
        modifier = modifier.clipToBounds(),
        state = pullState,
        indicator = {}, // no Material arrow, circular container or shadow
    ) {
        // Keep the touch surface stationary across the entire page, including the header
        // and the gap exposed by pulling. Child lists still handle their own scrolling.
        val contentScroll = contentScrollConnection?.let { Modifier.nestedScroll(it) } ?: Modifier
        Box(Modifier.fillMaxSize().then(contentScroll).scrollable(
            state = pageDragState,
            orientation = Orientation.Vertical,
        )) {
            Box(Modifier.fillMaxSize().graphicsLayer {
                translationY = thresholdPx * pullState.distanceFraction.coerceIn(0f, 1.5f)
            }) {
                CompositionLocalProvider(
                    LocalPageRingActive provides (LocalPageRingActive.current ||
                        (showAutomaticLoading && (refreshing || backgroundLoading)) || gestureRefresh),
                ) { content() }
            }
        }
        PullRefreshRing(
            pullState = pullState,
            thresholdPx = thresholdPx,
            running = gestureRefresh,
            modifier = Modifier.matchParentSize(),
        )
        LoadingRingOverlay(
            loading = showAutomaticLoading && (refreshing || backgroundLoading) && !gestureRefresh,
            modifier = Modifier.matchParentSize(),
        )
    }
}

/** Draw only a thin ring inside the actual gap revealed by the translated content. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PullRefreshRing(
    pullState: PullToRefreshState,
    thresholdPx: Float,
    running: Boolean,
    modifier: Modifier = Modifier,
) {
    val rotation = if (running) {
        rememberInfiniteTransition(label = "refresh-ring").animateFloat(
            initialValue = 0f, targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(850, easing = LinearEasing)),
            label = "refresh-ring-rotation",
        )
    } else null
    Canvas(modifier) {
        val fraction = pullState.distanceFraction.coerceIn(0f, 1.5f)
        val gap = (thresholdPx * fraction).coerceAtMost(size.height)
        val stroke = 2.5.dp.toPx()
        // For very small pulls, shrink the ring to fit the available space.
        val radius = minOf(11.dp.toPx(), (gap - stroke) / 2f - 4.dp.toPx())
        if (radius <= 0f) return@Canvas
        val center = Offset(size.width / 2f, gap / 2f)
        val alpha = (gap / 30.dp.toPx()).coerceIn(0f, 1f)
        val style = Stroke(width = stroke, cap = StrokeCap.Round)
        drawCircle(Sand.copy(alpha = alpha * 0.75f), radius, center, style = style)
        val progress = fraction.coerceIn(0f, 1f)
        val sweep = if (running) 260f else 360f * progress
        if (sweep >= 360f) {
            drawCircle(Walnut.copy(alpha = alpha), radius, center, style = style)
        } else if (sweep > 0f) {
            drawArc(
                color = Walnut.copy(alpha = alpha),
                startAngle = -90f + (rotation?.value ?: 0f),
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = style,
            )
        }
    }
}

/** DB image_url 키에 매핑된 메뉴 이미지를 표시하고, 없으면 카테고리 일러스트로 폴백한다. */

@Composable
fun MenuThumbnail(
    menu: MenuItem,
    modifier: Modifier = Modifier,
    markSoldOut: Boolean = true,
) {
    val trimmedUrl = menu.imageUrl?.trim()
    val isRemoteUrl = trimmedUrl != null &&
            (trimmedUrl.startsWith("http://") || trimmedUrl.startsWith("https://"))

    val drawableRes = if (isRemoteUrl) null else rememberMenuDrawable(trimmedUrl)
    val shape = RoundedCornerShape(8.dp)
    val soldOut = markSoldOut && menu.visibleInCatalog &&
            (menu.saleStatus == MenuSaleStatus.SOLD_OUT || menu.stockQuantity == 0)

    Box(modifier.clip(shape)) {
        when {
            isRemoteUrl -> {
                AsyncImage(
                    model = trimmedUrl,
                    contentDescription = menu.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            drawableRes != null -> {
                Image(
                    painter = painterResource(drawableRes),
                    contentDescription = menu.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            else -> {
                MenuPlaceholderCanvas(
                    categoryId = menu.categoryId,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (soldOut) {
            Canvas(Modifier.matchParentSize()) {
                drawRect(PhotoShade.copy(alpha = 0.48f))
                drawLine(
                    color = SoldOutLine,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
private fun MenuPlaceholderCanvas(
    categoryId: String,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.background(Cream)) {
        val w = size.width
        val h = size.height
        if (categoryId == "dessert" || categoryId == "bakery") {
            val cake = Path().apply {
                moveTo(w * .20f, h * .43f)
                lineTo(w * .64f, h * .23f)
                lineTo(w * .82f, h * .43f)
                lineTo(w * .82f, h * .72f)
                lineTo(w * .20f, h * .72f)
                close()
            }
            drawPath(cake, Sand)
            drawLine(Walnut, Offset(w * .20f, h * .55f), Offset(w * .82f, h * .55f), h * .045f)
        } else {
            val cup = Path().apply {
                moveTo(w * .24f, h * .28f)
                lineTo(w * .76f, h * .28f)
                lineTo(w * .68f, h * .79f)
                lineTo(w * .32f, h * .79f)
                close()
            }
            val drink = when (categoryId) {
                "ade" -> Sand
                "latte" -> PlaceholderLatte
                else -> Walnut
            }
            drawPath(cup, drink)
            drawRoundRect(
                color = Espresso,
                topLeft = Offset(w * .21f, h * .22f),
                size = Size(w * .58f, h * .08f),
                cornerRadius = CornerRadius(h * .025f),
            )
            drawLine(Paper, Offset(w * .37f, h * .48f), Offset(w * .63f, h * .48f), h * .025f)
        }
    }
}

/** 공통 찜 버튼: 채워진 하트는 등록 상태, 빈 하트는 미등록 상태. */
@Composable
fun FavoriteButton(
    selected: Boolean,
    onToggle: () -> Unit,
    itemName: String,
    modifier: Modifier = Modifier,
    glyphModifier: Modifier = Modifier,
) {
    val description = if (selected) "$itemName 찜 해제" else "$itemName 찜하기"
    IconButton(
        onClick = onToggle,
        modifier = modifier.size(40.dp, 44.dp).semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Canvas(glyphModifier.size(24.dp)) {
            val u = size.width / 24f
            val heart = Path().apply {
                moveTo(12 * u, 21 * u)
                cubicTo(8 * u, 17 * u, 1 * u, 12 * u, 2 * u, 7 * u)
                cubicTo(3 * u, 2 * u, 9 * u, 2 * u, 12 * u, 7 * u)
                cubicTo(15 * u, 2 * u, 21 * u, 2 * u, 22 * u, 7 * u)
                cubicTo(23 * u, 12 * u, 16 * u, 17 * u, 12 * u, 21 * u)
                close()
            }
            if (selected) drawPath(heart, Walnut)
            else drawPath(heart, Walnut, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.7f * u))
        }
    }
}

/** Menu-list action: keep option selection and unavailable-state handling at the caller. */
@Composable
fun MenuAddIconButton(menuName: String, onClick: () -> Unit, inCart: Boolean = false) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(40.dp, 44.dp).semantics {
            contentDescription = if (inCart) "$menuName 장바구니에 담김, 메뉴 옵션 보기" else "$menuName 담기"
        },
    ) {
        Canvas(Modifier.size(24.dp)) {
            val stroke = 1.5.dp.toPx()
            val radius = size.minDimension / 2 - stroke / 2
            val arm = size.width * 0.17f
            drawCircle(if (inCart) Walnut else Paper, radius = radius)
            if (inCart) {
                val check = Path().apply {
                    moveTo(size.width * .28f, size.height * .50f)
                    lineTo(size.width * .43f, size.height * .65f)
                    lineTo(size.width * .72f, size.height * .35f)
                }
                drawPath(check, Paper, style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = 2.dp.toPx(), cap = StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round,
                ))
            } else {
                drawCircle(Walnut, radius = radius,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke))
                drawLine(Walnut, Offset(center.x - arm, center.y), Offset(center.x + arm, center.y),
                    strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(Walnut, Offset(center.x, center.y - arm), Offset(center.x, center.y + arm),
                    strokeWidth = stroke, cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
fun MenuRow(
    menu: MenuItem,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onOpenDetails: (() -> Unit)? = null,
    storeLabel: String? = null,
    useAddIcon: Boolean = false,
    inCart: Boolean = false,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val detailClick = if (onOpenDetails != null) Modifier.clickable(onClick = onOpenDetails) else Modifier
        MenuThumbnail(menu, Modifier.size(76.dp).then(detailClick))
        Column(
            Modifier
                .weight(1f)
                .then(detailClick),
        ) {
            Text(menu.name, fontWeight = FontWeight.SemiBold, color = Espresso)
            storeLabel?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
            Spacer(Modifier.height(3.dp))
            Text(menu.description, style = MaterialTheme.typography.bodySmall, color = Muted)
            Spacer(Modifier.height(6.dp))
            Text(menu.price.toWon(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            menu.remainingStockLabel?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Walnut) }
        }
        Column(horizontalAlignment = Alignment.End) {
            if (onToggleFavorite != null) {
                FavoriteButton(isFavorite, onToggleFavorite, menu.name)
            }
            if (useAddIcon && (enabled || inCart)) {
                MenuAddIconButton(menu.name, onAction, inCart = inCart)
            } else {
                Button(
                    onClick = onAction,
                    enabled = enabled,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = Hairline)
}

/** 실제 바코드 규격이 아닌 더미 막대. TODO: 바코드 라이브러리 또는 서버 값으로 교체 */
@Composable
fun FakeBarcode(code: String, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val widths = code.flatMap { ch -> (0 until 5).map { i -> 1 + ((ch.code shr i) and 1) } }
        val unit = size.width / (widths.sum() * 2)
        var x = 0f
        widths.forEach { w ->
            drawRect(BarcodeInk, topLeft = Offset(x, 0f), size = Size(w * unit, size.height))
            x += w * unit * 2
        }
    }
}