package io.github.migueraoui.teacherlaw;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONObject;

/** الشاشة الرئيسية: تعرض ملفات الموقع المحفوظة في الهاتف داخل WebView */
public final class MainActivity extends Activity {
    private static final int MIN_WEBVIEW = 64;                 // أقدم محرّك جُرّبت عليه الصفحات
    private static final long CHECK_EVERY = 15 * 60 * 1000L, DAY = 24 * 60 * 60 * 1000L;
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();

    private final Handler ui = new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private WebView web;
    private volatile boolean dark;
    private boolean ready, updated;
    private AlertDialog dialog;
    private int load;                                           // رقم التحميل الحالي
    private long stoppedAt, checkedAt;
    private String version = "1.0";
    private String[] waiting;                                   // ملف ينتظر إذن التخزين

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        dark = Compat.dark(this);
        int code = 1;
        try {
            PackageInfo i = getPackageManager().getPackageInfo(getPackageName(), 0);
            code = i.versionCode;
            version = i.versionName;
        } catch (PackageManager.NameNotFoundException e) { /* مستحيل */ }
        Site.begin(this, code, state == null);
        Upgrade.daily(this);

        root = new FrameLayout(this);
        root.setBackgroundColor(getResources().getColor(R.color.bg));
        setContentView(root);
        Compat.fit(root);
        Compat.back(this, new Runnable() { @Override public void run() { goBack(); } });
        String hash = state == null ? "" : state.getString("hash", "");
        try { openWeb(hash); }
        catch (Throwable e) { needWebView(hash, false); }       // WebView معطّل أو قيد التحديث
    }

    private void openWeb(String hash) {
        web = new WebView(this);
        web.setBackgroundColor(getResources().getColor(R.color.bg));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSupportZoom(false);
        s.setTextZoom(100);                                     // حجم النص يُضبط من داخل الصفحة
        Matcher m = Pattern.compile("Chrome/(\\d+)").matcher(s.getUserAgentString());
        int engine = m.find() ? Integer.parseInt(m.group(1)) : 999;
        if (engine < MIN_WEBVIEW) { web.destroy(); web = null; needWebView(hash, true); return; }
        // محرّكات 2018 تترك أجزاء فارغة من الصفحة عند الرسم ببطاقة الرسوميات
        if (engine < 74) web.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        web.addJavascriptInterface(new Bridge(), "AndroidApp");
        web.setWebViewClient(new Client());
        web.setDownloadListener(new DownloadListener() {
            @Override public void onDownloadStart(String url, String ua, String cd, String mime, long len) { outside(url); }
        });
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        load++;
        web.loadUrl(Site.HOME + hash);
    }

    private void reload() { ready = false; load++; web.reload(); }

    /** شاشة بديلة عندما يكون WebView في الهاتف قديما جدا أو غير متوفر */
    private void needWebView(final String hash, boolean old) {
        root.removeAllViews();
        int p = Math.round(24 * getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(p, p, p, p);
        TextView t = new TextView(this);
        t.setText(old ? "نسخة Android System WebView في هاتفك قديمة، ولا يعمل التطبيق بها.\n\nحدّثها من متجر Play ثم افتح التطبيق من جديد."
            : "يحتاج التطبيق إلى Android System WebView.\n\nفعّله أو حدّثه من متجر Play ثم افتح التطبيق من جديد.");
        t.setTextSize(18);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(getResources().getColor(R.color.ink));
        box.addView(t);
        Button b = new Button(this);
        b.setText("تحديث WebView");
        b.setAllCaps(false);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                // في أندرويد 7 إلى 9 محرّك العرض هو Chrome نفسه
                String id = Build.VERSION.SDK_INT >= 24 && Build.VERSION.SDK_INT <= 28 ? "com.android.chrome" : "com.google.android.webview";
                if (!start(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + id))))
                    start(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + id)));
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = p;
        box.addView(b, lp);
        root.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /* ---------- دورة الحياة ---------- */
    @Override protected void onStart() {
        super.onStart();
        Upgrade.shown(this);
        long now = SystemClock.elapsedRealtime();
        if (stoppedAt > 0 && Site.hasNext(this)) refresh("window.appKeep&&window.appKeep(),true");
        stoppedAt = 0;
        if (checkedAt == 0 || now - checkedAt > CHECK_EVERY) { checkedAt = now; check(false); }
    }
    @Override protected void onStop() { super.onStop(); Upgrade.hidden(this); stoppedAt = SystemClock.elapsedRealtime(); }
    @Override protected void onResume() { super.onResume(); if (web != null) web.onResume(); afterSettings(); }
    @Override protected void onPause() { if (web != null) web.onPause(); super.onPause(); }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("hash", hash());
    }
    @Override protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        if (dialog != null) dialog.dismiss();
        if (web != null) { root.removeAllViews(); web.destroy(); web = null; }
        super.onDestroy();
    }
    private String hash() {
        String u = web == null ? null : web.getUrl();
        int i = u == null ? -1 : u.indexOf('#');
        return i < 0 ? "" : u.substring(i);
    }

    @Override public void onBackPressed() { goBack(); }
    private void goBack() {
        if (web == null || !ready) { moveTaskToBack(true); return; }
        web.evaluateJavascript("!!(window.appBack&&window.appBack())", new ValueCallback<String>() {
            @Override public void onReceiveValue(String v) { if (!"true".equals(v)) moveTaskToBack(true); }
        });
    }

    /* ---------- التحديث من الموقع ---------- */
    private void check(final boolean asked) {
        final Context app = getApplicationContext();
        WORK.execute(new Runnable() {
            @Override public void run() {
                final int r = Site.update(app);
                final boolean newer = Upgrade.fetch(app);
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        if (r == Site.READY) refresh(asked ? "true" : "!!(window.appIdle&&window.appIdle())");
                        if (newer) upgrade(asked);
                        else if (asked && r != Site.READY) say(r == Site.OFFLINE ? "تعذّر الاتصال بالموقع. تحقق من الإنترنت." : "لديك آخر نسخة");
                    }
                });
            }
        });
    }

    /** يعرض النسخة المجلوبة إذا أجابت الصفحة بـ true: عندما لا يكون المستعمل وسط قراءة أو بحث */
    private void refresh(String when) {
        if (web == null) return;
        if (!ready) { if (Site.promote(this)) reload(); return; }
        web.evaluateJavascript(when, new ValueCallback<String>() {
            @Override public void onReceiveValue(String v) { if (web != null && "true".equals(v) && Site.promote(MainActivity.this)) { updated = true; reload(); } }
        });
    }

    /* ---------- تحديث التطبيق نفسه ---------- */
    private void upgrade(boolean asked) {
        if (Upgrade.front != this || dialog != null) return;
        if (Upgrade.silent(this) && !asked) { Upgrade.soon(this); return; }     // يُثبَّت وحده بعد الخروج من التطبيق
        long now = System.currentTimeMillis(), last = Site.prefs(this).getLong("told", 0);
        if (!asked && now >= last && now - last < DAY) return;
        Site.prefs(this).edit().putLong("told", now).apply();
        dialog = new AlertDialog.Builder(this).setTitle("نسخة جديدة من التطبيق")
            .setMessage("النسخة " + Upgrade.name(this) + " جاهزة للتثبيت. تبقى المواد المحفوظة كما هي."
                + (Upgrade.allowed(this) ? "" : "\n\nسيطلب أندرويد السماح لهذا التطبيق بتثبيت تحديثاته. فعّل الخيار ثم ارجع إلى هنا. يُطلب هذا مرة واحدة فقط."))
            .setPositiveButton("تحديث", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) {
                    if (Upgrade.allowed(MainActivity.this)) { install(); return; }
                    // قد يوقف أندرويد التطبيق عند تغيير هذا الإذن، لذلك نحفظ أن المستعمل طلب التثبيت
                    Site.prefs(MainActivity.this).edit().putLong("asking", System.currentTimeMillis()).commit();
                    if (!start(Upgrade.settings(MainActivity.this))) say("اسمح للتطبيق بالتثبيت من إعدادات الهاتف");
                }
            }).setNegativeButton("لاحقا", null).create();
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() { @Override public void onDismiss(DialogInterface d) { dialog = null; } });
        dialog.show();
        dialog.getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
    }

    private void afterSettings() {
        long t = Site.prefs(this).getLong("asking", 0);
        if (t == 0) return;
        Site.prefs(this).edit().remove("asking").commit();
        if (Math.abs(System.currentTimeMillis() - t) < 10 * 60 * 1000L && Upgrade.allowed(this) && Upgrade.ready(this) != null) install();
    }

    private void install() {
        final Context app = getApplicationContext();
        if (Upgrade.silent(app)) Toast.makeText(app, "يُثبَّت التحديث. افتح التطبيق بعد لحظات.", Toast.LENGTH_LONG).show();
        WORK.execute(new Runnable() { @Override public void run() { if (!Upgrade.install(app)) say("تعذّر تثبيت التحديث"); } });
    }

    private void say(final String text) {
        ui.post(new Runnable() {
            @Override public void run() {
                if (web != null && ready) web.evaluateJavascript("window.appToast&&window.appToast(" + JSONObject.quote(text) + ")", null);
                else Toast.makeText(MainActivity.this, text, Toast.LENGTH_LONG).show();
            }
        });
    }

    /* ---------- الملفات والروابط ---------- */
    private void save(final String path, final String name) {
        if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT < 29
            && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            waiting = new String[]{path, name};
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
            return;
        }
        final Context app = getApplicationContext();
        WORK.execute(new Runnable() {
            @Override public void run() {
                try { Files.toDownloads(app, path, name); say("حُفظ الملف في التنزيلات"); }
                catch (Exception e) { say("تعذّر حفظ الملف"); }
            }
        });
    }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        String[] w = waiting;
        waiting = null;
        if (w == null) return;
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) save(w[0], w[1]);
        else say("اسمح للتطبيق بالتخزين كي يحفظ الملف");
    }

    private void view(String path, int page, String title) {
        start(new Intent(this, PdfActivity.class).putExtra("path", path).putExtra("page", page).putExtra("title", title));
    }

    private boolean start(Intent i) {
        try { startActivity(i); return true; }
        catch (ActivityNotFoundException e) { return false; }
        catch (SecurityException e) { return false; }
    }

    /** روابط PDF تُفتح داخل التطبيق، وكل ما هو خارج الموقع يُفتح في المتصفح */
    private boolean outside(String url) {
        Uri u = Uri.parse(url);
        String path = u.getPath() == null ? "" : u.getPath();
        if (Site.HOST.equals(u.getHost()) && path.startsWith(Site.ROOT)) {
            if (path.endsWith(".pdf")) {
                String f = u.getFragment();
                int page = f != null && f.matches("page=\\d{1,4}") ? Integer.parseInt(f.substring(5)) : 1;
                view(path.substring(Site.ROOT.length()), page, u.getLastPathSegment());
                return true;
            }
            if (!path.endsWith(".apk")) return false;
        }
        String s = u.getScheme();
        if ("https".equals(s) || "http".equals(s) || "mailto".equals(s) || "tel".equals(s)) start(new Intent(Intent.ACTION_VIEW, u));
        return true;
    }

    private final class Client extends WebViewClient {
        @SuppressWarnings("deprecation")
        @Override public boolean shouldOverrideUrlLoading(WebView v, String url) { return outside(url); }

        @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest q) {
            Uri u = q.getUrl();
            if (!Site.HOST.equals(u.getHost())) return null;
            String path = u.getPath() == null ? "" : u.getPath();
            path = path.startsWith(Site.ROOT) ? path.substring(Site.ROOT.length()) : "?";
            if (path.isEmpty()) path = "index.html";
            Map<String, String> h = new HashMap<String, String>();
            h.put("Cache-Control", "no-store");
            try {
                String m = Site.mime(path);
                boolean text = m.startsWith("text/") || m.endsWith("javascript") || m.endsWith("json");
                WebResourceResponse r = new WebResourceResponse(m, text ? "UTF-8" : null, Site.openOrFetch(MainActivity.this, path));
                r.setStatusCodeAndReasonPhrase(200, "OK");
                r.setResponseHeaders(h);
                return r;
            } catch (IOException e) {
                return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", h, new ByteArrayInputStream(new byte[0]));
            }
        }

        @Override public void onPageFinished(final WebView v, String url) {
            final int n = load;
            ui.postDelayed(new Runnable() {
                @Override public void run() { if (web == v && n == load && !ready && Site.reject(MainActivity.this)) reload(); }
            }, 8000);
        }

        /** لا توضع @Override: الطريقة موجودة منذ أندرويد 8 فقط. دونها يتوقف التطبيق حين يفرغ النظام الذاكرة */
        public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
            if (v == web) {
                final String hash = hash();
                root.removeAllViews();
                web = null;
                ready = false;
                v.destroy();
                ui.post(new Runnable() { @Override public void run() { if (!isFinishing()) try { openWeb(hash); } catch (Throwable e) { finish(); } } });
            }
            return true;
        }
    }

    /** ما تستدعيه الصفحة. لا تُعرض في هذا المكان إلا ملفات الموقع نفسه */
    private final class Bridge {
        @JavascriptInterface public String version() { return version; }
        @JavascriptInterface public boolean dark() { return dark; }
        @JavascriptInterface public void ready() {
            ui.post(new Runnable() { @Override public void run() { ready = true; Site.ready(MainActivity.this); if (updated) { updated = false; say("تم التحديث"); } } });
        }
        @JavascriptInterface public void bars(final String css) {
            ui.post(new Runnable() { @Override public void run() { paint(css); } });
        }
        @JavascriptInterface public void copy(final String text) {
            ui.post(new Runnable() {
                @Override public void run() {
                    try { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("نص", text)); }
                    catch (RuntimeException e) { say("تعذّر النسخ"); }
                }
            });
        }
        @JavascriptInterface public void share(final String title, final String url) {
            ui.post(new Runnable() {
                @Override public void run() {
                    start(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TEXT, title + "\n" + url), "مشاركة المادة"));
                }
            });
        }
        @JavascriptInterface public void save(final String path, final String name) {
            ui.post(new Runnable() { @Override public void run() { MainActivity.this.save(path, name); } });
        }
        @JavascriptInterface public void view(final String path, final int page, final String title) {
            ui.post(new Runnable() { @Override public void run() { MainActivity.this.view(path, page, title); } });
        }
        /** وجودها يعني أن هذه النسخة تحدّث نفسها */
        @JavascriptInterface public boolean self() { return true; }
        @JavascriptInterface public void update() {
            ui.post(new Runnable() { @Override public void run() { check(true); } });
        }
    }

    /** لون شريطي النظام من لون الصفحة: #fff أو #f2f2f7 */
    private void paint(String css) {
        int c;
        try {
            if (css.matches("#[0-9a-fA-F]{3}")) css = "#" + css.charAt(1) + css.charAt(1) + css.charAt(2) + css.charAt(2) + css.charAt(3) + css.charAt(3);
            c = Color.parseColor(css);
        } catch (RuntimeException e) { return; }
        root.setBackgroundColor(c);
        if (Build.VERSION.SDK_INT >= 23 || dark) getWindow().setStatusBarColor(c);
        if (Build.VERSION.SDK_INT >= 27 || dark) getWindow().setNavigationBarColor(c);
    }
}
