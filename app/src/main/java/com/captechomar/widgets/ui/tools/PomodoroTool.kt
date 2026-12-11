package com.captechomar.widgets.ui.tools

import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.captechomar.widgets.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- saved presets

private class PomPreset(val name: String, val seconds: Int)

private fun prefs(c: Context) = c.getSharedPreferences("pomodoro", Context.MODE_PRIVATE)

private fun loadPresets(c: Context): List<PomPreset> {
    val p = prefs(c)
    if (!p.contains("presets")) return listOf(PomPreset("Focus", 25 * 60), PomPreset("Short", 15 * 60))
    return p.getString("presets", "").orEmpty().lines().mapNotNull { l ->
        val i = l.lastIndexOf('|')
        if (i <= 0) null else l.substring(i + 1).toIntOrNull()?.let { PomPreset(l.substring(0, i), it) }
    }
}

private fun savePresets(c: Context, list: List<PomPreset>) {
    prefs(c).edit().putString("presets", list.joinToString("\n") { "${it.name.replace('|', ' ').replace('\n', ' ')}|${it.seconds}" }).apply()
}

private fun label(sec: Int): String = when {
    sec % 60 == 0 && sec < 3600 -> "${sec / 60} min"
    sec >= 3600 -> "%d:%02d:%02d".format(sec / 3600, sec % 3600 / 60, sec % 60)
    else -> "%d:%02d".format(sec / 60, sec % 60)
}

// ---------------------------------------------------------------- the running session

/** Lives as long as the app process, so leaving the tool does not stop the timer. */
private object Pomodoro {
    var active by mutableStateOf(false)
    var showing by mutableStateOf(false)
    var phase by mutableIntStateOf(0) // 0 focus, 1 break
    var paused by mutableStateOf(false)
    var endAt by mutableLongStateOf(0L)
    var leftMs by mutableLongStateOf(0L)
    var totalMs by mutableLongStateOf(1L)
    var startedAt by mutableLongStateOf(0L)
    var now by mutableLongStateOf(System.currentTimeMillis())
    var focusDone by mutableIntStateOf(0)
    var repeat by mutableStateOf(false)
    var drain by mutableStateOf(true)
    var focusMs = 25 * 60_000L

    fun remaining(): Long = if (paused) leftMs else (endAt - now).coerceAtLeast(0L)

    private fun startPhase(ms: Long) {
        totalMs = ms
        startedAt = now
        endAt = now + ms
        paused = false
    }

    fun begin(seconds: Int) {
        now = System.currentTimeMillis()
        focusMs = seconds * 1000L
        phase = 0
        focusDone = 0
        startPhase(focusMs)
        active = true
        showing = true
    }

    fun toggle() {
        if (paused) {
            endAt = now + leftMs
            paused = false
        } else {
            leftMs = remaining()
            paused = true
        }
    }

    fun adjust(deltaMs: Long) {
        val r = remaining()
        val n = max(1000L, r + deltaMs)
        totalMs = max(n, totalMs + (n - r))
        if (paused) leftMs = n else endAt = now + n
    }

    /** Moves on to the next phase. Returns true when the whole session is over. */
    fun advance(auto: Boolean): Boolean {
        if (phase == 0) {
            focusDone++
            phase = 1
            startPhase(if (focusDone % 4 == 0) 15 * 60_000L else 5 * 60_000L)
        } else {
            if (auto && !repeat) {
                stop()
                return true
            }
            phase = 0
            startPhase(focusMs)
        }
        return false
    }

    fun stop() {
        active = false
        showing = false
        paused = false
    }
}

private fun alert(c: Context) {
    runCatching {
        val v = c.getSystemService(Vibrator::class.java)
        v?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300, 150, 500), -1))
    }
    runCatching { RingtoneManager.getRingtone(c, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play() }
}

// ---------------------------------------------------------------- the tool (setup page)

private class Edit(val index: Int, val preset: PomPreset)

@Composable
fun PomodoroTool() {
    val ctx = LocalContext.current
    var draft by rememberSaveable { mutableIntStateOf(25 * 60) }
    var presets by remember { mutableStateOf(loadPresets(ctx)) }
    var edit by remember { mutableStateOf<Edit?>(null) }
    val haptic = LocalHapticFeedback.current

    // one clock for the session; also moves it on to the next phase when one runs out
    LaunchedEffect(Pomodoro.active) {
        while (Pomodoro.active) {
            Pomodoro.now = System.currentTimeMillis()
            var guard = 0
            while (Pomodoro.active && !Pomodoro.paused && Pomodoro.endAt <= Pomodoro.now && guard++ < 8) {
                alert(ctx)
                Pomodoro.advance(true)
            }
            delay(200)
        }
    }

    fun start(sec: Int) {
        if (sec <= 0) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        Pomodoro.begin(sec)
    }

    TwoPane(left = {
        Readout(draft)
        Keypad(
            onDigit = { c ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val s = "%02d%02d%02d".format(draft / 3600, draft % 3600 / 60, draft % 60)
                val t = (s + c).takeLast(6)
                draft = t.substring(0, 2).toInt() * 3600 + t.substring(2, 4).toInt() * 60 + t.substring(4).toInt()
            },
            onBackspace = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val s = ("0" + "%02d%02d%02d".format(draft / 3600, draft % 3600 / 60, draft % 60)).take(6)
                draft = s.substring(0, 2).toInt() * 3600 + s.substring(2, 4).toInt() * 60 + s.substring(4).toInt()
            },
        )
    }, right = {
        Winder(
            value = (draft / 60).coerceAtMost(60), range = 0..60,
            onValueChange = { draft = it * 60 },
        )
        val armed = draft > 0
        Surface(
            onClick = { start(draft) },
            shape = CircleShape,
            color = if (armed) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
            contentColor = if (armed) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().height(76.dp),
        ) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.pm_play), null, Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Text("Start", style = MaterialTheme.typography.titleLarge)
            }
        }
        if (Pomodoro.active && !Pomodoro.showing) {
            val r = Pomodoro.remaining() / 1000
            Surface(
                onClick = { Pomodoro.showing = true },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "${if (Pomodoro.phase == 0) "Focus" else "Break"} running  ·  %02d:%02d  ·  Open".format(r / 60, r % 60),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                )
            }
        }
        // saved timers: + saves what is on the keypad, tap starts one, long-press edits it
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = { edit = Edit(-1, PomPreset("", if (draft > 0) draft else 25 * 60)) },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.pm_add), "New preset", Modifier.size(28.dp))
                }
            }
            presets.forEachIndexed { i, p -> PresetPill(p, { start(p.seconds) }, { edit = Edit(i, p) }) }
        }
        Notes(
            "Keypad and slider: Type a time on the keypad, or drag the slider to wind it in minutes.",
            "Presets: Tap + to save the time on the keypad. Tap a preset to start it, long-press to edit or delete it.",
            "Focus and break: When a focus ends a 5 minute break starts, and every fourth break is 15 minutes. Turn on repeat in the menu of the running screen to start the next focus automatically.",
        )
    })

    edit?.let { e ->
        PresetDialog(
            e,
            onDismiss = { edit = null },
            onSave = { p ->
                presets = if (e.index < 0) presets + p else presets.toMutableList().also { it[e.index] = p }
                savePresets(ctx, presets)
                edit = null
            },
            onDelete = if (e.index >= 0) ({
                presets = presets.toMutableList().also { it.removeAt(e.index) }
                savePresets(ctx, presets)
                edit = null
            }) else null,
        )
    }

    if (Pomodoro.active && Pomodoro.showing) RunDialog()
}

@Composable
private fun Readout(total: Int) {
    val text = "%02d:%02d:%02d".format(total / 3600, total % 3600 / 60, total % 60)
    val first = text.indexOfFirst { it in '1'..'9' }.let { if (it < 0) text.length - 1 else it }
    val dim = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f)
    val on = MaterialTheme.colorScheme.onSurface
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = dim)) { append(text.take(first)) }
            withStyle(SpanStyle(color = on)) { append(text.drop(first)) }
        },
        fontSize = 56.sp, maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
        style = MaterialTheme.typography.displayLarge.copy(fontSize = 56.sp, fontFeatureSettings = "tnum"),
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    )
}

@Composable
private fun Keypad(onDigit: (Char) -> Unit, onBackspace: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("123", "456", "789").forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { c -> Key(Modifier.weight(1f), { onDigit(c) }) { Text(c.toString(), style = MaterialTheme.typography.headlineMedium) } }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(Modifier.weight(1f))
            Key(Modifier.weight(1f), { onDigit('0') }) { Text("0", style = MaterialTheme.typography.headlineMedium) }
            Key(Modifier.weight(1f), onBackspace, Color.Transparent) {
                Icon(painterResource(R.drawable.pm_backspace), "Delete", Modifier.size(26.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Key(modifier: Modifier, onClick: () -> Unit, container: Color = MaterialTheme.colorScheme.surfaceContainer, content: @Composable () -> Unit) {
    Surface(
        onClick = onClick, color = container, shape = CircleShape,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.height(58.dp),
    ) { Box(contentAlignment = Alignment.Center) { content() } }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PresetPill(p: PomPreset, onClick: () -> Unit, onLongClick: () -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = shape,
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column(
            Modifier.defaultMinSize(minWidth = 88.dp).padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Text(label(p.seconds), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f), maxLines = 1)
        }
    }
}

@Composable
private fun PresetDialog(e: Edit, onDismiss: () -> Unit, onSave: (PomPreset) -> Unit, onDelete: (() -> Unit)?) {
    var name by remember { mutableStateOf(e.preset.name) }
    var h by remember { mutableStateOf((e.preset.seconds / 3600).toString()) }
    var m by remember { mutableStateOf((e.preset.seconds % 3600 / 60).toString()) }
    var s by remember { mutableStateOf((e.preset.seconds % 60).toString()) }
    val total = ((h.toIntOrNull() ?: 0) * 3600 + (m.toIntOrNull() ?: 0) * 60 + (s.toIntOrNull() ?: 0)).coerceAtMost(99 * 3600 + 3599)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (onDelete == null) "New preset" else "Edit preset") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it.take(24) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Triple("Hours", h, { v: String -> h = v }), Triple("Min", m, { v: String -> m = v }), Triple("Sec", s, { v: String -> s = v })).forEach { (l, v, set) ->
                        OutlinedTextField(
                            v, { set(it.filter(Char::isDigit).take(2)) }, label = { Text(l) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = total > 0, onClick = { onSave(PomPreset(name.trim().ifEmpty { label(total) }, total)) }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

// ---------------------------------------------------------------- the slider with tick marks

/** A drum seen edge-on: tick marks bunch toward the rim and the one under the middle becomes the marker. */
@Composable
private fun Winder(value: Int, range: IntRange, onValueChange: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.primary
    val ridge = MaterialTheme.colorScheme.onSurfaceVariant
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val onChange by rememberUpdatedState(onValueChange)
    val haptics = LocalHapticFeedback.current
    val step = 0.080f
    val majorEvery = 5

    var pos by remember { mutableFloatStateOf(value.toFloat()) }
    var emitted by remember { androidx.compose.runtime.mutableIntStateOf(value) }
    if (value != emitted && abs(pos - value) > 0.5f) {
        pos = value.toFloat()
        emitted = value
    }

    Canvas(
        Modifier.fillMaxWidth().height(76.dp).pointerInput(range) {
            detectHorizontalDragGestures(
                onDragEnd = {
                    val target = pos.roundToInt().coerceIn(range.first, range.last).toFloat()
                    scope.launch {
                        animate(pos, target, animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)) { v, _ -> pos = v }
                    }
                    if (pos.roundToInt() != emitted) {
                        emitted = pos.roundToInt()
                        onChange(emitted)
                    }
                },
            ) { change, dx ->
                change.consume()
                val delta = -(dx / (size.width / 2f)) / step
                pos = (pos + delta).coerceIn(range.first.toFloat(), range.last.toFloat())
                val rounded = pos.roundToInt()
                if (rounded != emitted) {
                    emitted = rounded
                    onChange(rounded)
                    haptics.performHapticFeedback(if (rounded % majorEvery == 0) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                }
            }
        },
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.width / 2f
        drawRoundRect(track, Offset(0f, 0f), Size(size.width, size.height), CornerRadius(18.dp.toPx()))
        val ridgeLen = size.height * 0.68f
        val half = (PI / 2 / step).toInt()
        val selectRange = step * 1.6f
        for (i in -half..half) {
            val unit = pos.roundToInt() + i
            val theta = (unit - pos) * step
            val depth = cos(theta)
            if (depth <= 0.02f) continue
            val x = cx + r * sin(theta)
            val inRange = unit >= range.first && unit <= range.last
            val major = unit % majorEvery == 0 && inRange
            val t = (1f - abs(theta) / selectRange).coerceIn(0f, 1f)
            val sel = t * t * (3f - 2f * t)
            val a = ((if (major) 0.34f else 0.14f) + 0.66f * depth * depth) * (if (inRange) 1f else 0.22f)
            val h = ridgeLen * (1f + 0.22f * sel)
            val w = 6.4f * (0.26f + 0.74f * depth) * (1f + 1.05f * sel)
            val color = lerp((if (major) accent else ridge).copy(alpha = a.coerceIn(0f, 1f)), accent, sel)
            drawLine(color, Offset(x, cy - h / 2f), Offset(x, cy + h / 2f), strokeWidth = w, cap = StrokeCap.Round)
        }
    }
}

// ---------------------------------------------------------------- dot-matrix text

private fun g(vararg rows: String) = rows.toList()

private val GLYPHS: Map<Char, List<String>> = mapOf(
    '0' to g(".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."),
    '1' to g("..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."),
    '2' to g(".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"),
    '3' to g("####.", "....#", "....#", ".###.", "....#", "....#", "####."),
    '4' to g("...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."),
    '5' to g("#####", "#....", "####.", "....#", "....#", "#...#", ".###."),
    '6' to g(".###.", "#....", "#....", "####.", "#...#", "#...#", ".###."),
    '7' to g("#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."),
    '8' to g(".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."),
    '9' to g(".###.", "#...#", "#...#", ".####", "....#", "....#", ".###."),
    ':' to g(".", ".", "#", ".", "#", ".", "."),
    '/' to g("....#", "....#", "...#.", "..#..", ".#...", "#....", "#...."),
    ' ' to g("..", "..", "..", "..", "..", "..", ".."),
    'A' to g(".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
    'D' to g("####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."),
    'E' to g("#####", "#....", "#....", "####.", "#....", "#....", "#####"),
    'F' to g("#####", "#....", "#....", "####.", "#....", "#....", "#...."),
    'H' to g("#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
    'I' to g(".###.", "..#..", "..#..", "..#..", "..#..", "..#..", ".###."),
    'M' to g("#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"),
    'N' to g("#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#", "#...#"),
    'O' to g(".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
    'R' to g("####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"),
    'S' to g(".####", "#....", "#....", ".###.", "....#", "....#", "####."),
    'T' to g("#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."),
    'U' to g("#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
    'W' to g("#...#", "#...#", "#...#", "#.#.#", "#.#.#", "##.##", "#...#"),
)
private val BLANK = GLYPHS.getValue(' ')

private val Ink = Color(0xFFDDDDDD)

private val BIG: Map<Char, List<String>> = mapOf(
    '0' to g(".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
    '1' to g("..#..", ".##..", "#.#..", "..#..", "..#..", "..#..", "#####"),
    '2' to g(".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"),
    '3' to g(".###.", "#...#", "....#", ".###.", "....#", "#...#", ".###."),
    '4' to g("...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."),
    '5' to g("#####", "#....", "####.", "....#", "....#", "#...#", ".###."),
    '6' to g(".###.", "#....", "####.", "#...#", "#...#", "#...#", ".###."),
    '7' to g("#####", "....#", "...#.", "...#.", "..#..", "..#..", "..#.."),
    '8' to g(".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."),
    '9' to g(".###.", "#...#", "#...#", ".####", "....#", "#...#", ".###."),
)

/** Square pixels with a hairline gap, only the lit ones are drawn. */
@Composable
private fun PixelText(text: String, cell: Dp, glyphs: Map<Char, List<String>>, color: Color) {
    val gl = text.map { glyphs[it] ?: BLANK }
    val cols = gl.sumOf { it[0].length } + max(0, gl.size - 1)
    Canvas(Modifier.size(cell * cols, cell * 7)) {
        val c = cell.toPx()
        val gap = c * 0.05f
        var x0 = 0
        gl.forEach { glyph ->
            val w = glyph[0].length
            for (r in 0 until 7) for (k in 0 until w) {
                if (glyph[r][k] == '#') drawRect(color, Offset((x0 + k) * c + gap, r * c + gap), Size(c - 2 * gap, c - 2 * gap))
            }
            x0 += w + 1
        }
    }
}

// ---------------------------------------------------------------- the pixel tomato (12 x 12)

// L/l: leaf (light/dark), R: body, W: the shine
private val TOMATO = listOf(
    ".....LL.....",
    "...LllllL...",
    "..RRlLLlRR..",
    ".RRRRRRRRRR.",
    "RRRWRRRRRRRR",
    "RRWRRRRRRRRR",
    "RRRRRRRRRRRR",
    "RRRRRRRRRRRR",
    "RRRRRRRRRRRR",
    ".RRRRRRRRRR.",
    "..RRRRRRRR..",
    "...RRRRRR...",
)
private const val TOMATO_CELLS = 110
// from this column on, a row of the body is the darker red
private val SHADE_FROM = intArrayOf(99, 99, 99, 9, 9, 8, 7, 7, 5, 3, 0, 0)

private fun rgb(r: Int, g: Int, b: Int) = Color(r / 255f, g / 255f, b / 255f)
private fun bright(c: Color, k: Float) = Color((c.red * k).coerceAtMost(1f), (c.green * k).coerceAtMost(1f), (c.blue * k).coerceAtMost(1f))

/**
 * Cells light up one after another from the top, left to right. The cell being reached flashes
 * half-bright once a second until its turn is done, then stays lit.
 */
@Composable
private fun PixelTomato(lit: Int, half: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.aspectRatio(1f)) {
        val c = size.width / 12f
        val gap = c * 0.045f
        var n = 0
        TOMATO.forEachIndexed { r, row ->
            row.forEachIndexed { k, ch ->
                if (ch == '.') return@forEachIndexed
                val i = n++
                val dim: Color
                val on: Color
                when (ch) {
                    'L' -> { dim = rgb(20, 42, 26); on = rgb(67, 142, 89) }
                    'l' -> { dim = rgb(11, 35, 18); on = rgb(35, 119, 59) }
                    'W' -> { dim = rgb(75, 75, 75); on = rgb(235, 235, 235) }
                    else -> { dim = if (k >= SHADE_FROM[r]) rgb(67, 22, 19) else rgb(74, 29, 26); on = bright(dim, 3.1f) }
                }
                val color = when {
                    i < lit -> on
                    i == lit && half -> lerp(dim, on, 0.5f)
                    else -> dim
                }
                drawRect(color, Offset(k * c + gap, r * c + gap), Size(c - 2 * gap, c - 2 * gap))
            }
        }
    }
}

// ---------------------------------------------------------------- the running screen

@Composable
private fun RunDialog() {
    Dialog(
        onDismissRequest = { Pomodoro.showing = false },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        var dim by remember { mutableStateOf(false) }
        DisposableEffect(window, dim) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            window?.let {
                val lp = it.attributes
                lp.screenBrightness = if (dim) 0.03f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                it.attributes = lp
            }
            onDispose {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                window?.let {
                    val lp = it.attributes
                    lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    it.attributes = lp
                }
            }
        }
        // the bars at the top and bottom push the page off the middle of the screen; this puts it back
        val ins = WindowInsets.safeDrawing.asPaddingValues()
        val shift = (ins.calculateTopPadding() - ins.calculateBottomPadding()) / 2
        Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            RunPage(dim = dim, onDim = { dim = !dim }, shift = shift)
        }
    }
}

@Composable
private fun RunPage(dim: Boolean, onDim: () -> Unit, shift: Dp = 0.dp) {
    val ctx = LocalContext.current
    val rem = Pomodoro.remaining()
    val secs = ceil(rem / 1000.0).toInt()
    val mm = (secs / 60).coerceAtMost(99)
    val ss = secs % 60
    val total = Pomodoro.totalMs.coerceAtLeast(1L)
    val elapsedMs = (total - rem).coerceIn(0L, total)
    val cellMs = total / TOMATO_CELLS.toDouble()
    val lit = (elapsedMs / cellMs).toInt().coerceAtMost(TOMATO_CELLS)
    val half = (((elapsedMs - lit * cellMs) / 1000.0).toInt() % 2) == 0

    var chrome by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    // the buttons show for a moment, then fade away; a tap brings them back
    LaunchedEffect(chrome, menu, Pomodoro.paused) {
        if (chrome && !menu && !Pomodoro.paused) {
            delay(2500)
            chrome = false
        }
    }
    val dateText = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("EEE MM/dd", Locale.ENGLISH)).uppercase(Locale.ENGLISH) }

    Box(Modifier.fillMaxSize().clickableNoRipple { chrome = !chrome }) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (maxWidth > maxHeight) {
                // landscape: the tomato on the left, the time on the right with the date below it
                val dc = min(maxHeight.value / 32f, maxWidth.value * 0.9f / 46f).dp
                val u = dc / 0.0275f
                val btn = u * 0.1f
                // the room the date takes is left empty above too, so the tomato and the time are what sit in the middle
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.offset(y = -shift)) {
                Spacer(Modifier.height(dc * 2.5f + btn))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelTomato(lit, half, Modifier.size(dc * 12.3f))
                    Spacer(Modifier.width(dc * 6))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PixelText("%02d".format(mm), dc, BIG, Ink)
                        Box(Modifier.width(dc * 5).height(dc * 5)) {
                            Canvas(Modifier.fillMaxSize()) {
                                val c = dc.toPx()
                                val gap = c * 0.05f
                                listOf(1, 3).forEach { k -> drawRect(Ink, Offset(2 * c + gap, k * c + gap), Size(c - 2 * gap, c - 2 * gap)) }
                            }
                        }
                        PixelText("%02d".format(ss), dc, BIG, Ink)
                    }
                }
                Spacer(Modifier.height(dc * 2.5f))
                // the minute buttons sit beside the date while the controls show
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dc), modifier = Modifier.offset(x = dc * 9.3f, y = -dc * 2.65f)) {
                    Box(Modifier.size(btn)) { if (chrome) RoundBtn(R.drawable.pm_remove, "Minus one minute", btn) { Pomodoro.adjust(-60_000) } }
                    DatePill(u, dateText)
                    Box(Modifier.size(btn)) { if (chrome) RoundBtn(R.drawable.pm_add, "Plus one minute", btn) { Pomodoro.adjust(60_000) } }
                }
                }
                return@BoxWithConstraints
            }
            val u = min(maxWidth.value, maxHeight.value / 1.25f).dp
            val dc = u * 0.0275f
            val btn = u * 0.1f
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PixelTomato(lit, half, Modifier.size(u * 0.36f))
                Spacer(Modifier.height(u * 0.11f))
                PixelText("%02d".format(mm), dc, BIG, Ink)
                Spacer(Modifier.height(dc * 2))
                Box(Modifier.width(dc * 11).height(dc)) {
                    Canvas(Modifier.fillMaxSize()) {
                        val c = dc.toPx()
                        val gap = c * 0.05f
                        listOf(3, 7).forEach { k -> drawRect(Ink, Offset(k * c + gap, gap), Size(c - 2 * gap, c - 2 * gap)) }
                    }
                    if (chrome) Box(Modifier.align(Alignment.CenterStart).offset(x = -(btn + dc))) {
                        RoundBtn(R.drawable.pm_remove, "Minus one minute", btn) { Pomodoro.adjust(-60_000) }
                    }
                    if (chrome) Box(Modifier.align(Alignment.CenterEnd).offset(x = btn + dc)) {
                        RoundBtn(R.drawable.pm_add, "Plus one minute", btn) { Pomodoro.adjust(60_000) }
                    }
                }
                Spacer(Modifier.height(dc * 2))
                PixelText("%02d".format(ss), dc, BIG, Ink)
                Spacer(Modifier.height(u * 0.094f))
                DatePill(u, dateText)
            }
        }

        AnimatedVisibility(chrome, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                IconButton({ Pomodoro.showing = false }, Modifier.align(Alignment.TopStart).padding(top = 8.dp)) {
                    Icon(painterResource(R.drawable.pm_down), "Minimise", tint = Color.White)
                }
                Row(Modifier.align(Alignment.TopEnd).padding(top = 8.dp)) {
                    IconButton(onDim) { Icon(painterResource(R.drawable.pm_bright), "Dim screen", tint = if (dim) Color(0xFFE5392B) else Color.White) }
                    Box {
                        IconButton({ menu = true }) { Icon(painterResource(R.drawable.pm_more), "More", tint = Color.White) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(if (Pomodoro.repeat) "Repeat: on" else "Repeat: off") },
                                onClick = { Pomodoro.repeat = !Pomodoro.repeat; menu = false },
                            )
                            DropdownMenuItem(text = { Text("Add 1 minute") }, onClick = { Pomodoro.adjust(60_000); menu = false })
                            DropdownMenuItem(
                                text = { Text(if (Pomodoro.phase == 0) "Skip to break" else "Skip to focus") },
                                onClick = { Pomodoro.advance(false); menu = false },
                            )
                        }
                    }
                }
                Row(
                    Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 64.dp).clickableNoRipple { Pomodoro.advance(false) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (Pomodoro.phase == 0) "Focus" else "Break", color = Color.White, fontSize = 22.sp)
                    Icon(painterResource(R.drawable.pm_next), null, Modifier.size(22.dp), tint = Color(0xFFAAAAAA))
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundBtn(R.drawable.pm_music, "Music", 60.dp) {
                        runCatching {
                            ctx.startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                    Surface(
                        onClick = { Pomodoro.toggle() }, shape = androidx.compose.foundation.shape.RoundedCornerShape(32.dp),
                        color = Color.White, modifier = Modifier.size(width = 120.dp, height = 76.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(painterResource(if (Pomodoro.paused) R.drawable.pm_play else R.drawable.pm_pause), if (Pomodoro.paused) "Resume" else "Pause", Modifier.size(34.dp), tint = Color.Black)
                        }
                    }
                    RoundBtn(R.drawable.pm_stop, "Stop", 60.dp) { Pomodoro.stop() }
                }
            }
        }
    }
}

/** The date in pixel letters inside a dotted outline. */
@Composable
private fun DatePill(u: Dp, text: String) {
    val ink = Color(0xFFE6E6E6)
    Box(Modifier.size(u * 0.42f, u * 0.085f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = (u * 0.005f).toPx()
            drawRoundRect(
                ink, Offset(sw / 2, sw / 2), Size(size.width - sw, size.height - sw), CornerRadius(size.height * 0.3f),
                style = Stroke(sw, pathEffect = PathEffect.dashPathEffect(floatArrayOf(sw * 1.1f, sw * 0.9f))),
            )
        }
        PixelText(text, u * 0.0065f, GLYPHS, ink)
    }
}

@Composable
private fun RoundBtn(icon: Int, desc: String, size: Dp, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = Color(0xFF222222), modifier = Modifier.requiredSize(size)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), desc, Modifier.size(size * 0.45f), tint = Color.White)
        }
    }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = composed {
    clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onClick)
}
