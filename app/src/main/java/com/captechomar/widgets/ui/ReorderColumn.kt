package com.captechomar.widgets.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.captechomar.widgets.R

/**
 * Rows that are reordered by dragging their dots handle, like the devices of the battery widget. [row] draws the
 * content of one row and puts [handle] where the dots go.
 */
@Composable
fun ReorderColumn(keys: List<String>, onReorder: (List<String>) -> Unit, row: @Composable RowScope.(key: String, handle: @Composable () -> Unit) -> Unit) {
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableFloatStateOf(1f) }
    val keysNow by rememberUpdatedState(keys)
    val commitNow by rememberUpdatedState(onReorder)
    Column {
        keys.forEach { key ->
            androidx.compose.runtime.key(key) {
                val dragging = dragKey == key
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp)
                        .onSizeChanged { rowHeight = it.height.toFloat().coerceAtLeast(1f) }
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer { translationY = if (dragging) dragOffset else 0f },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    row(key) {
                        Icon(
                            painterResource(R.drawable.ic_drag_handle), contentDescription = "Drag to reorder",
                            modifier = Modifier.size(36.dp).padding(6.dp).pointerInput(key) {
                                detectDragGestures(
                                    onDragStart = { dragKey = key; dragOffset = 0f },
                                    onDragEnd = { dragKey = null; dragOffset = 0f },
                                    onDragCancel = { dragKey = null; dragOffset = 0f },
                                ) { change, amount ->
                                    change.consume()
                                    dragOffset += amount.y
                                    val list = keysNow
                                    val i = list.indexOf(key)
                                    val j = when {
                                        dragOffset > rowHeight / 2 && i < list.lastIndex -> i + 1
                                        dragOffset < -rowHeight / 2 && i > 0 -> i - 1
                                        else -> -1
                                    }
                                    if (j >= 0) {
                                        commitNow(list.toMutableList().also { it.add(j, it.removeAt(i)) })
                                        dragOffset += if (j > i) -rowHeight else rowHeight
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
