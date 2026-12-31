package com.afrousapl.polperro30l;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.IOException;

/** The saved dehumidifier: reads it, keeps the last values for the widget, and tells the user when it needs something. */
final class Unit {
    static final String[] READ = {"Pow", "Dmod", "Dwet", "DwatSen", "WdSpd", "DwatFul", "Dfltr", "AllErr", "TemSen", "Lig", "SwUpDn", "Health", "Quiet", "ChildLock", "PM2P5"};
    static final int TANK = 1, CARE = 2, TEST = 3;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("unit", Context.MODE_PRIVATE); }
    static boolean known(Context c) { return prefs(c).contains("mac"); }
    static Gree connect(Context c) {
        Gree g = new Gree();
        g.use(prefs(c).getString("ip", ""), prefs(c).getString("mac", ""));
        return g;
    }

    /** Reads the values. With quiet, the user has them on screen, so no new notification is shown. */
    static JSONObject read(Context c, Gree g, boolean quiet) throws IOException {
        JSONObject v = g.status(READ);
        note(v);
        prefs(c).edit().putString("last", v.toString()).putLong("at", System.currentTimeMillis()).apply();
        PowerWidget.draw(c, false);
        look(c, v, quiet);
        PhoneTimer.seen(c, v);
        return v;
    }
    private static final String[] TOLD = {"Pow", "Dmod", "Dwet", "WdSpd", "DwatFul", "Dfltr", "AllErr", "Lig", "SwUpDn", "Health", "Quiet", "ChildLock"};
    private static String told = "";
    /** Writes the settings to the log when they have changed. */
    private static synchronized void note(JSONObject v) {
        StringBuilder s = new StringBuilder("State:");
        for (String k : TOLD) s.append(' ').append(k).append('=').append(v.opt(k));
        if (!s.toString().equals(told)) { told = s.toString(); App.log(told); }
    }
    static JSONObject last(Context c) {
        try { return new JSONObject(prefs(c).getString("last", "")); } catch (Exception e) { return null; }
    }

    static boolean wants(Context c, String what) { return App.prefs(c).getBoolean("note_" + what, true); }
    static boolean allowed(Context c) { return android.os.Build.VERSION.SDK_INT < 24 || c.getSystemService(NotificationManager.class).areNotificationsEnabled(); }

    private static void look(Context c, JSONObject v, boolean quiet) {
        boolean tank = v.optInt("DwatFul") > 0, filter = v.optInt("Dfltr") > 0, fault = !tank && v.optInt("AllErr") > 0;
        tell(c, quiet, "tank", TANK, tank ? "tank" : "", "Water tank", "It is full or not in place. Empty it and put it back.");
        tell(c, quiet, "care", CARE, fault ? "fault" : filter ? "filter" : "", fault ? "Dehumidifier fault" : "Filter", fault ? "Check the code on its display." : "Time to clean the filter.");
    }
    /** Speaks once for each new problem, and takes the notification away when it is solved. */
    private static void tell(Context c, boolean quiet, String what, int id, String now, String title, String text) {
        SharedPreferences p = App.prefs(c);
        String before = p.getString("told_" + what, "");
        if (now.equals(before)) return;
        if (now.isEmpty()) c.getSystemService(NotificationManager.class).cancel(id);
        else if (!quiet && wants(c, what)) { if (!allowed(c)) return; show(c, id, title, text); }
        p.edit().putString("told_" + what, now).apply();
    }
    static void show(Context c, int id, String title, String text) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        if (!Old.ANDROID) m.createNotificationChannel(new NotificationChannel("needs", "Dehumidifier needs something", NotificationManager.IMPORTANCE_HIGH));
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Old.ANDROID ? new Notification.Builder(c).setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL) : new Notification.Builder(c, "needs");
        m.notify(id, b.setSmallIcon(R.drawable.ic_stat).setColor(0xFF0B7A6E).setContentTitle(title).setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build());
    }
    private Unit() {}
}
