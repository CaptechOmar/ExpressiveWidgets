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
        if (cardOnly) return bmp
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
            drawItemRow(canvas, paint, tp, col, items[index], w, p, p + row * rh + rh / 2f, size)
        }
        if (list.size < items.size) {
            tp.alpha = 150
            tp.textSize = size * 0.8f
            val y = p + list.size * rh + rh / 2f - (tp.fontMetrics.ascent + tp.fontMetrics.descent) / 2f
            canvas.drawText("+${items.size - list.size} more", p + box + gap, y, tp)
        }
        return bmp
    }


    /** One checklist row (box, text, and the wavy line when ticked) centred on [cy]. */
    internal fun drawItemRow(canvas: Canvas, paint: Paint, tp: TextPaint, col: WidgetColors, item: NoteItem, w: Float, p: Float, cy: Float, size: Float) {
        val box = size * 1.1f
        val gap = size * 0.6f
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
        tp.alpha = 255
    }

    /** The picture of the card alone (for the widget, whose text is a scrolling list over it). */
    fun card(context: Context, cfg: WidgetConfig, w: Int, h: Int, note: Note): Bitmap = render(context, cfg, w, h, note, cardOnly = true)

    /** The rows of the list that scrolls over the card: a gap, the lines of the note or its checklist items, a gap. */
    class Rows(private val context: Context, private val cfg: WidgetConfig, note: Note, wPx: Int, hPx: Int) {
        private val w = max(wPx, 1).toFloat()
        private val h = max(hPx, 1).toFloat()
        private val p = pad(w, h)
        private val size = textSize(w, h, cfg)
        private val col = Palettes.resolve(context, cfg.palette)
        private val checklist = note.checklist
        val items: List<NoteItem> = note.items.filter { it.text.isNotBlank() }
        private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).also {
            it.typeface = PlaypenFonts.typeface(context, cfg.noteWeight)
            it.textSize = size
            it.color = col.content
        }
        private val layout: StaticLayout? = if (checklist || note.text.isBlank()) null else
            StaticLayout.Builder.obtain(note.text, 0, note.text.length, tp, max((w - 2 * p).toInt(), 1))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.3f).build()
        private val body = if (checklist) items.size else layout?.lineCount ?: 0

        val count get() = if (body == 0) 0 else body + 2

        /** The item a row ticks, or -1 for a text line or a gap. */
        fun itemAt(row: Int) = if (checklist && row in 1..body) row - 1 else -1

        fun bitmap(row: Int): Bitmap {
            val canvas: Canvas
            val bmp: Bitmap
            if (row == 0 || row == count - 1) {
                return Bitmap.createBitmap(w.toInt(), max(p.toInt(), 1), Bitmap.Config.ARGB_8888)
            }
            val i = row - 1
            if (checklist) {
                val rh = rowHeight(size)
                bmp = Bitmap.createBitmap(w.toInt(), max(rh.toInt(), 1), Bitmap.Config.ARGB_8888)
                canvas = Canvas(bmp)
                drawItemRow(canvas, Paint(Paint.ANTI_ALIAS_FLAG), tp, col, items[i], w, p, rh / 2f, size)
            } else {
                val l = layout!!
                val top = l.getLineTop(i)
                bmp = Bitmap.createBitmap(w.toInt(), max(l.getLineBottom(i) - top, 1), Bitmap.Config.ARGB_8888)
                canvas = Canvas(bmp)
                canvas.translate(p, -top.toFloat())
                l.draw(canvas)
            }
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
        context, cfg, w, h, Note(false, "Pick up the parcel, call Sam and plan the weekend."),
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
        val template = if (note.checklist) {
            val tick = Intent(context, NoteCheckReceiver::class.java).putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            PendingIntent.getBroadcast(context, widgetId * 10 + 8, tick, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        } else {
            PendingIntent.getActivity(context, widgetId * 10 + 9, edit, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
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
