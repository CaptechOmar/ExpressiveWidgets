package com.captechomar.widgets.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import com.captechomar.widgets.widgets.WidgetKind
import androidx.compose.ui.unit.dp
import com.captechomar.widgets.widgets.BatteryKind
import com.captechomar.widgets.widgets.DrawingKind
import com.captechomar.widgets.widgets.SavingsKind
import com.captechomar.widgets.widgets.ShortcutsKind
import com.captechomar.widgets.widgets.WeatherKind
import com.captechomar.widgets.widgets.WidgetKinds
import com.captechomar.widgets.widgets.WidgetUpdater

/** Opened by the launcher when a widget is placed, and from the main screen to edit an existing one. */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)
        val widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        enableEdgeToEdge()
        setContent {
            AppTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    WidgetConfigContent(widgetId) { kind ->
                        WidgetUpdater.update(applicationContext, kind, widgetId)
                        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                        finish()
                    }
                }
            }
        }
    }
}

/** The settings page of one placed widget; shared by the launcher's configure screen and the in-app page. */
@Composable
fun WidgetConfigContent(widgetId: Int, onSaved: (WidgetKind) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val kind = WidgetKinds.byProvider(
        AppWidgetManager.getInstance(context).getAppWidgetInfo(widgetId)?.provider?.className
    ) ?: BatteryKind
    // on a tablet the settings sit in a centered column instead of stretching edge to edge
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = 720.dp).systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        ) {
            Text("${kind.title} widget", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(bottom = 16.dp))
            val done: () -> Unit = { onSaved(kind) }
            if (kind === SavingsKind) SavingsConfigPanel(widgetId, kind, "Done", done)
            else if (kind === DrawingKind) DrawingConfigPanel(widgetId, kind, "Done", done)
            else if (kind === ShortcutsKind) ShortcutsConfigPanel(widgetId, kind, "Done", done)
            else if (kind === WeatherKind) WeatherConfigPanel(widgetId, kind, "Done", done)
            else ConfigPanel(widgetId = widgetId, kind = kind, saveLabel = "Done", onSaved = done)
        }
    }
}
