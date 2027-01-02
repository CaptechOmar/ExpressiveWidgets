package com.captechomar.widgets.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.captechomar.widgets.R
import com.captechomar.widgets.ui.tools.ToolCategories

/** Full-screen search over every tool. Picking one calls [onPick] with its "category/tool" key. */
@Composable
fun ToolSearch(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val all = remember { ToolCategories.all.flatMap { c -> c.tools.map { c to it } } }
    val q = query.trim().lowercase()
    val hits = if (q.isEmpty()) all else all.filter { (c, t) ->
        q.split(' ').all { w -> t.title.lowercase().contains(w) || t.description.lowercase().contains(w) || c.title.lowercase().contains(w) }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // the page comes in like the tabs do: the search row first, then each result one after another
    val anim = remember { PageAnim(intro = true) }
    LaunchedEffect(Unit) { anim.introOrSettle() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
      CompositionLocalProvider(LocalPageAnim provides anim) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            // a tablet in landscape gets two columns of results
            val twoCols = maxWidth >= 720.dp && maxWidth > maxHeight
            Column((if (twoCols) Modifier.widthIn(max = 1200.dp).fillMaxWidth() else Modifier.widthIn(max = 680.dp)).systemBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.pageItem(0), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(painterResource(R.drawable.tool_back), contentDescription = "Close search") }
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        placeholder = { Text("Search tools") },
                        singleLine = true,
                        shape = RoundedCornerShape(28.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { hits.firstOrNull()?.let { (c, t) -> onPick("${c.id}/${t.id}") } }),
                        modifier = Modifier.weight(1f).focusRequester(focus),
                    )
                }
                if (hits.isEmpty()) {
                    Text("No tool matches that.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
                }
                LazyVerticalGrid(
                    GridCells.Fixed(if (twoCols) 2 else 1),
                    verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(hits, key = { _, (c, t) -> "${c.id}/${t.id}" }) { i, (c, t) ->
                        Surface(
                            shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.pageItem(1 + i).fillMaxWidth().clip(RoundedCornerShape(32.dp)).clickable { onPick("${c.id}/${t.id}") },
                        ) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(48.dp)) {
                                    androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                                        Icon(painterResource(t.iconRes), null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(t.title, style = MaterialTheme.typography.titleMedium)
                                    Text("${c.title} · ${t.description}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
          }
        }
      }
    }
}
