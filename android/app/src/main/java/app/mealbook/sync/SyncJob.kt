package app.mealbook.sync

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import app.mealbook.MealBookApp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Sends the outbox when the network comes back, even with the app closed (ARCHITECTURE
 * section 8.2). Android runs it once there is a network; if something is still unsent it asks
 * to run again later (30 s, then longer).
 */
class SyncJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as MealBookApp
        work = app.scope.launch {
            val allSent = app.engine.syncInBackground()
            jobFinished(params, !allSent)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true // try again later
    }

    companion object {
        private const val ID = 1

        fun schedule(context: Context) {
            val js = context.getSystemService(JobScheduler::class.java) ?: return
            if (js.getPendingJob(ID) != null) return
            js.schedule(
                JobInfo.Builder(ID, ComponentName(context, SyncJob::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setBackoffCriteria(30_000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                    .build(),
            )
        }
    }
}
