package io.github.migueraoui.teacherlaw;

import android.content.Context;
import android.os.Build;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/**
 * الهواتف القديمة (قبل أندرويد 8) لا تعرف سلطات التصديق الحديثة التي يستعملها GitHub.
 * نضيف الجذور العمومية المعروفة إلى جذور النظام، ويبقى التحقق من الشهادة واسم الموقع كاملا.
 */
final class Tls {
    private static SSLSocketFactory factory;
    private Tls() { }

    static synchronized void apply(Context c, HttpURLConnection h) {
        if (Build.VERSION.SDK_INT >= 26 || !(h instanceof HttpsURLConnection)) return;
        try {
            if (factory == null) {
                KeyStore k = KeyStore.getInstance(KeyStore.getDefaultType());
                k.load(null, null);
                InputStream in = c.getResources().openRawResource(R.raw.roots);
                try { int i = 0; for (Certificate x : CertificateFactory.getInstance("X.509").generateCertificates(in)) k.setCertificateEntry("r" + i++, x); }
                finally { in.close(); }
                final X509TrustManager system = manager(null), extra = manager(k);
                SSLContext s = SSLContext.getInstance("TLS");
                s.init(null, new TrustManager[]{new X509TrustManager() {
                    @Override public void checkClientTrusted(X509Certificate[] a, String t) throws CertificateException { system.checkClientTrusted(a, t); }
                    @Override public void checkServerTrusted(X509Certificate[] a, String t) throws CertificateException {
                        try { system.checkServerTrusted(a, t); } catch (CertificateException e) { extra.checkServerTrusted(a, t); }
                    }
                    @Override public X509Certificate[] getAcceptedIssuers() { return system.getAcceptedIssuers(); }
                }}, null);
                factory = s.getSocketFactory();
            }
            ((HttpsURLConnection) h).setSSLSocketFactory(factory);
        } catch (Exception e) { /* يبقى إعداد النظام */ }
    }

    private static X509TrustManager manager(KeyStore k) throws Exception {
        TrustManagerFactory f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        f.init(k);
        for (TrustManager t : f.getTrustManagers()) if (t instanceof X509TrustManager) return (X509TrustManager) t;
        throw new CertificateException();
    }
}
