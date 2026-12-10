package com.captechomar.widgets.ui

import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.captechomar.widgets.data.MonoIcons
import com.captechomar.widgets.data.WidgetPrefs
import com.captechomar.widgets.widgets.FolderTriangleKind

/** Opened by the four dots of a folder widget: every app in the folder, as a popup over whatever is on screen. */
class FolderPopupActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val apps = WidgetPrefs.load(this, widgetId, FolderTriangleKind.defaultConfig).folder.apps
            .filter { MonoIcons.launchIntent(this, it) != null }
        if (apps.isEmpty()) {
            finish()
            return
        }
        enableEdgeToEdge()
        setContent {
            AppTheme {
                FolderPopup(apps, onOpen = { pkg ->
                    try {
                        MonoIcons.launchIntent(this, pkg)?.let { startActivity(it) }
                    } catch (_: Throwable) {
                        Toast.makeText(this, "Couldn't open that app.", Toast.LENGTH_SHORT).show()
                    }
                    finish()
                }, onClose = { finish() })
            }
        }
    }

    override fun finish() {
        super.finish()
        overridePendingTransition(0, 0)
    }
}

@Composable
private fun FolderPopup(apps: List<String>, onOpen: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val ink = scheme.onSecondaryContainer.toArgb()
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose)
            .systemBarsPadding().padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            Modifier.fillMaxWidth()
                // a tap on the card itself must not close it
                .pointerInput(Unit) { detectTapGestures { } },
            shape = RoundedCornerShape(36.dp), color = scheme.surfaceContainerHigh,
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.heightIn(max = 480.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(apps, key = { it }) { pkg ->
                    Column(
                        Modifier.clip(RoundedCornerShape(16.dp)).clickable { onOpen(pkg) }.padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val glyph = remember(pkg, ink) { MonoIcons.glyph(context, pkg, 168, ink).asImageBitmap() }
                        Box(Modifier.size(60.dp).clip(CircleShape).background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
                            Image(glyph, null, Modifier.size(60.dp))
                        }
                        Text(
                            remember(pkg) { MonoIcons.label(context, pkg) },
                            style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
