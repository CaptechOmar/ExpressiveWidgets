package com.captechomar.widgets.widgets

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.widget.RemoteViews
import com.captechomar.widgets.R
import com.captechomar.widgets.data.Note
import com.captechomar.widgets.data.NoteItem
import com.captechomar.widgets.data.NoteStore
import com.captechomar.widgets.data.WidgetConfig
import com.captechomar.widgets.data.WidgetPrefs
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Draws a note: a card with the text, or the checklist whose ticked items have a wavy line through them. */
object NoteRenderer {
    private fun pad(w: Float, h: Float) = min(w, h) * 0.085f
    private fun textSize(w: Float, h: Float, cfg: WidgetConfig) = min(w, h) * 0.09f * cfg.noteSize.coerceIn(50, 200) / 100f
    private fun rowHeight(size: Float) = size * 1.95f

    /** How many checklist rows fit (the last of them may be the "+n more" line). */
    private fun capacity(w: Float, h: Float, cfg: WidgetConfig) =
        max(1, floor((h - 2 * pad(w, h)) / rowHeight(textSize(w, h, cfg))).toInt())

    /** The items that are shown, as the item index and the row it is on. */
    private fun shown(w: Float, h: Float, cfg: WidgetConfig, count: Int): List<Int> {
        val fit = capacity(w, h, cfg)
        return if (count <= fit) (0 until count).toList() else (0 until max(1, fit - 1)).toList()
    }

    /** The tap targets of the checklist rows, as (item index, rectangle in the same units as [w] and [h]). */
    fun rows(w: Float, h: Float, cfg: WidgetConfig, items: List<NoteItem>): List<Pair<Int, RectF>> {
        val rh = rowHeight(textSize(w, h, cfg))
        val p = pad(w, h)
        val inset = p * 0.5f
        return shown(w, h, cfg, items.size).mapIndexed { row, index -> index to RectF(inset, p + row * rh, w - inset, p + (row + 1) * rh) }
    }

    fun render(context: Context, cfg: WidgetConfig, wPx: Int, hPx: Int, note: Note = NoteStore.load(context, cfg.widgetId)): Bitmap {
        val w = max(wPx, 1).toFloat()
        val h = max(hPx, 1).toFloat()
        val bmp = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val col = Palettes.resolve(context, cfg.palette)
        val k = 0.2f + 0.8f * cfg.roundness.coerceIn(0f, 1f)
        val r = min(w, h) * 0.14f * k * 1.4f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = col.container
        canvas.drawRoundRect(RectF(0f, 0f, w, h), r, r, paint)

        val size = textSize(w, h, cfg)
        val p = pad(w, h)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
        tp.typeface = PlaypenFonts.typeface(context, cfg.noteWeight)
        tp.textSize = size
        tp.color = col.content

        if (note.isEmpty) {
            tp.alpha = 140
            tp.textAlign = Paint.Align.CENTER
            tp.textSize = min(h * 0.14f, w * 0.1f)
            canvas.drawText(if (note.checklist) "Tap to add items" else "Tap to write", w / 2f, h / 2f - (tp.fontMetrics.ascent + tp.fontMetrics.descent) / 2f, tp)
            return bmp
        }
        if (!note.checklist) {
            val lineH = size * 1.3f
            val lines = max(1, floor((h - 2 * p) / lineH).toInt())
            val layout = StaticLayout.Builder.obtain(note.text, 0, note.text.length, tp, max((w - 2 * p).toInt(), 1))
                .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.3f).build()
            canvas.save()
            canvas.translate(p, p)
            layout.draw(canvas)
            canvas.restore()
            return bmp
        }

        val items = note.items.filter { it.text.isNotBlank() }
        val rh = rowHeight(size)
        val box = size * 1.1f
        val gap = size * 0.6f
        val list = shown(w, h, cfg, items.size)
        list.forEachIndexed { row, index ->
            val item = items[index]
            val cy = p + row * rh + rh / 2f
            // the row is mirrored when the item is written right to left
            val probe = StaticLayout.Builder.obtain(item.text, 0, item.text.length, tp, 10000).build()
            val rtl = probe.getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT
            val boxLeft = if (rtl) w - p - box else p
            drawBox(canvas, paint, boxLeft, cy - box / 2f, box, item.checked, col.accentText, col.container, col.content, size)
            val textLeft = if (rtl) p else p + box + gap
            val textW = max((w - 2 * p - box - gap).toInt(), 1)
            tp.alpha = if (item.checked) 150 else 255
            val layout = StaticLayout.Builder.obtain(item.text, 0, item.text.length, tp, textW)
                .setMaxLines(1).setEllipsize(TextUtils.TruncateAt.END).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
            val top = cy - layout.height / 2f
            canvas.save()
            canvas.translate(textLeft, top)
            layout.draw(canvas)
            canvas.restore()
            if (item.checked) {
                val lineW = layout.getLineWidth(0)
                val x0 = if (rtl) textLeft + textW - lineW else textLeft
                squiggle(canvas, paint, x0, x0 + lineW, top + layout.getLineBaseline(0) - size * 0.3f, size, col.accentText)
            }
        }
        if (list.size < items.size) {
            tp.alpha = 150
            tp.textSize = size * 0.8f
            val y = p + list.size * rh + rh / 2f - (tp.fontMetrics.ascent + tp.fontMetrics.descent) / 2f
            canvas.drawText("+${items.size - list.size} more", p + box + gap, y, tp)
        }
        return bmp
    }

    /** The tick box: an outlined rounded square, or a filled one with a tick when [checked]. */
    private fun drawBox(c: Canvas, paint: Paint, x: Float, y: Float, s: Float, checked: Boolean, fill: Int, tick: Int, outline: Int, size: Float) {
        val rect = RectF(x, y, x + s, y + s)
        val radius = s * 0.32f
        paint.style = Paint.Style.FILL
        if (checked) {
            paint.color = fill
            c.drawRoundRect(rect, radius, radius, paint)
            paint.style = Paint.Style.STROKE
            paint.color = tick
            paint.strokeWidth = s * 0.12f
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            val path = Path().apply {
                moveTo(x + s * 0.27f, y + s * 0.53f)
                lineTo(x + s * 0.44f, y + s * 0.70f)
                lineTo(x + s * 0.74f, y + s * 0.32f)
            }
            c.drawPath(path, paint)
        } else {
            val sw = size * 0.09f
            paint.style = Paint.Style.STROKE
            paint.color = outline
            paint.alpha = 190
            paint.strokeWidth = sw
            c.drawRoundRect(RectF(rect.left + sw / 2, rect.top + sw / 2, rect.right - sw / 2, rect.bottom - sw / 2), radius, radius, paint)
        }
        paint.style = Paint.Style.FILL
        paint.alpha = 255
    }

    /** The Material Expressive wavy line (the squiggle of the wavy progress bar) drawn through a checked item. */
    private fun squiggle(c: Canvas, paint: Paint, x0: Float, x1: Float, y: Float, size: Float, color: Int) {
        val amp = size * 0.11f
        val wave = size * 0.7f
        val pad = size * 0.08f
        val path = Path()
        var x = x0 - pad
        path.moveTo(x, y)
        val end = x1 + pad
        while (x < end) {
            x = min(x + 2f, end)
            path.lineTo(x, y + amp * sin(2.0 * PI * (x - x0) / wave).toFloat())
        }
        paint.style = Paint.Style.STROKE
        paint.color = color
        paint.alpha = 255
        paint.strokeWidth = size * 0.1f
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        c.drawPath(path, paint)
        paint.style = Paint.Style.FILL
    }
}

/** The text note widget: type a note, or switch it to a checklist and tick the items on the widget itself. */
object NoteKind : WidgetKind {
    override val providerClass: Class<*> = NoteWidgetProvider::class.java
    override val iconRes = R.drawable.kind_drawing
    override val title = "Text note"
    override val description = "A note to type, or a checklist to tick off."
    override val layoutRes = R.layout.widget_folder
    override val defaultConfig = WidgetConfig(roundness = 0.6f)

    override fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        NoteRenderer.render(context, cfg, widthPx, heightPx)

    /** The picture on the Notes page: a sample note instead of the empty card. */
    fun renderPreview(context: Context, cfg: WidgetConfig, w: Int, h: Int): Bitmap = NoteRenderer.render(
        context, cfg, w, h, Note(false, "Pick up the parcel, call Sam and plan the weekend."),
    )

    override fun bindClicks(context: Context, views: RemoteViews, widgetId: Int, cfg: WidgetConfig, widthDp: Float, heightDp: Float) {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        // tapping the note opens its editor (the settings), ticking happens on the item rows that lie over it
        val edit = Intent(context, com.captechomar.widgets.ui.WidgetConfigActivity::class.java)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, widgetId * 10 + 7, edit, flags))
        views.removeAllViews(R.id.overlay)
        val note = NoteStore.load(context, widgetId)
        if (!note.checklist) return
        val items = note.items.filter { it.text.isNotBlank() }
        val placer = WidgetPlacer(context, widthDp, heightDp)
        for ((index, rect) in NoteRenderer.rows(widthDp, heightDp, cfg, items)) {
            val tick = Intent(context, NoteCheckReceiver::class.java)
                .setData(Uri.parse("note://$widgetId/$index"))
                .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .putExtra(NoteCheckReceiver.EXTRA_INDEX, index)
            val button = RemoteViews(context.packageName, R.layout.widget_hit_button)
            button.setInt(R.id.hit_button, "setBackgroundResource", R.drawable.widget_press)
            button.setContentDescription(R.id.hit_button, items[index].text)
            button.setOnClickPendingIntent(R.id.hit_button, PendingIntent.getBroadcast(context, widgetId * 1000 + index, tick, flags))
            placer.place(views, R.id.overlay, rect, button)
        }
    }
}

/** Ticks or unticks an item of a note widget's checklist and redraws the widget. */
class NoteCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        val index = intent.getIntExtra(EXTRA_INDEX, -1)
        if (id < 0 || index < 0) return
        // the rows are the non-blank items, as in the picture; the list in the file keeps blank ones out when it is saved
        NoteStore.toggle(context, id, index)
        WidgetUpdater.update(context, NoteKind, id)
    }

    companion object {
        const val EXTRA_INDEX = "item_index"
    }
}
