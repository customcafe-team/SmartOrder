package com.cafeorder.app.ui.menu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Canvas as BitmapCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.model.COUPON_TIME_UNAVAILABLE
import com.cafeorder.app.model.couponSeoulTime
import com.cafeorder.app.model.isCouponTimeRejection
import com.cafeorder.app.repository.ClaimCouponResult
import com.cafeorder.app.repository.UserCouponRow
import com.cafeorder.app.ui.components.BackNavigationButton
import com.cafeorder.app.shared.generated.resources.Res
import com.cafeorder.app.shared.generated.resources.haru_seasonal1_detail
import com.cafeorder.app.shared.generated.resources.haru_seasonal2_detail
import com.cafeorder.app.shared.generated.resources.haru_seasonal3_detail
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.imageResource
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.components.toWon
import com.cafeorder.app.ui.theme.Muted
import com.cafeorder.app.ui.theme.Paper
import com.cafeorder.app.ui.theme.Walnut
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlin.math.exp

private const val MORNING_COUPON_ID = "MORNING_1000"
internal const val ALREADY_DOWNLOADED_COUPON = "이미 다운받은 쿠폰입니다."

private data class SeasonalPoster(val title: String, val image: DrawableResource, val orderLabel: String? = null)

private val seasonalPosters = mapOf(
    "seasonal_1" to SeasonalPoster("여름 신메뉴 이야기", Res.drawable.haru_seasonal1_detail, "신메뉴 주문하러 가기"),
    "seasonal_2" to SeasonalPoster("모닝 할인 이벤트", Res.drawable.haru_seasonal2_detail),
    "seasonal_3" to SeasonalPoster("여름 에이드 페어링", Res.drawable.haru_seasonal3_detail, "추천 메뉴 주문하러 가기"),
)

internal fun hasMorningCouponToday(rows: List<UserCouponRow>, today: String): Boolean =
    rows.any { it.couponId == MORNING_COUPON_ID && it.issuedDate == today }

internal fun morningCouponFeedback(result: ClaimCouponResult, today: String): String =
    when {
        result.couponId != MORNING_COUPON_ID || result.issuedDate != today ->
            "쿠폰 발급 정보를 다시 확인해 주세요."
        result.alreadyClaimed || result.used -> ALREADY_DOWNLOADED_COUPON
        else -> "${result.discountAmount.toWon()} 할인 쿠폰이 발급되었어요."
    }

@Composable
fun SeasonalBannerDetailScreen(
    bannerId: String,
    state: AppState,
    onBack: () -> Unit,
    onGoOrder: () -> Unit,
    bottomInset: Dp,
    accountId: String?,
    accountReady: Boolean,
    authLoading: Boolean,
    onLoginRequired: () -> Unit,
    onLoadCoupons: suspend () -> Result<List<UserCouponRow>>,
    onClaimCoupon: suspend (String) -> Result<ClaimCouponResult>,
) {
    val poster = seasonalPosters[bannerId]
    val scope = rememberCoroutineScope()
    var claiming by remember(accountId, bannerId) { mutableStateOf(false) }
    // Cache only a confirmed issuance, scoped to this account and KST date.
    var issuedDate by remember(accountId, bannerId) { mutableStateOf<String?>(null) }

    fun claimFromPoster() {
        if (claiming || authLoading) return
        if (accountId == null) {
            onLoginRequired()
            return
        }
        if (!accountReady) {
            state.showFeedback("계정 정보를 확인 중이에요. 잠시 후 다시 시도해 주세요.")
            return
        }
        if (issuedDate == couponSeoulTime().date) {
            state.showFeedback(ALREADY_DOWNLOADED_COUPON)
            return
        }
        claiming = true
        scope.launch {
            try {
                // Check existing coupons even outside the morning usage window.
                // The server remains the authority for new coupon issuance.
                val existing = onLoadCoupons()
                currentCoroutineContext().ensureActive()
                val today = couponSeoulTime().date
                if (hasMorningCouponToday(existing.getOrNull().orEmpty(), today)) {
                    issuedDate = today
                    state.showFeedback(ALREADY_DOWNLOADED_COUPON)
                    return@launch
                }
                val result = onClaimCoupon(MORNING_COUPON_ID)
                currentCoroutineContext().ensureActive()
                result.onSuccess { issued ->
                    val responseDay = couponSeoulTime().date
                    if (issued.couponId == MORNING_COUPON_ID && issued.issuedDate == responseDay) {
                        issuedDate = responseDay
                    }
                    state.showFeedback(morningCouponFeedback(issued, responseDay))
                }.onFailure {
                    state.showFeedback(
                        if (isCouponTimeRejection(it.message, true)) COUPON_TIME_UNAVAILABLE
                        else "쿠폰 발급에 실패했어요. 다시 시도해 주세요."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                state.showFeedback("쿠폰 발급 상태를 확인하지 못했어요. 다시 시도해 주세요.")
            } finally {
                claiming = false
            }
        }
    }

    if (poster == null) {
        Column(Modifier.fillMaxSize().background(Paper)) {
            ScreenHeader("이벤트", onBack)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("이벤트 정보를 확인할 수 없어요.", color = Muted)
            }
        }
        return
    }

    // Reuse the existing detail-screen status bar and back navigation behavior.
    val detailWindow = LocalMenuDetailWindow.current
    val detailHost = LocalMenuDetailHost.current
    val detailToken = remember { Any() }
    DisposableEffect(detailWindow, detailHost, detailToken) {
        if (detailHost != null) detailWindow?.show(detailHost, detailToken)
        onDispose { detailWindow?.hide(detailToken) }
    }
    val statusInset = LocalMenuDetailTopInset.current
    val lightHeader = !isSystemInDarkTheme()
    val bitmap = imageResource(poster.image)

    BoxWithConstraints(Modifier.fillMaxSize().background(Paper)) {
        // Preserve the complete poster, including text and the printed coupon.
        // Only the surrounding area uses a soft, blurred extension sampled
        // from the original artwork. The poster itself is never stretched.
        val headerSpace = statusInset + 48.dp
        val footerSpace = bottomInset + if (poster.orderLabel != null) 68.dp else 0.dp
        val artArea = (maxHeight - footerSpace).coerceAtLeast(1.dp)
        val ratio = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)
        val posterWidth = minOf(maxWidth, artArea * ratio)
        val posterHeight = posterWidth / ratio
        val left = (maxWidth - posterWidth) / 2f
        // Center on the whole poster viewport. Only lift the artwork if
        // centering would place part of it behind the lower action button.
        val top = ((maxHeight - posterHeight) / 2f)
            .coerceIn(0.dp, (artArea - posterHeight).coerceAtLeast(0.dp))
        val lowerSpace = (maxHeight - top - posterHeight).coerceAtLeast(0.dp)
        // Feather only the shallow margins; never blur the central text,
        // coupon button, or product photography.
        val upperFeather = minOf(30.dp, posterHeight * .06f, top)
        val lowerFeather = minOf(30.dp, posterHeight * .06f, lowerSpace)

        PosterEdgeBackdrop(
            bitmap = bitmap,
            top = top,
            height = posterHeight,
            upperFeather = upperFeather,
            lowerFeather = lowerFeather,
            modifier = Modifier.matchParentSize(),
        )

        Box(Modifier.offset(x = left, y = top).size(posterWidth, posterHeight)) {
            Image(
                bitmap = bitmap,
                contentDescription = poster.title,
                modifier = Modifier.matchParentSize()
                    .posterFeather(upperFeather, lowerFeather),
                contentScale = ContentScale.FillBounds,
            )
            if (bannerId == "seasonal_2") {
                // Hit coordinates stay relative to the original, uncut poster.
                Box(
                    Modifier.offset(x = posterWidth * .232f, y = posterHeight * .693f)
                        .size(width = posterWidth * .526f, height = posterHeight * .055f)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(
                            enabled = !claiming && !authLoading,
                            role = Role.Button,
                            onClick = ::claimFromPoster,
                        )
                        .semantics { contentDescription = "할인 쿠폰 받기" }
                        .then(if (claiming) Modifier.background(Walnut) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    if (claiming) Text(
                        "발급 중…", color = Paper, style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }

        // No solid header or circle behind the common back button. The short
        // transparent fade keeps both the system icons and chevron readable.
        Box(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().height(headerSpace + 16.dp)
                .background(
                    Brush.verticalGradient(
                        0f to (if (lightHeader) Paper.copy(alpha = .70f) else Color.Black.copy(alpha = .58f)),
                        .60f to (if (lightHeader) Paper.copy(alpha = .48f) else Color.Black.copy(alpha = .42f)),
                        1f to Color.Transparent,
                    )
                )
        )
        Box(Modifier.align(Alignment.TopStart).padding(top = statusInset)) {
            BackNavigationButton(onClick = onBack, tint = if (lightHeader) Walnut else Color.White)
        }

        poster.orderLabel?.let { label ->
            Button(
                onClick = onGoOrder,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = bottomInset + 10.dp)
                    .fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Walnut, contentColor = Paper),
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * Crossfade the outer artwork margins on an isolated layer. The underlying
 * blurred band extends beneath these margins, so no blank or hard border
 * appears. Click targets remain in the parent, outside this alpha layer.
 */
private fun Modifier.posterFeather(top: Dp, bottom: Dp): Modifier =
    if (top <= 0.dp && bottom <= 0.dp) this
    else graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (size.height > 0f) {
                val start = (top.toPx() / size.height).coerceIn(0f, .45f)
                val end = (1f - bottom.toPx() / size.height).coerceIn(.55f, 1f)
                val stops = buildList {
                    add(0f to if (start > 0f) Color.Transparent else Color.White)
                    if (start > 0f) add(start to Color.White)
                    if (end < 1f) add(end to Color.White)
                    add(1f to if (end < 1f) Color.Transparent else Color.White)
                }
                drawRect(
                    brush = Brush.verticalGradient(*stops.toTypedArray(), startY = 0f, endY = size.height),
                    blendMode = BlendMode.DstIn,
                )
            }
        }

/**
 * Render a small Gaussian-filtered colour field from a real multi-row edge
 * band. Creating it once per poster keeps both platforms independent of
 * device/API-specific blur effects. No one-pixel rows/columns are stretched.
 */
private data class PosterBlurBand(val image: ImageBitmap, val mean: Color)

private fun blurredPosterBand(bitmap: ImageBitmap, upper: Boolean): PosterBlurBand {
    val columns = 64
    val rows = 28
    val bandHeight = (bitmap.height * .20f).toInt().coerceIn(1, bitmap.height)
    val start = if (upper) 0 else bitmap.height - bandHeight
    val pixels = bitmap.toPixelMap(startY = start, height = bandHeight)
    val raw = FloatArray(columns * rows * 3)

    // Reflect the source band outward at its real edge. Each extension
    // therefore blends from the actual nearest edge into the same photo.
    for (y in 0 until rows) {
        val progress = y.toFloat() / (rows - 1)
        val sourceY = ((1f - progress) * (bandHeight - 1)).toInt()
        val sampleY = sourceY.coerceIn(0, bandHeight - 1)
        for (x in 0 until columns) {
            val sampleX = (x * (bitmap.width - 1) / (columns - 1)).coerceIn(0, bitmap.width - 1)
            val c = pixels[sampleX, sampleY]
            val offset = (y * columns + x) * 3
            raw[offset] = c.red
            raw[offset + 1] = c.green
            raw[offset + 2] = c.blue
        }
    }

    // A separable Gaussian kernel is equivalent to a 2D Gaussian filter.
    // Use a little less blur next to the artwork, more toward the outer edge.
    fun gaussian(input: FloatArray, sigma: Float): FloatArray {
        val radius = (sigma * 3f).toInt().coerceAtLeast(1)
        val kernel = FloatArray(2 * radius + 1) { index ->
            val d = (index - radius).toFloat()
            exp((-d * d / (2f * sigma * sigma)).toDouble()).toFloat()
        }
        val sum = kernel.sum()
        for (i in kernel.indices) kernel[i] /= sum
        val horizontal = FloatArray(input.size)
        val output = FloatArray(input.size)
        for (y in 0 until rows) for (x in 0 until columns) for (channel in 0..2) {
            var value = 0f
            for (k in -radius..radius) {
                val sx = (x + k).coerceIn(0, columns - 1)
                value += input[(y * columns + sx) * 3 + channel] * kernel[k + radius]
            }
            horizontal[(y * columns + x) * 3 + channel] = value
        }
        for (y in 0 until rows) for (x in 0 until columns) for (channel in 0..2) {
            var value = 0f
            for (k in -radius..radius) {
                val sy = (y + k).coerceIn(0, rows - 1)
                value += horizontal[(sy * columns + x) * 3 + channel] * kernel[k + radius]
            }
            output[(y * columns + x) * 3 + channel] = value
        }
        return output
    }

    val near = gaussian(raw, 1.8f)
    val far = gaussian(raw, 5.0f)
    val output = ImageBitmap(columns, rows)
    val canvas = BitmapCanvas(output)
    val paint = Paint()
    var r = 0f
    var g = 0f
    var b = 0f
    for (y in 0 until rows) {
        val progress = y.toFloat() / (rows - 1)
        val distance = if (upper) 1f - progress else progress
        val mix = (distance * 1.8f).coerceIn(0f, 1f)
        for (x in 0 until columns) {
            val i = (y * columns + x) * 3
            fun channel(c: Int) = (near[i + c] * (1f - mix) + far[i + c] * mix).coerceIn(0f, 1f)
            val red = channel(0)
            val green = channel(1)
            val blue = channel(2)
            paint.color = Color(red, green, blue)
            canvas.drawRect(x.toFloat(), y.toFloat(), (x + 1).toFloat(), (y + 1).toFloat(), paint)
            r += red
            g += green
            b += blue
        }
    }
    val count = (columns * rows).toFloat()
    return PosterBlurBand(output, Color(r / count, g / count, b / count))
}

@Composable
private fun PosterEdgeBackdrop(
    bitmap: ImageBitmap,
    top: Dp,
    height: Dp,
    upperFeather: Dp,
    lowerFeather: Dp,
    modifier: Modifier = Modifier,
) {
    val (upper, lower) = remember(bitmap) {
        // If a device cannot read image pixels, retain a smooth colour
        // background rather than falling back to stretched image strips.
        runCatching { blurredPosterBand(bitmap, upper = true) }.getOrNull() to
            runCatching { blurredPosterBand(bitmap, upper = false) }.getOrNull()
    }
    val topColor = upper?.mean ?: Walnut
    val bottomColor = lower?.mean ?: Walnut
    Canvas(modifier) {
        val w = size.width.toInt().coerceAtLeast(1)
        val h = size.height.toInt().coerceAtLeast(1)
        val y = top.roundToPx().coerceIn(0, h)
        val bottom = (y + height.roundToPx()).coerceIn(y, h)
        // Extend the blurred bands under the original artwork's alpha mask.
        val upperEnd = (y + upperFeather.roundToPx()).coerceIn(0, h)
        val lowerStart = (bottom - lowerFeather.roundToPx()).coerceIn(0, h)

        // This soft gradient also covers the side gutters on wider screens.
        drawRect(Brush.verticalGradient(listOf(topColor, bottomColor)))
        if (upperEnd > 0 && upper != null) {
            drawImage(upper.image, dstOffset = IntOffset.Zero, dstSize = IntSize(w, upperEnd))
        }
        if (lowerStart < h && lower != null) {
            drawImage(lower.image, dstOffset = IntOffset(0, lowerStart), dstSize = IntSize(w, h - lowerStart))
        }
    }
}
