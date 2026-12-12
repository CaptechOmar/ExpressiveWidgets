package com.captechomar.widgets.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.captechomar.widgets.data.MonoIcons
import com.captechomar.widgets.data.WidgetPrefs
import com.captechomar.widgets.widgets.AppShortcutKind
import com.captechomar.widgets.widgets.AppsBarKind
import com.captechomar.widgets.widgets.BarShapes

/** Settings of an App shortcut widget: its colours and which app it opens. */
@Composable
fun AppShortcutConfigPanel(widgetId: Int, kind: AppShortcutKind, saveLabel: String, onSaved: () -> Unit) {
    val context = LocalContext.current
    var cfg by remember { mutableStateOf(WidgetPrefs.load(context, widgetId, kind.defaultConfig)) }
    var picking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (kind.appsOf(cfg).isEmpty()) picking = true }
    val preview = remember(cfg) { kind.render(context, cfg, 640, 400) }
    val pkg = kind.appsOf(cfg).firstOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Image(preview.asImageBitmap(), contentDescription = "Widget preview", modifier = Modifier.fillMaxWidth(0.8f).aspectRatio(640f / 400f))
        }
        Section("Colors") { PaletteRow(cfg.palette) { cfg = cfg.copy(palette = it) } }
        Section("App") {
            Text(
                if (pkg == null) "No app chosen yet." else remember(pkg) { MonoIcons.label(context, pkg) },
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "Resize the widget on your home screen: it stretches from a pill to a round blob.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
                Text(if (pkg == null) "Choose app" else "Change app")
            }
        }
        Button(
            onClick = { WidgetPrefs.save(context, widgetId, cfg); onSaved() },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(saveLabel) }
    }

    if (picking) {
        AppPickerDialog(
            title = kind.title, confirmLabel = "Done", single = true,
            onConfirm = { cfg = kind.withApps(cfg, it); picking = false },
            onDismiss = { picking = false },
        )
    }
}

/** Settings of an Apps bar widget: its colours, its apps, and the background shape of each. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppsBarConfigPanel(widgetId: Int, kind: AppsBarKind, saveLabel: String, onSaved: () -> Unit) {
    val context = LocalContext.current
    var cfg by remember { mutableStateOf(WidgetPrefs.load(context, widgetId, kind.defaultConfig)) }
    var picking by remember { mutableStateOf(false) }
    // the app whose shape is being chosen
    var shapeFor by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { if (kind.appsOf(cfg).isEmpty()) picking = true }
    val preview = remember(cfg) { kind.render(context, cfg, 640, 240) }
    val apps = kind.appsOf(cfg)

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Image(preview.asImageBitmap(), contentDescription = "Widget preview", modifier = Modifier.fillMaxWidth().aspectRatio(640f / 240f))
        Section("Colors") { PaletteRow(cfg.palette) { cfg = cfg.copy(palette = it) } }
        Section("Apps") {
            Text(
                "Every app is its own icon. They share the widget's space evenly: the more apps, the smaller each one.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ReorderColumn(apps, { cfg = kind.withApps(cfg, it) }) { pkg, handle ->
                val shape = BarShapes.byId(cfg.barShapes[pkg])
                handle()
                Box(
                    Modifier.size(44.dp).clip(shape.polygon.toShape()).background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable { shapeFor = pkg },
                )
                Column(Modifier.weight(1f).padding(start = 12.dp).clickable { shapeFor = pkg }) {
                    Text(remember(pkg) { MonoIcons.label(context, pkg) }, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                    Text(shape.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = {
                    cfg = kind.withApps(cfg, apps - pkg).copy(barShapes = cfg.barShapes - pkg)
                }) { Text("Remove") }
            }
            FilledTonalButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
                Text(if (apps.isEmpty()) "Choose apps" else "Add or remove apps")
            }
        }
        Button(
            onClick = { WidgetPrefs.save(context, widgetId, cfg); onSaved() },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(saveLabel) }
    }

    if (picking) {
        AppPickerDialog(
            title = kind.title, confirmLabel = "Done", initial = apps,
            onConfirm = { picked ->
                cfg = kind.withApps(cfg, picked).copy(barShapes = cfg.barShapes.filterKeys { it in picked })
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
    shapeFor?.let { pkg ->
        ShapePickerDialog(
            selected = cfg.barShapes[pkg] ?: BarShapes.DEFAULT,
            onPick = { cfg = cfg.copy(barShapes = cfg.barShapes + (pkg to it)); shapeFor = null },
            onDismiss = { shapeFor = null },
        )
    }
}

/** Every Material Expressive shape, to pick the background of one app. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ShapePickerDialog(selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit, defaultId: String? = null) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 48.dp),
            shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Choose a shape", style = MaterialTheme.typography.headlineSmall)
                LazyVerticalGrid(
                    GridCells.Adaptive(84.dp), Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // the first tile is the widget's own default shape, drawn as the 12-lobed cookie it is traced from
                    val entries = if (defaultId == null) BarShapes.all else listOf(BarShapes.Entry(defaultId, "Default", BarShapes.all.first { it.id == "cookie12" }.polygon)) + BarShapes.all
                    items(entries, key = { it.id }) { s ->
                        val on = s.id == selected
                        Column(
                            Modifier.clip(RoundedCornerShape(20.dp)).clickable { onPick(s.id) }.padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                Modifier.size(64.dp).clip(s.polygon.toShape())
                                    .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer),
                            )
                            Text(s.name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            }
        }
    }
}

/** Settings of a widget whose buttons are fixed: only its colours. */
@Composable
fun PalettePanel(widgetId: Int, kind: com.captechomar.widgets.widgets.WidgetKind, aspect: Float, saveLabel: String, onSaved: () -> Unit) {
    val context = LocalContext.current
    var cfg by remember { mutableStateOf(WidgetPrefs.load(context, widgetId, kind.defaultConfig)) }
    val preview = remember(cfg) { kind.render(context, cfg, 960, (960 / aspect).toInt()) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Image(preview.asImageBitmap(), contentDescription = "Widget preview", modifier = Modifier.fillMaxWidth().aspectRatio(aspect))
        Section("Colors") { PaletteRow(cfg.palette) { cfg = cfg.copy(palette = it) } }
        Button(onClick = { WidgetPrefs.save(context, widgetId, cfg); onSaved() }, modifier = Modifier.fillMaxWidth()) { Text(saveLabel) }
    }
}
