package io.github.migueraoui.teacherlaw;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;

/**
 * ملفات الموقع داخل التطبيق.
 * النسخة الأصلية مرفقة مع التطبيق (assets/www)، وعند توفر الإنترنت تُجلب آخر نسخة من الموقع
 * إلى مجلد خاص وتُستعمل بدلها. إذا لم تعمل النسخة الجديدة يعود التطبيق إلى المرفقة.
 */
final class Site {
    static final String HOST = "migueraoui.github.io", ROOT = "/Teacher--Law/", HOME = "https://" + HOST + ROOT;
    /** الملفات التي يتابع التطبيق تعديلها */
    static final String[] LIVE = {"index.html", "assets/style.css", "assets/app.js", "assets/laws.js"};
    static final int NONE = 0, READY = 1, OFFLINE = -1;
    private static final int MAX = 30 * 1024 * 1024;

    private Site() { }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("site", Context.MODE_PRIVATE); }
    private static File home(Context c) { return new File(c.getNoBackupFilesDir(), "www"); }

    /** عند كل فتح: نسخة تطبيق جديدة تلغي القديم، والتحديث المجلوب يصبح المستعمل */
    static void begin(Context c, int code, boolean fresh) {
        SharedPreferences p = prefs(c);
        if (p.getInt("code", 0) != code) {
            delete(home(c));
            delete(new File(c.getNoBackupFilesDir(), "apk"));
            p.edit().clear().putInt("code", code).commit();
        } else if (fresh && !promote(c) && p.getInt("trial", 0) > 0) {
            int n = p.getInt("trial", 0) + 1;
            if (n > 3) reject(c); else p.edit().putInt("trial", n).commit();
        }
    }

    static boolean promote(Context c) {
        SharedPreferences p = prefs(c);
        String next = p.getString("next", null), cur = p.getString("cur", null);
        if (next == null) return false;
        p.edit().putString("cur", next).remove("next").putInt("trial", 1).commit();
        if (cur != null) delete(new File(home(c), cur));
        return true;
    }

    static boolean hasNext(Context c) { return prefs(c).getString("next", null) != null; }

    /** الصفحة اشتغلت: النسخة الحالية سليمة */
    static void ready(Context c) { prefs(c).edit().remove("trial").apply(); }

    /** النسخة المجلوبة لا تعمل: ارجع إلى المرفقة ولا تجلبها مرة أخرى */
    static boolean reject(Context c) {
        SharedPreferences p = prefs(c);
        String cur = p.getString("cur", null);
        if (cur == null) return false;
        SharedPreferences.Editor e = p.edit().putString("bad", cur).remove("cur").remove("next").remove("trial");
        for (int i = 0; i < LIVE.length; i++) e.remove("tag" + i);
        e.commit();
        delete(new File(home(c), cur));
        return true;
    }

    static boolean safe(String path) { return path.matches("[A-Za-z0-9._/-]+") && !path.contains("..") && !path.startsWith("/"); }

    private static InputStream open(Context c, String set, String path) throws IOException {
        if (!safe(path)) throw new FileNotFoundException(path);
        if (set != null) {
            File f = new File(new File(home(c), set), path);
            if (f.isFile()) return new FileInputStream(f);
        }
        try { return c.getAssets().open("www/" + path); }
        catch (IOException missing) { return new FileInputStream(new File(new File(home(c), "extra"), path)); }
    }

    static InputStream open(Context c, String path) throws IOException { return open(c, prefs(c).getString("cur", null), path); }

    /** ملف أضيف إلى الموقع بعد صدور هذه النسخة من التطبيق: يُجلب مرة واحدة ويُحفظ */
    static InputStream openOrFetch(Context c, String path) throws IOException {
        try { return open(c, path); }
        catch (IOException missing) {
            if (!safe(path)) throw missing;
            write(new File(new File(home(c), "extra"), path), download(c, path));
            return open(c, path);
        }
    }

    /** من الموقع مباشرة، دون النسخة المحفوظة */
    static byte[] download(Context c, String path) throws IOException {
        if (!safe(path)) throw new FileNotFoundException(path);
        HttpURLConnection h = connect(c, path, null);
        try {
            if (h.getResponseCode() != 200 || !HOST.equals(h.getURL().getHost())) throw new IOException("code " + h.getResponseCode());
            return read(h.getInputStream());
        } finally { h.disconnect(); }
    }

    private static HttpURLConnection connect(Context c, String path, String tag) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(HOME + path).openConnection();
        Tls.apply(c, h);
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        h.setUseCaches(false);
        h.setRequestProperty("Cache-Control", "no-cache");
        if (tag != null) h.setRequestProperty("If-None-Match", tag);
        return h;
    }

    /** يقارن ملفات الموقع بالمستعملة، ويحضّر النسخة الجديدة كاملة قبل استعمالها */
    static synchronized int update(Context c) {
        SharedPreferences p = prefs(c);
        String next = p.getString("next", null), base = next != null ? next : p.getString("cur", null);
        byte[][] data = new byte[LIVE.length][];
        String[] tags = new String[LIVE.length];
        boolean changed = false;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (int i = 0; i < LIVE.length; i++) {
                byte[] have = read(open(c, base, LIVE[i]));
                String tag = p.getString("tag" + i, null);
                HttpURLConnection h = connect(c, LIVE[i], tag);
                try {
                    int code = h.getResponseCode();
                    if (code == 304 && tag != null) { data[i] = have; tags[i] = tag; }
                    else if (code == 200 && HOST.equals(h.getURL().getHost())) {
                        data[i] = read(h.getInputStream());
                        tags[i] = h.getHeaderField("ETag");
                        if (!Arrays.equals(data[i], have)) changed = true;
                    } else return OFFLINE;
                } finally { h.disconnect(); }
                md.update(data[i]);
            }
            if (changed) {
                String id = hex(md.digest());
                if (id.equals(p.getString("bad", null))) return NONE;
                if (!has(data[0], "id=\"app\"") || !has(data[0], "assets/app.js") || !has(data[2], "AndroidApp") || !has(data[3], "LAWS")) return NONE;
                File dir = new File(home(c), id);
                delete(dir);
                for (int i = 0; i < LIVE.length; i++) write(new File(dir, LIVE[i]), data[i]);
                p.edit().putString("next", id).commit();
                if (next != null && !next.equals(id)) delete(new File(home(c), next));
            }
            SharedPreferences.Editor e = p.edit();
            for (int i = 0; i < LIVE.length; i++) if (tags[i] == null) e.remove("tag" + i); else e.putString("tag" + i, tags[i]);
            e.commit();
            return changed || hasNext(c) ? READY : NONE;
        } catch (Exception e) {
            android.util.Log.w("teacherlaw", "update: " + e);
            return OFFLINE;
        }
    }

    static byte[] read(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream(1 << 16);
            byte[] b = new byte[1 << 14];
            for (int n; (n = in.read(b)) > 0; ) { o.write(b, 0, n); if (o.size() > MAX) throw new IOException("large"); }
            return o.toByteArray();
        } finally { in.close(); }
    }

    static void write(File f, byte[] data) throws IOException {
        File dir = f.getParentFile(), t = new File(dir, f.getName() + ".part");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("mkdirs");
        FileOutputStream o = new FileOutputStream(t);
        try { o.write(data); o.getFD().sync(); } finally { o.close(); }
        if (!t.renameTo(f)) throw new IOException("rename");
    }

    private static boolean has(byte[] data, String what) throws IOException { return new String(data, "UTF-8").contains(what); }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 16; i++) s.append(String.format(java.util.Locale.ROOT, "%02x", b[i] & 255));
        return s.toString();
    }

    static void delete(File f) {
        File[] in = f.listFiles();
        if (in != null) for (File x : in) delete(x);
        f.delete();
    }

    static String mime(String path) {
        String e = path.substring(path.lastIndexOf('.') + 1);
        if (e.equals("html")) return "text/html";
        if (e.equals("css")) return "text/css";
        if (e.equals("js")) return "application/javascript";
        if (e.equals("png")) return "image/png";
        if (e.equals("svg")) return "image/svg+xml";
        if (e.equals("woff2")) return "font/woff2";
        if (e.equals("pdf")) return "application/pdf";
        if (e.equals("webmanifest") || e.equals("json")) return "application/json";
        return "application/octet-stream";
    }
}
