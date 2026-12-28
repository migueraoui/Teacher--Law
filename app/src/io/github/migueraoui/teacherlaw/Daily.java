package io.github.migueraoui.teacherlaw;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Context;

/** مرتان في اليوم، والتطبيق مغلق: يجلب تعديلات الموقع ونسخة التطبيق الجديدة، فيجدها المستعمل جاهزة */
public final class Daily extends JobService {
    @Override public boolean onStartJob(final JobParameters p) {
        final Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    Site.update(app);
                    if (Upgrade.fetch(app) && Upgrade.silent(app)) {
                        if (Upgrade.away()) Upgrade.install(app); else Upgrade.soon(app);
                    }
                } finally { jobFinished(p, false); }
            }
        }).start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters p) { return false; }
}
