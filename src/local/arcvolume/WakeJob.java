package local.arcvolume;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.util.Log;

/** Backup for BootReceiver: starting the process is the whole job. */
public class WakeJob extends JobService {
    private static final int ID = 1;

    static void ensureScheduled(Context context) {
        JobScheduler jobs = context.getSystemService(JobScheduler.class);
        if (jobs.getPendingJob(ID) != null) return;
        jobs.schedule(new JobInfo.Builder(ID, new ComponentName(context, WakeJob.class))
                .setPeriodic(15 * 60 * 1000L) // the shortest Android allows
                .setPersisted(true)
                .build());
    }

    @Override public boolean onStartJob(JobParameters params) {
        Log.i("ArcVolume", "woken by job");
        return false;
    }

    @Override public boolean onStopJob(JobParameters params) {
        return false;
    }
}
