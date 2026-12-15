package com.captechomar.widgets.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.captechomar.widgets.data.Note
import com.captechomar.widgets.data.NoteItem
import com.captechomar.widgets.data.NoteStore
import com.captechomar.widgets.data.WidgetPrefs
import com.captechomar.widgets.widgets.NoteRenderer
import com.captechomar.widgets.widgets.PlaypenFonts
import com.captechomar.widgets.widgets.WidgetKind
import kotlin.math.roundToInt

/** One checklist line in the editor; [id] keeps the text field of a line when lines above it are removed. */
private class EditItem(val id: Int, val text: String, val checked: Boolean)

/** The editor of a text note widget: the note (text or checklist), the font weight and size, and the colours. */
@Composable
fun NoteConfigPanel(widgetId: Int, kind: WidgetKind, saveLabel: String, onSaved: () -> Unit) {
    val context = LocalContext.current
    var cfg by remember { mutableStateOf(WidgetPrefs.load(context, widgetId, kind.defaultConfig)) }
    val saved = remember { NoteStore.load(context, widgetId) }
    var checklist by remember { mutableStateOf(saved.checklist) }
    var text by remember { mutableStateOf(saved.text) }
    var nextId by remember { mutableStateOf(saved.items.size + 1) }
    val items = remember { mutableStateListOf<EditItem>().also { l -> saved.items.forEachIndexed { i, it -> l += EditItem(i, it.text, it.checked) } } }

    fun current(): Note {
        val list = items.map { NoteItem(it.text.trim(), it.checked) }.filter { it.text.isNotEmpty() }
        return Note(checklist, text, list)
    }

    fun switchMode() {
        if (!checklist) {
            // text -> checklist: every line becomes an item, keeping the ticks of items with the same words
            val old = items.map { NoteItem(it.text.trim(), it.checked) }
            val made = Note.itemsFromText(text, old)
            items.clear()
            made.forEach { items += EditItem(nextId++, it.text, it.checked) }
            if (items.isEmpty()) items += EditItem(nextId++, "", false)
        } else {
            text = Note.textFromItems(items.map { NoteItem(it.text, it.checked) })
        }
        checklist = !checklist
    }

    val font = remember(cfg.noteWeight) { FontFamily(PlaypenFonts.typeface(context, cfg.noteWeight)) }
    val fieldStyle = TextStyle(fontFamily = font, fontSize = MaterialTheme.typography.bodyLarge.fontSize)
    val preview = remember(cfg, checklist, text, items.toList().map { Triple(it.text, it.checked, it.id) }) {
        NoteRenderer.render(context, cfg, 600, 600, current())
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Image(
            bitmap = preview.asImageBitmap(), contentDescription = "Widget preview",
            modifier = Modifier.fillMaxWidth(0.7f).aspectRatio(1f).align(Alignment.CenterHorizontally),
        )
        Section("Note") {
            OutlinedButton(onClick = ::switchMode) { Text(if (checklist) "Switch to a text note" else "Switch to a checklist") }
            if (!checklist) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, label = { Text("Note") }, textStyle = fieldStyle,
                    minLines = 4, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            } else {
                items.forEachIndexed { index, item ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Checkbox(checked = item.checked, onCheckedChange = { items[index] = EditItem(item.id, item.text, it) })
                        OutlinedTextField(
                            value = item.text, onValueChange = { items[index] = EditItem(item.id, it, item.checked) },
                            textStyle = fieldStyle, singleLine = true, placeholder = { Text("Item") },
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        )
                        TextButton(onClick = { items.removeAt(index) }) { Text("Remove") }
                    }
                }
                OutlinedButton(onClick = { items += EditItem(nextId++, "", false) }) { Text("Add item") }
                Text("Tap an item on the widget to tick it off.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Section("Text") {
            Text("Font: Playpen Sans", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlaypenFonts.WEIGHTS.forEach { (weight, name) ->
                    FilterChip(selected = cfg.noteWeight == weight, onClick = { cfg = cfg.copy(noteWeight = weight) }, label = { Text(name) })
                }
            }
            NumberSlider("Size", cfg.noteSize, 60..160) { cfg = cfg.copy(noteSize = it) }
        }
        Section("Colors") {
            PaletteRow(cfg.palette) { cfg = cfg.copy(palette = it) }
            NumberSlider("Roundness", (cfg.roundness * 100).roundToInt(), 0..100) { cfg = cfg.copy(roundness = it / 100f) }
        }
        Button(
            onClick = {
                WidgetPrefs.save(context, widgetId, cfg)
                NoteStore.save(context, widgetId, current())
                onSaved()
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(saveLabel) }
    }
}
