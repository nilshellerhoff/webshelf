package de.hellerhoff.webshelf.blocking

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Downloads the latest blocklist (FR-62). */
class BlocklistUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

  @EntryPoint
  @InstallIn(SingletonComponent::class)
  interface Deps {
    fun blocklist(): Blocklist
  }

  override suspend fun doWork(): Result {
    val blocklist = EntryPointAccessors.fromApplication(applicationContext, Deps::class.java).blocklist()
    return try {
      blocklist.update()
      Result.success()
    } catch (e: Exception) {
      Log.w("BlocklistUpdateWorker", "Update failed", e)
      if (runAttemptCount < 3) Result.retry() else Result.failure()
    }
  }

  companion object {
    private const val PERIODIC = "blocklist-update-weekly"
    private const val MANUAL = "blocklist-update-now"

    /** Weekly refresh on unmetered networks. Safe to call on every app start. */
    fun schedule(context: Context) {
      val request =
        PeriodicWorkRequestBuilder<BlocklistUpdateWorker>(7, TimeUnit.DAYS)
          .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
          .build()
      WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** "Update now" from settings: any network connection. */
    fun runNow(context: Context) {
      val request =
        OneTimeWorkRequestBuilder<BlocklistUpdateWorker>()
          .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
          .build()
      WorkManager.getInstance(context).enqueueUniqueWork(MANUAL, ExistingWorkPolicy.REPLACE, request)
    }

    /** State of the latest manual update, null if none. */
    fun manualState(context: Context): Flow<WorkInfo.State?> =
      WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(MANUAL).map { it.firstOrNull()?.state }
  }
}
