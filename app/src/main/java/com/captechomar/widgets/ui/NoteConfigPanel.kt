package com.captechomar.widgets.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.captechomar.widgets.data.NoteStore
import com.captechomar.widgets.data.WidgetPrefs
import com.captechomar.widgets.widgets.NoteRenderer
import com.captechomar.widgets.widgets.PlaypenFonts
import com.captechomar.widgets.widgets.WidgetKind
import kotlin.math.roundToInt

/** Settings of a text note widget: the font weight and size, and the colours. The note itself is typed in the widget's own box. */
@Composable
fun NoteConfigPanel(widgetId: Int, kind: WidgetKind, saveLabel: String, onSaved: () -> Unit) {
    val context = LocalContext.current
    var cfg by remember { mutableStateOf(WidgetPrefs.load(context, widgetId, kind.defaultConfig)) }
    val note = remember { NoteStore.load(context, widgetId) }
    val preview = remember(cfg) { NoteRenderer.render(context, cfg, 800, 480, note.takeUnless { it.isEmpty } ?: com.captechomar.widgets.data.Note(false, "Pick up the parcel, call Sam and plan the weekend.")) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Image(
            bitmap = preview.asImageBitmap(), contentDescription = "Widget preview",
            modifier = Modifier.fillMaxWidth().aspectRatio(800f / 480f).align(Alignment.CenterHorizontally),
        )
        Section("Text") {
            Text("Weight")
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
                onSaved()
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(saveLabel) }
    }
}
