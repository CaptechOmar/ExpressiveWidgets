package com.captechomar.widgets.ui

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.captechomar.widgets.data.TapAction
import com.captechomar.widgets.data.WidgetConfig

/**
 * The watch and earbuds widgets show one device: the phone, a device from the list, or (automatic) the first connected
 * one that fits. Below it, what happens when the widget is tapped.
 */
@Composable
fun CardDevicePicker(cfg: WidgetConfig, entries: List<DeviceEntry>, onChange: (WidgetConfig) -> Unit) {
    val chosen = cfg.deviceAddresses.firstOrNull()
    Column {
        ChoiceRow("Automatic", "The first connected device of this kind, or the phone", chosen == null) {
            onChange(cfg.copy(deviceAddresses = emptyList(), manualDevices = false))
        }
        ChoiceRow("Phone", Build.MODEL, chosen == TapAction.PHONE) {
            onChange(cfg.copy(deviceAddresses = listOf(TapAction.PHONE), manualDevices = true))
        }
        entries.forEach { e ->
            ChoiceRow(e.name, null, chosen == e.key) { onChange(cfg.copy(deviceAddresses = listOf(e.key), manualDevices = true)) }
        }
        if (entries.isEmpty()) {
            Text("No devices found yet.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
fun CardTapAction(cfg: WidgetConfig, onChange: (WidgetConfig) -> Unit) {
    TapActionEditor(
        action = cfg.tapActions[TapAction.CARD] ?: TapAction(),
        onChange = { onChange(cfg.copy(tapActions = cfg.tapActions + (TapAction.CARD to it))) },
        pick = TapPick.BATTERY,
    )
}

@Composable
private fun ChoiceRow(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
