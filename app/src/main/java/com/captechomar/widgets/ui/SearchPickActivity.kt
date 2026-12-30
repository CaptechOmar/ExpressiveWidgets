package com.captechomar.widgets.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.captechomar.widgets.widgets.SearchIntents

/** The list of search apps the Search widget's search button opens; one can be made the app it always uses. */
class SearchPickActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overridePendingTransition(0, 0)
        setContent {
            AppTheme {
                var always by remember { mutableStateOf(false) }
                val apps = remember { SearchIntents.candidates(this) }
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f))
                        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { finish() },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
                    ) {
                        Column(Modifier.navigationBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text("Search with", style = MaterialTheme.typography.headlineSmall)
                            if (apps.isEmpty()) Text("No search app found.", style = MaterialTheme.typography.bodyMedium)
                            AppGrid(apps, Modifier.heightIn(max = 420.dp)) { app ->
                                if (always) SearchIntents.setDefault(this@SearchPickActivity, app.key)
                                try {
                                    startActivity(Intent(app.intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                } catch (_: Throwable) {
                                    Toast.makeText(this@SearchPickActivity, "Couldn't open that.", Toast.LENGTH_SHORT).show()
                                }
                                finish()
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Always use the app I pick", style = MaterialTheme.typography.bodyLarge)
                                    Text("Change it later in the Search widget's settings.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(checked = always, onCheckedChange = { always = it })
                            }
                        }
                    }
                }
            }
        }
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION") overridePendingTransition(0, 0)
    }
}

@Composable
private fun AppGrid(apps: List<SearchIntents.Candidate>, modifier: Modifier = Modifier, onPick: (SearchIntents.Candidate) -> Unit) {
    // four to a line, every cell one line of name tall, so the list is only as tall as its apps need
    val cols = 4
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        apps.chunked(cols).forEach { group ->
            Row(Modifier.fillMaxWidth()) {
                group.forEach { app ->
                    val bmp = remember(app.key) { app.icon.toBitmap(128, 128).asImageBitmap() }
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { onPick(app) }.padding(vertical = 8.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Image(bmp, null, Modifier.size(52.dp))
                        Text(app.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                }
                repeat(cols - group.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The Search widget's setting for which app its search button uses: one app, or the list each time. */
@Composable
fun SearchAppSetting() {
    val context: Context = LocalContext.current
    var current by remember { mutableStateOf(SearchIntents.defaultCandidate(context)?.label) }
    var dialog by remember { mutableStateOf(false) }
    Section("Search button") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(current?.let { "Always opens $it" } ?: "Asks which app each time", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            FilledTonalButton(onClick = { dialog = true }) { Text("Change") }
        }
    }
    if (dialog) {
        val apps = remember { SearchIntents.candidates(context) }
        AlertDialog(
            onDismissRequest = { dialog = false },
            title = { Text("Search button") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        "Ask every time", style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().clickable { SearchIntents.setDefault(context, null); current = null; dialog = false }.padding(vertical = 12.dp),
                    )
                    apps.forEach { app ->
                        Text(
                            app.label, style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickable { SearchIntents.setDefault(context, app.key); current = app.label; dialog = false }.padding(vertical = 12.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = false }) { Text("Close") } },
        )
    }
}
