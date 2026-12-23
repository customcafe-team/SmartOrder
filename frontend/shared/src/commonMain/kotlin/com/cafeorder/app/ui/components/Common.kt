package com.cafeorder.app.ui.components

import coil3.compose.AsyncImage
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import org.jetbrains.compose.resources.painterResource

fun Int.toWon(): String {
    val s = this.toString()
    val sb = StringBuilder()
    s.forEachIndexed { i, c ->
        if (i > 0 && (s.length - i) % 3 == 0) sb.append(',')
        sb.append(c)
    }
    return "${sb}원"
}

@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)? = null) =
    ScreenHeader(title, onBack, trailing = {})

@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)?, trailing: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            TextButton(onClick = onBack, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text("‹", fontSize = 28.sp, color = Espresso)
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
        )
        trailing()
    }
    HorizontalDivider(color = Hairline)
}

/** Shared pull-to-refresh for scrollable lists, including empty/error list items. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefreshableContent(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    contentScrollConnection: NestedScrollConnection? = null,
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
    LaunchedEffect(refreshing, gestureRefresh) {
        if (!refreshing && gestureRefresh) gestureRefresh = false
    }
    PullToRefreshBox(
        isRefreshing = refreshing && gestureRefresh,
        onRefresh = {
            if (!refreshing) {
                gestureRefresh = true
                onRefresh()
            }
        },
        modifier = modifier.clipToBounds(),
        state = pullState,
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
            }) { content() }
        }
        if (refreshing && !gestureRefresh) {
            LinearProgressIndicator(Modifier.align(Alignment.TopCenter).fillMaxWidth())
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
                drawRect(Color.Black.copy(alpha = 0.48f))
                drawLine(
                    color = Color(0xFFEF4444),
                    start = Offset(0f, size.height),
                    end = Offset(size.width, 0f),
                    strokeWidth = 4.dp.toPx(),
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
                "latte" -> Color(0xFFB79679)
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
fun FavoriteButton(selected: Boolean, onToggle: () -> Unit, itemName: String, modifier: Modifier = Modifier) {
    val description = if (selected) "$itemName 찜 해제" else "$itemName 찜하기"
    IconButton(
        onClick = onToggle,
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Canvas(Modifier.size(23.dp)) {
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
            else drawPath(heart, Muted, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.7f * u))
        }
    }
}

/** Menu-list action: keep option selection and unavailable-state handling at the caller. */
@Composable
fun MenuAddIconButton(menuName: String, onClick: () -> Unit, inCart: Boolean = false) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp).semantics {
            contentDescription = if (inCart) "$menuName 장바구니에 담김, 메뉴 옵션 보기" else "$menuName 담기"
        },
    ) {
        Canvas(Modifier.size(28.dp)) {
            val stroke = 1.5.dp.toPx()
            val radius = size.minDimension / 2 - stroke / 2
            val arm = size.width * 0.17f
            drawCircle(if (inCart) Espresso else Paper, radius = radius)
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
                drawCircle(Espresso, radius = radius,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke))
                drawLine(Espresso, Offset(center.x - arm, center.y), Offset(center.x + arm, center.y),
                    strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(Espresso, Offset(center.x, center.y - arm), Offset(center.x, center.y + arm),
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
            drawRect(Color.Black, topLeft = Offset(x, 0f), size = Size(w * unit, size.height))
            x += w * unit * 2
        }
    }
}