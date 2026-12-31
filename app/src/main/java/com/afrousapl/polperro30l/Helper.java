package com.afrousapl.polperro30l;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Talks to the small schedule service (server/server.py) on the home network. */
final class Helper {
    /** "192.168.1.10" becomes "http://192.168.1.10:8097". Null when it is not an address. */
    static String address(String s) {
        String t = s.trim().replaceFirst("(?i)^http://", "").replaceFirst("/+$", "");
        if (!t.matches("[A-Za-z0-9][A-Za-z0-9.-]*(:\\d{1,5})?")) return null;
        return "http://" + (t.contains(":") ? t : t + ":8097");
    }
    /** The answer, with the status code on the first line. */
    static String call(String base, String method, String path, String body) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(base + path).openConnection();
        try {
            h.setRequestMethod(method);
            h.setConnectTimeout(4000); h.setReadTimeout(8000); h.setUseCaches(false); h.setInstanceFollowRedirects(false);
            h.setRequestProperty("X-Polperro30L", "1");
            if (!body.isEmpty()) {
                h.setDoOutput(true);
                h.setRequestProperty("Content-Type", "application/json");
                try (OutputStream o = h.getOutputStream()) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
            }
            int code = h.getResponseCode();
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            try (InputStream in = code < 400 ? h.getInputStream() : h.getErrorStream()) {
                byte[] b = new byte[8192];
                if (in != null) for (int n; (n = in.read(b)) > 0 && o.size() < 500_000; ) o.write(b, 0, n);
            }
            return code + "\n" + o.toString("UTF-8");
        } finally { h.disconnect(); }
    }
    private Helper() {}
}
