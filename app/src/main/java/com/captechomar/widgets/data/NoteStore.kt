package com.captechomar.widgets.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One line of a checklist. */
data class NoteItem(val text: String, val checked: Boolean = false)

/**
 * A note: plain [text], or a checklist of [items] when [checklist] is on. Both are kept, so switching to a checklist
 * and back doesn't lose what was typed.
 */
data class Note(val checklist: Boolean = false, val text: String = "", val items: List<NoteItem> = emptyList()) {
    val isEmpty get() = if (checklist) items.none { it.text.isNotBlank() } else text.isBlank()

    companion object {
        /** The lines of [text] as checklist items, keeping the checks of [old] items that have the same words. */
        fun itemsFromText(text: String, old: List<NoteItem> = emptyList()): List<NoteItem> {
            val pool = old.toMutableList()
            return text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
                val at = pool.indexOfFirst { it.text.trim() == line }
                if (at >= 0) pool.removeAt(at).copy(text = line) else NoteItem(line)
            }
        }

        fun textFromItems(items: List<NoteItem>) = items.map { it.text.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
    }
}

/** Keeps each note widget's note in a small file of its own. */
object NoteStore {
    private fun file(context: Context, id: Int) = File(context.applicationContext.filesDir, "note_$id.json")

    fun load(context: Context, id: Int): Note = try {
        val f = file(context, id)
        if (!f.exists()) Note()
        else {
            val o = JSONObject(f.readText())
            val arr = o.optJSONArray("items") ?: JSONArray()
            Note(
                o.optBoolean("checklist"), o.optString("text"),
                (0 until arr.length()).map { arr.getJSONObject(it).let { i -> NoteItem(i.optString("t"), i.optBoolean("c")) } },
            )
        }
    } catch (_: Throwable) {
        Note()
    }

    fun save(context: Context, id: Int, note: Note) {
        try {
            val o = JSONObject().put("checklist", note.checklist).put("text", note.text)
                .put("items", JSONArray().also { a -> note.items.forEach { a.put(JSONObject().put("t", it.text).put("c", it.checked)) } })
            val tmp = File(file(context, id).path + ".tmp")
            tmp.writeText(o.toString())
            tmp.renameTo(file(context, id))
        } catch (_: Throwable) {
        }
    }

    /** Ticks or unticks item [index] of the checklist (the widget's tap). */
    fun toggle(context: Context, id: Int, index: Int) {
        val note = load(context, id)
        if (index !in note.items.indices) return
        save(context, id, note.copy(items = note.items.mapIndexed { i, it -> if (i == index) it.copy(checked = !it.checked) else it }))
    }

    fun delete(context: Context, id: Int) {
        file(context, id).delete()
    }
}
