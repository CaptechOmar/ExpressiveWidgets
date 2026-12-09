package com.captechomar.widgets.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.Image
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import com.captechomar.widgets.data.CounterConfig
import com.captechomar.widgets.data.CounterFormat
import com.captechomar.widgets.data.SavingsStore
import com.captechomar.widgets.data.WidgetPrefs
import com.captechomar.widgets.widgets.WidgetKind
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.roundToInt

/** Settings of a counter widget: colours and appearance, then what it counts (its dates and how it is written). */
@Composable
fun CounterConfigPanel(widgetId: Int, kind: WidgetKind, saveLabel: String, onSaved: () -> Unit) {
    val context = LocalContext.current
    // dates that were never picked are filled in now, so what the fields show is what gets saved
    var cfg by remember {
        val loaded = WidgetPrefs.load(context, widgetId, kind.defaultConfig)
        mutableStateOf(loaded.copy(counter = loaded.counter.stamped()))
    }
    val c = cfg.counter
    fun update(change: (CounterConfig) -> CounterConfig) {
        cfg = cfg.copy(counter = change(cfg.counter))
    }

    var pickingStart by remember { mutableStateOf(false) }
    var pickingTarget by remember { mutableStateOf(false) }
    var pickingFormat by remember { mutableStateOf(false) }

    // the previous background is only deleted once the new settings are saved
    val oldBg = remember { c.bgFile }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val name = SavingsStore.saveBackground(context, uri)
            if (name != null) {
                if (cfg.counter.bgFile != oldBg) SavingsStore.deleteBackground(context, cfg.counter.bgFile)
                update { it.copy(bgFile = name) }
            }
        }
    }

    val preview = remember(cfg) { kind.render(context, cfg, 900, 566) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Image(
            bitmap = preview.asImageBitmap(),
            contentDescription = "Widget preview",
            modifier = Modifier.fillMaxWidth().aspectRatio(900f / 566f),
        )

        Section("Colors") {
            PaletteRow(cfg.palette) { cfg = cfg.copy(palette = it) }
            NumberSlider("Roundness", (cfg.roundness * 100).roundToInt(), 0..100) { cfg = cfg.copy(roundness = it / 100f) }
        }

        Section("Appearance") {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { picker.launch("image/*") },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Set background image", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (c.bgFile.isEmpty()) "Choose a photo from your gallery" else "Tap to change the photo",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (c.bgFile.isNotEmpty()) {
                    TextButton(onClick = {
                        if (cfg.counter.bgFile != oldBg) SavingsStore.deleteBackground(context, cfg.counter.bgFile)
                        update { it.copy(bgFile = "") }
                    }) { Text("Remove") }
                }
            }
            CounterSwitchRow("Expressive style", "Use wavy shapes instead of standard linear ones", c.expressive) { v -> update { it.copy(expressive = v) } }
            CounterSwitchRow("Monochrome emoji", "Make the emoji match the widget's text color", c.monoEmoji) { v -> update { it.copy(monoEmoji = v) } }
            CounterSwitchRow("Infinite counter", "Track time without a fixed target date", c.infinite) { v -> update { it.copy(infinite = v) } }
            Row(
                modifier = Modifier.fillMaxWidth().clickable { pickingFormat = true },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Display format", style = MaterialTheme.typography.bodyLarge)
                    Text(c.format.label, style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(
                "Tap the time on the widget to switch between the formats.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Section("Content") {
            OutlinedTextField(
                value = c.name,
                onValueChange = { v -> update { it.copy(name = v.take(40)) } },
                label = { Text("Counter Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = c.emoji,
                onValueChange = { v -> update { it.copy(emoji = v.take(8)) } },
                label = { Text("Emoji") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                DateField("Start Date", c.start, true, Modifier.weight(1f)) { pickingStart = true }
                // without a target there is nothing to pick, so the field is switched off
                DateField(
                    "Target Date", c.target, !c.infinite, Modifier.weight(1f),
                    error = !c.infinite && !c.target.isAfter(c.start),
                ) { pickingTarget = true }
            }
            if (!c.infinite && !c.target.isAfter(c.start)) {
                Text("Pick a target date after the start date.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }

        Button(
            onClick = {
                if (cfg.counter.bgFile != oldBg) SavingsStore.deleteBackground(context, oldBg)
                WidgetPrefs.save(context, widgetId, cfg)
                onSaved()
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(saveLabel) }
    }

    if (pickingStart) {
        DateDialog(c.start, onPick = { d -> update { it.copy(startDate = d.toString()) }; pickingStart = false }, onDismiss = { pickingStart = false })
    }
    if (pickingTarget) {
        DateDialog(c.target, onPick = { d -> update { it.copy(targetDate = d.toString()) }; pickingTarget = false }, onDismiss = { pickingTarget = false })
    }
    if (pickingFormat) {
        FormatDialog(c.format, onPick = { f -> update { it.copy(format = f) }; pickingFormat = false }, onDismiss = { pickingFormat = false })
    }
}

/** A date shown in an outlined field; tapping anywhere on it opens the picker. */
@Composable
private fun DateField(
    label: String, date: LocalDate, enabled: Boolean, modifier: Modifier = Modifier, error: Boolean = false, onClick: () -> Unit,
) {
    Box(modifier) {
        OutlinedTextField(
            value = CounterConfig.longDate(date),
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            isError = error,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Rounded.DateRange, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
        )
        if (enabled) Box(Modifier.matchParentSize().clickable(onClick = onClick))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // the picker works in UTC midnights, whatever the time zone
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val ms = state.selectedDateMillis
                if (ms != null) onPick(java.time.Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()) else onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DatePicker(state = state)
    }
}

/** The three ways to write the time, as radio buttons. */
@Composable
private fun FormatDialog(current: CounterFormat, onPick: (CounterFormat) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Display Format") },
        text = {
            Column {
                CounterFormat.entries.forEach { f ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onPick(f) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = f == current, onClick = null)
                        Text(f.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun CounterSwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
