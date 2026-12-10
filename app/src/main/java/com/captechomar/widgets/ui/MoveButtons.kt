package com.captechomar.widgets.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/** Up and down buttons that move an item of a list one place. */
@Composable
fun MoveButtons(index: Int, count: Int, onMove: (from: Int, to: Int) -> Unit) {
    Row {
        TextButton(onClick = { onMove(index, index - 1) }, enabled = index > 0) { Text("\u2191") }
        TextButton(onClick = { onMove(index, index + 1) }, enabled = index < count - 1) { Text("\u2193") }
    }
}

fun <T> List<T>.moved(from: Int, to: Int): List<T> =
    toMutableList().also { val x = it.removeAt(from); it.add(to.coerceIn(0, it.size), x) }
