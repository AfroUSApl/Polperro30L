package com.afrousapl.polperro30l;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONObject;

/** Home screen widget: the humidity on the left opens the app, the power button on the right switches. */
public class PowerWidget extends AppWidgetProvider {
    private static final String TAP = "com.afrousapl.polperro30l.POWER", READ = "com.afrousapl.polperro30l.READ";
    private static final long OLD = 45 * 60_000L;
    private static volatile boolean busy;

    static boolean used(Context c) { return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, PowerWidget.class)).length > 0; }

    static void draw(Context c, boolean working) {
        if (used(c)) AppWidgetManager.getInstance(c).updateAppWidget(new ComponentName(c, PowerWidget.class), view(c, working));
    }
    static RemoteViews view(Context c, boolean working) {
        RemoteViews w = new RemoteViews(c.getPackageName(), R.layout.widget);
        JSONObject v = Unit.last(c);
        long at = Unit.prefs(c).getLong("at", 0);
        boolean on = v != null && v.optInt("Pow") == 1, old = System.currentTimeMillis() - at > OLD;
        int hum = v == null ? 0 : v.optInt("DwatSen");
        String time = android.text.format.DateFormat.getTimeFormat(c).format(new java.util.Date(at));
        String state = v == null ? Unit.known(c) ? "Tap for a reading" : "Set up in the app"
                : working ? "Switching…" : v.optInt("DwatFul") > 0 ? "Tank full · " + time : (on ? "On · " : "Off · ") + time;
        w.setTextViewText(R.id.w_hum, hum > 0 ? hum + "%" : "–");
        w.setTextViewText(R.id.w_state, state);
        w.setTextColor(R.id.w_hum, old ? 0xFF8A979E : 0xFFFFFFFF);
        w.setTextColor(R.id.w_state, v != null && v.optInt("DwatFul") > 0 ? 0xFFFFD166 : 0xFFAEBAC1);
        w.setInt(R.id.w_pow, "setBackgroundResource", on && !old ? R.drawable.w_on : R.drawable.w_off);
        w.setInt(R.id.w_pow, "setColorFilter", on && !old ? 0xFFFFFFFF : 0xFF9FB2B8);
        w.setContentDescription(R.id.w_pow, on ? "Turn off" : "Turn on");
        w.setViewVisibility(R.id.w_pow, Unit.known(c) ? View.VISIBLE : View.GONE);
        int f = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        w.setOnClickPendingIntent(R.id.w_left, PendingIntent.getActivity(c, 1, new Intent(c, MainActivity.class), f));
        // The tap carries what the button shows, so it never does the opposite of what the user saw.
        w.setOnClickPendingIntent(R.id.w_pow, PendingIntent.getBroadcast(c, 2, new Intent(c, PowerWidget.class).setAction(v == null || old ? READ : TAP).putExtra("on", !on), f));
        return w;
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { draw(c, false); Watch.plan(c); work(c, null); }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, android.os.Bundle o) { draw(c, false); }
    @Override public void onDisabled(Context c) { Watch.plan(c); }
    @Override public void onReceive(Context c, Intent i) {
        if (TAP.equals(i.getAction())) work(c, i.getBooleanExtra("on", false));
        else if (READ.equals(i.getAction())) work(c, null);
        else super.onReceive(c, i);
    }

    /** Switches when asked to, then reads the real state. */
    private void work(Context c, Boolean on) {
        if (busy || !Unit.known(c)) return;
        busy = true;
        if (on != null) draw(c, true);
        PendingResult r = goAsync();
        new Thread(() -> {
            try {
                Gree g = Unit.connect(c);
                if (on != null) { App.log("Widget: turn " + (on ? "on" : "off")); g.command(new JSONObject().put("Pow", on ? 1 : 0)); Thread.sleep(1500); }
                Unit.read(c, g, on != null);
            } catch (Exception e) {
                App.log("! Widget: " + e);
                draw(c, false);
                if (on != null) App.ui.post(() -> android.widget.Toast.makeText(c, "The dehumidifier did not answer. Is the phone on home Wi-Fi?", android.widget.Toast.LENGTH_LONG).show());
            } finally { busy = false; if (r != null) r.finish(); }
        }).start();
    }
}
