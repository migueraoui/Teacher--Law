package io.github.migueraoui.teacherlaw;

import android.app.Activity;
import android.content.res.Configuration;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

/** ما تغيّر بين نسخ أندرويد: حواف الشاشة وزر الرجوع */
final class Compat {
    private Compat() { }

    static boolean dark(Activity a) {
        return (a.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    /** أندرويد 15 وما بعده يرسم التطبيق تحت الأشرطة ولوحة المفاتيح: أبعد المحتوى عنها */
    static void fit(View root) {
        if (Build.VERSION.SDK_INT < 30) return;
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                try {
                    Class<?> t = Class.forName("android.view.WindowInsets$Type");
                    int mask = (Integer) t.getMethod("systemBars").invoke(null) | (Integer) t.getMethod("displayCutout").invoke(null) | (Integer) t.getMethod("ime").invoke(null);
                    Object r = WindowInsets.class.getMethod("getInsets", int.class).invoke(in, mask);
                    Class<?> k = r.getClass();
                    v.setPadding(k.getField("left").getInt(r), k.getField("top").getInt(r), k.getField("right").getInt(r), k.getField("bottom").getInt(r));
                    return (WindowInsets) WindowInsets.class.getField("CONSUMED").get(null);
                } catch (Exception e) {
                    v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(), in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
                    return in.consumeSystemWindowInsets();
                }
            }
        });
    }

    /** أندرويد 16 لم يعد يستدعي onBackPressed */
    static void back(Activity a, Runnable run) {
        if (Build.VERSION.SDK_INT >= 33) Back33.register(a, run);
    }
}
