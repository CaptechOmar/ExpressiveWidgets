package com.captechomar.widgets.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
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
 * The page change animation of the Tools and Widgets tabs, timed from a 120 fps screen recording.
 *
 * Switching tabs plays once, in two steps:
 *  1. Exit, 0 to 150 ms: the old page slides up a little (lower items slightly more) and fades to about a third.
 *  2. Enter, from 150 ms: the new page's items come in one after another, [STAGGER_MS] ms apart from the top.
 *     Each rises from [RISE_DP] below on its own spring while fading in over 200 ms: items near the top are
 *     close to critically damped, items further down get bouncier (about 9% overshoot for the lowest).
 *
 * Items opt in with [pageItem]. Nothing here runs again until the tab changes, so scrolling, opening a
 * tool or tapping the tab you are already on never replays it.
 */
@Stable
class PageAnim(intro: Boolean = false, private val parent: PageAnim? = null) {
    // with [intro] the first page starts hidden and comes in the same way as after a tab change (opening the app)
    private var pendingIntro = intro
    // the Widgets page has big cards, so it comes in softer and slower than the Tools page
    private var soft = false
    private val exit = Animatable(0f)
    // a page inside the tab (a category list) leaves together with the tab, so it follows the tab's exit
    private val exitSource: PageAnim get() = parent ?: this
    /** 1 = a full [RISE_DP] below its place, 0 = at rest, below 0 = the overshoot past it. */
    private val rise = List(SLOTS) { Animatable(if (intro) 1f else 0f) }
    /** 0 = not yet visible, 1 = fully in. */
    private val fade = List(SLOTS) { Animatable(if (intro) 0f else 1f) }

    /**
     * Runs the whole change. [swap] is called at the moment the old page has left, and must put the new page
     * on screen. With [change] false (the tab was switched back before the swap) it only settles the page.
     */
    suspend fun transition(change: Boolean, soft: Boolean = false, swap: () -> Unit) {
        this.soft = soft
        if (!change && pendingIntro) {
            pendingIntro = false
            playEnter()
            return
        }
        pendingIntro = false
        if (!change) {
            exit.animateTo(0f, tween(100, easing = LinearEasing))
            rise.forEach { it.snapTo(0f) }
            fade.forEach { it.snapTo(1f) }
            return
        }
        exit.animateTo(1f, tween(EXIT_MS, easing = LinearEasing))
        // set up the new page's first frame before it exists, so it never shows at rest for a frame
        rise.forEach { it.snapTo(1f) }
        fade.forEach { it.snapTo(0f) }
        swap()
        exit.snapTo(0f)
        playEnter()
    }

    /** Takes every item off screen, ready for [reveal]. */
    suspend fun hide() {
        rise.forEach { it.snapTo(1f) }
        fade.forEach { it.snapTo(0f) }
    }

    /** Brings the items in one after another from the top, as after a tab change. */
    suspend fun reveal() = playEnter()

    private suspend fun playEnter() {
        val stiffness = if (soft) SOFT_STIFFNESS else STIFFNESS
        val fadeMs = if (soft) SOFT_FADE_MS else FADE_MS
        val stagger = if (soft) SOFT_STAGGER_MS else STAGGER_MS
        coroutineScope {
            for (i in 0 until SLOTS) {
                // one after another: each item waits for its turn (invisible until then), then rises on its own spring
                val wait = (stagger * minOf(i, MAX_STAGGERED)).toLong()
                launch { delay(wait); rise[i].animateTo(0f, spring(dampingRatio = damping(i), stiffness = stiffness, visibilityThreshold = 0.001f)) }
                launch { delay(wait); fade[i].animateTo(1f, tween(fadeMs, easing = LinearOutSlowInEasing)) }
            }
        }
    }

    internal fun applyTo(scope: GraphicsLayerScope, index: Int) = with(scope) {
        val i = index.coerceIn(0, SLOTS - 1)
        val e = exitSource.exit.value
        translationY = (-(EXIT_BASE_DP + EXIT_STEP_DP * minOf(i, 5)) * e + RISE_DP * rise[i].value) * density
        alpha = (1f - (1f - EXIT_END_ALPHA) * e) * fade[i].value
    }

    private fun damping(i: Int) = if (soft) 0.88f - 0.18f * (minOf(i, 5) / 5f) else 0.85f - 0.25f * (minOf(i, 5) / 5f)

    companion object {
        private const val SLOTS = 12
        private const val EXIT_MS = 150
        private const val FADE_MS = 200
        private const val STIFFNESS = 250f
        private const val RISE_DP = 55f
        private const val EXIT_BASE_DP = 7f
        private const val EXIT_STEP_DP = 1.5f
        private const val EXIT_END_ALPHA = 0.35f
        private const val STAGGER_MS = 45
        private const val SOFT_STIFFNESS = 150f
        private const val SOFT_FADE_MS = 340
        private const val SOFT_STAGGER_MS = 60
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
