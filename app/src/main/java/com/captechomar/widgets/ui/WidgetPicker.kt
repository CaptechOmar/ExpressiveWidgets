package com.captechomar.widgets.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.captechomar.widgets.R
import com.captechomar.widgets.widgets.WidgetKind
import com.captechomar.widgets.widgets.WidgetVariant
import com.captechomar.widgets.widgets.WidgetVariants

/**
 * A card on the Widgets tab for a widget that comes in several shapes. There is no Add button: the title sits at the
 * top left, the widget's icon below it and a [picture] of a widget on the right. Tapping the card opens the page with
 * the shapes to choose from. [polygon] and [index] give the icon its shape and colour like the other cards.
 */
@Composable
internal fun PictureCard(
    kind: WidgetKind, index: Int, polygon: RoundedPolygon, modifier: Modifier = Modifier,
    rowHeight: Dp, iconGap: Dp, onClick: () -> Unit, picture: @Composable () -> Unit,
) {
    Container(modifier.clip(RoundedCornerShape(28.dp)).clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().height(rowHeight), horizontalArrangement = Arrangement.SpaceBetween) {
            // the title sits at the top and the icon below it
            Column(Modifier.padding(start = 10.dp, top = 9.dp)) {
                Text(kind.title, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(iconGap))
                ShapeIcon(kind.iconRes, index, polygon, 70.dp)
            }
            picture()
        }
    }
}

/** The Music card: a picture of the 2 x 2 music widget. */
@Composable
internal fun MusicCard(kind: WidgetKind, index: Int, polygon: RoundedPolygon, modifier: Modifier = Modifier, onClick: () -> Unit) =
    PictureCard(kind, index, polygon, modifier, rowHeight = 181.dp, iconGap = 25.dp, onClick = onClick) {
        MusicWidgetPicture(Modifier.padding(top = 13.dp).size(147.dp))
    }

/** The Batteries card: a picture of a battery bar. */
@Composable
internal fun BatteryCard(kind: WidgetKind, index: Int, polygon: RoundedPolygon, modifier: Modifier = Modifier, onClick: () -> Unit) =
    PictureCard(kind, index, polygon, modifier, rowHeight = 158.dp, iconGap = 25.dp, onClick = onClick) {
        Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.Center) { BatteryWidgetPicture() }
    }

/** The Savings card: a picture of the savings widget. */
@Composable
internal fun SavingsCard(kind: WidgetKind, index: Int, polygon: RoundedPolygon, modifier: Modifier = Modifier, onClick: () -> Unit) =
    PictureCard(kind, index, polygon, modifier, rowHeight = 181.dp, iconGap = 25.dp, onClick = onClick) {
        SavingsWidgetPicture(Modifier.width(159.dp).fillMaxHeight())
    }

/**
 * A picture of the 2 x 2 music widget: album art, play, previous and next, each in its own shape. Every colour comes
 * from the app's colour scheme, so the picture follows the wallpaper (Material You) and light or dark mode. The album
 * art is a grey picture that is tinted from the scheme's secondary container to its content colour.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MusicWidgetPicture(modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val cookie = MaterialShapes.Cookie12Sided.toShape()
    val artTint = remember(c.secondaryContainer, c.onSecondaryContainer) { duotone(c.secondaryContainer, c.onSecondaryContainer) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Image(
                painterResource(R.drawable.music_preview_art), contentDescription = null,
                modifier = Modifier.weight(1f).aspectRatio(1f).clip(CircleShape), contentScale = ContentScale.Crop,
                colorFilter = artTint,
            )
            Box(Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(c.primary), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_play), null, Modifier.size(28.dp), tint = c.onPrimary)
            }
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Box(Modifier.weight(1f).aspectRatio(1f).clip(cookie).background(c.tertiary), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_skip_previous), null, Modifier.size(28.dp), tint = c.onTertiary)
            }
            Box(Modifier.weight(1f).aspectRatio(1f).clip(cookie).background(c.tertiary), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_skip_next), null, Modifier.size(28.dp), tint = c.onTertiary)
            }
        }
    }
}

/** A picture of a battery bar filled to 75 %, in the colours of the colour scheme like the music picture. */
@Composable
private fun BatteryWidgetPicture(modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Box(modifier.width(155.dp).height(68.dp).clip(CircleShape).background(c.surfaceContainerHighest)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(0.75f).background(c.secondaryContainer)) {
            Text(
                "75%", style = MaterialTheme.typography.headlineMedium, color = c.onSecondaryContainer.copy(alpha = 0.8f),
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
            )
        }
    }
}

/** A picture of the savings widget (name, amount, target and a wavy progress line) in the colours of the colour scheme. */
@Composable
private fun SavingsWidgetPicture(modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val text = c.onSecondaryContainer
    val dim = text.copy(alpha = 0.75f)
    Column(
        modifier.clip(RoundedCornerShape(28.dp)).background(c.secondaryContainer.copy(alpha = 0.35f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("Savings", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = dim)
                Text("My Goal", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = text, maxLines = 1)
            }
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(c.secondaryContainer.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center,
            ) { Text("\uD83D\uDCBB", fontSize = 18.sp) }
        }
        Spacer(Modifier.weight(1f))
        Text(
            "0% this month", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = text, maxLines = 1,
            modifier = Modifier.clip(CircleShape).background(c.secondaryContainer.copy(alpha = 0.6f)).padding(horizontal = 8.dp, vertical = 3.dp),
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text("\$400", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = text, maxLines = 1, modifier = Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text("target", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = dim)
                Text("\$1,000", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = text, maxLines = 1)
            }
        }
        Spacer(Modifier.height(4.dp))
        WavyProgress(0.4f, c.primary, text.copy(alpha = 0.25f), Modifier.fillMaxWidth().height(14.dp))
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("40%", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = dim)
            Text("left \$600", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = dim)
        }
    }
}

/** A wavy line up to [progress], then a thin track with a dot at its end. */
@Composable
private fun WavyProgress(progress: Float, color: Color, track: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val cy = size.height / 2f
        val split = w * progress
        val amp = size.height * 0.22f
        val wave = size.height * 1.6f
        val path = Path().apply {
            moveTo(0f, cy)
            var x = 0f
            while (x <= split) {
                lineTo(x, cy + amp * sin(x / wave * 2f * PI.toFloat()))
                x += 2f
            }
        }
        drawPath(path, color, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(track, Offset(split + 4.dp.toPx(), cy), Offset(w - 4.dp.toPx(), cy), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(color, radius = 2.dp.toPx(), center = Offset(w - 3.dp.toPx(), cy))
    }
}

/** Turns a grey picture into one that runs from [dark] (black) to [light] (white), keeping its transparency. */
private fun duotone(dark: Color, light: Color): ColorFilter {
    fun row(d: Float, l: Float) = floatArrayOf((l - d) * 0.2126f, (l - d) * 0.7152f, (l - d) * 0.0722f, 0f, d * 255f)
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                *row(dark.red, light.red),
                *row(dark.green, light.green),
                *row(dark.blue, light.blue),
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}

/**
 * The page behind a widget's card: the shapes the widget comes in. Its items take part in the page animation (the
 * header first, then one card per shape), so they come in like the tool categories do. Tapping a shape asks the
 * launcher to add it to the home screen.
 */
@Composable
internal fun WidgetPickerContent(kind: WidgetKind, onBack: () -> Unit) {
    val context = LocalContext.current
    Box(Modifier.pageItem(0)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(painterResource(R.drawable.tool_back), contentDescription = "Back") }
            Text(kind.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 4.dp))
        }
    }
    WidgetVariants.of(kind).forEachIndexed { i, variant ->
        Container(Modifier.pageItem(1 + i).clip(RoundedCornerShape(28.dp)).clickable { WidgetVariants.requestAdd(context, kind, variant) }) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(variant.title, style = MaterialTheme.typography.titleLarge)
                Text(variant.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            VariantPreview(kind, variant)
        }
    }
}

/** What the shape looks like on the home screen, drawn by the widget's own renderer with its live content. */
@Composable
private fun VariantPreview(kind: WidgetKind, variant: WidgetVariant) {
    val context = LocalContext.current
    val w = 960
    val h = WidgetVariants.previewHeight(kind, variant.config, w)
    val bitmap: Bitmap = remember(kind, variant.id) { kind.render(context, variant.config, w, h) }
    Image(
        bitmap.asImageBitmap(), contentDescription = "${variant.title} ${kind.title} widget",
        modifier = Modifier.fillMaxWidth().aspectRatio(w.toFloat() / h),
        contentScale = ContentScale.FillWidth,
    )
}
