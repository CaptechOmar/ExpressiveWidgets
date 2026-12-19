package com.captechomar.widgets.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import com.captechomar.widgets.data.NoteStore
import com.captechomar.widgets.widgets.NoteCheckReceiver
import com.captechomar.widgets.widgets.NoteKind
import com.captechomar.widgets.widgets.WidgetUpdater

/** A tap on a row of a note that mixes lines with and without a box: a box line is ticked, any other tap opens the editor. */
class NoteTapActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        val index = intent.getIntExtra(NoteCheckReceiver.EXTRA_INDEX, -1)
        if (id >= 0 && index >= 0) {
            NoteStore.toggle(this, id, index)
            WidgetUpdater.update(this, NoteKind, id)
        } else if (id >= 0) {
            startActivity(Intent(this, NoteActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
        overridePendingTransition(0, 0)
    }
}
