package id.churma.walletspending.worker

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import id.churma.walletspending.data.CacheStore
import id.churma.walletspending.data.FetchResult
import id.churma.walletspending.data.TokenStore
import id.churma.walletspending.data.WalletApiClient
import id.churma.walletspending.widget.SpendingWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class SpendingRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val tokenStore = TokenStore(applicationContext)
        val cacheStore = CacheStore(applicationContext)
        val token = tokenStore.readToken()
        if (token.isNullOrBlank()) {
            tokenStore.saveLastError("Token not configured")
            SpendingWidget().updateAll(applicationContext)
            return@withContext Result.success()
        }

        val currency = tokenStore.readCurrency().takeUnless { it.equals("auto", ignoreCase = true) }
        val fetchResult = WalletApiClient().fetchCurrentMonth(token, currency)

        when (fetchResult) {
            is FetchResult.Ok -> {
                cacheStore.save(fetchResult.data)
                tokenStore.saveLastError(null)
            }
            else -> {
                tokenStore.saveLastError(fetchResult.userMessage())
            }
        }

        SpendingWidget().updateAll(applicationContext)
        val nonRetryable = fetchResult is FetchResult.Ok ||
            fetchResult is FetchResult.AuthError ||
            (fetchResult is FetchResult.NetworkError && fetchResult.status in listOf(400, 404, 200))
        if (nonRetryable) Result.success() else Result.retry()
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "wallet_spending_periodic_refresh"
        private const val ONETIME_WORK_NAME = "wallet_spending_manual_refresh"

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<SpendingRefreshWorker>(30, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        fun enqueueNow(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<SpendingRefreshWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                ONETIME_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }
}
