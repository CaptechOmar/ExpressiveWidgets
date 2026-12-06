package com.captechomar.widgets.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The page change animation of the Tools and Widgets tabs, fitted to a 120 fps recording of the reference app.
 *
 * Leaving: the whole page fades out over [EXIT_MS] on an accelerating curve while it drifts up, lower items
 * further than upper ones ([EXIT_BASE_DP] plus [EXIT_STEP_DP] per item).
 *
 * Arriving: every item has one spring (progress 0 to 1, a little bouncy) that drives three things together:
 * it rises into place from below, grows from [START_SCALE] to full size and fades in. Items start one after
 * another from the top, and lower items start lower ([RISE_BASE_DP] plus [RISE_STEP_DP] per item), so they
 * travel further, overshoot slightly and settle last. On a tab change the new page starts [TAB_ENTER_DELAY_MS]
 * after the old one begins to leave, so the two overlap for a moment.
 *
 * Each tab has its own instance, so the page that leaves and the one that arrives are on screen together.
 * Items opt in with [pageItem]. Nothing runs again until the page changes, so scrolling, opening a tool or
 * tapping the tab you are already on never replays it.
 */
@Stable
class PageAnim(intro: Boolean = false, private val parent: PageAnim? = null) {
    // with [intro] the first page starts hidden and comes in the same way as after a tab change (opening the app)
    private var pendingIntro = intro
    private val exit = Animatable(0f)
    // a page inside the tab (a category list) leaves together with the tab, so it follows the tab's exit
    private val exitSource: PageAnim get() = parent ?: this
    /** 0 = not shown yet, 1 = at rest; a little above 1 is the overshoot. */
    private val progress = List(SLOTS) { Animatable(if (intro) 0f else 1f) }

    /** The page fades out and drifts up; it stays composed while the next page comes in over it. */
    suspend fun leave() {
        exit.animateTo(1f, tween(EXIT_MS, easing = FastOutLinearInEasing))
    }

    /** Puts the page back at rest, used once it has left or when a change is cut short. */
    suspend fun reset() {
        exit.snapTo(0f)
        progress.forEach { it.snapTo(1f) }
    }

    /** Opening the app plays the page's entrance once; any other time it just settles. */
    suspend fun introOrSettle() {
        if (pendingIntro) {
            pendingIntro = false
            reveal()
        } else {
            reset()
        }
    }

    /** Takes every item off screen, ready for [reveal]. */
    suspend fun hide() {
        progress.forEach { it.snapTo(0f) }
    }

    /** Brings the items in one after another from the top; [baseDelayMs] holds the first one back. */
    suspend fun reveal(baseDelayMs: Long = 0) {
        coroutineScope {
            for (i in 0 until SLOTS) {
                val wait = baseDelayMs + (STAGGER_MS * minOf(i, MAX_STAGGERED)).toLong()
                launch {
                    delay(wait)
                    progress[i].animateTo(1f, spring(dampingRatio = DAMPING, stiffness = STIFFNESS, visibilityThreshold = 0.001f))
                }
            }
        }
    }

    internal fun applyTo(scope: GraphicsLayerScope, index: Int) = with(scope) {
        val i = index.coerceIn(0, SLOTS - 1)
        val e = exitSource.exit.value
        val p = progress[i].value
        val rise = (RISE_BASE_DP + RISE_STEP_DP * minOf(i, 4)) * (1f - p)
        val drift = (EXIT_BASE_DP + EXIT_STEP_DP * minOf(i, 5)) * e
        translationY = (rise - drift) * density
        val s = START_SCALE + (1f - START_SCALE) * p
        scaleX = s
        scaleY = s
        alpha = p.coerceIn(0f, 1f) * (1f - e)
    }

    companion object {
        /** On a tab change the new page starts this long after the old one begins to leave. */
        const val TAB_ENTER_DELAY_MS = 110L
        private const val SLOTS = 12
        private const val EXIT_MS = 230
        private const val EXIT_BASE_DP = 16f
        private const val EXIT_STEP_DP = 6f
        private const val RISE_BASE_DP = 62f
        private const val RISE_STEP_DP = 16f
        private const val START_SCALE = 0.88f
        private const val DAMPING = 0.7f
        private const val STIFFNESS = 180f
        private const val STAGGER_MS = 30
        private const val MAX_STAGGERED = 8
    }
}

val LocalPageAnim = staticCompositionLocalOf<PageAnim?> { null }

/** Takes part in the tab change animation; [index] is the item's position from the top of its page. */
@Composable
fun Modifier.pageItem(index: Int): Modifier {
    val anim = LocalPageAnim.current ?: return this
    return this.graphicsLayer { anim.applyTo(this, index) }
}
