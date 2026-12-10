package com.captechomar.widgets.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.widget.RemoteViews
import android.widget.Toast
import com.captechomar.widgets.R
import com.captechomar.widgets.data.MonoIcons
import com.captechomar.widgets.data.WidgetConfig
import com.captechomar.widgets.data.WidgetPrefs
import com.captechomar.widgets.ui.FolderPopupActivity
import com.captechomar.widgets.ui.WidgetConfigActivity

/**
 * A folder of apps: a shape with a circle for each app, showing the app's monochrome icon. Tapping an icon opens the
 * app; the four dots open a popup with every app in the folder, which matters once more apps were picked than the
 * shape has room for.
 */
abstract class FolderKind(
    override val providerClass: Class<*>, val shape: FolderShape, override val title: String, override val description: String,
) : AppPickKind {
    override val iconRes = R.drawable.kind_shortcuts
    override val layoutRes = R.layout.widget_folder
    override val maxApps = Int.MAX_VALUE
    override fun appsOf(cfg: WidgetConfig) = cfg.folder.apps
    override fun withApps(cfg: WidgetConfig, apps: List<String>) = cfg.copy(folder = com.captechomar.widgets.data.FolderConfig(apps))
    override val defaultConfig = WidgetConfig(roundness = 1f)

    /** The folder's apps that are still installed. */
    fun apps(context: Context, cfg: WidgetConfig): List<String> =
        cfg.folder.apps.filter { MonoIcons.launchIntent(context, it) != null }

    override fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        FolderRenderer.render(context, shape, cfg, widthPx, heightPx, apps(context, cfg).map { FolderRenderer.Entry(it) })

    override fun bindClicks(
        context: Context, views: RemoteViews, widgetId: Int, cfg: WidgetConfig, widthDp: Float, heightDp: Float,
    ) {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        // a resize applies this update to the widget already on screen, so what was added before must go first
        views.removeAllViews(R.id.overlay)
        val apps = apps(context, cfg)
        if (apps.isEmpty()) {
            // nothing picked yet (the widget came from the launcher's own list): tapping it asks for the apps
            val settings = Intent(context, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, widgetId * 100, settings, flags))
            return
        }
        views.setOnClickPendingIntent(R.id.widget_root, null)

        val placer = WidgetPlacer(context, widthDp, heightDp)
        val p = FolderRenderer.place(shape, widthDp, heightDp)
        fun hit(r: RectF, tap: PendingIntent, description: String) {
            val button = RemoteViews(context.packageName, R.layout.widget_hit_button)
            button.setInt(R.id.hit_button, "setBackgroundResource", R.drawable.widget_press_round)
            button.setContentDescription(R.id.hit_button, description)
            button.setOnClickPendingIntent(R.id.hit_button, tap)
            placer.place(views, R.id.overlay, r, button)
        }
        apps.take(p.slots.size).forEachIndexed { i, pkg ->
            val launch = MonoIcons.launchIntent(context, pkg) ?: return@forEachIndexed
            hit(p.slots[i], PendingIntent.getActivity(context, widgetId * 100 + i, launch, flags), MonoIcons.label(context, pkg))
        }
        val popup = Intent(context, FolderPopupActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        hit(p.dots, PendingIntent.getActivity(context, widgetId * 100 + 99, popup, flags), "All apps in this folder")
    }
}

object FolderTriangleKind : FolderKind(
    FolderTriangleWidgetProvider::class.java, FolderShape.TRIANGLE, "Folder triangle", "Your apps in a soft triangle, with their themed icons.",
)

object FolderSquareKind : FolderKind(
    FolderSquareWidgetProvider::class.java, FolderShape.SQUARE, "Folder square", "Your apps in a rounded square, with their themed icons.",
)

object FolderFlowerKind : FolderKind(
    FolderFlowerWidgetProvider::class.java, FolderShape.FLOWER, "Folder flower", "Your apps on a flower, with their themed icons.",
)

class FolderTriangleWidgetProvider : BaseWidgetProvider(FolderTriangleKind)
class FolderSquareWidgetProvider : BaseWidgetProvider(FolderSquareKind)
class FolderFlowerWidgetProvider : BaseWidgetProvider(FolderFlowerKind)

/** Putting a folder on the home screen with the apps already picked. */
object FolderWidgets {
    const val ACTION_ADDED = "com.captechomar.widgets.FOLDER_ADDED"
    private const val EXTRA_APPS = "apps"
    private const val PENDING = "folder_pending"
    /** How long the apps picked in the app wait for the launcher to place the widget. */
    private const val PENDING_MS = 2 * 60 * 1000L

    /** Asks the launcher to place a folder widget; once it is there it gets [apps]. */
    fun requestAdd(context: Context, kind: AppPickKind, apps: List<String>) {
        val awm = AppWidgetManager.getInstance(context)
        if (!awm.isRequestPinAppWidgetSupported) {
            Toast.makeText(context, "Long-press your home screen, open Widgets and pick Warsha.", Toast.LENGTH_LONG).show()
            return
        }
        // the launcher opens the widget's settings once it is placed; they take these apps instead of asking again
        context.applicationContext.getSharedPreferences(PENDING, Context.MODE_PRIVATE).edit()
            .putString(kind.providerClass.name, org.json.JSONArray(apps).toString())
            .putLong(kind.providerClass.name + "_at", System.currentTimeMillis()).apply()
        // the system adds the new widget's id to this intent, so it has to be mutable (and explicit)
        val callback = PendingIntent.getBroadcast(
            context, 6000 + WidgetKinds.all.indexOf(kind),
            Intent(context, kind.providerClass).setAction(ACTION_ADDED).putExtra(EXTRA_APPS, apps.toTypedArray()),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        awm.requestPinAppWidget(ComponentName(context, kind.providerClass), null, callback)
    }

    /** The apps picked in the app for a widget that was just asked for, once; null when there are none or they are old. */
    fun takePending(context: Context, kind: AppPickKind): List<String>? {
        val sp = context.applicationContext.getSharedPreferences(PENDING, Context.MODE_PRIVATE)
        val key = kind.providerClass.name
        val json = sp.getString(key, null)
        val fresh = System.currentTimeMillis() - sp.getLong(key + "_at", 0L) < PENDING_MS
        sp.edit().remove(key).remove(key + "_at").apply()
        if (json == null || !fresh) return null
        return try {
            val arr = org.json.JSONArray(json)
            (0 until arr.length()).map { arr.getString(it) }.takeIf { it.isNotEmpty() }
        } catch (_: Throwable) {
            null
        }
    }

    /** The launcher placed a folder asked for with [requestAdd]: give it the apps that were picked. */
    fun onAdded(context: Context, kind: AppPickKind, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val apps = intent.getStringArrayExtra(EXTRA_APPS)?.toList() ?: return
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        takePending(context, kind)
        val base = WidgetPrefs.load(context, id, kind.defaultConfig)
        WidgetPrefs.save(context, id, kind.withApps(base, apps.distinct()))
        WidgetUpdater.update(context, kind, id)
    }
}
