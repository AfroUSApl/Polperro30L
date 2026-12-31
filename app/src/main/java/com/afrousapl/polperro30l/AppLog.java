package com.afrousapl.polperro30l;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;

/** Log kept in memory and in a file, so it survives restarts and crashes. Used from any thread. */
final class AppLog {
    private static final int MAX_LINES = 3000;
    private static final long MAX_BYTES = 400_000;
    private static final ArrayDeque<String> lines = new ArrayDeque<>();
    private static File file;
    private static Writer out;

    static synchronized void init(Context c) {
        file = new File(c.getFilesDir(), "log.txt");
        if (file.exists()) try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) { for (String l; (l = r.readLine()) != null; ) keep(l); } catch (Exception ignored) {}
        if (file.length() > MAX_BYTES) rewrite(); else open();
    }
    static synchronized void add(String s) {
        String t = new SimpleDateFormat("dd/MM HH:mm:ss", Locale.UK).format(new Date()) + "  ";
        for (String l : s.split("\n")) {
            keep(t + l);
            try { if (out != null) { out.write(t + l + "\n"); out.flush(); } } catch (IOException ignored) {}
        }
        if (file != null && file.length() > MAX_BYTES) rewrite();
    }
    static void crash(String trace) { add("! APP CRASH\n" + trace.replaceAll("(?m)^", "! ")); }
    static synchronized List<String> all() { return new ArrayList<>(lines); }
    static synchronized void clear() { lines.clear(); rewrite(); }

    private static void keep(String l) { lines.add(l); if (lines.size() > MAX_LINES) lines.poll(); }
    private static void open() { try { out = new OutputStreamWriter(new FileOutputStream(file, true), StandardCharsets.UTF_8); } catch (IOException e) { out = null; } }
    private static void rewrite() {
        while (lines.size() > MAX_LINES / 2) lines.poll();
        try { if (out != null) out.close(); } catch (Exception ignored) {}
        try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) { for (String l : lines) w.write(l + "\n"); } catch (Exception ignored) {}
        open();
    }
    private AppLog() {}
}
