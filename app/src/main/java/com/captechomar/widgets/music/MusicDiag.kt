package com.captechomar.widgets.music

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A few lines about what the music widget has been doing, shown in its settings, so a widget that is stuck can be explained. */
object MusicDiag {
    private fun sp(context: Context) = context.applicationContext.getSharedPreferences("music_diag", Context.MODE_PRIVATE)

    private fun now() = SimpleDateFormat("d MMM HH:mm:ss", Locale.getDefault()).format(Date())

    private fun note(context: Context, key: String, text: String) {
        try {
            sp(context).edit().putString(key, "${now()}  $text").apply()
        } catch (_: Throwable) {
        }
    }

    fun listener(context: Context, text: String) = note(context, "listener", text)
    fun refresh(context: Context, text: String) = note(context, "refresh", text)
    fun cover(context: Context, text: String) = note(context, "cover", text)
    fun error(context: Context, where: String, t: Throwable) = note(context, "error", "$where: ${t.javaClass.simpleName} ${t.message ?: ""}".take(300))

    fun report(context: Context): String {
        val sp = sp(context)
        fun line(label: String, key: String) = "$label: ${sp.getString(key, null) ?: "nothing yet"}"
        return listOf(
            "Notification access: ${if (MediaAccess.isEnabled(context)) "on" else "OFF"}",
            "Listener running: ${if (MediaListenerService.alive) "yes" else "NO"}",
            line("Listener", "listener"),
            line("Last track", "refresh"),
            line("Cover", "cover"),
            line("Last error", "error"),
        ).joinToString("\n")
    }
}
