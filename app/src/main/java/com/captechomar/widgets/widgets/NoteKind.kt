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

/** Draws a note: a card with its lines, some with a tick box; a ticked line has a wavy line through it. */
object NoteRenderer {
    private fun pad(w: Float, h: Float) = min(w, h) * 0.085f
    private fun textSize(w: Float, h: Float, cfg: WidgetConfig) = min(w, h) * 0.09f * cfg.noteSize.coerceIn(50, 200) / 100f
    private fun rowHeight(size: Float) = size * 1.95f

    /** One line of the note, measured: its wrapped text, whether it reads right to left, and how tall the row is. */
    internal class Measured(val item: NoteItem, val layout: StaticLayout, val rtl: Boolean, val height: Float, val textLeft: Float, val textW: Int)

    internal fun measure(tp: TextPaint, item: NoteItem, w: Float, p: Float, size: Float): Measured {
        val box = size * 1.1f
        val gap = size * 0.6f
        val probe = StaticLayout.Builder.obtain(item.text, 0, item.text.length, tp, 10000).build()
        val rtl = probe.getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT
        val indent = if (item.box) box + gap else 0f
        val textW = max((w - 2 * p - indent).toInt(), 1)
        val layout = StaticLayout.Builder.obtain(item.text, 0, item.text.length, tp, textW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.1f).build()
        val textLeft = if (rtl) p else p + indent
        val height = max(if (item.box) box else 0f, layout.height.toFloat()) + size * 0.76f
        return Measured(item, layout, rtl, max(height, if (item.box) rowHeight(size) else size * 1.5f), textLeft, textW)
    }

    private fun paintFor(context: Context, cfg: WidgetConfig, size: Float, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).also {
        it.typeface = PlaypenFonts.typeface(context, cfg.noteWeight)
        it.textSize = size
        it.color = color
    }

    fun render(context: Context, cfg: WidgetConfig, wPx: Int, hPx: Int, note: Note = NoteStore.load(context, cfg.widgetId), cardOnly: Boolean = false): Bitmap {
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
        val tp = paintFor(context, cfg, size, col.content)

        if (note.isEmpty) {
            tp.alpha = 140
            tp.textAlign = Paint.Align.CENTER
            tp.textSize = min(h * 0.14f, w * 0.1f)
            canvas.drawText("Tap to write", w / 2f, h / 2f - (tp.fontMetrics.ascent + tp.fontMetrics.descent) / 2f, tp)
            return bmp
        }
        if (cardOnly) return bmp

        val items = note.items.filter { it.text.isNotBlank() }
        val rows = items.map { measure(tp, it, w, p, size) }
        // as many rows as fit; if some don't, the last space holds a "+n more" line
        var shown = 0
        var y = p
        while (shown < rows.size && y + rows[shown].height <= h - p) { y += rows[shown].height; shown++ }
        if (shown < rows.size) {
            val more = rowHeight(size) * 0.8f
            while (shown > 1 && y + more > h - p) { shown--; y -= rows[shown].height }
            shown = max(shown, 1)
        }
        y = p
        for (i in 0 until shown) {
            drawRow(canvas, paint, tp, col, rows[i], w, p, y, size)
            y += rows[i].height
        }
        if (shown < rows.size) {
            tp.alpha = 150
            tp.textSize = size * 0.8f
            canvas.drawText("+${rows.size - shown} more", p, y + rowHeight(size) * 0.4f - (tp.fontMetrics.ascent + tp.fontMetrics.descent) / 2f, tp)
        }
        return bmp
    }

    /** One row from its [top]: the box (if it has one), the wrapped text, and a wavy line through each line when ticked. */
    internal fun drawRow(canvas: Canvas, paint: Paint, tp: TextPaint, col: WidgetColors, m: Measured, w: Float, p: Float, top: Float, size: Float) {
        val item = m.item
        val box = size * 1.1f
        val layout = m.layout
        val textTop = top + (m.height - layout.height) / 2f
        if (item.box) {
            val boxLeft = if (m.rtl) w - p - box else p
            val boxTop = if (layout.lineCount == 1) top + (m.height - box) / 2f else textTop + (layout.getLineBottom(0) - box) / 2f
            drawBox(canvas, paint, boxLeft, boxTop, box, item.checked, col.accentText, col.container, col.content, size)
        }
        tp.alpha = if (item.checked) 150 else 255
        canvas.save()
        canvas.translate(m.textLeft, textTop)
        layout.draw(canvas)
        canvas.restore()
        if (item.checked) {
            for (line in 0 until layout.lineCount) {
                val lineW = layout.getLineWidth(line)
                val x0 = if (m.rtl) m.textLeft + m.textW - lineW else m.textLeft
                squiggle(canvas, paint, x0, x0 + lineW, textTop + layout.getLineBaseline(line) - size * 0.3f, size, col.accentText)
            }
        }
        tp.alpha = 255
    }

    /** The picture of the card alone (for the widget, whose text is a scrolling list over it). */
    fun card(context: Context, cfg: WidgetConfig, w: Int, h: Int, note: Note): Bitmap = render(context, cfg, w, h, note, cardOnly = true)

    /** The rows of the list that scrolls over the card: a gap, the lines of the note, a gap. */
    class Rows(context: Context, cfg: WidgetConfig, note: Note, wPx: Int, hPx: Int) {
        private val w = max(wPx, 1).toFloat()
        private val h = max(hPx, 1).toFloat()
        private val p = pad(w, h)
        private val size = textSize(w, h, cfg)
        private val col = Palettes.resolve(context, cfg.palette)
        val items: List<NoteItem> = note.items.filter { it.text.isNotBlank() }
        private val tp = paintFor(context, cfg, size, col.content)
        private val measured = items.map { measure(tp, it, w, p, size) }

        val count get() = if (items.isEmpty()) 0 else items.size + 2

        /** The item a row ticks, or -1 for a line with no box or a gap. */
        fun itemAt(row: Int) = if (row in 1..items.size && items[row - 1].box) row - 1 else -1

        /** True when every line has a box, so a tap can only tick. */
        val allBoxes get() = items.isNotEmpty() && items.all { it.box }

        fun bitmap(row: Int): Bitmap {
            if (row == 0 || row == count - 1) {
                return Bitmap.createBitmap(w.toInt(), max(p.toInt(), 1), Bitmap.Config.ARGB_8888)
            }
            val m = measured[row - 1]
            val bmp = Bitmap.createBitmap(w.toInt(), max(m.height.toInt(), 1), Bitmap.Config.ARGB_8888)
            drawRow(Canvas(bmp), Paint(Paint.ANTI_ALIAS_FLAG), tp, col, m, w, p, 0f, size)
            return bmp
        }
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
    override val layoutRes = R.layout.widget_note
    override val defaultConfig = WidgetConfig(roundness = 0.6f)

    /** The card; the note's lines are a list over it, so that a long note scrolls. */
    override fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        NoteRenderer.card(context, cfg, widthPx, heightPx, NoteStore.load(context, cfg.widgetId))

    /** The picture on the Notes page: a sample note instead of the empty card. */
    fun renderPreview(context: Context, cfg: WidgetConfig, w: Int, h: Int): Bitmap = NoteRenderer.render(
        context, cfg, w, h, Note.of("Pick up the parcel, call Sam and plan the weekend."),
    )

    override fun bindClicks(context: Context, views: RemoteViews, widgetId: Int, cfg: WidgetConfig, widthDp: Float, heightDp: Float) {
        val note = NoteStore.load(context, widgetId)
        // tapping the note opens the typing box; on a checklist a tap on an item ticks it instead
        val edit = Intent(context, com.captechomar.widgets.ui.NoteActivity::class.java)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        views.setOnClickPendingIntent(
            R.id.widget_root,
            PendingIntent.getActivity(context, widgetId * 10 + 7, edit, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
        )
        views.setViewVisibility(R.id.note_list, if (note.isEmpty) android.view.View.GONE else android.view.View.VISIBLE)
        val adapter = Intent(context, NoteListService::class.java)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            .setData(Uri.parse("note-list://$widgetId"))
        views.setRemoteAdapter(R.id.note_list, adapter)
        // ticking is a broadcast; when some lines have no box a tap can also mean "edit", so a trampoline decides
        val template = if (note.items.isNotEmpty() && note.items.all { it.box || it.text.isBlank() }) {
            val tick = Intent(context, NoteCheckReceiver::class.java).putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            PendingIntent.getBroadcast(context, widgetId * 10 + 8, tick, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        } else {
            val tap = Intent(context, com.captechomar.widgets.ui.NoteTapActivity::class.java)
                .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            PendingIntent.getActivity(context, widgetId * 10 + 9, tap, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        views.setPendingIntentTemplate(R.id.note_list, template)
        // the list reads the note again whenever the widget is redrawn
        android.appwidget.AppWidgetManager.getInstance(context).notifyAppWidgetViewDataChanged(widgetId, R.id.note_list)
    }
}

/** Feeds the scrolling list of a note widget: one picture per line of text, or per checklist item. */
class NoteListService : android.widget.RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        Factory(applicationContext, intent.getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, -1))

    private class Factory(private val context: Context, private val widgetId: Int) : RemoteViewsFactory {
        private var rows: NoteRenderer.Rows? = null

        override fun onCreate() {}
        override fun onDataSetChanged() {
            val cfg = WidgetPrefs.load(context, widgetId, NoteKind.defaultConfig)
            val (w, h) = WidgetUpdater.pixelSize(context, widgetId)
            rows = NoteRenderer.Rows(context, cfg, NoteStore.load(context, widgetId), w, h)
        }

        override fun onDestroy() {
            rows = null
        }

        override fun getCount() = rows?.count ?: 0

        override fun getViewAt(position: Int): RemoteViews {
            val r = rows ?: return RemoteViews(context.packageName, R.layout.widget_note_row)
            val v = RemoteViews(context.packageName, R.layout.widget_note_row)
            v.setImageViewBitmap(R.id.note_row_image, r.bitmap(position))
            val index = r.itemAt(position)
            v.setOnClickFillInIntent(
                R.id.note_row_image,
                Intent().apply { if (index >= 0) putExtra(NoteCheckReceiver.EXTRA_INDEX, index) },
            )
            return v
        }

        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = position.toLong()
        override fun hasStableIds() = false
    }
}

/** Ticks or unticks an item of a note widget's checklist and redraws the widget. */
class NoteCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        val index = intent.getIntExtra(EXTRA_INDEX, -1)
        if (id < 0 || index < 0) return
        // the rows are the items of the saved list, which never holds blank ones
        NoteStore.toggle(context, id, index)
        WidgetUpdater.update(context, NoteKind, id)
    }

    companion object {
        const val EXTRA_INDEX = "item_index"
    }
}
