package com.cafeorder.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.getPlatform
import com.cafeorder.app.ui.theme.Cream
import com.cafeorder.app.ui.theme.Paper
import com.cafeorder.app.ui.theme.Walnut
import com.cafeorder.app.ui.theme.PhotoShade
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

// Register only the actual, visible header action, not every entry in the navigation stack.
// A disabled header also takes precedence over any header beneath it.
private class BackAction(val enabled: () -> Boolean, val invoke: () -> Unit)
private class BackActionRegistry {
    private val actions = mutableStateListOf<BackAction>()
    val current: BackAction? get() = actions.lastOrNull()
    fun add(action: BackAction) { actions.add(action) }
    fun remove(action: BackAction) { actions.remove(action) }
}
private val LocalBackActions = compositionLocalOf<BackActionRegistry?> { null }
internal val LocalCafeFeedback = compositionLocalOf<(String) -> Unit> { {} }

@Composable
internal fun RegisterSwipeBackAction(enabled: Boolean, onBack: () -> Unit) {
    val registry = LocalBackActions.current ?: return
    val latestEnabled = rememberUpdatedState(enabled)
    val latestBack = rememberUpdatedState(onBack)
    val action = remember(registry) { BackAction({ latestEnabled.value }, { latestBack.value() }) }
    DisposableEffect(registry, action) {
        registry.add(action)
        onDispose { registry.remove(action) }
    }
}

internal fun isEdgeBackDrag(dx: Float, dy: Float, slop: Float): Boolean =
    dx > slop && dx > abs(dy) * 1.3f

internal fun shouldCommitEdgeBack(distance: Float, width: Float, minimum: Float): Boolean =
    width > 0f && distance >= maxOf(minimum, width * .30f)

/**
 * Android system Back and iOS leading-edge drag share the visible header action.
 * On iOS a cached image, not a second live composition, reveals the previous page.
 */
@Composable
fun CafeInteractionHost(
    state: AppState,
    modifier: Modifier = Modifier,
    entryId: Long = 0L,
    parentEntryId: Long? = null,
    activeEntryIds: List<Long> = listOf(entryId),
    contentTopInset: Dp = 0.dp,
    capturePreview: Boolean = true,
    interceptSystemBack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val registry = remember(state) { BackActionRegistry() }
    val ios = remember { getPlatform().supportsEdgeSwipeBack }
    val scope = rememberCoroutineScope()
    val cache = remember(state, ios) { if (ios) BackPreviewCache() else null }
    val captureLayer = if (ios) rememberGraphicsLayer() else null
    SideEffect { cache?.retainEntries(activeEntryIds) }
    DisposableEffect(cache) { onDispose { cache?.dispose() } }
    val latestEntryId = rememberUpdatedState(entryId)
    val latestParentEntryId = rememberUpdatedState(parentEntryId)
    var preview by remember(state) { mutableStateOf<BackPreviewFrame?>(null) }
    var offset by remember(state) { mutableStateOf(0f) }
    var settling by remember(state) { mutableStateOf(false) }
    val density = LocalDensity.current
    val topInsetPx = with(density) { contentTopInset.toPx() }
    // A hidden header on a subpage is usually a busy/unsafe-to-leave state. Consume,
    // rather than exiting the Activity or bypassing the order's existing guard.
    PlatformBackHandler(enabled = registry.current != null || interceptSystemBack) {
        val action = registry.current
        if (!settling && action?.enabled() == true) action.invoke()
    }
    val edge = with(density) { 24.dp.toPx() }
    val minimum = with(density) { 72.dp.toPx() }
    val gesture = if (!ios) Modifier else Modifier.pointerInput(registry, edge, minimum) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!settling && offset == 0f) cache?.captureBeforeTouch(scope)
            val target = registry.current
            if (settling || target == null || !target.enabled() || down.position.x > edge)
                return@awaitEachGesture
            val width = size.width.toFloat()
            if (width <= 0f) return@awaitEachGesture
            var dragging = false
            var commit = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (registry.current !== target || !target.enabled() || event.changes.size != 1 || change.isConsumed)
                        break
                    val dx = change.position.x - down.position.x
                    val dy = change.position.y - down.position.y
                    if (!change.pressed) {
                        if (dragging) {
                            change.consume()
                            commit = shouldCommitEdgeBack(offset, width, minimum)
                        }
                        break
                    }
                    if (!dragging) {
                        if (isEdgeBackDrag(dx, dy, viewConfiguration.touchSlop)) {
                            dragging = true
                            preview = cache?.previous(latestEntryId.value, latestParentEntryId.value)
                        }
                        else if (abs(dy) > viewConfiguration.touchSlop ||
                            dx < -viewConfiguration.touchSlop) break
                    }
                    if (dragging) {
                        change.consume()
                        offset = dx.coerceIn(0f, width)
                    }
                }
            } finally {
                if (dragging) {
                    settling = true
                    val start = offset
                    val finish = commit
                    scope.launch {
                        try {
                            Animatable(start).animateTo(if (finish) width else 0f,
                                tween(if (finish) 150 else 190, easing = FastOutSlowInEasing)) {
                                offset = value
                            }
                            if (finish && registry.current === target && target.enabled()) {
                                target.invoke()
                            }
                        } finally {
                            offset = 0f
                            preview = null
                            settling = false
                        }
                    }
                } else {
                    offset = 0f
                    preview = null
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalBackActions provides registry,
        LocalBackPreview provides cache,
        LocalCafeFeedback provides state::showFeedback,
    ) {
        Box(modifier.clipToBounds().background(Cream).then(gesture)) {
            val previousFrame = preview
            if (previousFrame != null && offset > 0f) {
                Canvas(Modifier.fillMaxSize().background(Paper)) {
                    val image = previousFrame.image
                    // Never stretch a portrait snapshot into a different device orientation.
                    if (kotlin.math.abs(image.width - size.width) < 2f) {
                        val progress = (offset / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        drawImage(image, topLeft = Offset(
                            -size.width * .16f * (1f - progress),
                            previousFrame.topInsetPx - topInsetPx,
                        ))
                        drawRect(PhotoShade.copy(alpha = .10f * (1f - progress)))
                    }
                }
            }
            val captureModifier = if (cache != null && captureLayer != null) Modifier.drawWithContent {
                captureLayer.record { this@drawWithContent.drawContent() }
                drawLayer(captureLayer)
                cache.onRecorded(scope, entryId, cache.currentPage, captureLayer, topInsetPx, capturePreview)
            } else Modifier
            Box(Modifier.fillMaxSize().graphicsLayer { translationX = offset }
                .then(captureModifier).background(Paper)) {
                content()
            }
            val feedback = state.feedback
            LaunchedEffect(state, feedback?.id) {
                if (feedback != null) {
                    delay(2200)
                    state.dismissFeedback(feedback.id)
                }
            }
            if (feedback != null) {
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .padding(start = 20.dp, end = 20.dp, bottom = 72.dp)
                        .widthIn(max = 340.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    shape = RoundedCornerShape(24.dp),
                    color = Walnut,
                    contentColor = Paper,
                    shadowElevation = 3.dp,
                ) {
                    Text(
                        feedback.message,
                        Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                        color = Paper,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
