package com.captechomar.widgets.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.captechomar.widgets.data.LaunchableApp
import com.captechomar.widgets.data.MonoIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Asks which apps go in a folder: every app with a launcher entry, with a search box, and a button that confirms
 * the choice. The apps come back in the order they were ticked.
 */
@Composable
fun AppPickerDialog(
    title: String, confirmLabel: String, initial: List<String> = emptyList(), single: Boolean = false,
    onConfirm: (List<String>) -> Unit, onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val apps by produceState<List<LaunchableApp>?>(null) { value = withContext(Dispatchers.Default) { MonoIcons.launchable(context) } }
    val selected = remember { mutableStateListOf<String>().apply { addAll(initial) } }
    var query by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 32.dp),
            shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                Text(if (single) "Choose the app for this widget." else "Choose the apps for this widget.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    label = { Text("Search apps") }, modifier = Modifier.fillMaxWidth(),
                )
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    val shown = apps?.filter { it.label.contains(query, ignoreCase = true) }
                    if (shown == null) {
                        Text("Loading apps…", Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(shown, key = { it.pkg }) { app ->
                                val on = app.pkg in selected
                                val toggle = {
                                    if (single) onConfirm(listOf(app.pkg))
                                    else if (on) selected.remove(app.pkg) else selected.add(app.pkg)
                                    Unit
                                }
                                Row(
                                    Modifier.fillMaxWidth().clickable(onClick = toggle).padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    val icon by produceState<ImageBitmap?>(null, app.pkg) {
                                        value = withContext(Dispatchers.Default) { MonoIcons.colorBitmap(context, app.pkg, 96)?.asImageBitmap() }
                                    }
                                    Box(Modifier.size(40.dp)) { icon?.let { Image(it, null, Modifier.size(40.dp)) } }
                                    Text(app.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                                    Checkbox(checked = on, onCheckedChange = { toggle() })
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    if (!single) Button(onClick = { onConfirm(selected.toList()) }, enabled = selected.isNotEmpty()) {
                        Text(if (selected.isEmpty()) confirmLabel else "$confirmLabel (${selected.size})")
                    }
                }
            }
        }
    }
}
