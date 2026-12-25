package com.hrk.myfinance.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.hrk.myfinance.MyFinanceApp
import com.hrk.myfinance.data.repository.SyncBatchOutcome

class SyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as MyFinanceApp
        return when (app.container.syncRepository.processQueueFifo()) {
            SyncBatchOutcome.AllDone -> Result.success()
            SyncBatchOutcome.RetryLater -> Result.retry()
            SyncBatchOutcome.BlockedNeedsAuth -> Result.failure()
        }
    }
}
