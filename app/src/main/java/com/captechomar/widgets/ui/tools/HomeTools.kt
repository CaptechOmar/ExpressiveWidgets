package com.captechomar.widgets.ui.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.captechomar.widgets.R
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlin.math.ceil

private val hint @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

/** Help-icon rows explaining each field, shown under a tool in a soft tonal card. */
@Composable
fun Notes(vararg lines: String) {
    androidx.compose.material3.Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Notes", style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
            lines.forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                    androidx.compose.material3.Surface(shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.size(28.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.tool_help), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    }
                    Text(line, style = MaterialTheme.typography.bodyMedium, color = hint, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- QR code

@Composable
fun QrTool() {
    var text by rememberSaveable { mutableStateOf("") }
    TwoPane(left = {
        Inputs {
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                label = { Text("Text or link") },
                shape = RoundedCornerShape(24.dp),
                minLines = 2, maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }, right = {
        val matrix = remember(text) {
            if (text.isBlank()) null
            else runCatching {
                QRCodeWriter().encode(
                    text, BarcodeFormat.QR_CODE, 0, 0,
                    mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 0),
                )
            }.getOrNull()
        }
        if (matrix == null) {
            Text(if (text.isBlank()) "Type something to make a QR code." else "That is too long for a QR code.", style = MaterialTheme.typography.bodyLarge, color = hint)
        } else {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.widthIn(max = 360.dp).fillMaxWidth().aspectRatio(1f)
                        .clip(RoundedCornerShape(36.dp)).background(Color.White).padding(24.dp),
                ) {
                    Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
                        val n = matrix.width
                        val cell = size.width / n
                        for (y in 0 until n) for (x in 0 until n) {
                            if (matrix.get(x, y)) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
                        }
                    }
                }
            }
        }
        Notes("Text or link: Anything you want the code to hold. Scan it with any camera app.")
    })
}

// ---------------------------------------------------------------- recipe scaler

@Composable
fun RecipeScaleTool() {
    var original by rememberSaveable { mutableStateOf("") }
    var target by rememberSaveable { mutableStateOf("") }
    TwoPane(left = {
        Inputs {
            NumField("Original Servings", original, { original = it })
            NumField("Target Servings", target, { target = it })
        }
    }, right = {
        val o = original.toNum()
        val t = target.toNum()
        if (o != null && t != null && o > 0) {
            ResultCard("Multiply by", "${fmt(t / o, 2)} ×", "Multiply every ingredient amount by this number")
        } else Text("Enter the original and the target servings.", style = MaterialTheme.typography.bodyLarge, color = hint)
        Notes(
            "Original Servings: Original number of servings in the recipe.",
            "Target Servings: Desired number of servings.",
        )
    })
}

// ---------------------------------------------------------------- paint

@Composable
fun PaintTool() {
    var area by rememberSaveable { mutableStateOf("") }
    var coverage by rememberSaveable { mutableStateOf("") }
    TwoPane(left = {
        Inputs {
            NumField("Wall Area (m²)", area, { area = it })
            NumField("Coverage (m²/L)", coverage, { coverage = it })
        }
    }, right = {
        val a = area.toNum()
        val c = coverage.toNum()
        if (a != null && c != null && c > 0) {
            ResultCard("Paint Needed", "${fmt(a / c, 2)} L")
        } else Text("Enter the wall area and the coverage.", style = MaterialTheme.typography.bodyLarge, color = hint)
        Notes(
            "Wall Area: Total wall/ceiling area to paint.",
            "Coverage: Paint coverage stated on the can.",
        )
    })
}

// ---------------------------------------------------------------- tiles

@Composable
fun TileTool() {
    var room by rememberSaveable { mutableStateOf("") }
    var tile by rememberSaveable { mutableStateOf("") }
    var waste by rememberSaveable { mutableStateOf("10") }
    TwoPane(left = {
        Inputs {
            NumField("Room Area (m²)", room, { room = it })
            NumField("Tile Area (m²)", tile, { tile = it })
            NumField("Waste (%)", waste, { waste = it })
        }
    }, right = {
        val r = room.toNum()
        val t = tile.toNum()
        val w = waste.toNum() ?: 0.0
        if (r != null && t != null && t > 0) {
            // whole pieces only, so round up
            val pieces = ceil(r / t * (1 + w / 100) - 1e-9).toInt()
            ResultCard("Tiles Needed", "$pieces pcs", "Includes ${fmt(w, 0)}% extra for cuts and breakage")
        } else Text("Enter the room area and the tile area.", style = MaterialTheme.typography.bodyLarge, color = hint)
        Notes(
            "Room Area: Room or project area.",
            "Tile Area: Area covered by a single tile/plank.",
            "Waste (%): Extra percentage to add (typical 5–10%).",
        )
    })
}

// ---------------------------------------------------------------- fuel cost

@Composable
fun FuelTool() {
    var distance by rememberSaveable { mutableStateOf("") }
    var consumption by rememberSaveable { mutableStateOf("") }
    var unit by rememberSaveable { mutableIntStateOf(0) }
    var price by rememberSaveable { mutableStateOf("") }
    TwoPane(left = {
        Inputs {
            NumField("Distance (km)", distance, { distance = it })
            NumField(if (unit == 0) "Consumption (L/100km)" else "Consumption (L/km)", consumption, { consumption = it })
            Text("Metric Unit", style = MaterialTheme.typography.titleMedium)
            Choice(listOf("L / 100km", "L / km"), unit) { unit = it }
            NumField("Fuel Price (per L)", price, { price = it })
        }
    }, right = {
        val d = distance.toNum()
        val c = consumption.toNum()
        if (d != null && c != null) {
            val litres = if (unit == 0) d * c / 100 else d * c
            val p = price.toNum()
            ResultCard("Fuel Needed", "${fmt(litres, 2)} L")
            if (p != null) ResultCard("Fuel Cost", fmt(litres * p, 2))
        } else Text("Enter the distance and your car's consumption.", style = MaterialTheme.typography.bodyLarge, color = hint)
        Notes(
            "Distance: Trip distance.",
            "Consumption: Vehicle fuel consumption rate.",
            "Metric Unit: Choose how consumption is written, litres per 100 km or litres per km.",
            "Fuel Price: Fuel price per liter.",
        )
    })
}
