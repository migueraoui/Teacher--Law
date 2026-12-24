package io.github.migueraoui.teacherlaw;

import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import java.io.*;

/** حفظ ملفات PDF في مجلد التنزيلات ومشاركتها */
final class Files {
    private Files() { }

    static String clean(String name) {
        String s = (name == null ? "" : name).replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").trim();
        if (s.isEmpty()) s = "document";
        return s.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf") ? s : s + ".pdf";
    }

    /** نسخة في الذاكرة المؤقتة: يحتاجها عارض PDF والمشاركة */
    static File cached(Context c, String path, String name) throws IOException {
        File f = new File(new File(c.getCacheDir(), "pdf"), clean(name));
        Site.write(f, Site.read(Site.openOrFetch(c, path)));
        return f;
    }

    static void toDownloads(Context c, String path, String name) throws IOException {
        byte[] data = Site.read(Site.openOrFetch(c, path));
        name = clean(name);
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver r = c.getContentResolver();
            ContentValues v = new ContentValues();
            v.put("_display_name", name);
            v.put("mime_type", "application/pdf");
            v.put("relative_path", Environment.DIRECTORY_DOWNLOADS);
            v.put("is_pending", 1);
            Uri u = r.insert(Uri.parse("content://media/external/downloads"), v);
            if (u == null) throw new IOException("insert");
            try {
                OutputStream o = r.openOutputStream(u);
                try { o.write(data); } finally { o.close(); }
                v.clear();
                v.put("is_pending", 0);
                r.update(u, v, null, null);
            } catch (IOException e) { r.delete(u, null, null); throw e; }
            return;
        }
        File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        String stem = name.substring(0, name.length() - 4);
        File f = new File(dir, name);
        for (int i = 1; f.exists(); i++) f = new File(dir, stem + " (" + i + ").pdf");
        Site.write(f, data);
        try {
            DownloadManager m = (DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE);
            m.addCompletedDownload(f.getName(), f.getName(), true, "application/pdf", f.getPath(), data.length, false);
        } catch (Exception e) { /* الملف محفوظ، ولا يظهر في قائمة التنزيلات فقط */ }
    }

    static Uri uri(File f) {
        return new Uri.Builder().scheme("content").authority(PdfProvider.AUTHORITY).appendPath(f.getName()).build();
    }

    static void sharePdf(Context c, File f) {
        Uri u = uri(f);
        Intent i = new Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, u)
            .putExtra(Intent.EXTRA_SUBJECT, f.getName()).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri(f.getName(), u));
        c.startActivity(Intent.createChooser(i, "مشاركة الملف").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }
}
