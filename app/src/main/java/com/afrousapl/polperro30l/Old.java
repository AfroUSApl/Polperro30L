package com.afrousapl.polperro30l;

import android.content.Context;
import android.os.Build;

import java.io.InputStream;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.Collections;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

/** What Android 6 and 7 need. Newer Androids skip all of it. */
final class Old {
    static final boolean ANDROID = Build.VERSION.SDK_INT < 26;

    /** Old Androids don't know the newer certificate authorities that GitHub and Google use. Adds those to the phone's own list. */
    static void certificates(Context c) {
        if (!ANDROID) return;
        try (InputStream in = c.getResources().openRawResource(R.raw.roots)) {
            KeyStore phone = KeyStore.getInstance("AndroidCAStore"), all = KeyStore.getInstance(KeyStore.getDefaultType());
            phone.load(null);
            all.load(null, null);
            for (String a : Collections.list(phone.aliases())) if (phone.getCertificate(a) != null) all.setCertificateEntry(a, phone.getCertificate(a));
            int n = 0;
            for (Certificate r : CertificateFactory.getInstance("X.509").generateCertificates(in)) all.setCertificateEntry("app" + n++, r);
            TrustManagerFactory t = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            t.init(all);
            SSLContext s = SSLContext.getInstance("TLS");
            s.init(null, t.getTrustManagers(), null);
            HttpsURLConnection.setDefaultSSLSocketFactory(s.getSocketFactory());
        } catch (Exception e) { App.log("! Certificates: " + e); }
    }
    /** Before Android 8 there is no permission for each app: Android's installer itself asks for "Unknown sources". */
    static boolean mayInstall(Context c) { return ANDROID || c.getPackageManager().canRequestPackageInstalls(); }
    @SuppressWarnings("deprecation")
    static int code(android.content.pm.PackageInfo i) { return i.versionCode; }
    private Old() {}
}
