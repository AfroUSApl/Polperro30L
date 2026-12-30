package com.afrousapl.polperro30l;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.PowerManager;

import org.json.JSONObject;

/**
 * The timer behind the Timer button: one switch, on or off, after 1 to 24 hours. This phone sends the command.
 * The dehumidifier can't do it itself: it stores a timer sent over Wi-Fi but never runs it, and its panel timer is not on the network.
 */
public class PhoneTimer extends BroadcastReceiver {
    private static final String RING = "com.afrousapl.polperro30l.TIMER";
    private static final int NOTE = 4;
    private static final long MINUTE = 60_000L, GIVE_UP = 60 * MINUTE;

    static long at(Context c) { return Unit.prefs(c).getLong("timer_at", 0); }
    static boolean on(Context c) { return Unit.prefs(c).getBoolean("timer_on", false); }
    /** For the page: when, in seconds, and what it does. Empty when no timer is set. */
    static String state(Context c) { return at(c) == 0 ? "" : "{\"at\":" + at(c) / 1000 + ",\"on\":" + on(c) + "}"; }

    static synchronized void set(Context c, int minutes, boolean on) {
        if (minutes < 1 || minutes > 24 * 60 || !Unit.known(c)) return;
        long at = System.currentTimeMillis() + minutes * MINUTE;
        Unit.prefs(c).edit().putLong("timer_at", at).putBoolean("timer_on", on).remove("timer_told").apply();
        c.getSystemService(NotificationManager.class).cancel(NOTE);
        App.log("Timer: turn " + word(on) + " in " + minutes + " min");
        plan(c, at);
    }
    static synchronized void clear(Context c, String why) {
        if (at(c) == 0) return;
        App.log("Timer: " + why);
        Unit.prefs(c).edit().remove("timer_at").remove("timer_on").remove("timer_told").apply();
        c.getSystemService(AlarmManager.class).cancel(ring(c));
        c.getSystemService(NotificationManager.class).cancel(NOTE);
    }
    /** After each reading: when the dehumidifier already is what the timer wants, there is nothing left to do. */
    static void seen(Context c, JSONObject v) {
        if (at(c) != 0 && v.has("Pow") && (v.optInt("Pow") == 1) == on(c)) clear(c, "done, the dehumidifier is " + word(on(c)));
    }

    private static String word(boolean on) { return on ? "on" : "off"; }
    private static PendingIntent ring(Context c) {
        return PendingIntent.getBroadcast(c, 40, new Intent(c, PhoneTimer.class).setAction(RING), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private static void plan(Context c, long when) {
        AlarmManager m = c.getSystemService(AlarmManager.class);
        try {
            if (Build.VERSION.SDK_INT < 31 || m.canScheduleExactAlarms()) {
                // Like an alarm clock: Android then keeps to the minute, also when the phone sleeps.
                m.setAlarmClock(new AlarmManager.AlarmClockInfo(when, PendingIntent.getActivity(c, 41, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE)), ring(c));
                return;
            }
        } catch (SecurityException e) { App.log("! Timer: " + e); }
        m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, ring(c));
    }

    @Override public void onReceive(Context c, Intent i) {
        long at = at(c);
        if (at == 0) return;
        if (!RING.equals(i.getAction())) {      // the phone restarted or the app was updated: Android has forgotten the alarm
            App.log("Timer: planned again");
            plan(c, Math.max(at, System.currentTimeMillis() + 20_000));
            return;
        }
        if (System.currentTimeMillis() < at - 5_000) { plan(c, at); return; }
        PowerManager.WakeLock awake = c.getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "polperro30l:timer");
        awake.acquire(MINUTE);
        PendingResult r = goAsync();
        boolean on = on(c);
        new Thread(() -> {
            try {
                Gree g = Unit.connect(c);
                if ((g.status("Pow").optInt("Pow") == 1) != on) { App.log("Timer: turn " + word(on)); g.command(new JSONObject().put("Pow", on ? 1 : 0)); Thread.sleep(2000); }
                Unit.read(c, g, false);         // clears the timer when it worked
                if (at(c) == at) later(c, at, on);
            } catch (Exception e) {
                App.log("! Timer: " + e);
                if (at(c) == at) later(c, at, on);
            } finally {
                if (awake.isHeld()) awake.release();
                if (r != null) r.finish();
            }
        }).start();
    }
    /** No success, probably because the phone is not at home. Tries again for an hour. */
    private static synchronized void later(Context c, long at, boolean on) {
        long now = System.currentTimeMillis(), late = now - at;
        if (late > GIVE_UP) {
            clear(c, "given up");
            Unit.show(c, NOTE, "Timer didn't work", "The dehumidifier could not be turned " + word(on) + ". This phone could not reach it on home Wi-Fi.");
            return;
        }
        SharedPreferences p = Unit.prefs(c);
        if (!p.getBoolean("timer_told", false)) {
            p.edit().putBoolean("timer_told", true).apply();
            Unit.show(c, NOTE, "Timer: can't reach the dehumidifier", "It is not turned " + word(on) + " yet. This phone needs home Wi-Fi. The app keeps trying for an hour.");
        }
        plan(c, now + (late < 3 * MINUTE ? 1 : 5) * MINUTE);
    }
}
