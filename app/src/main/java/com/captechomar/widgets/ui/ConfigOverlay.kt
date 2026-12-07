package com.captechomar.widgets.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import com.captechomar.widgets.widgets.WidgetUpdater

/** Opens a placed widget's settings as a page inside the app. */
val LocalOpenWidgetConfig = staticCompositionLocalOf<(Int) -> Unit> { {} }

/** Animation state shared by the settings page and the page beneath it. */
class ConfigNav {
    val enterP = mutableFloatStateOf(0f)
    val backP = mutableFloatStateOf(0f)
    val leaveP = mutableFloatStateOf(0f)
    var edgeRight by mutableStateOf(false)
    var committing by mutableStateOf(false)

    /** Scale of the page underneath: shrunken while the settings are open, popping back as they leave. */
    fun baseScale(open: Boolean): Float =
        if (!open) 1f else 1f - 0.08f * (1f - backP.floatValue.coerceIn(0f, 1f)) * enterP.floatValue.coerceIn(0f, 1f)
}

/**
 * Settings page laid over the widgets page. Going back uses the same order as the tools pages: the leaving page
 * fades, is removed, and only a few frames later are the animation values reset, so it can never flash again.
 */
@Composable
fun ConfigOverlay(widgetId: Int, nav: ConfigNav, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { animate(nav.enterP.floatValue, 1f, animationSpec = tween(220)) { v, _ -> nav.enterP.floatValue = v } }

    suspend fun commitPop() {
        if (nav.committing) return
        nav.committing = true
        coroutineScope {
            launch { animate(nav.leaveP.floatValue, 1f, animationSpec = tween(170)) { v, _ -> nav.leaveP.floatValue = v } }
            animate(nav.backP.floatValue, 1f, animationSpec = spring(dampingRatio = 0.7f, stiffness = 800f)) { v, _ -> nav.backP.floatValue = v }
        }
        // take the page out first, and reset the animation only when nothing depends on it any more
        Snapshot.withMutableSnapshot { onClose() }
        repeat(3) { withFrameNanos { } }
        Snapshot.withMutableSnapshot {
            nav.backP.floatValue = 0f
            nav.leaveP.floatValue = 0f
            nav.enterP.floatValue = 0f
            nav.committing = false
        }
    }

    PredictiveBackHandler(enabled = true) { events ->
        try {
            events.collect { e ->
                if (nav.committing) return@collect
                nav.edgeRight = e.swipeEdge == androidx.activity.BackEventCompat.EDGE_RIGHT
                nav.backP.floatValue = e.progress
                nav.leaveP.floatValue = e.progress
            }
            if (!nav.committing) scope.launch { commitPop() }
        } catch (c: CancellationException) {
            if (nav.committing) throw c
            scope.launch {
                launch { animate(nav.leaveP.floatValue, 0f, animationSpec = tween(180)) { v, _ -> nav.leaveP.floatValue = v } }
                animate(nav.backP.floatValue, 0f, animationSpec = tween(180)) { v, _ -> nav.backP.floatValue = v }
            }
            throw c
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val lv = nav.leaveP.floatValue.coerceIn(0f, 1f)
                val enter = nav.enterP.floatValue.coerceIn(0f, 1f)
                val scale = (0.94f + 0.06f * enter) * (1f - 0.1f * lv)
                scaleX = scale; scaleY = scale
                translationX = (if (nav.edgeRight) -1f else 1f) * size.width * 0.06f * lv
                alpha = (enter * (1f - lv)).coerceIn(0f, 1f)
                shape = RoundedCornerShape(28.dp)
                clip = lv > 0f || enter < 1f
            }
            .background(MaterialTheme.colorScheme.background)
            // blank space must not let taps through to the page underneath
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        WidgetConfigContent(widgetId) { kind ->
            WidgetUpdater.update(context.applicationContext, kind, widgetId)
            if (!nav.committing) scope.launch { commitPop() }
        }
    }
}
