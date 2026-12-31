package com.afrousapl.polperro30l;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * The local protocol of Gree Wi-Fi modules: encrypted JSON over UDP port 7000.
 * The two starting keys are the same in every module and publicly known. The unit then gives its own key.
 */
final class Gree {
    static final int PORT = 7000;
    private static final byte[][] START = {null, bytes("a3K8Bx%2r8Y7#xDh"), bytes("{yxAHAY_Lm6pbC/<")};
    private static final byte[] NONCE = {0x54, 0x40, 0x78, 0x44, 0x49, 0x67, 0x5a, 0x51, 0x6c, 0x5e, 0x63, 0x13};
    private static final byte[] AAD = bytes("qualcomm-test");

    private String host, mac;
    private int version;
    private byte[] key;          // kept in memory only

    private static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    /* ---- Encryption: version 1 is AES-ECB, version 2 is AES-GCM ---- */
    private static byte[] aes(int mode, int version, byte[] key, byte[] data) throws GeneralSecurityException {
        Cipher c = Cipher.getInstance(version == 1 ? "AES/ECB/NoPadding" : "AES/GCM/NoPadding");
        SecretKeySpec k = new SecretKeySpec(key, "AES");
        if (version == 1) c.init(mode, k);
        else { c.init(mode, k, new GCMParameterSpec(128, NONCE)); c.updateAAD(AAD); }
        return c.doFinal(data);
    }
    private static void seal(JSONObject envelope, int version, byte[] key, JSONObject pack) throws GeneralSecurityException, JSONException {
        byte[] d = bytes(pack.toString());
        if (version == 1) {
            int pad = 16 - d.length % 16, n = d.length;
            d = java.util.Arrays.copyOf(d, n + pad);
            java.util.Arrays.fill(d, n, n + pad, (byte) pad);
            envelope.put("pack", Base64.encodeToString(aes(Cipher.ENCRYPT_MODE, 1, key, d), Base64.NO_WRAP));
        } else {
            byte[] s = aes(Cipher.ENCRYPT_MODE, 2, key, d);
            int n = s.length - 16;
            envelope.put("pack", Base64.encodeToString(java.util.Arrays.copyOf(s, n), Base64.NO_WRAP));
            envelope.put("tag", Base64.encodeToString(java.util.Arrays.copyOfRange(s, n, s.length), Base64.NO_WRAP));
        }
    }
    /** Null for anything that is not a message for this key. */
    private static JSONObject open(JSONObject envelope, int version, byte[] key) {
        try {
            byte[] d = Base64.decode(envelope.getString("pack"), Base64.DEFAULT);
            if (version == 2) {
                byte[] t = Base64.decode(envelope.getString("tag"), Base64.DEFAULT);
                int n = d.length;
                d = java.util.Arrays.copyOf(d, n + t.length);
                System.arraycopy(t, 0, d, n, t.length);
            }
            String s = new String(aes(Cipher.DECRYPT_MODE, version, key, d), StandardCharsets.UTF_8);
            return new JSONObject(s.substring(0, s.lastIndexOf('}') + 1));
        } catch (Exception e) { return null; }
    }

    /* ---- Finding units ---- */
    /** Asks one address, or the whole home network when target is empty. Gives ip, mac and mid of each unit. */
    static JSONArray find(String target, int millis) throws IOException {
        Set<InetAddress> to = new LinkedHashSet<>();
        if (!target.isEmpty()) to.add(InetAddress.getByName(target));
        else {
            to.add(InetAddress.getByName("255.255.255.255"));
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces()))
                if (n.isUp() && !n.isLoopback()) for (InterfaceAddress a : n.getInterfaceAddresses()) if (a.getBroadcast() != null) to.add(a.getBroadcast());
        }
        Map<String, JSONObject> found = new LinkedHashMap<>();
        try (DatagramSocket s = new DatagramSocket()) {
            s.setBroadcast(true);
            byte[] ask = bytes("{\"t\":\"scan\"}");
            IOException failed = null;
            for (int round = 0; round < 2 && found.isEmpty(); round++) {
                int sent = 0;
                for (InetAddress a : to) try { s.send(new DatagramPacket(ask, ask.length, a, PORT)); sent++; } catch (IOException e) { failed = e; }
                if (sent == 0) throw failed;
                long end = System.nanoTime() + millis * 1_000_000L;
                for (Datagram d; (d = receive(s, end)) != null; ) {
                    JSONObject i = open(d.json, 1, START[1]);
                    if (i == null) i = open(d.json, 2, START[2]);
                    if (i == null) continue;
                    String m = plain(i.optString("mac", i.optString("cid")));
                    if (m.isEmpty()) continue;
                    try { found.put(m, new JSONObject().put("ip", d.from).put("mac", m).put("mid", i.optString("mid")).put("ver", i.optString("ver"))); } catch (JSONException e) { throw new IOException(e); }
                    if (!target.isEmpty()) break;
                }
            }
        }
        return new JSONArray(found.values());
    }
    private static String plain(String mac) { return mac.replaceAll("[:.-]", "").toLowerCase(java.util.Locale.ROOT); }

    private static final class Datagram { String from; JSONObject json; }
    /** The next JSON message, or null when the time is up. */
    private static Datagram receive(DatagramSocket s, long end) throws IOException {
        byte[] b = new byte[8192];
        while (true) {
            long left = (end - System.nanoTime()) / 1_000_000;
            if (left <= 0) return null;
            s.setSoTimeout((int) left);
            DatagramPacket p = new DatagramPacket(b, b.length);
            try { s.receive(p); } catch (SocketTimeoutException e) { return null; }
            Datagram d = new Datagram();
            d.from = p.getAddress().getHostAddress();
            try { d.json = new JSONObject(new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8)); } catch (JSONException e) { continue; }
            return d;
        }
    }

    /* ---- First setup: the module's own hotspot ---- */
    interface Prepare { void on(DatagramSocket s) throws IOException; }
    private static String quote(String s) { return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }    // some modules do not understand "\\/", so no JSONObject here
    /**
     * Gives the module the home Wi-Fi name and password. Unless force is set, only after a Gree module has answered at that address,
     * so the password does not go to anything else. Returns "sent" when the module confirmed, "maybe" when it was silent, "none" when no module answered.
     */
    static String join(String host, String ssid, String password, boolean force, Prepare prepare) throws IOException {
        InetAddress to = InetAddress.getByName(host);
        try (DatagramSocket s = new DatagramSocket()) {
            prepare.on(s);
            if (!force) {
                byte[] ask = bytes("{\"t\":\"scan\"}");
                boolean gree = false;
                for (int i = 0; i < 3 && !gree; i++) {
                    s.send(new DatagramPacket(ask, ask.length, to, PORT));
                    long end = System.nanoTime() + 1_500_000_000L;
                    for (Datagram d; !gree && (d = receive(s, end)) != null; ) gree = d.from.equals(to.getHostAddress()) && (open(d.json, 1, START[1]) != null || open(d.json, 2, START[2]) != null);
                }
                if (!gree) return "none";
            }
            byte[] b = bytes("{\"psw\":" + quote(password) + ",\"ssid\":" + quote(ssid) + ",\"t\":\"wlan\"}");
            for (int i = 0; i < 3; i++) {
                try {
                    s.send(new DatagramPacket(b, b.length, to, PORT));
                    long end = System.nanoTime() + 1_500_000_000L;
                    for (Datagram d; (d = receive(s, end)) != null; ) if (d.json.optString("t").equals("ret") && d.json.optInt("r") == 200) return "sent";
                } catch (IOException e) { if (i == 0) throw e; break; }      // the hotspot can vanish as soon as the module has the details
            }
            return "maybe";
        }
    }

    /* ---- Talking to one unit ---- */
    synchronized void use(String host, String mac) {
        if (host.equals(this.host) && plain(mac).equals(this.mac)) return;
        this.host = host; this.mac = plain(mac); key = null;
    }
    private JSONObject ask(int version, byte[] key, JSONObject pack, String want, int tries) throws IOException {
        try (DatagramSocket s = new DatagramSocket()) {
            InetAddress to = InetAddress.getByName(host);
            JSONObject e = new JSONObject().put("cid", "app").put("i", want.equals("bindok") ? 1 : 0).put("t", "pack").put("uid", 0).put("tcid", mac);
            seal(e, version, key, pack);
            byte[] b = bytes(e.toString());
            for (int i = 0; i < tries; i++) {
                s.send(new DatagramPacket(b, b.length, to, PORT));
                long end = System.nanoTime() + 2_000_000_000L;
                for (Datagram d; (d = receive(s, end)) != null; ) {
                    if (!d.from.equals(to.getHostAddress())) continue;
                    JSONObject r = open(d.json, version, key);
                    if (r != null && r.optString("t").equalsIgnoreCase(want)) return r;
                }
            }
            return null;
        } catch (JSONException | GeneralSecurityException e) { throw new IOException(e); }
    }
    private void bind() throws IOException {
        if (host == null) throw new IOException("no address");
        try {
            for (int v : new int[]{1, 2, 1, 2}) {
                JSONObject r = ask(v, START[v], new JSONObject().put("mac", mac).put("t", "bind").put("uid", 0), "bindok", 1);
                if (r != null && r.optString("key").length() == 16) { version = v; key = bytes(r.getString("key")); App.log("Connected, encryption V" + v); return; }
            }
        } catch (JSONException e) { throw new IOException(e); }
        throw new IOException("no answer");
    }
    /** One request and its answer. When the unit is silent, asks once more with a new key: it may have restarted. */
    private JSONObject session(JSONObject pack, String want) throws IOException {
        boolean fresh = key == null;
        if (fresh) bind();
        JSONObject r = ask(version, key, pack, want, 2);
        if (r == null && !fresh) { key = null; bind(); r = ask(version, key, pack, want, 1); }
        if (r == null) { key = null; throw new IOException("no answer"); }
        return r;
    }
    /** Reads values. Names the unit does not know are left out. */
    synchronized JSONObject status(String... names) throws IOException {
        try {
            JSONObject r = session(new JSONObject().put("cols", new JSONArray(java.util.Arrays.asList(names))).put("mac", mac).put("t", "status"), "dat"), out = new JSONObject();
            JSONArray n = r.optJSONArray("cols"), v = r.optJSONArray("dat");
            if (n == null || v == null || n.length() != v.length() || n.length() == 0) throw new IOException("bad answer");
            for (int i = 0; i < n.length(); i++) out.put(n.getString(i), v.get(i));
            return out;
        } catch (JSONException e) { throw new IOException(e); }
    }
    /** Sends new values in one command, so the unit beeps once. */
    synchronized void command(JSONObject values) throws IOException {
        try {
            JSONArray n = new JSONArray(), v = new JSONArray();
            for (java.util.Iterator<String> i = values.keys(); i.hasNext(); ) { String k = i.next(); n.put(k); v.put(values.getInt(k)); }
            JSONObject r = session(new JSONObject().put("mac", mac).put("opt", n).put("p", v).put("t", "cmd"), "res");
            if (r.optInt("r", 200) != 200) throw new IOException("refused");
        } catch (JSONException e) { throw new IOException(e); }
    }
}
