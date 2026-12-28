package local.tb520.weather;

import android.app.job.*;
import android.content.*;
import java.util.concurrent.*;

public class WeatherJobService extends JobService {
    static final int JOB_ID = 5201;
    static final long NORMAL_INTERVAL_MS = 3L * 3600L * 1000L;  // 3 hours
    static final long ALERT_INTERVAL_MS  = 1L * 3600L * 1000L;  // 1 hour during typhoon/suspension
    static final long FLEX_MS            = 20L * 60L * 1000L;   // 20 min flex for Doze batching
    static final ExecutorService EXEC = Executors.newSingleThreadExecutor();

    public static void schedule(Context ctx, boolean alertMode) {
        JobScheduler js = (JobScheduler) ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        long wantMs = alertMode ? ALERT_INTERVAL_MS : NORMAL_INTERVAL_MS;
        JobInfo existing = js.getPendingJob(JOB_ID);
        if (existing != null && existing.getIntervalMillis() == wantMs) {
            return;
        }
        ComponentName cn = new ComponentName(ctx.getApplicationContext(), WeatherJobService.class);
        JobInfo info = new JobInfo.Builder(JOB_ID, cn)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(wantMs, FLEX_MS)
                .setPersisted(true)
                .build();
        js.schedule(info);
    }

    public static void cancelAll(Context ctx) {
        JobScheduler js = (JobScheduler) ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js != null) js.cancel(JOB_ID);
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        EXEC.execute(() -> {
            try {
                WeatherFetcher.fetchAll(getApplicationContext());
            } catch (Exception ignored) {
            } finally {
                jobFinished(params, false);
            }
        });
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
