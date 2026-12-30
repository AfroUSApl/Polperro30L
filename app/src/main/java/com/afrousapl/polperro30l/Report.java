package com.afrousapl.polperro30l;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Collection;
import java.util.List;
import java.util.regex.Pattern;

/** Makes the log safe to send to the developer, and sends it. Only when somebody presses Send. */
final class Report {
    /** The developer's form. The address can only add an answer, it cannot read any. */
    static final String FORM = "https://docs.google.com/forms/d/e/1FAIpQLSdsmKtWlhlq7SlhsAbv4GFS4CIfUJOZs2z_XD_CR2tXJPwGPQ/formResponse", FIELD = "entry.507247760";
    /** A form refuses very long answers. If a report is refused, a shorter one is tried, with the newest part of the log. */
    static final int[] SIZES = {20_000, 9_000, 4_000};
    private static final String[][] RULES = {
            {"(?i)\\b(?:content|file|https?)://\\S+", "(link)"},
            {"(?i)\\b(?:[0-9a-f]{2}[:-]){5}[0-9a-f]{2}\\b", "(device)"}, {"(?i)\\b(?=[0-9a-f]*[0-9])[0-9a-f]{12}\\b", "(device)"},
            {"\\b\\d{1,3}(?:\\.\\d{1,3}){3}\\b", "(address)"}, {"(?i)(?<![\\w.:])(?:[0-9a-f]{0,4}:){1,7}:[0-9a-f:]*(?:%\\w+)?", "(address)"}, {"(?i)(?<![\\w.:])(?:[0-9a-f]{1,4}:){4,}[0-9a-f]{1,4}(?:%\\w+)?", "(address)"},
            {"/(?:data|storage|sdcard|mnt)/\\S+", "(file)"}};
    private static final Pattern[] FIND = new Pattern[RULES.length];
    static { for (int i = 0; i < FIND.length; i++) FIND[i] = Pattern.compile(RULES[i][0]); }

    private static final Pattern TIMED = Pattern.compile("\\d\\d/\\d\\d \\d\\d:\\d\\d:\\d\\d  .*");

    /** @param hide things to take out wherever they appear: the name of the home server and of the phone */
    static String clean(List<String> log, Collection<String> hide) {
        StringBuilder out = new StringBuilder();
        String first = null, same = null, last = "";
        int times = 0;
        for (String l : log) {
            boolean timed = TIMED.matcher(l).matches();
            String at = timed ? l.substring(0, 14) : "", m = line(timed ? l.substring(16) : l, hide);
            if (timed && m.equals(same)) { times++; last = at; continue; }     // the same line many times in a row is written once
            add(out, first, times, last);
            first = (timed ? at + "  " : "") + m; same = timed ? m : null; times = 1;
        }
        add(out, first, times, last);
        return out.toString();
    }
    private static void add(StringBuilder out, String line, int times, String last) {
        if (line != null) out.append(line).append(times > 1 ? "  (" + times + " times, last " + last + ")" : "").append('\n');
    }
    static String line(String m, Collection<String> hide) {
        for (int i = 0; i < FIND.length; i++) m = FIND[i].matcher(m).replaceAll(RULES[i][1]);
        for (String h : hide) if (h != null && h.length() > 2) m = m.replace(h, "(name)");
        return m;
    }
    /** The beginning, and as much of the end of the log as fits. */
    static String fit(String head, String log, int most) {
        String h = plain(head), l = plain(log);
        int room = Math.max(0, most - h.length() - 4);
        if (l.length() > room) { int from = l.indexOf('\n', l.length() - room); l = "…\n" + (from < 0 ? "" : l.substring(from + 1)); }
        return h + "\n\n" + l;
    }
    /** Without control characters and halves of a symbol, which a form does not take. */
    private static String plain(String s) { return s.replaceAll("[\\p{Cntrl}&&[^\n\t]]|\\p{Cs}|[\\uFFFE\\uFFFF]", ""); }

    /** The form's answer: 200 is accepted, 0 is no answer. */
    static int send(String head, String log) {
        int answer = 0, before = 0;
        try {
            for (int most : SIZES) {
                String text = fit(head, log, most);
                if (text.length() == before) continue;
                before = text.length();
                answer = post(FORM, FIELD, text);
                App.log((answer == 200 ? "" : "! ") + "Report of " + text.length() + " characters, the form answered " + answer);
                if (answer != 400 && answer != 413 && answer < 500) break;
            }
        } catch (Exception e) { App.log("! Report: " + e); return 0; }
        return answer;
    }
    static int post(String form, String field, String text) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(form).openConnection();
        h.setConnectTimeout(15_000); h.setReadTimeout(30_000); h.setInstanceFollowRedirects(false);   // a closed form, or one that wants a sign-in, sends us elsewhere
        try {
            byte[] b = (field + "=" + URLEncoder.encode(text, "UTF-8")).getBytes("US-ASCII");
            h.setRequestMethod("POST"); h.setDoOutput(true); h.setRequestProperty("Content-Type", "application/x-www-form-urlencoded"); h.setFixedLengthStreamingMode(b.length);
            try (OutputStream o = h.getOutputStream()) { o.write(b); }
            return h.getResponseCode();
        } finally { h.disconnect(); }
    }
    private Report() {}
}
