package io.github.migueraoui.teacherlaw;

import android.app.Activity;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

/** لا يُحمّل هذا الصنف إلا على أندرويد 13 وما بعده */
final class Back33 implements OnBackInvokedCallback {
    private final Runnable run;
    private Back33(Runnable r) { run = r; }
    @Override public void onBackInvoked() { run.run(); }

    static void register(Activity a, Runnable r) {
        try {
            Object d = Activity.class.getMethod("getOnBackInvokedDispatcher").invoke(a);
            ((OnBackInvokedDispatcher) d).registerOnBackInvokedCallback(0, new Back33(r));
        } catch (Exception e) { /* يبقى السلوك الافتراضي للنظام */ }
    }
}
