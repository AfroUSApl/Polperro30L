package com.afrousapl.polperro30l;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Shows the bundled screen (assets/index.html) and talks to the dehumidifier for it. */
public class MainActivity extends Activity {
    /** The only settings this app may change. */
    private static final Set<String> WRITE = new HashSet<>(Arrays.asList("Pow", "Dmod", "Dwet", "WdSpd", "Dfltr", "Lig", "SwUpDn", "Health", "Quiet", "ChildLock"));

    private WebView web;
    private SharedPreferences prefs;
    private final Gree gree = new Gree();
    private final ExecutorService pool = Executors.newSingleThreadExecutor();   // the unit takes one request at a time

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (getResources().getConfiguration().smallestScreenWidthDp >= 580) setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER);   // tablets may turn
        prefs = getSharedPreferences("unit", MODE_PRIVATE);
        if (prefs.contains("mac")) gree.use(prefs.getString("ip", ""), prefs.getString("mac", ""));
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
            @Override @SuppressWarnings("deprecation") public boolean shouldOverrideUrlLoading(WebView v, String url) { return true; }     // Android 6
        });
        web.addJavascriptInterface(new Bridge(), "Native");
        setContentView(web);
        bars();
        awake();
        web.loadUrl("file:///android_asset/index.html");
        Updater.whatsNew(this);
    }
    @Override protected void onResume() { super.onResume(); web.onResume(); js("window.appVisible&&appVisible(true)"); Watch.plan(this); PowerWidget.draw(this, false); Updater.check(this, true); Stats.send(this); }
    @Override protected void onPause() { js("window.appVisible&&appVisible(false)"); web.onPause(); super.onPause(); }
    @Override protected void onDestroy() { pool.shutdownNow(); web.destroy(); web = null; OtherApps.told = null; super.onDestroy(); }
    @Override public void onBackPressed() {
        web.evaluateJavascript("window.goBack?goBack():false", r -> { if (!"true".equals(r)) finish(); });
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        bars();
        js("window.applyTheme&&applyTheme()");
    }

    /** Keeps the screen on while the app is open, for a tablet used as a control panel. */
    private void awake() {
        int f = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        if (App.prefs(this).getBoolean("awake", false)) getWindow().addFlags(f); else getWindow().clearFlags(f);
    }
    /** Colours of the window and the system bars, matching the page. */
    private void bars() {
        String t = App.prefs(this).getString("theme", "auto");
        boolean dark = t.equals("dark") || !t.equals("light") && Ui.dark(this);
        int bg = Color.parseColor(dark ? "#10181C" : "#F2F5F6"), nav = Color.parseColor(dark ? "#151F24" : Old.ANDROID ? "#10181C" : "#FFFFFF");
        web.setBackgroundColor(bg);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(nav);
        getWindow().getDecorView().setSystemUiVisibility(dark ? 0 : android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | (Old.ANDROID ? 0 : android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
    }
    private void js(String code) { if (web != null) web.evaluateJavascript(code, null); }

    private interface Job { String run() throws Exception; }
    /** Runs a job off the screen's thread and hands the page its answer; an empty answer means it failed. */
    private void work(int id, Job job) {
        try {
            pool.execute(() -> {
                String r;
                try { r = job.run(); } catch (Exception e) { App.log("! " + e); r = ""; }
                String out = r;
                runOnUiThread(() -> js("onReply(" + id + "," + JSONObject.quote(out) + ")"));
            });
        } catch (java.util.concurrent.RejectedExecutionException e) { App.log("closing"); }
    }

    private void askNotifications() {
        SharedPreferences p = App.prefs(this);
        if (android.os.Build.VERSION.SDK_INT >= 33 && (!p.getBoolean("note_asked", false) || shouldShowRequestPermissionRationale("android.permission.POST_NOTIFICATIONS"))) {
            p.edit().putBoolean("note_asked", true).apply();
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7);
            return;
        }
        try { startActivity(Old.ANDROID ? new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())) : new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName())); }
        catch (Exception e) { App.log("! No notification settings: " + e); }
    }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { super.onRequestPermissionsResult(code, p, r); js("window.rows&&rows()"); }

    /** What phone and dehumidifier it is, for a report. */
    private String about() {
        JSONObject v = Unit.last(this);
        return "Polperro 30L v" + Updater.versionName(this) + "\n" + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL + ", Android " + android.os.Build.VERSION.RELEASE
                + "\nDehumidifier: " + (Unit.known(this) ? "model " + prefs.getString("mid", "?") + ", Wi-Fi module " + prefs.getString("ver", "?") : "not set up")
                + "\nLast values: " + (v == null ? "none" : v) + "\nSchedule service: " + (prefs.getString("helper", "").isEmpty() ? "not set up" : "set up")
                + "\nNotifications: " + (Unit.allowed(this) ? "allowed" : "blocked") + ", tank " + Unit.wants(this, "tank") + ", filter and faults " + Unit.wants(this, "care") + "\nTimer: " + (PhoneTimer.at(this) == 0 ? "no" : PhoneTimer.on(this) ? "turn on" : "turn off") + "\nWidgets: " + PowerWidget.list(this);
    }
    private String head(String number, String message) { String w = message.trim(); return "Report " + number + (w.isEmpty() ? "" : "\nMessage: " + w) + "\n\n" + about(); }
    private String cleanLog() {
        String h = prefs.getString("helper", "").replace("http://", "").replaceFirst(":\\d+$", ""), phone = android.provider.Settings.Global.getString(getContentResolver(), "device_name");
        return Report.clean(AppLog.all(), Arrays.asList(h, android.os.Build.MODEL.equals(phone) ? null : phone));
    }
    private static long reported;

    private final class Bridge {
        /* ---- The developer's other apps ---- */
        @JavascriptInterface public String apps() { return OtherApps.list(MainActivity.this); }
        @JavascriptInterface public void appLatest(int id, String pkg) { away(id, () -> OtherApps.latest(pkg)); }
        @JavascriptInterface public void appOpen(String pkg) { runOnUiThread(() -> OtherApps.open(MainActivity.this, pkg)); }
        @JavascriptInterface public void appPage(String pkg) {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(OtherApps.page(pkg)))); } catch (Exception e) { App.log("! No browser"); }
        }
        /** Answers "ok" when Android has the file, "allow" when the user must first permit installs, or "!" and the reason. */
        @JavascriptInterface public void appInstall(int id, String pkg) {
            if (!Old.mayInstall(MainActivity.this)) {
                runOnUiThread(() -> { js("onReply(" + id + ",'allow')"); startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))); });
                return;
            }
            OtherApps.told = (p, ok, text) -> runOnUiThread(() -> js("window.appDone&&appDone(" + JSONObject.quote(p) + "," + ok + "," + JSONObject.quote(text) + ")"));
            away(id, () -> { try { return OtherApps.install(getApplicationContext(), pkg); } catch (Exception e) { App.log("! Other app: " + e); return "!" + (e instanceof java.net.UnknownHostException || e instanceof java.net.SocketTimeoutException || e instanceof java.net.ConnectException ? "No answer from GitHub. Check the internet connection." : e.getMessage()); } });
        }
        /** Like work, but on its own thread, so the dehumidifier's buttons do not wait for the internet. */
        private void away(int id, Job job) {
            new Thread(() -> {
                String r;
                try { r = job.run(); } catch (Exception e) { App.log("! " + e); r = ""; }
                String out = r;
                runOnUiThread(() -> js("onReply(" + id + "," + JSONObject.quote(out) + ")"));
            }).start();
        }

        @JavascriptInterface public String log(boolean problems) {
            StringBuilder s = new StringBuilder();
            java.util.List<String> all = AppLog.all();
            if (problems) for (java.util.Iterator<String> i = all.iterator(); i.hasNext(); ) { String l = i.next(); if (l.length() < 17 || l.charAt(16) != '!') i.remove(); }
            for (String l : all.subList(Math.max(0, all.size() - 400), all.size())) s.append(l).append('\n');
            return s.toString();
        }
        @JavascriptInterface public void clearLog() { AppLog.clear(); }
        @JavascriptInterface public void shareLog() {
            String t = about() + "\n\n" + cleanLog();
            String text = t.length() > 100_000 ? t.substring(0, 2_000) + "\n…\n" + t.substring(t.length() - 98_000) : t;
            runOnUiThread(() -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Polperro 30L log").putExtra(Intent.EXTRA_TEXT, text), "Share log")));
        }
        @JavascriptInterface public String reportNumber() { return Integer.toHexString(new java.security.SecureRandom().nextInt() | 0x10000000).toUpperCase(java.util.Locale.ROOT); }
        /** Exactly what would be sent. */
        @JavascriptInterface public String reportText(String number, String message) { return Report.fit(head(number, message), cleanLog(), Report.SIZES[0]); }
        @JavascriptInterface public void sendReport(int id, String number, String message) {
            String h = head(number, message), l = cleanLog();
            new Thread(() -> {
                boolean soon = System.currentTimeMillis() - reported < 30_000;
                int code = soon ? -1 : Report.send(h, l);
                if (code == 200) reported = System.currentTimeMillis();
                runOnUiThread(() -> js("onReply(" + id + ",'" + code + "')"));
            }).start();
        }
        @JavascriptInterface public String stats() { return !Stats.asked(MainActivity.this) ? "ask" : Stats.on(MainActivity.this) ? "on" : "off"; }
        @JavascriptInterface public void setStats(boolean on) { Stats.choose(MainActivity.this, on); }
        @JavascriptInterface public String notes() {
            Activity a = MainActivity.this;
            return "{\"tank\":" + Unit.wants(a, "tank") + ",\"care\":" + Unit.wants(a, "care") + ",\"allowed\":" + Unit.allowed(a) + ",\"asked\":" + (android.os.Build.VERSION.SDK_INT < 33 || App.prefs(a).getBoolean("note_asked", false)) + "}";
        }
        @JavascriptInterface public void setNote(String k, boolean on) {
            if (!k.equals("tank") && !k.equals("care")) return;
            App.prefs(MainActivity.this).edit().putBoolean("note_" + k, on).apply();
            Watch.plan(MainActivity.this);
        }
        @JavascriptInterface public void allowNotes() { runOnUiThread(() -> askNotifications()); }
        @JavascriptInterface public void testNote() { Unit.show(MainActivity.this, Unit.TEST, "Test from Polperro 30L", "Notifications are working."); }

        /** The schedule service has its own thread, so a slow answer does not hold up the buttons. */
        @JavascriptInterface public void helper(int id, String method, String path, String body) {
            String base = prefs.getString("helper", "");
            new Thread(() -> {
                String r = "";
                try { if (!base.isEmpty()) r = Helper.call(base, method, path, body); if (!method.equals("GET") || !r.startsWith("200")) App.log((r.startsWith("200") ? "" : "! ") + "Schedule service: " + method + " " + path + " " + r.split("\n")[0]); } catch (Exception e) { App.log("! Helper: " + e); }
                String out = r;
                runOnUiThread(() -> js("onReply(" + id + "," + JSONObject.quote(out) + ")"));
            }).start();
        }
        @JavascriptInterface public String helperAddress() { return prefs.getString("helper", ""); }
        @JavascriptInterface public boolean setHelper(String s) {
            String a = s.trim().isEmpty() ? "" : Helper.address(s);
            if (a == null) return false;
            prefs.edit().putString("helper", a).apply();
            return true;
        }
        @JavascriptInterface public String timer() { return PhoneTimer.state(MainActivity.this); }
        /** 0 minutes cancels it. */
        @JavascriptInterface public void setTimer(int minutes, boolean on) {
            if (minutes <= 0) PhoneTimer.clear(MainActivity.this, "cancelled"); else PhoneTimer.set(MainActivity.this, minutes, on);
        }
        @JavascriptInterface public void status(int id) { work(id, () -> Unit.read(MainActivity.this, gree, true).toString()); }
        @JavascriptInterface public void command(int id, String json) {
            work(id, () -> {
                JSONObject o = new JSONObject(json);
                for (Iterator<String> i = o.keys(); i.hasNext(); ) if (!WRITE.contains(i.next())) throw new IllegalArgumentException("not allowed");
                App.log("Send " + json);
                gree.command(o);
                return "ok";
            });
        }
        @JavascriptInterface public void find(int id, String address) { work(id, () -> { org.json.JSONArray f = Gree.find(address.trim(), 2500); StringBuilder s = new StringBuilder("Search" + (address.trim().isEmpty() ? "" : " at one address") + ": " + f.length() + " found"); for (int i = 0; i < f.length(); i++) s.append(", model ").append(f.getJSONObject(i).optString("mid")).append(" ").append(f.getJSONObject(i).optString("ver")); App.log(s.toString()); return f.toString(); }); }

        /** Sends the home Wi-Fi details to the dehumidifier's own hotspot. They are not saved or logged. */
        @JavascriptInterface public void join(int id, String ssid, String password, boolean force) {
            work(id, () -> {
                android.net.ConnectivityManager cm = getSystemService(android.net.ConnectivityManager.class);
                for (android.net.Network n : cm.getAllNetworks()) {          // the hotspot has no internet, so Android may prefer mobile data
                    android.net.NetworkCapabilities c = cm.getNetworkCapabilities(n);
                    if (c == null || !c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) || c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) continue;
                    String host = "192.168.1.1";
                    android.net.LinkProperties l = cm.getLinkProperties(n);
                    if (l != null) for (android.net.RouteInfo r : l.getRoutes()) if (r.isDefaultRoute() && r.getGateway() instanceof java.net.Inet4Address && !r.getGateway().isAnyLocalAddress()) host = r.getGateway().getHostAddress();
                    String r = Gree.join(host, ssid, password, force, n::bindSocket);
                    App.log("Wi-Fi setup: " + r + (force ? " (sent without a check)" : ""));
                    return r;
                }
                return "nowifi";
            });
        }
        @JavascriptInterface public void wifiSettings() {
            try { startActivity(new Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)); } catch (Exception e) { App.log("! No Wi-Fi settings"); }
        }

        /** Its firmware and Wi-Fi signal, for the details in Settings. */
        @JavascriptInterface public void details(int id) { work(id, () -> gree.status("hid", "rssi").toString()); }
        @JavascriptInterface public String unitName() { return prefs.getString("name", ""); }
        @JavascriptInterface public void setUnitName(String s) { prefs.edit().putString("name", s).apply(); }
        @JavascriptInterface public String unit() {
            try { return new JSONObject().put("ip", prefs.getString("ip", "")).put("mac", prefs.getString("mac", "")).put("mid", prefs.getString("mid", "")).put("ver", prefs.getString("ver", "")).toString(); }
            catch (Exception e) { return "{}"; }
        }
        @JavascriptInterface public void setUnit(String ip, String mac, String mid, String ver) {
            if (!mac.equals(prefs.getString("mac", ""))) { PhoneTimer.clear(MainActivity.this, "cancelled, another dehumidifier"); prefs.edit().remove("name").apply(); }
            prefs.edit().putString("ip", ip).putString("mac", mac).putString("mid", mid).putString("ver", ver).remove("last").remove("at").apply();
            pool.execute(() -> gree.use(ip, mac));
            runOnUiThread(() -> { Watch.plan(MainActivity.this); PowerWidget.draw(MainActivity.this, false); });
        }

        /** The same text as CHANGELOG.md on GitHub. */
        @JavascriptInterface public String changes() {
            try (java.io.InputStream in = getAssets().open("CHANGELOG.md")) {
                java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
                return o.toString("UTF-8");
            } catch (Exception e) { return ""; }
        }
        @JavascriptInterface public String theme() { return App.prefs(MainActivity.this).getString("theme", "auto"); }
        @JavascriptInterface public boolean night() { return Ui.dark(MainActivity.this); }
        @JavascriptInterface public boolean awake() { return App.prefs(MainActivity.this).getBoolean("awake", false); }
        @JavascriptInterface public void setAwake(boolean on) { App.prefs(MainActivity.this).edit().putBoolean("awake", on).apply(); runOnUiThread(MainActivity.this::awake); }
        @JavascriptInterface public void setTheme(String t) {
            if (!t.matches("auto|light|dark")) return;
            App.prefs(MainActivity.this).edit().putString("theme", t).apply();
            runOnUiThread(() -> bars());
        }
        @JavascriptInterface public String version() { return Updater.versionName(MainActivity.this); }
        @JavascriptInterface public String updateState() { return Updater.state(MainActivity.this); }
        @JavascriptInterface public void checkUpdate() { runOnUiThread(() -> Updater.check(MainActivity.this, false)); }
        @JavascriptInterface public boolean autoUpdate() { return App.prefs(MainActivity.this).getBoolean("autoupdate", true); }
        @JavascriptInterface public void setAutoUpdate(boolean on) { App.prefs(MainActivity.this).edit().putBoolean("autoupdate", on).apply(); }
        @JavascriptInterface public void openReleases() {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/AfroUSApl/Polperro30L/releases"))); }
            catch (Exception e) { App.log("! No browser"); }
        }
        @JavascriptInterface public void openIssues() {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/AfroUSApl/Polperro30L/issues"))); }
            catch (Exception e) { App.log("! No browser"); }
        }
        @JavascriptInterface public void openGuide() {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/AfroUSApl/Polperro30L/tree/main/server#readme"))); }
            catch (Exception e) { App.log("! No browser"); }
        }
    }
}
