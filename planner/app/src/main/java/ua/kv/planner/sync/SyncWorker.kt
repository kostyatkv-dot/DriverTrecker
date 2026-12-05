package ua.kv.planner.sync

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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ua.kv.planner.PlannerApp
import java.util.concurrent.TimeUnit

object SyncRunner {
    private val mutex = Mutex()

    /** Повний цикл: Drive (завантажити і злити) → Календар → Drive (вивантажити). */
    suspend fun syncNow(context: Context): Boolean = mutex.withLock {
        val prefs = PlannerApp.sync
        if (!prefs.current.connected) return true
        prefs.edit { it.copy(running = true) }
        try {
            var token = GoogleAuth.tokenSilently(context)
            if (token == null) {
                prefs.edit { it.copy(running = false, needsReconnect = true) }
                return false
            }
            try {
                runWith(context, token)
            } catch (e: ApiException) {
                if (e.code != 401) throw e
                GoogleAuth.invalidate(context, token)
                token = GoogleAuth.tokenSilently(context) ?: throw e
                runWith(context, token)
            }
            prefs.edit { it.copy(running = false, lastSync = System.currentTimeMillis(), error = null, needsReconnect = false) }
            true
        } catch (e: Exception) {
            prefs.edit { it.copy(running = false, error = e.message?.take(200) ?: e.javaClass.simpleName) }
            false
        }
    }

    private suspend fun runWith(context: Context, token: String) = withContext(Dispatchers.IO) {
        val api = GoogleApi(token)
        val prefs = PlannerApp.sync
        val repo = PlannerApp.repo
        val s = prefs.current
        val drive = DriveSync(api, prefs)
        var remote: ua.kv.planner.data.PlannerData? = null
        if (s.driveEnabled) {
            remote = drive.download()
            remote?.let { repo.mergeRemote(it) }
        }
        if (s.calendarEnabled || s.externalEnabled) {
            CalendarSync(context, api, repo).run(syncTasks = s.calendarEnabled, showExternal = s.externalEnabled)
        } else {
            ExternalEvents.clear(context)
        }
        if (s.driveEnabled && repo.current != remote) drive.upload(repo.current)
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if (SyncRunner.syncNow(applicationContext)) Result.success()
        else if (PlannerApp.sync.current.needsReconnect) Result.success()
        else Result.retry()
}

object SyncScheduler {
    private const val PERIODIC = "planner-sync-periodic"
    private const val ONCE = "planner-sync-once"

    private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun schedulePeriodic(context: Context) {
        val req = PeriodicWorkRequestBuilder<SyncWorker>(30, TimeUnit.MINUTES).setConstraints(constraints).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** Синхронізувати незабаром (з невеликою затримкою, щоб об'єднати кілька змін поспіль). */
    fun requestSoon(context: Context, delaySeconds: Long = 15) {
        if (!PlannerApp.sync.current.connected) return
        val req = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(ONCE, ExistingWorkPolicy.REPLACE, req)
    }

    fun cancelAll(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
        WorkManager.getInstance(context).cancelUniqueWork(ONCE)
    }
}
