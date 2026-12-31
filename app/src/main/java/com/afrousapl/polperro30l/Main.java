package com.afrousapl.polperro30l;

import android.app.Application;

/** Runs before anything else, also when only the widget or a background check starts the app. */
public class Main extends Application {
    @Override public void onCreate() {
        super.onCreate();
        AppLog.init(this);
        Old.certificates(this);
        Thread.UncaughtExceptionHandler before = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try { AppLog.crash(android.util.Log.getStackTraceString(e)); } catch (Throwable ignored) {}
            if (before != null) before.uncaughtException(t, e);
        });
    }
}
