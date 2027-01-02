package com.captechomar.widgets.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import com.captechomar.widgets.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** "Today, 7:34", "Yesterday", "3 days ago" or a date. */
private fun whenText(millis: Long): String {
    val d = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    val days = ChronoUnit.DAYS.between(d.toLocalDate(), LocalDate.now())
    return when {
        days <= 0 -> "Today, " + DateTimeFormatter.ofPattern("H:mm").format(d)
        days == 1L -> "Yesterday"
        days < 7 -> "$days days ago"
        else -> DateTimeFormatter.ofPattern("d MMM").format(d)
    }
}

private val Narrow = 124.dp
private val Wide = 206.dp
private val Gap = 10.dp
private val Pad = 16.dp

/**
 * The tools opened last. The card at the left edge is wide and shows more; as the row is scrolled the next card
 * grows while the one leaving shrinks, and the row settles on a card when it stops.
 */
@Composable
internal fun RecentRow(items: List<Pair<Entry, Long>>, onOpen: (Entry) -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val stepPx = with(density) { (Narrow + Gap).toPx() }
    val scroll = rememberScrollState()
    val p = scroll.value / stepPx
    LaunchedEffect(scroll.isScrollInProgress, items.size) {
        if (!scroll.isScrollInProgress) {
            val target = ((scroll.value / stepPx).roundToInt().coerceIn(0, (items.size - 1).coerceAtLeast(0)) * stepPx).roundToInt()
            if (abs(target - scroll.value) > 1) scroll.animateScrollTo(target)
        }
    }
    // the row runs edge to edge even though the page has side padding
    BoxWithConstraints(
        modifier.layout { m, c ->
            val extra = 32.dp.roundToPx()
            val pl = m.measure(c.copy(minWidth = c.maxWidth + extra, maxWidth = c.maxWidth + extra))
            layout(c.maxWidth, pl.height) { pl.place(-extra / 2, 0) }
        },
    ) {
        val trailing = (maxWidth - Wide - Pad).coerceAtLeast(Pad)
        Row(Modifier.horizontalScroll(scroll)) {
            Spacer(Modifier.width(Pad))
            items.forEachIndexed { i, (entry, time) ->
                val w = (1f - abs(p - i)).coerceIn(0f, 1f)
                RecentCard(entry, time, i, w, Narrow + (Wide - Narrow) * w) { onOpen(entry) }
                if (i < items.lastIndex) Spacer(Modifier.width(Gap))
            }
            Spacer(Modifier.width(trailing))
        }
    }
}

@Composable
private fun RecentCard(entry: Entry, time: Long, index: Int, grow: Float, width: Dp, onClick: () -> Unit) {
    val (bg, fg) = pair(index)
    Column(
        Modifier.width(width).height(132.dp).clip(RoundedCornerShape(30.dp)).background(bg).clickable(onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Icon(painterResource(entry.tool.iconRes), null, Modifier.size(42.dp), tint = fg)
            Spacer(Modifier.weight(1f))
            Text(
                entry.category.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = fg, maxLines = 1,
                modifier = Modifier.alpha(grow).clip(RoundedCornerShape(12.dp)).background(fg.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Column {
            Text(entry.tool.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = fg, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(whenText(time), style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.75f), maxLines = 1)
        }
    }
}

private fun tileColors(id: String, fallback: Pair<Color, Color>): Pair<Color, Color> = when (id) {
    FAVORITES -> Color(0xFFE5494A) to Color(0xFF3D0A0B)
    "everyday" -> Color(0xFFFF9F00) to Color(0xFF3B2400)
    "health" -> Color(0xFF0C9180) to Color(0xFFD6FFF6)
    "finance" -> Color(0xFF7C4DFF) to Color(0xFFF1E9FF)
    "calculation" -> Color(0xFF5AB0FF) to Color(0xFF002A4D)
    "random" -> Color(0xFFF58FC6) to Color(0xFF4D0030)
    else -> fallback
}

/** A category: a rounded tile with a large faded picture. The wide form lists some of the tools inside. */
@Composable
internal fun CategoryCard(category: ToolCategory, index: Int, wide: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val (bg, fg) = tileColors(category.id, pair(index))
    val count = category.tools.size
    Box(
        modifier.height(if (wide) 128.dp else 112.dp).clip(RoundedCornerShape(34.dp)).background(bg).clickable(onClick = onClick),
    ) {
        CategoryArt(
            category.id, fg.copy(alpha = 0.2f), bg,
            Modifier.align(Alignment.TopEnd).offset(x = 14.dp, y = (-12).dp).size(if (wide) 124.dp else 104.dp),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 18.dp, vertical = 16.dp)) {
            Text(category.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = fg, maxLines = 1)
            Text(
                if (category.id == FAVORITES) "$count starred" else "$count tools",
                style = MaterialTheme.typography.labelLarge, color = fg.copy(alpha = 0.78f),
            )
            if (wide) {
                val names = category.tools.take(3)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    names.forEach { t -> Chip(t.title, fg) }
                    if (count > names.size) Chip("+${count - names.size}", fg)
                }
            }
        }
    }
}

@Composable
private fun Chip(text: String, fg: Color) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.widthIn(max = 110.dp).clip(RoundedCornerShape(12.dp)).background(fg.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** The picture behind a category's name, drawn on a 100 by 100 grid centred on zero. */
@Composable
private fun CategoryArt(id: String, ink: Color, bg: Color, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val s = size.minDimension / 100f
        withTransform({ translate(size.width / 2, size.height / 2); scale(s, s, Offset.Zero) }) {
            when (id) {
                FAVORITES -> {
                    val pts = listOf(0f to -42f, 12f to -14f, 42f to -12f, 19f to 8f, 27f to 38f, 0f to 22f, -27f to 38f, -19f to 8f, -42f to -12f, -12f to -14f)
                    val path = Path().apply { pts.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }
                    drawPath(path, ink)
                    drawPath(path, ink, style = Stroke(8f, join = StrokeJoin.Round))
                }
                "everyday" -> rotate(-35f, Offset.Zero) {
                    drawRoundRect(ink, Offset(-46f, -14f), Size(92f, 28f), CornerRadius(7f))
                    for (k in 0..6) {
                        val x = -36f + 12f * k
                        drawLine(bg, Offset(x, -14f), Offset(x, -14f + if (k % 2 == 0) 12f else 8f), 3f, StrokeCap.Round)
                    }
                }
                "health" -> {
                    val path = Path().apply {
                        moveTo(0f, 40f)
                        cubicTo(-50f, 6f, -44f, -36f, -20f, -36f)
                        cubicTo(-8f, -36f, -2f, -28f, 0f, -22f)
                        cubicTo(2f, -28f, 8f, -36f, 20f, -36f)
                        cubicTo(44f, -36f, 50f, 6f, 0f, 40f)
                        close()
                    }
                    drawPath(path, ink)
                }
                "finance" -> {
                    drawCircle(ink, 40f)
                    drawCircle(bg, 28f, style = Stroke(5f))
                    val layout = measurer.measure("$", TextStyle(fontSize = 44f.toSp(), fontWeight = FontWeight.Black, fontFamily = FontFamily.SansSerif))
                    drawText(layout, bg, Offset(-layout.size.width / 2f, -layout.size.height / 2f))
                }
                "calculation" -> {
                    drawRoundRect(ink, Offset(-40f, -34f), Size(80f, 76f), CornerRadius(16f))
                    drawRect(bg, Offset(-40f, -20f), Size(80f, 6f))
                    listOf(-18f to -2f, 0f to -2f, 18f to -2f, -18f to 16f, 0f to 16f).forEach { (x, y) -> drawCircle(bg, 5f, Offset(x, y)) }
                    drawLine(ink, Offset(-20f, -42f), Offset(-20f, -28f), 7f, StrokeCap.Round)
                    drawLine(ink, Offset(20f, -42f), Offset(20f, -28f), 7f, StrokeCap.Round)
                }
                else -> rotate(14f, Offset.Zero) {
                    drawRoundRect(ink, Offset(-36f, -36f), Size(72f, 72f), CornerRadius(18f))
                    listOf(-16f to -16f, 16f to -16f, 0f to 0f, -16f to 16f, 16f to 16f).forEach { (x, y) -> drawCircle(bg, 6f, Offset(x, y)) }
                }
            }
        }
    }
}

/** The robot, drawn in the theme's colours. */
@Composable
internal fun ToolsRobot(modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val head = c.primaryContainer
    val dark = c.onPrimaryContainer
    val ear = c.tertiaryContainer
    val tip = c.tertiary
    Canvas(modifier) {
        val s = size.minDimension / 112f
        withTransform({ translate(size.width / 2, size.height / 2); scale(s, s, Offset.Zero) }) {
            drawLine(head, Offset(0f, -40f), Offset(0f, -30f), 5f, StrokeCap.Round)
            drawCircle(tip, 6f, Offset(0f, -43f))
            drawRoundRect(ear, Offset(-50f, -8f), Size(12f, 26f), CornerRadius(6f))
            drawRoundRect(ear, Offset(38f, -8f), Size(12f, 26f), CornerRadius(6f))
            drawRoundRect(head, Offset(-40f, -32f), Size(80f, 72f), CornerRadius(28f))
            drawRoundRect(dark, Offset(-30f, -20f), Size(60f, 38f), CornerRadius(19f))
            drawCircle(head, 6.5f, Offset(-12f, -2f))
            drawCircle(head, 6.5f, Offset(12f, -2f))
            val smile = Path().apply { moveTo(-9f, 25f); quadraticTo(0f, 32f, 9f, 25f) }
            drawPath(smile, dark, style = Stroke(4.5f, cap = StrokeCap.Round))
        }
    }
}
