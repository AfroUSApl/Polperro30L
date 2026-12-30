package com.afrousapl.polperro30l;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The developer's apps, this one included, on Settings > About. Each publishes the same small update.json with its GitHub releases,
 * so its newest version can be shown, downloaded, checked and handed to Android's installer.
 */
final class OtherApps {
    private static final class App1 {
        final String name, icon, pkg, repo, about; final int sdk;
        App1(String name, String icon, String pkg, String repo, int sdk, String about) { this.name = name; this.icon = icon; this.pkg = pkg; this.repo = repo; this.sdk = sdk; this.about = about; }
        String file(String f) { return "https://github.com/AfroUSApl/" + repo + "/releases/latest/download/" + f; }
    }
    private static final App1[] ALL = {
            new App1("ChargeLog", "⚡", "com.afrousapl.chargelab", "ChargeLog", 29, "Charging and battery monitor: live watts, real battery health, every charge saved, AirPods battery."),
            new App1("Watch9", "⌚", "com.afrousapl.watch9", "Watch9", 29, "Companion app for the \"Watch 9\" smartwatch: health data, reminders and watch faces. No account, no cloud."),
            new App1("Vacuum", "🧹", "com.afrousapl.s5vacuum", "Vacuum", 26, "Remote for robot vacuums running Valetudo, made for the Roborock S5 Max: clean rooms or zones, manual control, maintenance. No cloud."),
            new App1("Polperro 30L", "💧", "com.afrousapl.polperro30l", "Polperro30L", 26, "This app. Remote for the Polperro L30 dehumidifier, laid out like its front panel: modes, humidity, schedules. No cloud."),
    };
    interface Told { void result(String pkg, boolean ok, String text); }
    static volatile Told told;
    private static final Map<Integer, String> sessions = new ConcurrentHashMap<>();

    private static App1 find(String pkg) { for (App1 a : ALL) if (a.pkg.equals(pkg)) return a; throw new IllegalArgumentException("unknown app"); }

    /** What is on this phone. Asks nothing on the internet. */
    static String list(Context c) {
        JSONArray l = new JSONArray();
        try {
            for (App1 a : ALL) {
                JSONObject o = new JSONObject().put("name", a.name).put("icon", a.icon).put("pkg", a.pkg).put("about", a.about).put("fits", Build.VERSION.SDK_INT >= a.sdk).put("self", a.pkg.equals(c.getPackageName()));
                try { PackageInfo i = c.getPackageManager().getPackageInfo(a.pkg, 0); o.put("code", i.getLongVersionCode()).put("version", i.versionName); } catch (Exception e) { o.put("code", 0); }
                l.put(o);
            }
        } catch (Exception e) { App.log("! Other apps: " + e); }
        return l.toString();
    }
    static String latest(String pkg) throws Exception {
        JSONObject o = new JSONObject(new String(Updater.get(find(pkg).file("update.json"), 200_000), StandardCharsets.UTF_8));
        return new JSONObject().put("code", o.getLong("versionCode")).put("version", o.getString("versionName")).put("size", o.optLong("size")).toString();
    }
    /** Downloads, checks and hands over. Android then asks the user. The end comes through told. */
    static String install(Context c, String pkg) throws Exception {
        App1 a = find(pkg);
        JSONObject o = new JSONObject(new String(Updater.get(a.file("update.json"), 200_000), StandardCharsets.UTF_8));
        byte[] apk = Updater.get(a.file(a.repo + ".apk"), 60_000_000);
        StringBuilder h = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(apk)) h.append(String.format("%02x", b & 255));
        if (!h.toString().equalsIgnoreCase(o.getString("sha256"))) throw new IOException("The download is damaged. Please try again.");
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        sp.setAppPackageName(pkg);
        sp.setSize(apk.length);
        int id = pi.createSession(sp);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (OutputStream out = s.openWrite("app", 0, apk.length)) { out.write(apk); s.fsync(out); }
            sessions.put(id, pkg);
            App.log(a.name + " " + o.getString("versionName") + " downloaded, handing it to Android (install " + id + ")");
            s.commit(PendingIntent.getBroadcast(c, id, new Intent(c, Result.class), PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0)).getIntentSender());
        }
        return "ok";
    }
    static void open(Context c, String pkg) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(find(pkg).pkg);
        if (i != null) c.startActivity(i);
    }
    static String page(String pkg) { return "https://github.com/AfroUSApl/" + find(pkg).repo; }

    public static class Result extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE), id = i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1);
            String msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE), pkg = sessions.get(id);
            App.log("Android's answer for install " + id + " of " + pkg + ": " + st + " " + msg);
            if (pkg == null) return;
            if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (ask != null) c.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            }
            sessions.remove(id);
            Told t = told;
            if (t == null) return;
            t.result(pkg, st == PackageInstaller.STATUS_SUCCESS, st == PackageInstaller.STATUS_SUCCESS ? "Installed"
                    : st == PackageInstaller.STATUS_FAILURE_ABORTED ? "The install was cancelled."
                    : st == PackageInstaller.STATUS_FAILURE_CONFLICT ? "A copy signed with another key is already installed. Uninstall it first, then try again."
                    : st == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ? "This phone can't run it."
                    : st == PackageInstaller.STATUS_FAILURE_STORAGE ? "There is not enough space on the phone." : "Android could not install it: " + msg);
        }
    }
    private OtherApps() {}
}
