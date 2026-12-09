package com.captechomar.widgets.widgets

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Fallback refresh every 15 minutes, in case a broadcast was missed. */
class UpdateWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        WeatherWidgetProvider.scheduleDateChange(applicationContext)
        CounterWidgetProvider.ensureScheduled(applicationContext)
        try {
            WeatherRefresh.all(applicationContext, 55 * 60 * 1000L)
        } catch (_: Throwable) {
        }
        // a dead media listener means the music widget stops following what plays
        com.captechomar.widgets.music.MediaAccess.requestRebind(applicationContext)
        WidgetUpdater.updateAll(applicationContext)
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UpdateWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork("widget-refresh", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
