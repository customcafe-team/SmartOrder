package com.cafeorder.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

enum class PageMotionDirection { FORWARD, BACK, TAB, SLIDE_FORWARD, SLIDE_BACK }

/**
 * Animate only the newly visible content. The outgoing screen is not kept
 * composed, so network effects and account-scoped data retain their existing lifecycle.
 */
@Composable
fun PageMotion(
    pageKey: Any?,
    direction: PageMotionDirection,
    modifier: Modifier = Modifier,
    retainPageState: Boolean = false,
    stateOwner: Any? = null,
    content: @Composable () -> Unit,
) {
    var appeared by remember { mutableStateOf(false) }
    val progress = remember(pageKey) { Animatable(if (appeared) 0f else 1f) }
    val motion = remember(pageKey) { direction }
    SideEffect { appeared = true }
    LaunchedEffect(progress) {
        if (progress.value < 1f) {
            progress.animateTo(1f, tween(
                durationMillis = when (motion) {
                    PageMotionDirection.TAB -> 160
                    PageMotionDirection.SLIDE_FORWARD, PageMotionDirection.SLIDE_BACK -> 270
                    else -> 210
                },
                easing = FastOutSlowInEasing,
            ))
        }
    }
    val distance = with(LocalDensity.current) {
        when (motion) {
            PageMotionDirection.FORWARD -> 20.dp.toPx()
            PageMotionDirection.BACK -> -16.dp.toPx()
            PageMotionDirection.TAB, PageMotionDirection.SLIDE_FORWARD, PageMotionDirection.SLIDE_BACK -> 0f
        }
    }
    Box(modifier.background(MaterialTheme.colorScheme.background).clipToBounds()) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            val remaining = 1f - progress.value
            translationX = when (motion) {
                PageMotionDirection.SLIDE_FORWARD -> size.width * remaining
                PageMotionDirection.SLIDE_BACK -> -size.width * remaining
                else -> distance * remaining
            }
            // Avoid a blank frame, even if animation is interrupted by a slow device.
            alpha = 1f - remaining * (if (motion == PageMotionDirection.TAB) 0.10f else 0.07f)
        }) {
            if (retainPageState) {
                key(stateOwner) {
                    RetainedPageContent(pageKey, motion, content)
                }
            } else content()
        }
    }
}

/** Restore saveable scroll positions, not the outgoing live composition or its effects. */
@Composable
private fun RetainedPageContent(pageKey: Any?, direction: PageMotionDirection, content: @Composable () -> Unit) {
    val holder = rememberSaveableStateHolder()
    val history = remember { mutableListOf<String>() }
    val key = if (pageKey == null) "null-page" else "page:$pageKey"
    SideEffect {
        val old = history.lastOrNull()
        if (old != key) {
            if (old != null && direction in setOf(PageMotionDirection.BACK, PageMotionDirection.SLIDE_BACK, PageMotionDirection.TAB)) {
                holder.removeState(old)
                history.remove(old)
            }
            if (direction == PageMotionDirection.TAB) {
                history.filter { it != key }.forEach(holder::removeState)
                history.clear()
            }
            history.remove(key)
            history.add(key)
            while (history.size > 6) holder.removeState(history.removeAt(0))
        }
    }
    holder.SaveableStateProvider(key, content)
}
