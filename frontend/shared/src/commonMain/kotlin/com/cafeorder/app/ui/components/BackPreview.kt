package com.cafeorder.app.ui.components

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Local page identities are scoped to a unique navigation entry, not merely its Route type. */
internal data class PreviewPage(val key: Any, val backKey: Any? = null)
internal data class PreviewAddress(val entry: Long, val page: Any)
internal data class BackPreviewFrame(val image: ImageBitmap, val topInsetPx: Float)
private object RootPreviewPage

/** A local detail must never preview an unrelated parent route if its frame is missing. */
internal fun backPreviewTarget(entry: Long, localBackKey: Any?, parentAddress: PreviewAddress?): PreviewAddress? =
    localBackKey?.let { PreviewAddress(entry, it) } ?: parentAddress

/**
 * In-memory visual frames only. No hidden composables, duplicate network effects, saved
 * screenshots, or navigation callbacks. Cache keys are account- and entry-scoped.
 */
internal class BackPreviewCache {
    private data class Registration(val token: Any, val page: PreviewPage)
    private data class Recorded(
        val address: PreviewAddress,
        val page: PreviewPage,
        val layer: GraphicsLayer,
        val topInsetPx: Float,
        val captureAllowed: Boolean,
    )

    private val registrations = mutableStateListOf<Registration>()
    private val frames = linkedMapOf<PreviewAddress, BackPreviewFrame>()
    private val lastVisible = mutableMapOf<Long, PreviewAddress>()
    private var activeEntries: Set<Long> = emptySet()
    private var recorded: Recorded? = null
    private var captureJob: Job? = null

    val currentPage: PreviewPage
        get() = registrations.lastOrNull()?.page ?: PreviewPage(RootPreviewPage)

    fun register(token: Any, page: PreviewPage) { registrations.add(Registration(token, page)) }
    fun unregister(token: Any) { registrations.removeAll { it.token === token } }

    fun retainEntries(entries: List<Long>) {
        activeEntries = entries.toSet()
        frames.keys.retainAll { it.entry in activeEntries }
        lastVisible.keys.retainAll(activeEntries)
    }

    /** Called after recording the currently visible, untranslated page. */
    fun onRecorded(
        scope: CoroutineScope,
        entry: Long,
        page: PreviewPage,
        layer: GraphicsLayer,
        topInsetPx: Float,
        captureAllowed: Boolean,
    ) {
        val address = PreviewAddress(entry, page.key)
        val previous = recorded
        recorded = Recorded(address, page, layer, topInsetPx, captureAllowed)
        lastVisible[entry] = address
        if (!captureAllowed) {
            frames.remove(address)
            captureJob?.cancel()
            return
        }
        if (previous == null || previous.address != address || previous.topInsetPx != topInsetPx ||
            previous.layer !== layer || !previous.captureAllowed) {
            // Avoid capturing the first, still-entering animation frame.
            schedule(scope, delayMillis = 320)
        }
    }

    /** The tap before navigating can refresh the outgoing image at its exact scroll position. */
    fun captureBeforeTouch(scope: CoroutineScope) {
        if (recorded?.captureAllowed == true) schedule(scope, delayMillis = 0)
    }

    private fun schedule(scope: CoroutineScope, delayMillis: Long) {
        val expected = recorded ?: return
        captureJob?.cancel()
        captureJob = scope.launch {
            if (delayMillis != 0L) delay(delayMillis)
            val source = recorded ?: return@launch
            if (source.address != expected.address || source.layer !== expected.layer ||
                !source.captureAllowed || source.address.entry !in activeEntries) return@launch
            try {
                val image = source.layer.toImageBitmap()
                // The render layer may already contain another screen when capture returns.
                if (recorded?.address == source.address && recorded?.layer === source.layer &&
                    recorded?.topInsetPx == source.topInsetPx &&
                    source.address.entry in activeEntries && recorded?.captureAllowed == true &&
                    image.width > 0 && image.height > 0) {
                    frames.remove(source.address)
                    frames[source.address] = BackPreviewFrame(image, source.topInsetPx)
                    while (frames.size > 6) frames.remove(frames.keys.first())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Capture is visual polish only; never prevent or repeat the actual Back action.
            }
        }
    }

    fun previous(entry: Long, parentEntry: Long?): BackPreviewFrame? {
        val source = recorded?.takeIf { it.address.entry == entry } ?: return null
        val target = backPreviewTarget(entry, source.page.backKey, parentEntry?.let { lastVisible[it] })
        return target?.let { frames[it] }
    }

    fun dispose() {
        captureJob?.cancel()
        frames.clear()
        lastVisible.clear()
        recorded = null
    }
}

internal val LocalBackPreview = compositionLocalOf<BackPreviewCache?> { null }

/** Register the actual local subpage, e.g. search results -> result details. */
@Composable
internal fun RegisterBackPreviewPage(pageKey: Any, backPageKey: Any? = null) {
    val cache = LocalBackPreview.current ?: return
    val token = remember { Any() }
    DisposableEffect(cache, token, pageKey, backPageKey) {
        cache.register(token, PreviewPage(pageKey, backPageKey))
        onDispose { cache.unregister(token) }
    }
}

@Composable
internal expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
