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
    private static final String[] READ = {"Pow", "Dmod", "Dwet", "DwatSen", "WdSpd", "DwatFul", "Dfltr", "AllErr", "TemSen", "Lig", "SwUpDn", "Health", "Quiet", "ChildLock", "PM2P5"};
    /** The only settings this app may change. */
    private static final Set<String> WRITE = new HashSet<>(Arrays.asList("Pow", "Dmod", "Dwet", "WdSpd", "Dfltr", "Lig", "SwUpDn", "Health", "Quiet", "ChildLock"));

    private WebView web;
    private SharedPreferences prefs;
    private final Gree gree = new Gree();
    private final ExecutorService pool = Executors.newSingleThreadExecutor();   // the unit takes one request at a time

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("unit", MODE_PRIVATE);
        if (prefs.contains("mac")) gree.use(prefs.getString("ip", ""), prefs.getString("mac", ""));
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
        });
        web.addJavascriptInterface(new Bridge(), "Native");
        setContentView(web);
        bars();
        web.loadUrl("file:///android_asset/index.html");
        Updater.whatsNew(this);
    }
    @Override protected void onResume() { super.onResume(); web.onResume(); js("window.appVisible&&appVisible(true)"); Updater.check(this, true); }
    @Override protected void onPause() { js("window.appVisible&&appVisible(false)"); web.onPause(); super.onPause(); }
    @Override protected void onDestroy() { pool.shutdownNow(); web.destroy(); web = null; super.onDestroy(); }
    @Override public void onBackPressed() {
        web.evaluateJavascript("window.goBack?goBack():false", r -> { if (!"true".equals(r)) finish(); });
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        bars();
        js("window.applyTheme&&applyTheme()");
    }

    /** Colours of the window and the system bars, matching the page. */
    private void bars() {
        String t = App.prefs(this).getString("theme", "auto");
        boolean dark = t.equals("dark") || !t.equals("light") && Ui.dark(this);
        int bg = Color.parseColor(dark ? "#10181C" : "#F2F5F6"), nav = Color.parseColor(dark ? "#151F24" : "#FFFFFF");
        web.setBackgroundColor(bg);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(nav);
        getWindow().getDecorView().setSystemUiVisibility(dark ? 0 : android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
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

    private final class Bridge {
        @JavascriptInterface public void status(int id) { work(id, () -> gree.status(READ).toString()); }
        @JavascriptInterface public void command(int id, String json) {
            work(id, () -> {
                JSONObject o = new JSONObject(json);
                for (Iterator<String> i = o.keys(); i.hasNext(); ) if (!WRITE.contains(i.next())) throw new IllegalArgumentException("not allowed");
                gree.command(o);
                return "ok";
            });
        }
        @JavascriptInterface public void find(int id, String address) { work(id, () -> Gree.find(address.trim(), 2500).toString()); }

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
                    return Gree.join(host, ssid, password, force, n::bindSocket);
                }
                return "nowifi";
            });
        }
        @JavascriptInterface public void wifiSettings() {
            try { startActivity(new Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)); } catch (Exception e) { App.log("! No Wi-Fi settings"); }
        }

        @JavascriptInterface public String unit() {
            try { return new JSONObject().put("ip", prefs.getString("ip", "")).put("mac", prefs.getString("mac", "")).put("mid", prefs.getString("mid", "")).put("ver", prefs.getString("ver", "")).toString(); }
            catch (Exception e) { return "{}"; }
        }
        @JavascriptInterface public void setUnit(String ip, String mac, String mid, String ver) {
            prefs.edit().putString("ip", ip).putString("mac", mac).putString("mid", mid).putString("ver", ver).apply();
            pool.execute(() -> gree.use(ip, mac));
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
    }
}
