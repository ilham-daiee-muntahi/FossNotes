package com.fossnotes.core.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.fossnotes.core.database.EditorPreferences
import com.fossnotes.core.database.EditorSettings
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import timber.log.Timber
import java.util.concurrent.TimeUnit

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SyncWorkerEntryPoint {
    fun localBackupManager(): LocalBackupManager
    fun cloudSyncManager(): CloudSyncManager
    fun editorPreferences(): EditorPreferences
}

/**
 * WorkManager periodic worker running automatic local backups (default ON, every 3 days).
 * Always overwrites the previous rolling backup archive to save device storage.
 */
class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ep = EntryPointAccessors.fromApplication(applicationContext, SyncWorkerEntryPoint::class.java)
        val settings = ep.editorPreferences().settingsFlow.first()
        if (!settings.autoLocalBackupEnabled) {
            return Result.success()
        }
        val res = ep.localBackupManager().performAutoLocalBackup()
        return if (res.success) {
            Timber.i("Periodic local backup completed: %d notes (%d bytes)", res.noteCount, res.sizeBytes)
            Result.success()
        } else {
            Timber.w("Periodic local backup failed: %s", res.errorMessage)
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}

/**
 * WorkManager periodic worker running background Google Drive / Sync Folder sync when connected.
 */
class CloudSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ep = EntryPointAccessors.fromApplication(applicationContext, SyncWorkerEntryPoint::class.java)
        val settings = ep.editorPreferences().settingsFlow.first()
        if (!settings.cloudSyncEnabled || !settings.isCloudSyncReady) {
            return Result.success()
        }
        val res = ep.cloudSyncManager().syncNow()
        return if (res.success) {
            Timber.i("Background cloud sync completed: %s", res.summary)
            Result.success()
        } else {
            Timber.w("Background cloud sync failed: %s", res.errorMessage)
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}

/**
 * Schedules and updates WorkManager jobs for periodic local backups (default ON every 3 days)
 * and background Google Drive sync.
 */
object SyncWorkScheduler {
    const val AUTO_BACKUP_WORK_NAME = "fossnotes_auto_local_backup"
    const val AUTO_BACKUP_CATCHUP_NAME = "fossnotes_auto_local_backup_catchup"
    const val CLOUD_SYNC_WORK_NAME = "fossnotes_cloud_sync_periodic"

    fun syncSchedules(context: Context, settings: EditorSettings) {
        syncAutoBackupSchedule(context, settings)
        syncCloudSchedule(context, settings)
    }

    fun syncAutoBackupSchedule(context: Context, settings: EditorSettings) {
        val wm = WorkManager.getInstance(context)
        if (!settings.autoLocalBackupEnabled) {
            wm.cancelUniqueWork(AUTO_BACKUP_WORK_NAME)
            wm.cancelUniqueWork(AUTO_BACKUP_CATCHUP_NAME)
            return
        }
        val intervalDays = settings.autoLocalBackupIntervalDays.coerceIn(1, 30).toLong()
        val constraints = Constraints.Builder()
            .setRequiresStorageNotLow(true)
            .build()
        val periodicReq = PeriodicWorkRequestBuilder<AutoBackupWorker>(intervalDays, TimeUnit.DAYS)
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(
            AUTO_BACKUP_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodicReq,
        )

        // If never backed up yet or overdue beyond the configured interval, schedule a light catch-up run
        val now = System.currentTimeMillis()
        val intervalMs = intervalDays * 86_400_000L
        val isOverdue = settings.lastAutoBackupTimestampMs == 0L ||
            (now - settings.lastAutoBackupTimestampMs) >= intervalMs
        if (isOverdue) {
            val catchupReq = OneTimeWorkRequestBuilder<AutoBackupWorker>()
                .setInitialDelay(15, TimeUnit.SECONDS)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniqueWork(
                AUTO_BACKUP_CATCHUP_NAME,
                ExistingWorkPolicy.KEEP,
                catchupReq,
            )
        }
    }

    fun syncCloudSchedule(context: Context, settings: EditorSettings) {
        val wm = WorkManager.getInstance(context)
        if (!settings.cloudSyncEnabled || !settings.isCloudSyncReady) {
            wm.cancelUniqueWork(CLOUD_SYNC_WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val periodicReq = PeriodicWorkRequestBuilder<CloudSyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(
            CLOUD_SYNC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodicReq,
        )
    }
}
