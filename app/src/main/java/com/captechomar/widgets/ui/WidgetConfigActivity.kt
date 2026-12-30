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
import androidx.compose.ui.unit.dp
import com.captechomar.widgets.widgets.BatteryKind
import com.captechomar.widgets.widgets.CounterKind
import com.captechomar.widgets.widgets.DrawingKind
import com.captechomar.widgets.widgets.FolderKind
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
        val kind = WidgetKinds.byProvider(
            AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)?.provider?.className
        ) ?: BatteryKind
        // a folder added from the app already has its apps (picked before it was placed): no second question
        if (kind is com.captechomar.widgets.widgets.AppPickKind) {
            val cfg = com.captechomar.widgets.data.WidgetPrefs.load(this, widgetId, kind.defaultConfig)
            val picked = if (kind.appsOf(cfg).isEmpty()) com.captechomar.widgets.widgets.FolderWidgets.takePending(this, kind) else null
            if (picked != null) {
                com.captechomar.widgets.data.WidgetPrefs.save(this, widgetId, kind.withApps(cfg, picked))
                WidgetUpdater.update(applicationContext, kind, widgetId)
                setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                finish()
                return
            }
        }
        enableEdgeToEdge()
        setContent {
            AppTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    // on a tablet the settings sit in a centered column instead of stretching edge to edge
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
                    Column(
                        modifier = Modifier.widthIn(max = 720.dp).systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                    ) {
                        Text("${kind.title} widget", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(bottom = 16.dp))
                        val onSaved: () -> Unit = {
                            WidgetUpdater.update(applicationContext, kind, widgetId)
                            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                            finish()
                        }
                        if (kind === SavingsKind) SavingsConfigPanel(widgetId, kind, "Done", onSaved)
                        else if (kind === CounterKind) CounterConfigPanel(widgetId, kind, "Done", onSaved)
                        else if (kind === DrawingKind) DrawingConfigPanel(widgetId, kind, "Done", onSaved)
                        else if (kind === com.captechomar.widgets.widgets.NoteKind) NoteConfigPanel(widgetId, kind, "Done", onSaved)
                        else if (kind === ShortcutsKind) ShortcutsConfigPanel(widgetId, kind, "Done", onSaved)
                        else if (kind is com.captechomar.widgets.widgets.WeatherTilesKind) WeatherConfigPanel(widgetId, kind, "Done", onSaved)
                        else if (kind is com.captechomar.widgets.widgets.SlotKind && kind.customizable) ShortcutsConfigPanel(widgetId, kind, "Done", onSaved, aspect = 1f, fixed = true)
                        else if (kind === com.captechomar.widgets.widgets.SearchBarKind) {
                            SearchAppSetting()
                            androidx.compose.foundation.layout.Spacer(Modifier.padding(8.dp))
                            PalettePanel(widgetId, kind, 588f / 120f, "Done", onSaved)
                        }
                        else if (kind is com.captechomar.widgets.widgets.SlotKind && kind !is com.captechomar.widgets.widgets.MusicTilesKind) PalettePanel(widgetId, kind, 588f / 120f, "Done", onSaved)
                        else if (kind is FolderKind) FolderConfigPanel(widgetId, kind, "Done", onSaved)
                        else if (kind === com.captechomar.widgets.widgets.AppShortcutKind) AppShortcutConfigPanel(widgetId, kind, "Done", onSaved)
                        else if (kind === com.captechomar.widgets.widgets.AppsBarKind) AppsBarConfigPanel(widgetId, kind, "Done", onSaved)
                        else if (kind === WeatherKind) WeatherConfigPanel(widgetId, kind, "Done", onSaved)
                        else ConfigPanel(widgetId = widgetId, kind = kind, saveLabel = "Done", onSaved = onSaved)
                    }
                    }
                }
            }
        }
    }
}
