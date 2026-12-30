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

import java.util.concurrent.atomic.AtomicBoolean;

/** The Home screen widgets. This class is the 3x1 one, and also draws and works for the other sizes. */
public class PowerWidget extends AppWidgetProvider {
    public static class Button extends PowerWidget {}
    public static class Humidity extends PowerWidget {}
    public static class Small extends PowerWidget {}
    public static class Target extends PowerWidget {}
    public static class Modes extends PowerWidget {}
    public static class Panel extends PowerWidget {}
    private static final Class<?>[] KINDS = {PowerWidget.class, Button.class, Humidity.class, Small.class, Target.class, Modes.class, Panel.class};
    private static final int[] LAYOUTS = {R.layout.widget, R.layout.w_button, R.layout.w_humidity, R.layout.w_small, R.layout.w_target, R.layout.w_modes, R.layout.w_panel};
    private static final int[] MODES = {2, 5, 9}, MODE_IDS = {R.id.m_dehu, R.id.m_dry, R.id.m_pure};
    private static final String[] MODE_NAMES = {"Dehumidify", "Dry clothes", "Purify"};

    private static final String TAP = "com.afrousapl.polperro30l.POWER", READ = "com.afrousapl.polperro30l.READ", MODE = "com.afrousapl.polperro30l.MODE", STEP = "com.afrousapl.polperro30l.STEP";
    private static final long OLD = 45 * 60_000L;
    private static final AtomicBoolean busy = new AtomicBoolean(), stepping = new AtomicBoolean();
    /** The target the user is tapping towards, as the unit's code, or 0. */
    private static volatile int want;
    private static volatile long wantAt;

    private static int[] ids(Context c, Class<?> kind) { return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, kind)); }
    static boolean used(Context c) { for (Class<?> k : KINDS) if (ids(c, k).length > 0) return true; return false; }
    /** Which widgets are on the Home screen, for a report. */
    static String list(Context c) {
        StringBuilder s = new StringBuilder();
        for (Class<?> k : KINDS) if (ids(c, k).length > 0) s.append(s.length() > 0 ? ", " : "").append(k == PowerWidget.class ? "Standard" : k.getSimpleName());
        return s.length() > 0 ? s.toString() : "no";
    }

    static void draw(Context c, boolean working) {
        for (int i = 0; i < KINDS.length; i++) if (ids(c, KINDS[i]).length > 0) AppWidgetManager.getInstance(c).updateAppWidget(new ComponentName(c, KINDS[i]), view(c, i, working));
    }
    /** One method for every size: Android skips the parts that a layout doesn't have. */
    private static RemoteViews view(Context c, int kind, boolean working) {
        RemoteViews w = new RemoteViews(c.getPackageName(), LAYOUTS[kind]);
        JSONObject v = Unit.last(c);
        long at = Unit.prefs(c).getLong("at", 0);
        boolean known = Unit.known(c), on = v != null && v.optInt("Pow") == 1, full = v != null && v.optInt("DwatFul") > 0, old = System.currentTimeMillis() - at > OLD;
        int hum = v == null ? 0 : v.optInt("DwatSen"), mode = v == null ? 0 : v.optInt("Dmod");
        String percent = hum > 0 ? hum + "%" : "–", time = android.text.format.DateFormat.getTimeFormat(c).format(new java.util.Date(at)), name = on ? "On" : "Off";
        boolean narrow = kind != 0 && KINDS[kind] != Panel.class;
        if (on && KINDS[kind] == Panel.class) for (int i = 0; i < MODES.length; i++) if (MODES[i] == mode) name = MODE_NAMES[i];
        String state = v == null ? known ? narrow ? "Tap" : "Tap for a reading" : narrow ? "Set up" : "Set up in the app"
                : working ? "Switching…" : full ? narrow ? "Tank full" : "Tank full · " + time : name + " · " + time;
        int bright = old ? 0xFF8A979E : 0xFFFFFFFF, soft = full ? 0xFFFFD166 : 0xFFAEBAC1;
        w.setTextViewText(R.id.w_hum, KINDS[kind] == Button.class && (full || working) ? working ? "…" : "Full" : percent);
        w.setTextViewText(R.id.w_state, state);
        w.setTextColor(R.id.w_hum, KINDS[kind] == Button.class && full ? soft : bright);
        w.setTextColor(R.id.w_state, soft);
        boolean lit = on && !old;
        w.setInt(R.id.w_pow, "setBackgroundResource", lit ? R.drawable.w_on : R.drawable.w_off);
        w.setInt(R.id.w_pow, "setColorFilter", lit ? 0xFFFFFFFF : 0xFF9FB2B8);
        w.setImageViewResource(R.id.w_btn, lit ? R.drawable.p_on : R.drawable.p_off);
        w.setContentDescription(R.id.w_pow, on ? "Turn off" : "Turn on");
        w.setContentDescription(R.id.w_btn, on ? "Turn off" : "Turn on");
        w.setViewVisibility(R.id.w_pow, known ? View.VISIBLE : View.GONE);

        int f = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open = PendingIntent.getActivity(c, 1, new Intent(c, MainActivity.class), f);
        w.setOnClickPendingIntent(R.id.w_left, open);
        // The tap carries what the button shows, so it never does the opposite of what the user saw.
        PendingIntent power = !known ? open : PendingIntent.getBroadcast(c, 2, new Intent(c, PowerWidget.class).setAction(v == null || old ? READ : TAP).putExtra("on", !on), f);
        w.setOnClickPendingIntent(R.id.w_pow, power);
        w.setOnClickPendingIntent(R.id.w_btn, power);

        // As on the unit itself, modes and target work only while it is on and the tank is in place. Otherwise these buttons open the app.
        boolean ready = known && lit && !full;
        for (int i = 0; i < MODES.length; i++) {
            boolean now = ready && mode == MODES[i];
            w.setInt(MODE_IDS[i], "setBackgroundResource", now ? R.drawable.c_on : R.drawable.c_off);
            w.setInt(MODE_IDS[i], "setColorFilter", now ? 0xFFFFFFFF : ready ? 0xFFAEBAC1 : 0xFF4A565D);
            w.setContentDescription(MODE_IDS[i], MODE_NAMES[i] + (now ? ", on" : ""));
            w.setOnClickPendingIntent(MODE_IDS[i], !ready ? open : PendingIntent.getBroadcast(c, 10 + i, new Intent(c, PowerWidget.class).setAction(MODE).putExtra("mode", MODES[i]), f));
        }
        boolean free = ready && mode == 2;
        int goal = want > 0 ? want : v == null ? 0 : v.optInt("Dwet");
        w.setTextViewText(R.id.w_goal, mode == 5 ? "50%" : mode == 9 || goal < 3 ? "–" : 15 + 5 * goal + "%");
        w.setTextColor(R.id.w_goal, free ? 0xFFFFFFFF : 0xFF8A979E);
        w.setTextViewText(R.id.w_now, v == null ? known ? "Tap" : "Set up" : full ? "Tank full" : on ? "now " + percent : "Off");
        w.setTextColor(R.id.w_now, soft);
        for (int d = -1; d <= 1; d += 2) {
            int id = d < 0 ? R.id.w_minus : R.id.w_plus;
            w.setInt(id, "setColorFilter", free ? 0xFFFFFFFF : 0xFF4A565D);
            w.setOnClickPendingIntent(id, !free ? open : PendingIntent.getBroadcast(c, 20 + d, new Intent(c, PowerWidget.class).setAction(STEP).putExtra("by", d), f));
        }
        return w;
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { draw(c, false); Watch.plan(c); if (System.currentTimeMillis() - Unit.prefs(c).getLong("at", 0) > 60_000) work(c, null, 0); }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, android.os.Bundle o) { draw(c, false); }
    @Override public void onDisabled(Context c) { Watch.plan(c); }
    @Override public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (TAP.equals(a)) work(c, "Pow", i.getBooleanExtra("on", false) ? 1 : 0);
        else if (MODE.equals(a)) work(c, "Dmod", i.getIntExtra("mode", 2));
        else if (STEP.equals(a)) step(c, i.getIntExtra("by", 0));
        else if (READ.equals(a)) work(c, null, 0);
        else super.onReceive(c, i);
    }

    /** Sends one value when there is one, then reads the real state. */
    private void work(Context c, String key, int value) {
        if (!Unit.known(c) || !busy.compareAndSet(false, true)) return;
        if (key != null) draw(c, true);
        PendingResult r = goAsync();
        new Thread(() -> {
            try {
                Gree g = Unit.connect(c);
                if (key != null) { App.log("Widget: " + key + "=" + value); g.command(new JSONObject().put(key, value)); Thread.sleep(1500); }
                Unit.read(c, g, key != null);
            } catch (Exception e) { failed(c, e, key != null); }
            finally { busy.set(false); if (r != null) r.finish(); }
        }).start();
    }
    /** Moves the target by 5%. Waits for the last tap, so several taps give one command and one beep. */
    private void step(Context c, int by) {
        JSONObject v = Unit.last(c);
        if (v == null || !Unit.known(c)) return;
        want = Math.max(3, Math.min(13, (want > 0 ? want : v.optInt("Dwet")) + by));
        wantAt = android.os.SystemClock.elapsedRealtime();
        draw(c, false);
        if (!stepping.compareAndSet(false, true)) return;
        // No goAsync here: Android would hold back the next taps until this one is done.
        new Thread(() -> {
            try {
                Gree g = Unit.connect(c);
                int sent;
                do {
                    while (android.os.SystemClock.elapsedRealtime() - wantAt < 900) Thread.sleep(100);
                    sent = want;
                    App.log("Widget: Dwet=" + sent);
                    g.command(new JSONObject().put("Dwet", sent));
                    Thread.sleep(700);
                } while (want != sent);
                want = 0;
                Unit.read(c, g, true);
            } catch (Exception e) { want = 0; failed(c, e, true); }
            finally { stepping.set(false); }
        }).start();
    }
    private static void failed(Context c, Exception e, boolean tell) {
        App.log("! Widget: " + e);
        draw(c, false);
        if (tell) App.ui.post(() -> android.widget.Toast.makeText(c, "The dehumidifier did not answer. Is the phone on home Wi-Fi?", android.widget.Toast.LENGTH_LONG).show());
    }
}
