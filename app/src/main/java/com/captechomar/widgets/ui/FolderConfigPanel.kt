package com.captechomar.widgets.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.captechomar.widgets.data.FolderConfig
import com.captechomar.widgets.data.MonoIcons
import com.captechomar.widgets.data.WidgetPrefs
import com.captechomar.widgets.widgets.FolderKind

/** Settings of a folder widget: its colours and which apps are in it. */
@Composable
fun FolderConfigPanel(widgetId: Int, kind: FolderKind, saveLabel: String, onSaved: () -> Unit) {
    val context = LocalContext.current
    var cfg by remember { mutableStateOf(WidgetPrefs.load(context, widgetId, kind.defaultConfig)) }
    var picking by remember { mutableStateOf(false) }
    // a new widget from the launcher's own list has no apps yet: ask for them straight away
    LaunchedPick(cfg.folder.apps.isEmpty()) { picking = true }
    val preview = remember(cfg) { kind.render(context, cfg, 640, 640) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Image(preview.asImageBitmap(), contentDescription = "Widget preview", modifier = Modifier.size(240.dp))
        }
        Section("Colors") {
            PaletteRow(cfg.palette) { cfg = cfg.copy(palette = it) }
        }
        Section("Apps") {
            Text(
                "The first ${kind.shape.capacity} show in the widget, in this order. Tap its four dots to see them all.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            cfg.folder.apps.forEachIndexed { i, pkg ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(remember(pkg) { MonoIcons.label(context, pkg) }, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                    MoveButtons(i, cfg.folder.apps.size) { from, to -> cfg = cfg.copy(folder = FolderConfig(cfg.folder.apps.moved(from, to))) }
                    TextButton(onClick = { cfg = cfg.copy(folder = FolderConfig(cfg.folder.apps - pkg)) }) { Text("Remove") }
                }
            }
            FilledTonalButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
                Text(if (cfg.folder.apps.isEmpty()) "Choose apps" else "Change apps")
            }
        }
        Button(
            onClick = {
                WidgetPrefs.save(context, widgetId, cfg)
                onSaved()
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(saveLabel) }
    }

    if (picking) {
        AppPickerDialog(
            title = kind.title, confirmLabel = "Done", initial = cfg.folder.apps,
            onConfirm = { cfg = cfg.copy(folder = FolderConfig(it)); picking = false },
            onDismiss = { picking = false },
        )
    }
}

/** Runs [open] once, when the panel first appears and [needed] is true. */
@Composable
private fun LaunchedPick(needed: Boolean, open: () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(Unit) { if (needed) open() }
}
