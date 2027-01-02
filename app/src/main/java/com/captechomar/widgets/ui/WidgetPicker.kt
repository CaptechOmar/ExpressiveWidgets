package com.captechomar.widgets.ui

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import com.captechomar.widgets.R
import com.captechomar.widgets.widgets.CounterKind
import com.captechomar.widgets.widgets.DrawingKind
import com.captechomar.widgets.widgets.FolderKind
import com.captechomar.widgets.widgets.FolderRenderer
import com.captechomar.widgets.widgets.Palettes
import com.captechomar.widgets.widgets.SavingsKind
import com.captechomar.widgets.widgets.WidgetKind
import com.captechomar.widgets.widgets.BatteryBudsKind
import com.captechomar.widgets.widgets.BatteryCardKind
import com.captechomar.widgets.widgets.BatteryWatchKind
import com.captechomar.widgets.widgets.WidgetVariant
import com.captechomar.widgets.widgets.WidgetVariants

/** Every card with a picture is this tall (the height of the Music and Savings cards, the tallest) and has this gap under its title. */
private val PICTURE_CARD_ROW = 181.dp
private val PICTURE_CARD_ICON_GAP = 25.dp
private val PICTURE_ICON_SIZE = 70.dp

/**
 * A card on the Widgets tab for a widget that comes in several shapes. There is no Add button: the title sits at the
 * top left, the widget's icon below it and a [picture] of a widget on the right. Tapping the card opens the page with
 * the shapes to choose from. [polygon] and [index] give the icon its shape and colour like the other cards.
 */
@Composable
internal fun PictureCard(
    kind: WidgetKind, index: Int, polygon: RoundedPolygon, modifier: Modifier = Modifier,
    /** The card's heading, when it is not the widget's own title. */
    title: String = kind.title,
    /** The picture sits level with the icon (its centre on the icon's centre line) instead of at the top. */
    alignToIcon: Boolean = false,
    onClick: () -> Unit, picture: @Composable () -> Unit,
) {
    Container(modifier.clip(RoundedCornerShape(28.dp)).clickable(onClick = onClick)) {
        // the title sits at the top and the icon below it
        val titleAndIcon: @Composable () -> Unit = {
            Column(Modifier.padding(start = 10.dp, top = 9.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(PICTURE_CARD_ICON_GAP))
                ShapeIcon(kind.iconRes, index, polygon, PICTURE_ICON_SIZE)
            }
        }
        if (alignToIcon) {
            // the icon is the last thing in the left column, so its centre is half an icon above the column's bottom
            Layout(
                content = { titleAndIcon(); Box { picture() } },
                modifier = Modifier.fillMaxWidth().height(PICTURE_CARD_ROW),
            ) { measurables, constraints ->
                val left = measurables[0].measure(constraints.copy(minWidth = 0, minHeight = 0))
                val right = measurables[1].measure(Constraints())
                layout(constraints.maxWidth, constraints.maxHeight) {
                    left.placeRelative(0, 0)
                    val iconCentre = left.height - (PICTURE_ICON_SIZE / 2).roundToPx()
                    right.placeRelative(constraints.maxWidth - right.width, iconCentre - right.height / 2)
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().height(PICTURE_CARD_ROW), horizontalArrangement = Arrangement.SpaceBetween) {
                titleAndIcon()
                picture()
            }
        }
    }
}

/** The Music card: a picture of the 2 x 2 music widget. */
@Composable
internal fun MusicCard(kind: WidgetKind, index: Int, polygon: RoundedPolygon, modifier: Modifier = Modifier, onClick: () -> Unit) =
    PictureCard(kind, index, polygon, modifier, onClick = onClick) {
        MusicWidgetPicture(Modifier.padding(top = 13.dp).size(147.dp))
    }

/** The Batteries card: a picture of a battery bar. */
@Composable
internal fun BatteryCard(kind: WidgetKind, index: Int, polygon: RoundedPolygon, modifier: Modifier = Modifier, onClick: () -> Unit) =
    PictureCard(kind, index, polygon, modifier, alignToIcon = true, onClick = onClick) {
        BatteryWidgetPicture()
    }

/** The Weather card: a picture of the weather widget. */
@Composable
internal fun WeatherCard(kind: WidgetKind, index: Int, polygon: RoundedPolygon, modifier: Modifier = Modifier, onClick: () -> Unit) =
    PictureCard(kind, index, polygon, modifier, alignToIcon = true, onClick = onClick) {
        WeatherWidgetPicture(Modifier.size(112.dp))
    }

/** What the folder cards' pictures show: built-in icons, so they look the same whatever apps are installed. */
private val FOLDER_SAMPLE = listOf(
    R.drawable.sci_lucide_phone, R.drawable.sci_lucide_camera, R.drawable.sci_lucide_mail, R.drawable.sci_lucide_music,
    R.drawable.sci_lucide_calendar, R.drawable.sci_lucide_globe, R.drawable.sci_lucide_map_pin, R.drawable.sci_lucide_clock,
).map { FolderRenderer.Entry(iconRes = it) }

/**
 * A card for one of the folder widgets, made to sit two to a line: its name over a picture of the widget. Tapping it
 * asks which apps go in the folder, then puts the widget on the home screen.
 */
@Composable
internal fun FolderCard(kind: FolderKind, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val appColors = rememberAppColors()
    val bitmap = remember(kind, appColors) {
        FolderRenderer.render(context, kind.shape, kind.defaultConfig.copy(palette = Palettes.APP), 480, 480, FOLDER_SAMPLE)
    }
    Surface(modifier.clip(RoundedCornerShape(28.dp)).clickable(onClick = onClick), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(kind.title, style = MaterialTheme.typography.titleMedium)
            Image(bitmap.asImageBitmap(), contentDescription = "${kind.title} widget", modifier = Modifier.fillMaxWidth().aspectRatio(1f))
        }
    }
}

/** The App shortcut card: a pill, the shape the widget has before it is resized. */
@Composable
internal fun AppShortcutCard(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val appColors = rememberAppColors()
    val kind = com.captechomar.widgets.widgets.AppShortcutKind
    val bitmap = remember(appColors) {
        kind.render(context, kind.defaultConfig.copy(palette = Palettes.APP), 480, 300, null, R.drawable.sci_lucide_camera)
    }
    Surface(modifier.clip(RoundedCornerShape(28.dp)).clickable(onClick = onClick), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(kind.title, style = MaterialTheme.typography.titleMedium)
            Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                Image(bitmap.asImageBitmap(), contentDescription = "${kind.title} widget", modifier = Modifier.fillMaxWidth().aspectRatio(480f / 300f))
            }
        }
    }
}

/** A card for one of the Search / Quick tiles widgets: its name over a picture of the widget. */
@Composable
internal fun SlotCard(kind: com.captechomar.widgets.widgets.SlotKind, aspect: Float, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val appColors = rememberAppColors()
    val w = if (aspect > 1.5f) 960 else 480
    val bitmap = remember(kind, appColors) { kind.render(context, kind.defaultConfig.copy(palette = Palettes.APP), w, (w / aspect).toInt()) }
    Surface(modifier.clip(RoundedCornerShape(28.dp)).clickable(onClick = onClick), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(kind.title, style = MaterialTheme.typography.titleMedium)
            Image(bitmap.asImageBitmap(), contentDescription = "${kind.title} widget", modifier = Modifier.fillMaxWidth().aspectRatio(aspect))
        }
    }
}

/** The Apps bar card, a wide one: a picture of a bar with a different shape behind each app. */
@Composable
internal fun AppsBarCard(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val appColors = rememberAppColors()
    val kind = com.captechomar.widgets.widgets.AppsBarKind
    val w = 960
    val h = 290
    val bitmap = remember(appColors) {
        val icons = listOf(R.drawable.sci_lucide_phone, R.drawable.sci_lucide_camera, R.drawable.sci_lucide_mail, R.drawable.sci_lucide_music, R.drawable.sci_lucide_calendar)
        val shapes = listOf("cookie6", "circle", "clover4", "pill", "soft_burst")
        val cfg = kind.defaultConfig.copy(palette = Palettes.APP, barShapes = icons.indices.associate { "s$it" to shapes[it] })
        kind.render(context, cfg, w, h, icons.mapIndexed { i, r -> "s$i" to (r as Int?) })
    }
    Container(modifier.clip(RoundedCornerShape(28.dp)).clickable(onClick = onClick)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(kind.title, style = MaterialTheme.typography.titleLarge)
            Text(kind.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Image(bitmap.asImageBitmap(), contentDescription = "${kind.title} widget", modifier = Modifier.fillMaxWidth().aspectRatio(w.toFloat() / h))
    }
}

/**
 * The Shortcuts Bar card, a wide one of its own: a picture of the bar in the shape it has on the home screen (the
 * widget's own renderer, at the same proportions as the preview in its settings). Tapping it adds the widget.
 */
@Composable
internal fun ShortcutsBarCard(kind: WidgetKind, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val appColors = rememberAppColors()
    val w = 960
    val h = w * 290 / 960
    val bitmap = remember(kind, appColors) { kind.render(context, kind.defaultConfig.copy(palette = Palettes.APP), w, h) }
    Container(modifier.clip(RoundedCornerShape(28.dp)).clickable(onClick = onClick)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(kind.title, style = MaterialTheme.typography.titleLarge)
            Text(kind.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Image(bitmap.asImageBitmap(), contentDescription = "${kind.title} widget", modifier = Modifier.fillMaxWidth().aspectRatio(w.toFloat() / h))
    }
}

/** The Shortcuts card: a picture of the shortcuts widget. */
@Composable
internal fun ShortcutsCard(kind: WidgetKind, index: Int, polygon: RoundedPolygon, modifier: Modifier = Modifier, onClick: () -> Unit) =
    PictureCard(kind, index, polygon, modifier, title = "Shortcuts", alignToIcon = true, onClick = onClick) {
        ShortcutsWidgetPicture()
    }

/** The Drawing card: a picture of the drawing widget. */
@Composable
internal fun DrawingCard(kind: WidgetKind, index: Int, polygon: RoundedPolygon, modifier: Modifier = Modifier, onClick: () -> Unit) =
    PictureCard(kind, index, polygon, modifier, alignToIcon = true, onClick = onClick) {
        DrawingWidgetPicture(Modifier.size(112.dp))
    }

/** The Goals card: a picture of the savings widget. Its page has the savings and the counter widgets. */
@Composable
internal fun SavingsCard(kind: WidgetKind, index: Int, polygon: RoundedPolygon, modifier: Modifier = Modifier, onClick: () -> Unit) =
    PictureCard(kind, index, polygon, modifier, title = "Goals", onClick = onClick) {
        SavingsWidgetPicture(Modifier.fillMaxHeight())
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
            Box(Modifier.weight(1f).aspectRatio(1f).background(c.tertiary, cookie), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_skip_previous), null, Modifier.size(28.dp), tint = c.onTertiary)
            }
            Box(Modifier.weight(1f).aspectRatio(1f).background(c.tertiary, cookie), contentAlignment = Alignment.Center) {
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

/** A picture of the weather widget: a scalloped circle with the weather icon of a partly cloudy day on it. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WeatherWidgetPicture(modifier: Modifier = Modifier) {
    Box(
        modifier.background(MaterialTheme.colorScheme.secondaryContainer, MaterialShapes.Cookie12Sided.toShape()),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.wn_pcloudy1), contentDescription = null, modifier = Modifier.size(62.dp))
    }
}

/**
 * A square turned on its corner with big round corners, like the shape behind the waveform in the reference picture
 * (the built-in diamond is taller than wide and would be squeezed).
 */
private val RoundedDiamond: RoundedPolygon by lazy {
    // The shape is drawn into the unit square (0..1), so it is built there: with a half-diagonal of 0.6066 and a corner
    // radius of 0.2574 (30 % of a side) the rounded tips just touch the edges of the square.
    val a = 0.6066f
    RoundedPolygon(
        floatArrayOf(0.5f, 0.5f - a, 0.5f + a, 0.5f, 0.5f, 0.5f + a, 0.5f - a, 0.5f),
        CornerRounding(0.2574f), centerX = 0.5f, centerY = 0.5f,
    )
}

/**
 * A picture of the shortcuts widget, in the proportions of the reference picture: a square with a full-height pill
 * on the left and a soft diamond with a sound wave over a scalloped circle with the QR code on the right, the three
 * shapes the same width and the gaps between them equal. Like the other pictures its colours come from the app's
 * colour scheme. The shapes are filled, not clipped to, so their edges stay smooth on every device.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ShortcutsWidgetPicture(modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val diamond = RoundedDiamond.toShape()
    val cookie = MaterialShapes.Cookie9Sided.toShape()
    Row(modifier.size(131.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f).fillMaxHeight().background(c.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.sci_lucide_flashlight), null, Modifier.size(30.dp), tint = c.primary)
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.fillMaxWidth().weight(1f).background(c.tertiary, diamond), contentAlignment = Alignment.Center) {
                WaveformIcon(c.onTertiary, Modifier.size(24.dp))
            }
            Box(Modifier.fillMaxWidth().weight(1f).background(c.primary, cookie), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.sci_lucide_qr_code), null, Modifier.size(26.dp), tint = c.onPrimary)
            }
        }
    }
}

/** A sound wave: five round bars, tallest in the middle. */
@Composable
private fun WaveformIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val heights = floatArrayOf(0.35f, 0.7f, 1f, 0.55f, 0.3f)
        val bar = size.width / 9f // five bars and four gaps as wide as a bar
        heights.forEachIndexed { i, h ->
            val x = i * 2 * bar + bar / 2f
            val half = size.height * h / 2f - bar / 2f
            drawLine(color, Offset(x, size.height / 2f - half), Offset(x, size.height / 2f + half), strokeWidth = bar, cap = StrokeCap.Round)
        }
    }
}

/**
 * Makes the pictures that the widget renderers draw (palette [Palettes.APP]) use the colours of the app itself. On
 * Android 12+ those are the wallpaper's Material You colours, like the widgets; older versions have no Material You,
 * and there the picture takes the colour scheme the app shows instead of the widget palette, so it matches the card
 * around it. The returned key changes with the colours, for pictures that are drawn once and remembered.
 */
@Composable
private fun rememberAppColors(): Any {
    val scheme = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    return remember(scheme, dark) {
        Palettes.setAppColors(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) null else Palettes.fromScheme(scheme))
        Any()
    }
}

/**
 * A picture of the drawing widget: the rounded card with a wavy line on it, the same drawing the launcher's widget
 * picker shows. The colours are the widget's own, taken from the wallpaper, so they follow Material You and light or
 * dark mode like the widget does.
 */
@Composable
private fun DrawingWidgetPicture(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val appColors = rememberAppColors()
    val col = remember(appColors) { Palettes.resolve(context, Palettes.APP) }
    Canvas(modifier) {
        val k = size.minDimension / 110f
        drawRoundRect(Color(col.container), cornerRadius = CornerRadius(28f * k))
        val line = Path().apply {
            moveTo(24f * k, 72f * k)
            cubicTo(34f * k, 30f * k, 46f * k, 92f * k, 58f * k, 52f * k)
            cubicTo(70f * k, 12f * k, 80f * k, 42f * k, 88f * k, 66f * k)
        }
        drawPath(line, Color(col.content), style = Stroke(width = 6f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * A picture of the savings widget, drawn by the widget's own renderer with a sample goal and the mono emoji, so its
 * text sizes and spacing are exactly the widget's whatever the phone's font size is. The renderer takes its colours
 * from the wallpaper like the widget does, so the picture is redrawn when they or the light/dark mode change.
 */
@Composable
private fun SavingsWidgetPicture(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val appColors = rememberAppColors()
    val w = 480
    val h = (w / SAVINGS_PICTURE_RATIO).toInt()
    val bitmap = remember(appColors) {
        val config = WidgetVariants.sampleSavings(SavingsKind.defaultConfig.let { base -> base.copy(savings = base.savings.copy(monoEmoji = true)) })
        SavingsKind.render(context, config.copy(palette = Palettes.APP), w, h)
    }
    Image(
        bitmap.asImageBitmap(), contentDescription = "Savings widget",
        modifier = modifier.aspectRatio(SAVINGS_PICTURE_RATIO, matchHeightConstraintsFirst = true), contentScale = ContentScale.FillBounds,
    )
}

/** Width over height of the savings picture, as in the reference screenshot. */
private const val SAVINGS_PICTURE_RATIO = 437f / 504f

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
internal fun WidgetPickerContent(kind: WidgetKind, onBack: () -> Unit, columns: Int = 1, onPickFolder: (com.captechomar.widgets.widgets.AppPickKind) -> Unit = {}) {
    val context = LocalContext.current
    Box(Modifier.pageItem(0)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(painterResource(R.drawable.tool_back), contentDescription = "Back") }
            Text(if (kind === SavingsKind) "Goals" else if (kind === com.captechomar.widgets.widgets.ShortcutsKind) "Shortcuts" else kind.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 4.dp))
        }
    }
    if (kind === com.captechomar.widgets.widgets.ShortcutsKind) {
        val folders = com.captechomar.widgets.widgets.WidgetKinds.folders
        fun pin(k: WidgetKind) {
            val awm = android.appwidget.AppWidgetManager.getInstance(context)
            if (awm.isRequestPinAppWidgetSupported) awm.requestPinAppWidget(android.content.ComponentName(context, k.providerClass), null, null)
            else android.widget.Toast.makeText(context, "Long-press your home screen, open Widgets and pick Warsha.", android.widget.Toast.LENGTH_LONG).show()
        }
        if (columns > 1) {
            // a wide window: the small cards (folders, app shortcut, quick tiles) two to a column, the wide bars one to a column
            val small = ArrayList<@Composable (Modifier) -> Unit>()
            folders.forEachIndexed { n, folder -> small += { m -> FolderCard(folder, m.pageItem(1 + n)) { onPickFolder(folder) } } }
            small += { m -> AppShortcutCard(m.pageItem(1 + folders.size)) { onPickFolder(com.captechomar.widgets.widgets.AppShortcutKind) } }
            small += { m -> SlotCard(com.captechomar.widgets.widgets.TilesTallKind, 1f, m.pageItem(2 + folders.size)) { pin(com.captechomar.widgets.widgets.TilesTallKind) } }
            small += { m -> SlotCard(com.captechomar.widgets.widgets.TilesWideKind, 1f, m.pageItem(2 + folders.size)) { pin(com.captechomar.widgets.widgets.TilesWideKind) } }
            val bars = listOf<@Composable (Modifier) -> Unit>(
                { m -> ShortcutsBarCard(kind, m.pageItem(3 + folders.size)) { pin(kind) } },
                { m -> AppsBarCard(m.pageItem(4 + folders.size)) { onPickFolder(com.captechomar.widgets.widgets.AppsBarKind) } },
                { m -> SlotCard(com.captechomar.widgets.widgets.SearchBarKind, 588f / 120f, m.pageItem(5 + folders.size)) { pin(com.captechomar.widgets.widgets.SearchBarKind) } },
            )
            small.chunked(columns * 2).forEach { group ->
                Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    group.forEach { it(Modifier.weight(1f).fillMaxHeight()) }
                    repeat(columns * 2 - group.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            bars.chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    group.forEach { it(Modifier.weight(1f)) }
                    repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            return
        }
        // the Shortcuts page: the folders two to a line (each asks for its apps first), the Shortcuts Bar wide below them
        folders.chunked(2).forEachIndexed { n, pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEachIndexed { m, folder -> FolderCard(folder, Modifier.weight(1f).pageItem(1 + n * 2 + m)) { onPickFolder(folder) } }
                // the App shortcut sits next to the last folder when that one is alone on its line
                if (pair.size == 1) AppShortcutCard(Modifier.weight(1f).pageItem(1 + folders.size)) { onPickFolder(com.captechomar.widgets.widgets.AppShortcutKind) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SlotCard(com.captechomar.widgets.widgets.TilesTallKind, 1f, Modifier.weight(1f).pageItem(2 + folders.size)) { pin(com.captechomar.widgets.widgets.TilesTallKind) }
            SlotCard(com.captechomar.widgets.widgets.TilesWideKind, 1f, Modifier.weight(1f).pageItem(2 + folders.size)) { pin(com.captechomar.widgets.widgets.TilesWideKind) }
        }
        ShortcutsBarCard(kind, Modifier.pageItem(3 + folders.size)) { pin(kind) }
        AppsBarCard(Modifier.pageItem(4 + folders.size)) { onPickFolder(com.captechomar.widgets.widgets.AppsBarKind) }
        SlotCard(com.captechomar.widgets.widgets.SearchBarKind, 588f / 120f, Modifier.fillMaxWidth().pageItem(5 + folders.size)) { pin(com.captechomar.widgets.widgets.SearchBarKind) }
        return
    }
    // the watch and earbuds shapes are squares: they sit side by side on one row, the others get a card each
    val rows = ArrayList<List<WidgetVariant>>()
    if (kind === SavingsKind) {
        // the Goals page: each row has a savings shape and the counter shape that goes with it
        rows += WidgetVariants.of(kind).chunked(2)
    } else WidgetVariants.of(kind).forEach { v ->
        val last = rows.lastOrNull()
        if (v.kind is BatteryCardKind && last != null && last.first().kind is BatteryCardKind) rows[rows.lastIndex] = last + v
        else if (v.kind is com.captechomar.widgets.widgets.MusicTilesKind && last != null && last.size == 1 && last.first().kind is com.captechomar.widgets.widgets.MusicTilesKind) rows[rows.lastIndex] = last + v
        else if (v.kind is com.captechomar.widgets.widgets.WeatherTilesKind && last != null && last.size == 1 && last.first().kind is com.captechomar.widgets.widgets.WeatherTilesKind) rows[rows.lastIndex] = last + v
        else rows += listOf(v)
    }
    @Composable
    fun Cell(i: Int, row: List<WidgetVariant>, modifier: Modifier) {
        Column(modifier) {
            if (row.size == 1) {
                val variant = row[0]
                Container(Modifier.pageItem(1 + i).clip(RoundedCornerShape(28.dp)).clickable { WidgetVariants.requestAdd(context, kind, variant) }) {
                    // the Music page shows pictures only
                    if (kind !== com.captechomar.widgets.widgets.MusicKind) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(variant.title, style = MaterialTheme.typography.titleLarge)
                        Text(variant.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    VariantPreview(kind, variant)
                }
            } else {
                // each shape is a card of its own, side by side
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEachIndexed { n, variant ->
                        Container(Modifier.weight(1f).pageItem(1 + i + n).clip(RoundedCornerShape(28.dp)).clickable { WidgetVariants.requestAdd(context, kind, variant) }) {
                            // on the Goals page the card is named after the widget, not the shape
                            if (kind !== com.captechomar.widgets.widgets.MusicKind) Text(if (kind === SavingsKind) (variant.kind ?: kind).title else variant.title, style = MaterialTheme.typography.titleLarge)
                            VariantPreview(kind, variant, fill = true)
                        }
                    }
                }
            }
        }
    }
    // a wide window (a tablet in landscape) lays the cards out in columns, as the tools lists do
    rows.chunked(columns).forEachIndexed { g, group ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            group.forEachIndexed { n, row -> Cell(g * columns + n, row, Modifier.weight(1f)) }
            repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** What the shape looks like on the home screen, drawn by the widget's own renderer with its live content. */
@Composable
private fun VariantPreview(kind: WidgetKind, variant: WidgetVariant, fill: Boolean = false) {
    val context = LocalContext.current
    // the watch and earbuds widgets are squares: shown at their own size, not stretched over the whole card
    val shown = variant.kind ?: kind
    val square = shown === BatteryWatchKind || shown === BatteryBudsKind || shown is com.captechomar.widgets.widgets.MusicTilesKind || shown is com.captechomar.widgets.widgets.WeatherTilesKind
    // savings and counter sit side by side on the Goals page, so they are drawn tall, like the card on the Widgets tab
    val tall = fill && (shown === SavingsKind || shown === CounterKind)
    val w = if (square || tall) 480 else 960
    val h = if (tall) (w / SAVINGS_PICTURE_RATIO).toInt() else WidgetVariants.previewHeight(shown, variant.previewConfig, w)
    val appColors = rememberAppColors()
    val bitmap: Bitmap = remember(kind, variant.id, appColors) { WidgetVariants.renderPreview(context, shown, variant.previewConfig.copy(palette = Palettes.APP), w, h) }
    Image(
        bitmap.asImageBitmap(), contentDescription = "${variant.title} ${kind.title} widget",
        modifier = if (fill) Modifier.fillMaxWidth().aspectRatio(w.toFloat() / h) else if (square) Modifier.size(150.dp) else Modifier.fillMaxWidth().aspectRatio(w.toFloat() / h),
        contentScale = ContentScale.FillWidth,
    )
}
