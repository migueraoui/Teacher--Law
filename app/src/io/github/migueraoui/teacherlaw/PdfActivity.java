package io.github.migueraoui.teacherlaw;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** عارض صفحات الجريدة الرسمية: يعمل دون إنترنت ودون تطبيق PDF، مع التكبير بإصبعين */
public final class PdfActivity extends Activity {
    private static final String BASE = "https://pdf.invalid/";
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private final Object lock = new Object();
    private PdfRenderer pdf;
    private WebView web;
    private String path, title;
    private int width;
    private volatile File file;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        path = getIntent().getStringExtra("path");
        title = getIntent().getStringExtra("title");
        if (path == null) { finish(); return; }
        if (title == null) title = "PDF";
        final int page = Math.max(1, getIntent().getIntExtra("page", 1));
        int screen = Math.min(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
        width = Math.max(1000, Math.min(1800, screen * 2));     // ضعف عرض الشاشة كي يبقى النص واضحا عند التكبير

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getResources().getColor(R.color.cell));
        root.addView(bar());
        try {
            web = new WebView(this);
            web.setBackgroundColor(getResources().getColor(R.color.bg));
            WebSettings s = web.getSettings();
            s.setJavaScriptEnabled(true);
            s.setAllowFileAccess(false);
            s.setAllowContentAccess(false);
            s.setBuiltInZoomControls(true);
            s.setDisplayZoomControls(false);
            s.setUseWideViewPort(true);
            web.setWebViewClient(new Client());
            root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        } catch (Throwable e) { web = null; }
        setContentView(root);
        Compat.fit(root);
        Compat.back(this, new Runnable() { @Override public void run() { finish(); } });
        if (Build.VERSION.SDK_INT >= 23 || Compat.dark(this)) getWindow().setStatusBarColor(getResources().getColor(R.color.cell));

        work.execute(new Runnable() {
            @Override public void run() {
                try {
                    file = Files.cached(PdfActivity.this, path, title);
                    final String html;
                    synchronized (lock) {
                        pdf = new PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY));
                        html = html(Math.min(page, pdf.getPageCount()));
                    }
                    ui.post(new Runnable() { @Override public void run() { if (web != null) web.loadDataWithBaseURL(BASE, html, "text/html", "UTF-8", null); else elsewhere(); } });
                } catch (Throwable e) {
                    ui.post(new Runnable() { @Override public void run() { elsewhere(); } });
                }
            }
        });
    }

    /** إن تعذّر العرض هنا: افتح الملف في أي تطبيق PDF */
    private void elsewhere() {
        if (isFinishing()) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(Files.uri(file), "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (RuntimeException e) { note("تعذّر فتح الملف"); }
        finish();
    }

    private String html(int start) {
        StringBuilder h = new StringBuilder("<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1,minimum-scale=1,maximum-scale=6\">"
            + "<style>html,body{margin:0;background:").append(Compat.dark(this) ? "#000" : "#e5e5ea")
            .append("}div{position:relative;background:#fff;margin:0 0 8px}img{position:absolute;top:0;left:0;width:100%;height:100%}</style></head><body>");
        for (int i = 0; i < pdf.getPageCount(); i++) {
            PdfRenderer.Page p = pdf.openPage(i);
            float r = 100f * p.getHeight() / p.getWidth();
            p.close();
            h.append("<div id=\"p").append(i + 1).append("\" style=\"padding-top:").append(String.format(java.util.Locale.ROOT, "%.3f", r)).append("%\"></div>");
        }
        return h.append("<script>(function(){var d=[].slice.call(document.querySelectorAll('div'));"
            + "function near(){var h=innerHeight;d.forEach(function(e,i){var r=e.getBoundingClientRect(),v=r.bottom>-h*1.5&&r.top<h*2.5,m=e.firstChild;"
            + "if(v&&!m){m=new Image();m.src='").append(BASE).append("'+(i+1)+'.jpg';e.appendChild(m)}else if(!v&&m){m.src='';e.removeChild(m)}})}"
            + "var t;addEventListener('scroll',function(){clearTimeout(t);t=setTimeout(near,60)});addEventListener('resize',near);"
            + "document.getElementById('p").append(start).append("').scrollIntoView();near()})()</script></body></html>").toString();
    }

    private byte[] draw(int n) {
        synchronized (lock) {
            if (pdf == null || n < 1 || n > pdf.getPageCount()) return null;
            PdfRenderer.Page p = pdf.openPage(n - 1);
            Bitmap b = null;
            try {
                int w = width;
                for (; ; w = w * 2 / 3) {
                    try { b = Bitmap.createBitmap(w, Math.round((float) w * p.getHeight() / p.getWidth()), Bitmap.Config.ARGB_8888); break; }
                    catch (OutOfMemoryError e) { if (w < 500) return null; }
                }
                b.eraseColor(Color.WHITE);
                p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                ByteArrayOutputStream o = new ByteArrayOutputStream(1 << 19);
                b.compress(Bitmap.CompressFormat.JPEG, 88, o);
                return o.toByteArray();
            } finally { p.close(); if (b != null) b.recycle(); }
        }
    }

    private final class Client extends WebViewClient {
        @SuppressWarnings("deprecation")
        @Override public boolean shouldOverrideUrlLoading(WebView v, String url) { return true; }
        @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest q) {
            Uri u = q.getUrl();
            byte[] img = null;
            try { img = draw(Integer.parseInt(u.getLastPathSegment().replace(".jpg", ""))); } catch (RuntimeException e) { /* ليست صفحة */ }
            return img == null ? new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]))
                : new WebResourceResponse("image/jpeg", null, new ByteArrayInputStream(img));
        }
        public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) { finish(); return true; }
    }

    /* ---------- الشريط العلوي ---------- */
    private View bar() {
        float d = getResources().getDisplayMetrics().density;
        LinearLayout bar = new LinearLayout(this);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Math.round(4 * d), 0, Math.round(4 * d), 0);
        bar.addView(button(R.drawable.ic_back, "رجوع", new View.OnClickListener() { @Override public void onClick(View v) { finish(); } }));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        t.setTextColor(getResources().getColor(R.color.ink));
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        bar.addView(button(R.drawable.ic_share, "مشاركة الملف", new View.OnClickListener() {
            @Override public void onClick(View v) { if (file != null) try { Files.sharePdf(PdfActivity.this, file); } catch (ActivityNotFoundException e) { note("لا يوجد تطبيق للمشاركة"); } }
        }));
        bar.addView(button(R.drawable.ic_save, "حفظ في التنزيلات", new View.OnClickListener() { @Override public void onClick(View v) { save(); } }));
        bar.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(54 * d)));
        return bar;
    }
    private View button(int icon, String label, View.OnClickListener l) {
        int s = Math.round(48 * getResources().getDisplayMetrics().density);
        ImageButton b = new ImageButton(this);
        b.setImageResource(icon);
        b.setContentDescription(label);
        TypedValue v = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, v, true);
        b.setBackgroundResource(v.resourceId);
        b.setOnClickListener(l);
        b.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        return b;
    }

    private void save() {
        if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT < 29
            && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
            return;
        }
        final Context app = getApplicationContext();
        work.execute(new Runnable() {
            @Override public void run() {
                try { Files.toDownloads(app, path, title); note("حُفظ الملف في التنزيلات"); }
                catch (Exception e) { note("تعذّر حفظ الملف"); }
            }
        });
    }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) save(); else note("اسمح للتطبيق بالتخزين كي يحفظ الملف");
    }
    private void note(final String s) {
        final Context app = getApplicationContext();
        ui.post(new Runnable() { @Override public void run() { Toast.makeText(app, s, Toast.LENGTH_SHORT).show(); } });
    }

    @Override protected void onStart() { super.onStart(); Upgrade.shown(this); }
    @Override protected void onStop() { super.onStop(); Upgrade.hidden(this); }
    @Override protected void onDestroy() {
        if (web != null) { ((ViewGroup) web.getParent()).removeView(web); web.destroy(); web = null; }
        work.execute(new Runnable() {
            @Override public void run() { synchronized (lock) { if (pdf != null) { try { pdf.close(); } catch (RuntimeException e) { /* مغلق */ } pdf = null; } } }
        });
        work.shutdown();
        super.onDestroy();
    }
}
