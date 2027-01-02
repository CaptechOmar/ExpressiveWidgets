package com.captechomar.widgets.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import com.captechomar.widgets.ui.Container

/** A number field: keeps whatever the user typed, [toNum] reads it. */
@Composable
fun NumField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier.fillMaxWidth(), suffix: String? = null) {
    OutlinedTextField(
        value = value,
        onValueChange = { s -> if (s.all { it.isDigit() || it == '.' || it == ',' }) onChange(s) },
        label = { Text(label) },
        suffix = suffix?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(24.dp),
        modifier = modifier,
    )
}

fun String.toNum(): Double? = replace(',', '.').toDoubleOrNull()

/** Two or more choices in a row, like metric / imperial: a connected button group whose selected button rounds off. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Choice(
    options: List<String>, selected: Int, modifier: Modifier = Modifier.fillMaxWidth(),
    /** Optional icon per option: the one shown normally and the one shown when it is selected. */
    icons: List<Pair<Int, Int>>? = null,
    onSelect: (Int) -> Unit,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(androidx.compose.material3.ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, text ->
            androidx.compose.material3.ToggleButton(
                checked = i == selected,
                onCheckedChange = { onSelect(i) },
                modifier = Modifier.weight(1f).height(56.dp),
                shapes = when (i) {
                    0 -> androidx.compose.material3.ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> androidx.compose.material3.ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> androidx.compose.material3.ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) {
                val pair = icons?.getOrNull(i)
                if (pair != null) {
                    androidx.compose.material3.Icon(
                        androidx.compose.ui.res.painterResource(if (i == selected) pair.second else pair.first), null,
                        Modifier.size(20.dp),
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                }
                Text(text, maxLines = 1, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/**
 * A big pill button for the main action of a tool. It is a stadium that squares off a little while it is held down,
 * like the coin tool's Flip button.
 */
@Composable
fun PillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    container: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary,
    content: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onPrimary,
    height: androidx.compose.ui.unit.Dp = 88.dp,
    label: @Composable () -> Unit,
) {
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val radius by animateDpAsState(
        if (pressed) height * 0.32f else height / 2,
        androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium), label = "radius",
    )
    androidx.compose.material3.Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(radius),
        interactionSource = press,
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
        // the height is set first so it wins over whatever a tool passes in
        modifier = Modifier.height(height).then(modifier),
    ) {
        androidx.compose.material3.ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)) { label() }
    }
}

/** The answer of a calculator, big and coloured. */
@Composable
fun ResultCard(
    title: String, value: String, note: String? = null,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primaryContainer,
    onColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    Surface(shape = RoundedCornerShape(36.dp), color = color, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 26.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = onColor)
            Text(value, style = MaterialTheme.typography.displaySmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = onColor)
            if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = onColor)
        }
    }
}

/** Fields in a rounded container, the way the settings screens are laid out. */
@Composable
fun Inputs(content: @Composable () -> Unit) {
    Container { content() }
}

@Composable
fun Row2(a: @Composable (Modifier) -> Unit, b: @Composable (Modifier) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        a(Modifier.weight(1f))
        b(Modifier.weight(1f))
    }
}

fun fmt(v: Double, digits: Int = 1): String = "%.${digits}f".format(v)

/**
 * Two columns when there is room (a tablet or a wide window), one column otherwise. Tools put their fields on the left
 * and the results on the right, so on a big screen the answer is next to the question instead of below it.
 */
@Composable
fun TwoPane(
    left: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
    right: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 600.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { left() }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { right() }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                left()
                right()
            }
        }
    }
}


/**
 * The expressive slider: a thick rounded track that stops short of the handle, and a tall pill as the handle.
 * The handle grows a little while it is dragged.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveSlider(
    value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0, onValueChangeFinished: (() -> Unit)? = null,
) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val dragging by source.collectIsDraggedAsState()
    val pressed by source.collectIsPressedAsState()
    val thumbWidth by animateDpAsState(if (dragging || pressed) 3.dp else 6.dp, label = "thumb")
    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.secondaryContainer
    androidx.compose.material3.Slider(
        value = value, onValueChange = onValueChange, modifier = modifier, valueRange = valueRange, steps = steps,
        onValueChangeFinished = onValueChangeFinished, interactionSource = source,
        thumb = {
            androidx.compose.foundation.layout.Box(Modifier.size(width = thumbWidth, height = 44.dp).background(active, RoundedCornerShape(3.dp)))
        },
        track = { state ->
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(44.dp)) {
                val frac = ((state.value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
                val thumbPx = thumbWidth.toPx()
                val gap = 6.dp.toPx()
                val trackH = 24.dp.toPx()
                val top = (size.height - trackH) / 2f
                val cx = 6.dp.toPx() / 2f + frac * (size.width - 6.dp.toPx())
                val outer = androidx.compose.ui.geometry.CornerRadius(trackH / 2f)
                val inner = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
                val aEnd = cx - thumbPx / 2f - gap
                val iStart = cx + thumbPx / 2f + gap
                if (aEnd > 0f) {
                    drawPath(
                        androidx.compose.ui.graphics.Path().apply {
                            addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, top, aEnd, top + trackH, outer, inner, inner, outer))
                        },
                        active,
                    )
                }
                if (iStart < size.width) {
                    drawPath(
                        androidx.compose.ui.graphics.Path().apply {
                            addRoundRect(androidx.compose.ui.geometry.RoundRect(iStart, top, size.width, top + trackH, inner, outer, outer, inner))
                        },
                        inactive,
                    )
                }
            }
        },
    )
}
