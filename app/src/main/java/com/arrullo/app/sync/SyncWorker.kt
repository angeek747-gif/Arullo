package com.arrullo.app.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.arrullo.app.container
import kotlinx.coroutines.withTimeout
import java.util.concurrent.TimeUnit

/** Envía los cambios pendientes (Wi-Fi, internet y Firebase si existe); reintenta si falla. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        withTimeout(90_000) { applicationContext.container.sync.pushAll() }
        Result.success()
    } catch (e: Exception) {
        if (runAttemptCount < 8) Result.retry() else Result.failure()
    }

    companion object {
        private const val NAME = "arrullo_push"

        fun enqueue(context: Context) {
            if (!context.container.sync.isConfigured) return
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
