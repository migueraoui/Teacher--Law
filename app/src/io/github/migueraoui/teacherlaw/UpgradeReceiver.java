package io.github.migueraoui.teacherlaw;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** نتيجة التثبيت من النظام، وإعادة جدولة الفحص بعد تثبيت نسخة جديدة */
public final class UpgradeReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) { Upgrade.daily(c); return; }
        int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        Activity a = Upgrade.front;
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (a != null && ask != null) try { a.startActivity(ask); return; } catch (RuntimeException e) { /* يُعاد عند الفتح القادم */ }
            try { c.getPackageManager().getPackageInstaller().abandonSession(i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, 0)); } catch (RuntimeException e) { /* انتهت */ }
        } else if (st != PackageInstaller.STATUS_SUCCESS) {
            android.util.Log.w("teacherlaw", "install status " + st + " " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
            if (a != null && st != PackageInstaller.STATUS_FAILURE_ABORTED) Toast.makeText(c, "تعذّر تثبيت التحديث", Toast.LENGTH_LONG).show();
        }
    }
}
