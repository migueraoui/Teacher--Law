package io.github.migueraoui.teacherlaw;

import android.app.Activity;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import org.json.JSONObject;

/**
 * تحديث التطبيق نفسه من المستودع.
 * الملف app/version.json في الموقع يذكر آخر نسخة، فتُنزَّل وتُفحص ثم تُثبَّت.
 * أندرويد 12 وما بعده يثبّتها دون سؤال بعد سماح المستعمل مرة واحدة، وما قبله يطلب تأكيدا في كل نسخة.
 * أندرويد يرفض أي ملف لم يوقَّع بمفتاح التطبيق نفسه.
 */
final class Upgrade {
    static final String INFO = "app/version.json";
    static final long AWAY = 10 * 60 * 1000L;
    private static final int DAILY = 1, SOON = 2;

    /** الشاشة المعروضة الآن، أو null عندما يكون التطبيق في الخلفية */
    static volatile Activity front;
    static volatile long leftAt;

    private Upgrade() { }

    static void shown(Activity a) { front = a; }
    static void hidden(Activity a) { if (front == a) { front = null; leftAt = SystemClock.elapsedRealtime(); } }

    static int installed(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; }
        catch (PackageManager.NameNotFoundException e) { return Integer.MAX_VALUE; }
    }

    private static File dir(Context c) { return new File(c.getNoBackupFilesDir(), "apk"); }

    /** نسخة أحدث نُزّلت وفُحصت وتنتظر التثبيت */
    static File ready(Context c) {
        int code = Site.prefs(c).getInt("apk", 0);
        File f = new File(dir(c), code + ".apk");
        return code > installed(c) && f.isFile() ? f : null;
    }
    static String name(Context c) { return Site.prefs(c).getString("apkName", ""); }

    static synchronized boolean fetch(Context c) {
        try {
            JSONObject j = new JSONObject(new String(Site.download(c, INFO), "UTF-8"));
            int code = j.getInt("code");
            if (code <= installed(c) || j.optInt("minSdk", 21) > Build.VERSION.SDK_INT) return ready(c) != null;
            String sha = j.getString("sha256");
            File f = new File(dir(c), code + ".apk");
            if (!f.isFile() || !sha.equalsIgnoreCase(sha(Site.read(new FileInputStream(f))))) {
                byte[] data = Site.download(c, j.getString("file"));
                if (!sha.equalsIgnoreCase(sha(data))) return ready(c) != null;
                Site.delete(dir(c));
                Site.write(f, data);
            }
            PackageInfo i = c.getPackageManager().getPackageArchiveInfo(f.getPath(), 0);
            if (i == null || !c.getPackageName().equals(i.packageName) || i.versionCode != code) { f.delete(); return false; }
            SharedPreferences.Editor e = Site.prefs(c).edit();
            e.putInt("apk", code).putString("apkName", j.optString("name", "")).commit();
            return true;
        } catch (Exception e) {
            android.util.Log.w("teacherlaw", "upgrade: " + e);
            return ready(c) != null;
        }
    }

    private static String sha(byte[] b) throws Exception {
        StringBuilder s = new StringBuilder();
        for (byte x : MessageDigest.getInstance("SHA-256").digest(b)) s.append(String.format(java.util.Locale.ROOT, "%02x", x & 255));
        return s.toString();
    }

    /** منذ أندرويد 8 يسمح المستعمل لكل تطبيق على حدة بالتثبيت */
    static boolean allowed(Context c) {
        if (Build.VERSION.SDK_INT < 26) return true;
        try { return (Boolean) PackageManager.class.getMethod("canRequestPackageInstalls").invoke(c.getPackageManager()); }
        catch (Exception e) { return false; }
    }
    static Intent settings(Context c) {
        return new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", Uri.parse("package:" + c.getPackageName()));
    }
    static boolean silent(Context c) { return Build.VERSION.SDK_INT >= 31 && allowed(c); }

    static synchronized boolean install(Context c) {
        File f = ready(c);
        if (f == null) return false;
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        int id = 0;
        try {
            for (PackageInstaller.SessionInfo s : pi.getMySessions()) pi.abandonSession(s.getSessionId());
            PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            p.setAppPackageName(c.getPackageName());
            p.setSize(f.length());
            if (Build.VERSION.SDK_INT >= 31) try { PackageInstaller.SessionParams.class.getMethod("setRequireUserAction", int.class).invoke(p, 2); } catch (Exception e) { /* يسأل النظام */ }
            id = pi.createSession(p);
            PackageInstaller.Session s = pi.openSession(id);
            try {
                byte[] data = Site.read(new FileInputStream(f));
                OutputStream o = s.openWrite("app", 0, data.length);
                try { o.write(data); s.fsync(o); } finally { o.close(); }
                // النظام يضيف النتيجة إلى هذا الـ Intent، لذلك يجب أن يكون قابلا للتعديل (FLAG_MUTABLE)
                PendingIntent r = PendingIntent.getBroadcast(c, id, new Intent(c, UpgradeReceiver.class), PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? 0x02000000 : 0));
                s.commit(r.getIntentSender());
            } finally { s.close(); }
            return true;
        } catch (Exception e) {
            android.util.Log.w("teacherlaw", "install: " + e);
            if (id != 0) try { pi.abandonSession(id); } catch (RuntimeException x) { /* انتهت */ }
            return false;
        }
    }

    /* ---------- الفحص في الخلفية ---------- */
    static void daily(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            for (JobInfo j : js.getAllPendingJobs()) if (j.getId() == DAILY) return;
            js.schedule(new JobInfo.Builder(DAILY, new ComponentName(c, Daily.class)).setPeriodic(12 * 60 * 60 * 1000L)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
        } catch (RuntimeException e) { android.util.Log.w("teacherlaw", "daily: " + e); }
    }
    /** ثبّت بعد أن يترك المستعمل التطبيق */
    static void soon(Context c) {
        try {
            ((JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE)).schedule(new JobInfo.Builder(SOON, new ComponentName(c, Daily.class))
                .setMinimumLatency(AWAY + 60 * 1000L).setOverrideDeadline(2 * 60 * 60 * 1000L).setPersisted(true).build());
        } catch (RuntimeException e) { android.util.Log.w("teacherlaw", "soon: " + e); }
    }
    static boolean away() { return front == null && (leftAt == 0 || SystemClock.elapsedRealtime() - leftAt > AWAY); }
}
