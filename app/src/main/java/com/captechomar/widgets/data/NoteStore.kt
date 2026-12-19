package com.captechomar.widgets.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One line of a note; a line with a [box] is a checklist item, one without is plain text. */
data class NoteItem(val text: String, val checked: Boolean = false, val box: Boolean = true)

/** A note: lines, each of which may or may not have a tick box. */
data class Note(val items: List<NoteItem> = emptyList()) {
    val isEmpty get() = items.none { it.text.isNotBlank() }

    companion object {
        /** Plain text as lines without boxes. */
        fun of(text: String) = Note(text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { NoteItem(it, box = false) })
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
            val list = (0 until arr.length()).map { arr.getJSONObject(it).let { i -> NoteItem(i.optString("t"), i.optBoolean("c"), i.optBoolean("b", true)) } }
            when {
                // notes saved before lines could differ: a plain note was its text, a checklist had a box on every line
                o.has("lines") -> Note(list)
                o.optBoolean("checklist") -> Note(list)
                o.optString("text").isNotBlank() -> Note.of(o.optString("text"))
                else -> Note(list)
            }
        }
    } catch (_: Throwable) {
        Note()
    }

    fun save(context: Context, id: Int, note: Note) {
        try {
            val o = JSONObject().put("lines", true)
                .put("items", JSONArray().also { a -> note.items.forEach { a.put(JSONObject().put("t", it.text).put("c", it.checked).put("b", it.box)) } })
            val tmp = File(file(context, id).path + ".tmp")
            tmp.writeText(o.toString())
            tmp.renameTo(file(context, id))
        } catch (_: Throwable) {
        }
    }

    /** Ticks or unticks item [index] of the checklist (the widget's tap). */
    fun toggle(context: Context, id: Int, index: Int) {
        val note = load(context, id)
        if (index !in note.items.indices || !note.items[index].box) return
        save(context, id, note.copy(items = note.items.mapIndexed { i, it -> if (i == index) it.copy(checked = !it.checked) else it }))
    }

    fun delete(context: Context, id: Int) {
        file(context, id).delete()
    }
}
