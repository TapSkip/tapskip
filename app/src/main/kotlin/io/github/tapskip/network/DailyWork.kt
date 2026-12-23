package io.github.tapskip.network

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import io.github.tapskip.core.DailyCheck
import io.github.tapskip.settings.SettingsStore
import java.util.concurrent.TimeUnit

/** Schedules the daily connections of TapSkip, all controlled by the network setting (F4). */
internal object DailyWork {
    private const val MARKERS = "markers"
    private const val UPDATE = "update"

    /** Keeps the daily checks scheduled while the network setting is on, cancels them otherwise. */
    suspend fun followSetting(context: Context) {
        val settings = SettingsStore(context)
        val workManager = WorkManager.getInstance(context)
        settings.networkEnabled.collect { enabled ->
            if (enabled) {
                workManager.schedule<MarkersWorker>(MARKERS, settings.markersCheckedAt())
                workManager.schedule<UpdateWorker>(UPDATE, settings.updateCheckedAt())
            } else {
                workManager.cancelUniqueWork(MARKERS)
                workManager.cancelUniqueWork(UPDATE)
            }
        }
    }

    private inline fun <reified W : CoroutineWorker> WorkManager.schedule(
        name: String,
        lastCheckAtMs: Long?,
    ) {
        val delayMs = DailyCheck.nextDelayMs(lastCheckAtMs, System.currentTimeMillis())
        val connected =
            Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val request =
            PeriodicWorkRequest
                .Builder(W::class.java, DailyCheck.INTERVAL_MS, TimeUnit.MILLISECONDS)
                .setConstraints(connected)
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .build()
        enqueueUniquePeriodicWork(name, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
