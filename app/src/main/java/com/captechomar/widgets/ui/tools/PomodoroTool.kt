package com.captechomar.widgets.ui.tools

import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.WindowManager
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
            "Focus and break: When a focus ends a 5 minute break starts, and every fourth break is 15 minutes. Swipe the running screen for the repeat button.",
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

private val DotOn = Color(0xFFF2F2F2)
private val DotOff = Color(0xFF1C1C1C)

@Composable
private fun DotText(text: String, cell: Dp, on: Color = DotOn, off: Color = DotOff) {
    val glyphs = text.map { GLYPHS[it] ?: BLANK }
    val cols = glyphs.sumOf { it[0].length } + max(0, glyphs.size - 1)
    Canvas(Modifier.size(cell * cols, cell * 7)) {
        val c = cell.toPx()
        var x0 = 0
        glyphs.forEach { gl ->
            val w = gl[0].length
            for (r in 0 until 7) for (k in 0 until w) {
                drawCircle(if (gl[r][k] == '#') on else off, c * 0.42f, Offset((x0 + k + 0.5f) * c, (r + 0.5f) * c))
            }
            x0 += w + 1
        }
    }
}

// ---------------------------------------------------------------- the pixel tomato

private val TOMATO = listOf(
    ".......GG.......",
    "....GG.GG.GG....",
    "...GGGGGGGGGG...",
    "..RRRGGGGGGRRR..",
    ".RRRRRRRRRRRRRR.",
    "RRRRRRRRRRRRRRRR",
    "RRRRRRRRRRRRRRRR",
    "RRRRRRRRRRRRRRRR",
    "RRRRRRRRRRRRRRRR",
    "RRRRRRRRRRRRRRRR",
    "RRRRRRRRRRRRRRRR",
    "RRRRRRRRRRRRRRRR",
    "RRRRRRRRRRRRRRRR",
    ".RRRRRRRRRRRRRR.",
    "..RRRRRRRRRRRR..",
    "....RRRRRRRR....",
)

@Composable
private fun PixelTomato(level: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.aspectRatio(1f)) {
        val c = size.width / 16f
        val gap = c * 0.07f
        val filled = ceil(level.coerceIn(0f, 1f) * 13f - 1e-4f).toInt()
        TOMATO.forEachIndexed { r, row ->
            row.forEachIndexed { k, ch ->
                if (ch == '.') return@forEachIndexed
                val color = when {
                    ch == 'G' -> Color(0xFF4CAF50)
                    r >= 16 - filled -> Color(0xFFE5392B)
                    else -> Color(0xFF262626)
                }
                drawRoundRect(color, Offset(k * c + gap, r * c + gap), Size(c - 2 * gap, c - 2 * gap), CornerRadius(c * 0.2f))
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
        val pager = rememberPagerState(pageCount = { 2 })
        Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                RunPage(detailed = page == 0, dim = dim, onDim = { dim = !dim })
            }
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(2) { i ->
                    Box(Modifier.size(if (i == pager.currentPage) 9.dp else 7.dp).background(if (i == pager.currentPage) Color.White else Color(0xFF555555), CircleShape))
                }
            }
        }
    }
}

@Composable
private fun RunPage(detailed: Boolean, dim: Boolean, onDim: () -> Unit) {
    val ctx = LocalContext.current
    val rem = Pomodoro.remaining()
    val secs = ceil(rem / 1000.0).toInt()
    val mm = (secs / 60).coerceAtMost(99)
    val ss = secs % 60
    val frac = (rem.toFloat() / Pomodoro.totalMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val level = if (Pomodoro.drain) frac else 1f - frac
    val pill = Color(0xFF1A1A1A)
    var menu by remember { mutableStateOf(false) }
    val dateText = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("EEE MM/dd", Locale.ENGLISH)).uppercase(Locale.ENGLISH) }
    val timeFmt = remember { DateTimeFormatter.ofPattern("h:mma", Locale.ENGLISH) }
    fun clock(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(timeFmt).uppercase(Locale.ENGLISH)

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Box(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            IconButton({ Pomodoro.showing = false }, Modifier.align(Alignment.CenterStart)) {
                Icon(painterResource(R.drawable.pm_down), "Minimise", tint = Color.White)
            }
            Surface(shape = CircleShape, color = pill, modifier = Modifier.align(Alignment.Center)) {
                Box(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) { DotText(dateText, 3.dp, Color(0xFFB0B0B0)) }
            }
            if (detailed) Row(Modifier.align(Alignment.CenterEnd)) {
                IconButton(onDim) { Icon(painterResource(R.drawable.pm_bright), "Dim screen", tint = if (dim) Color(0xFFE5392B) else Color.White) }
                Box {
                    IconButton({ menu = true }) { Icon(painterResource(R.drawable.pm_more), "More", tint = Color.White) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (Pomodoro.drain) "Tomato fills up" else "Tomato drains") },
                            onClick = { Pomodoro.drain = !Pomodoro.drain; menu = false },
                        )
                        DropdownMenuItem(text = { Text("Add 1 minute") }, onClick = { Pomodoro.adjust(60_000); menu = false })
                        DropdownMenuItem(
                            text = { Text(if (Pomodoro.phase == 0) "Skip to break" else "Skip to focus") },
                            onClick = { Pomodoro.advance(false); menu = false },
                        )
                    }
                }
            }
        }
        if (detailed) {
            Row(
                Modifier.padding(start = 12.dp, top = 4.dp).clickableNoRipple { Pomodoro.advance(false) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (Pomodoro.phase == 0) "Focus" else "Break", color = Color.White, fontSize = 22.sp)
                Icon(painterResource(R.drawable.pm_next), null, Modifier.size(22.dp), tint = Color(0xFFAAAAAA))
            }
        }

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val wide = maxWidth > maxHeight * 1.1f
            val stackH = maxHeight * 0.36f
            val cell = min(stackH.value / 23f, (maxWidth.value * 0.28f) / 11f).dp.coerceAtLeast(3.dp)
            val tomato = if (wide) min(maxHeight.value * 0.8f, maxWidth.value * 0.42f).dp else min(maxWidth.value * 0.72f, maxHeight.value * 0.5f).dp
            val stack: @Composable () -> Unit = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(cell)) {
                    DotText("%02d".format(mm), cell)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(cell * 2)) {
                        if (detailed) RoundBtn(R.drawable.pm_remove, "Minus one minute", 40.dp) { Pomodoro.adjust(-60_000) }
                        DotText(":", cell)
                        if (detailed) RoundBtn(R.drawable.pm_add, "Plus one minute", 40.dp) { Pomodoro.adjust(60_000) }
                    }
                    DotText("%02d".format(ss), cell)
                    if (detailed) {
                        val end = Pomodoro.now + rem
                        Text("${clock(Pomodoro.startedAt)} - ${clock(end)}", color = Color(0xFF9A9A9A), fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    PixelTomato(level, Modifier.size(tomato))
                    stack()
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)) {
                    PixelTomato(level, Modifier.size(tomato))
                    stack()
                }
            }
        }

        if (detailed) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 36.dp),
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
        } else {
            Box(Modifier.fillMaxWidth().padding(bottom = 36.dp), contentAlignment = Alignment.CenterEnd) {
                Surface(
                    onClick = { Pomodoro.repeat = !Pomodoro.repeat },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
                    color = if (Pomodoro.repeat) Color(0xFFE5392B) else pill,
                    modifier = Modifier.size(64.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.pm_repeat), "Repeat", Modifier.size(28.dp), tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundBtn(icon: Int, desc: String, size: Dp, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = Color(0xFF222222), modifier = Modifier.size(size)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), desc, Modifier.size(size * 0.45f), tint = Color.White)
        }
    }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = composed {
    clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onClick)
}
