package com.captechomar.widgets.ui.tools

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

private const val BREATH_MS = 4000
private val DURATIONS = listOf(1, 2, 3, 5, 10)

/** A soft, slightly wobbling rounded blob filling the box at [x], [y] of size [w] x [h]. */
private fun blob(x: Float, y: Float, w: Float, h: Float, phase: Float, seed: Float): Path {
    val path = Path()
    val steps = 90
    val cx = x + w / 2f
    val cy = y + h / 2f
    for (i in 0..steps) {
        val a = (2 * PI * i / steps).toFloat()
        val c = cos(a)
        val s = sin(a)
        // a squarish curve, pushed in and out a little so it never looks like a plain rounded rectangle
        val wob = 1f + 0.025f * sin(3 * a + phase + seed) + 0.018f * sin(2 * a - phase * 1.3f + seed * 2)
        val px = cx + w / 2f * sign(c) * abs(c).pow(2f / 3.2f) * wob
        val py = cy + h / 2f * sign(s) * abs(s).pow(2f / 3.2f) * wob
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    return path
}

/** Breathe in and out with two blobs: pick how long, then follow the one that grows. */
@Composable
fun BreathingTool() {
    var minutes by rememberSaveable { mutableIntStateOf(1) }
    var running by rememberSaveable { mutableStateOf(false) }
    var finished by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (!running) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Text(
                    if (finished) "Well done. Take a moment before you go on." else "How many minutes would you like to breathe for?",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Choice(DURATIONS.map { "$it" }, DURATIONS.indexOf(minutes).coerceAtLeast(0)) { minutes = DURATIONS[it] }
                androidx.compose.material3.Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Breathe in for four seconds as the lower shape grows, then out for four as the upper one does.",
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                    )
                }
            }
            // a big pill like the coin tool's Flip button; it squares off a little while held down
            val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val pressed by press.collectIsPressedAsState()
            val radius by animateDpAsState(if (pressed) 30.dp else 60.dp, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium), label = "radius")
            // the space below the text is the button's, so it sits in the middle of it
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Button(
                    onClick = { finished = false; running = true },
                    shape = RoundedCornerShape(radius),
                    interactionSource = press,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary,
                    ),
                    modifier = Modifier.fillMaxWidth(0.85f).height(120.dp),
                ) { Text(if (finished) "Again" else "Start", style = MaterialTheme.typography.headlineMedium) }
            }
        } else {
            Session(minutes * 60, onStop = { running = false }, onDone = { running = false; finished = true })
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Session(seconds: Int, onStop: () -> Unit, onDone: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val level = remember { Animatable(0f) }
    var breatheIn by remember { mutableStateOf(true) }
    var left by remember { mutableIntStateOf(seconds) }
    var phase by remember { mutableFloatStateOf(0f) }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    // the countdown
    LaunchedEffect(Unit) {
        val end = System.currentTimeMillis() + seconds * 1000L
        while (true) {
            val remaining = end - System.currentTimeMillis()
            if (remaining <= 0) break
            left = ((remaining + 999) / 1000).toInt()
            delay(200)
        }
        onDone()
    }
    // the breathing: in (lower blob grows), out (upper blob grows)
    LaunchedEffect(Unit) {
        while (true) {
            breatheIn = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            level.animateTo(1f, tween(BREATH_MS, easing = FastOutSlowInEasing))
            breatheIn = false
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            level.animateTo(0f, tween(BREATH_MS, easing = FastOutSlowInEasing))
        }
    }
    // a slow drift so the edges keep moving
    LaunchedEffect(Unit) {
        var last = System.nanoTime()
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                phase += (now - last) / 1_000_000_000f * 1.2f
                last = now
            }
        }
    }

    Box(Modifier.weight(1f).fillMaxWidth()) {
        BreathingBlobs(level.value, breatheIn, phase)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text("%d:%02d left".format(left / 60, left % 60), style = MaterialTheme.typography.titleMedium)
        FilledTonalButton(onClick = onStop) { Text("Stop") }
    }
}

/**
 * The two blobs: at [level] 1 the lower one is large and the upper one small, at 0 the other way round. "Breathe in"
 * is written in the lower blob and follows it as it grows; "Breathe out" comes from the upper one.
 */
@Composable
private fun BreathingBlobs(level: Float, breatheIn: Boolean, phase: Float) {
    val scheme = MaterialTheme.colorScheme
    val top = scheme.primaryContainer
    val bottom = scheme.tertiaryContainer
    val inAlpha by androidx.compose.animation.core.animateFloatAsState(if (breatheIn) 1f else 0f, tween(500), label = "in")
    val outAlpha by androidx.compose.animation.core.animateFloatAsState(if (breatheIn) 0f else 1f, tween(500), label = "out")
    val small = 0.16f
    val big = 0.82f
    val gapF = 0.015f
    val topF = small + (big - small) * (1f - level)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().padding(vertical = 4.dp)) {
        val hDp = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val gap = h * gapF
            val topH = h * topF
            val botH = h - topH - gap
            // the upper blob is a little narrower, as in the reference
            val topInset = w * 0.04f * (0.3f + 0.7f * level)
            drawPath(blob(topInset, 0f, w - 2 * topInset, topH, phase, 0f), top)
            drawPath(blob(0f, topH + gap, w, botH, phase, 2f), bottom)
        }
        val style = MaterialTheme.typography.headlineMedium.copy(fontSize = 32.sp, fontWeight = FontWeight.Bold)
        // each word sits in the middle of its own blob
        val topMid = hDp * topF / 2f
        val botMid = hDp * (topF + gapF) + hDp * (1f - topF - gapF) / 2f
        Text(
            "Breathe out", style = style, color = scheme.onPrimaryContainer,
            modifier = Modifier.align(Alignment.TopCenter).offset(y = topMid - 20.dp).graphicsLayer { alpha = outAlpha },
        )
        Text(
            "Breathe in", style = style, color = scheme.onTertiaryContainer,
            modifier = Modifier.align(Alignment.TopCenter).offset(y = botMid - 20.dp).graphicsLayer { alpha = inAlpha },
        )
    }
}
