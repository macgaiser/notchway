package io.github.macgaiser.notchway.helper

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/**
 * Looking for the Mac takes up to 20 seconds, too long for a broadcast receiver, which the system may
 * stop early. A job gets the time it needs.
 */
class MacJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Wireless.log(this, "job started")
        Wireless.switchOnWhenMacIsNear(this, "job") { jobFinished(params, false) }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        Wireless.log(this, "job stopped by the system")
        return false
    }

    companion object {
        fun schedule(ctx: Context) {
            val job = JobInfo.Builder(1, ComponentName(ctx, MacJobService::class.java))
                .setExpedited(true)
                .build()
            val result = ctx.getSystemService(JobScheduler::class.java).schedule(job)
            if (result != JobScheduler.RESULT_SUCCESS) Wireless.log(ctx, "job not scheduled")
        }
    }
}
