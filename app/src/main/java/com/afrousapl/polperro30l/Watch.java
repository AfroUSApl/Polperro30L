package com.afrousapl.polperro30l;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** Looks at the dehumidifier about every 15 minutes while the app is closed. Android decides the exact moment. */
public class Watch extends JobService {
    private static final int ID = 30;

    /** Starts or stops the checks, depending on whether anything needs them. */
    static void plan(Context c) {
        JobScheduler s = c.getSystemService(JobScheduler.class);
        boolean need = Unit.known(c) && (Unit.wants(c, "tank") || Unit.wants(c, "care") || PowerWidget.used(c));
        if (!need) { s.cancel(ID); return; }
        for (JobInfo i : s.getAllPendingJobs()) if (i.getId() == ID) return;
        s.schedule(new JobInfo.Builder(ID, new ComponentName(c, Watch.class)).setPeriodic(15 * 60_000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
    }
    @Override public boolean onStartJob(JobParameters p) {
        new Thread(() -> {
            // Without an answer the phone is probably not at home. The next check tries again.
            try { if (Unit.known(this)) Unit.read(this, Unit.connect(this), false); } catch (Exception e) { App.log("Check in the background: " + e.getMessage()); PowerWidget.draw(this, false); }
            jobFinished(p, false);
        }).start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters p) { return false; }
}
