package com.captechomar.widgets.widgets

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.ui.graphics.toArgb

/** [accent] / [onAccent] are the tertiary container and its content colour, used for small highlights. */
data class WidgetColors(
    val container: Int, val track: Int, val fill: Int, val content: Int,
    val accent: Int = fill, val onAccent: Int = content,
    /** The battery bar and the text on it; the same as [fill]/[content] unless a palette sets them. */
    val bar: Int = fill, val onBar: Int = content,
    /** The lighter tile on the weather card, and the bright colour for the city name. */
    val tile: Int = container, val accentText: Int = bar,
    /** Text colours of the weather card (onSurface / onSurfaceVariant) and its city name (primaryContainer). */
    val text: Int = content, val textVar: Int = content, val city: Int = accentText,
    /** Text on the clock tile. */
    val onTile: Int = text,
    /** The watch and earbuds cards: the strap, the case ring, the dark face, the time and the name, the earbuds and their blobs. */
    val strap: Int = accentText, val ring: Int = tile, val face: Int = track, val timeText: Int = content,
    val soft: Int = textVar, val bud: Int = accentText, val blob: Int = fill,
)

/** Adds tertiary-style accents by turning the hue of the main colours, for palettes that have none of their own. */
fun WidgetColors.withTertiary(): WidgetColors {
    fun turn(c: Int): Int {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(c, hsv)
        hsv[0] = (hsv[0] + 40f) % 360f
        return android.graphics.Color.HSVToColor(android.graphics.Color.alpha(c), hsv)
    }
    return copy(accent = turn(fill), onAccent = turn(content))
}

data class PaletteOption(val id: String, val label: String)

object Palettes {
    /** Material You first, then every palette the Expressive Clock app offers. */
    val options: List<PaletteOption> = listOf(PaletteOption("dynamic", "Wallpaper")) +
        Palette.entries.map { PaletteOption(it.name, it.displayName) }

    // ids saved by earlier versions
    private val legacy = mapOf("forest" to "FOREST", "ocean" to "AZURE", "rose" to "FUCHSIA", "amber" to "CITRON", "mono" to "BASELINE")

    /** Maps ids saved by earlier versions onto the current ones. */
    fun normalize(id: String): String =
        if (id == "dynamic" || Palette.entries.any { it.name == id }) id else legacy[id] ?: "dynamic"

    fun scheme(id: String, dark: Boolean): androidx.compose.material3.ColorScheme {
        val p = Palette.entries.firstOrNull { it.name == id } ?: Palette.entries.firstOrNull { it.name == legacy[id] } ?: Palette.FOREST
        return if (dark) p.dark else p.light
    }

    fun isDark(context: Context) =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    /**
     * The id of the palette that pictures inside the app use: the app's own colours, so a picture of a widget never
     * clashes with the screen around it. It is set with [setAppColors] by the screen that draws the picture; with
     * none set (or on Android 12+, where the app's colours are the wallpaper's Material You ones, like the
     * widgets') it is the same as "dynamic".
     */
    const val APP = "app"

    @Volatile
    private var appColors: WidgetColors? = null

    fun setAppColors(colors: WidgetColors?) {
        appColors = colors
    }

    /** True when [id] ends up as the system's Material You colours (the app's own palette does so too, from Android 12). */
    fun isMaterialYou(context: Context, id: String): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (id == "dynamic" || (id == APP && appColors == null))

    fun resolve(context: Context, id: String): WidgetColors {
        if (id == APP) return appColors ?: resolve(context, "dynamic")
        val dark = isDark(context)
        if (id == "dynamic" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // the weather card's text and city colours come from the same scheme the app itself is drawn with
            val s = if (dark) androidx.compose.material3.dynamicDarkColorScheme(context) else androidx.compose.material3.dynamicLightColorScheme(context)
            return dynamic(context, dark).copy(onTile = s.onSurface.toArgb(), text = s.onSurface.toArgb(), textVar = s.onSurfaceVariant.toArgb(), city = s.primaryContainer.toArgb())
        }
        val s = scheme(if (id == "dynamic") "FOREST" else id, dark)
        return fromScheme(s)
    }

    /** The widget colours for a colour scheme: the container and text of a card, and the accents on it. */
    fun fromScheme(s: androidx.compose.material3.ColorScheme): WidgetColors {
        // Text is drawn straight on the container, exactly like the Expressive Clock's dial, so the
        // pair is surface / onSurface. The bar colour is the first accent that stays readable under that text.
        val content = s.onSurface.toArgb()
        val darkCard = androidx.core.graphics.ColorUtils.calculateLuminance(s.surfaceContainerHigh.toArgb()) < 0.5
        val fill = listOf(s.primaryContainer, s.secondaryContainer, s.tertiaryContainer, s.surfaceContainerHighest)
            .map { it.toArgb() }
            .firstOrNull { androidx.core.graphics.ColorUtils.calculateContrast(content, it) >= 4.5 }
            ?: s.surfaceContainerHighest.toArgb()
        return WidgetColors(
            container = s.surfaceContainerHigh.toArgb(),
            track = s.surfaceContainerLow.toArgb(),
            fill = fill,
            content = content,
            accent = s.tertiaryContainer.toArgb(),
            onAccent = s.onTertiaryContainer.toArgb(),
            bar = s.primary.toArgb(),
            onBar = s.onPrimary.toArgb(),
            // like the savings emoji tile and pills: tertiary container with its own text colour
            tile = s.tertiaryContainer.toArgb(),
            onTile = s.onTertiaryContainer.toArgb(),
            accentText = s.primary.toArgb(),
            text = s.onSurface.toArgb(),
            textVar = s.onSurfaceVariant.toArgb(),
            city = s.tertiaryContainer.toArgb(),
            // other palettes: the strap has the earbud colour and the ring the tertiary colour (Material You has its own, see dynamic())
            strap = s.primary.toArgb(),
            // the ring has the colour of the earbud tips
            ring = s.tertiaryContainer.toArgb(),
            face = if (darkCard) s.surfaceContainerLowest.toArgb() else s.onSurface.toArgb(),
            timeText = if (darkCard) s.onTertiaryContainer.toArgb() else s.tertiaryContainer.toArgb(),
            soft = if (darkCard) s.secondary.toArgb() else s.onSurfaceVariant.toArgb(),
            bud = s.primary.toArgb(),
            // the earbud tips have the colour of the emoji tile of the savings widget
            blob = s.tertiaryContainer.toArgb(),
        )
    }

    private fun dynamic(c: Context, dark: Boolean): WidgetColors =
        if (dark) WidgetColors(
            container = c.getColor(android.R.color.system_accent2_800),
            track = c.getColor(android.R.color.system_accent2_900),
            fill = c.getColor(android.R.color.system_accent1_700),
            content = c.getColor(android.R.color.system_accent1_100),
            accent = c.getColor(android.R.color.system_accent3_700),
            onAccent = c.getColor(android.R.color.system_accent3_100),
            tile = c.getColor(android.R.color.system_accent2_700),
            accentText = c.getColor(android.R.color.system_accent1_200),
            strap = c.getColor(android.R.color.system_accent3_300),
            ring = c.getColor(android.R.color.system_accent2_700),
            face = c.getColor(android.R.color.system_accent2_900),
            timeText = c.getColor(android.R.color.system_accent3_100),
            soft = c.getColor(android.R.color.system_accent2_300),
            bud = c.getColor(android.R.color.system_accent1_200),
            blob = c.getColor(android.R.color.system_accent1_600),
        ) else WidgetColors(
            container = c.getColor(android.R.color.system_accent2_100),
            track = c.getColor(android.R.color.system_accent2_50),
            fill = c.getColor(android.R.color.system_accent1_300),
            content = c.getColor(android.R.color.system_accent1_900),
            accent = c.getColor(android.R.color.system_accent3_100),
            onAccent = c.getColor(android.R.color.system_accent3_900),
            tile = c.getColor(android.R.color.system_accent2_200),
            accentText = c.getColor(android.R.color.system_accent1_600),
            strap = c.getColor(android.R.color.system_accent3_600),
            ring = c.getColor(android.R.color.system_accent2_300),
            face = c.getColor(android.R.color.system_accent2_900),
            timeText = c.getColor(android.R.color.system_accent3_100),
            soft = c.getColor(android.R.color.system_accent2_700),
            bud = c.getColor(android.R.color.system_accent1_600),
            blob = c.getColor(android.R.color.system_accent1_200),
        )
}
