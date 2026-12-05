package com.adwan.connect.service

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.adwan.connect.data.local.SecurityKeyManager
import com.adwan.connect.data.network.FirebaseAuthAndFcmManager
import java.util.concurrent.TimeUnit

/**
 * Periodic background worker refreshing Firebase Auth tokens, FCM token registration,
 * and device presence in RTDB without requiring an abusive permanent wake lock.
 */
class BackgroundSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val WORK_NAME = "adwan_firebase_presence_sync"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<BackgroundSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }

    override suspend fun doWork(): Result {
        return runCatching {
            val keyManager = SecurityKeyManager(applicationContext)
            val okHttp = okhttp3.OkHttpClient()
            val authManager = FirebaseAuthAndFcmManager(applicationContext, keyManager, okHttp)
            authManager.getValidIdToken(forceRefresh = false)
            authManager.fetchFcmTokenIfAvailable()
            Result.success()
        }.getOrElse { Result.retry() }
    }
}
