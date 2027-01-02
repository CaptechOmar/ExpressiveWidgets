package com.captechomar.widgets.ui.tools

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** The tools that were opened last, newest first, each with the time it was opened ("category/tool" keys). */
class RecentTools(private val prefs: SharedPreferences) {
    var items: List<Pair<String, Long>> by mutableStateOf(load())
        private set

    private fun load(): List<Pair<String, Long>> =
        (prefs.getString(KEY, "") ?: "").split(';').mapNotNull {
            val p = it.split('|')
            val t = p.getOrNull(1)?.toLongOrNull()
            if (p.size == 2 && t != null) p[0] to t else null
        }

    fun record(key: String) {
        items = (listOf(key to System.currentTimeMillis()) + items.filter { it.first != key }).take(MAX)
        prefs.edit().putString(KEY, items.joinToString(";") { "${it.first}|${it.second}" }).apply()
    }

    private companion object {
        const val KEY = "recent"
        const val MAX = 8
    }
}

@Composable
fun rememberRecentTools(): RecentTools {
    val context = LocalContext.current.applicationContext
    return remember { RecentTools(context.getSharedPreferences("tools", Context.MODE_PRIVATE)) }
}
