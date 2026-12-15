package com.captechomar.widgets.widgets

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle
import android.os.Build

/**
 * Playpen Sans (OFL), the handwriting-style font of the notes. It is a variable font, so every weight from 100 to 800
 * comes out of the same file. Its scripts are separate fonts (Latin with Greek and Cyrillic, Arabic, Devanagari,
 * Hebrew, Thai) that are chained, so a note can mix them; anything else falls back to the system font.
 */
object PlaypenFonts {
    val WEIGHTS = listOf(100 to "Thin", 200 to "Extra light", 300 to "Light", 400 to "Regular", 500 to "Medium", 600 to "Semi bold", 700 to "Bold", 800 to "Extra bold")

    private val files = listOf("PlaypenSans", "PlaypenSansArabic", "PlaypenSansDeva", "PlaypenSansHebrew", "PlaypenSansThai").map { "fonts/$it.ttf" }
    private val cache = HashMap<Int, Typeface>()

    @Synchronized
    fun typeface(context: Context, weight: Int): Typeface {
        val w = weight.coerceIn(100, 800)
        return cache.getOrPut(w) { build(context.applicationContext, w) }
    }

    private fun build(context: Context, weight: Int): Typeface = try {
        val assets = context.assets
        if (Build.VERSION.SDK_INT >= 29) {
            fun family(path: String): FontFamily {
                val font = Font.Builder(assets, path).setFontVariationSettings("'wght' $weight").setWeight(weight).build()
                return FontFamily.Builder(font).build()
            }
            val b = Typeface.CustomFallbackBuilder(family(files[0]))
            files.drop(1).forEach { b.addCustomFallback(family(it)) }
            b.setStyle(FontStyle(weight, FontStyle.FONT_SLANT_UPRIGHT)).setSystemFallback("sans-serif").build()
        } else {
            // before Android 10 only one font file can be used (the Latin one)
            Typeface.Builder(assets, files[0]).setFontVariationSettings("'wght' $weight").build() ?: Typeface.DEFAULT
        }
    } catch (_: Throwable) {
        Typeface.create("sans-serif", Typeface.NORMAL)
    }
}
