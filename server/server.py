#!/usr/bin/env python3
"""Timer and schedules for the Polperro 30L app.

A small web service for a computer that is always on, such as TrueNAS. The app saves the
schedules here, and this switches the dehumidifier at the right time over the home network.
Plain Python, nothing to install. Settings: PORT (8097), DATA (/data), TZ (time zone).
"""
import base64
import json
import os
import re
import socket
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PORT = 7000
KEYS = {1: b"a3K8Bx%2r8Y7#xDh", 2: b"{yxAHAY_Lm6pbC/<"}  # public generic keys
NONCE = bytes.fromhex("5440784449675a516c5e6313")
AAD = b"qualcomm-test"
GRACE = 600        # seconds a late action may still run, e.g. after a restart or while the unit is silent
RETRY = 30


# ---- AES-128 in plain Python, so nothing has to be installed ----
def _xt(a):
    a <<= 1
    return (a ^ 0x11B) if a & 0x100 else a


def _mul(a, b):
    r = 0
    while b:
        if b & 1:
            r ^= a
        a, b = _xt(a), b >> 1
    return r


def _sbox():
    box = [0x63] * 256
    for x in range(1, 256):
        inv = next(y for y in range(1, 256) if _mul(x, y) == 1)
        s = inv
        for i in range(1, 5):
            s ^= ((inv << i) | (inv >> (8 - i))) & 0xFF
        box[x] = s ^ 0x63
    return box


SBOX = _sbox()
INV = [0] * 256
for _i, _v in enumerate(SBOX):
    INV[_v] = _i


class AES:
    def __init__(self, key):
        if len(key) != 16:
            raise ValueError("unexpected key length %d" % len(key))
        w = [list(key[i:i + 4]) for i in range(0, 16, 4)]
        rcon = 1
        for i in range(4, 44):
            t = list(w[i - 1])
            if i % 4 == 0:
                t = [SBOX[b] for b in t[1:] + t[:1]]
                t[0] ^= rcon
                rcon = _xt(rcon)
            w.append([a ^ b for a, b in zip(w[i - 4], t)])
        self.rk = [sum(w[i:i + 4], []) for i in range(0, 44, 4)]

    @staticmethod
    def _mix(s, m):
        out = []
        for c in range(0, 16, 4):
            for r in range(4):
                v = 0
                for k in range(4):
                    v ^= _mul(s[c + k], m[(k - r) % 4])
                out.append(v)
        return out

    def enc(self, block):
        s = [a ^ b for a, b in zip(block, self.rk[0])]
        for n in range(1, 11):
            s = [SBOX[s[(i + 4 * (i % 4)) % 16]] for i in range(16)]
            if n < 10:
                s = self._mix(s, (2, 3, 1, 1))
            s = [a ^ b for a, b in zip(s, self.rk[n])]
        return bytes(s)

    def dec(self, block):
        s = [a ^ b for a, b in zip(block, self.rk[10])]
        for n in range(9, -1, -1):
            s = [INV[s[(i - 4 * (i % 4)) % 16]] for i in range(16)]
            s = [a ^ b for a, b in zip(s, self.rk[n])]
            if n:
                s = self._mix(s, (14, 11, 13, 9))
        return bytes(s)


def _blocks(data):
    return [data[i:i + 16] for i in range(0, len(data), 16)]


def ecb_encrypt(key, data):
    pad = 16 - len(data) % 16
    aes = AES(key)
    return b"".join(aes.enc(b) for b in _blocks(data + bytes([pad]) * pad))


def ecb_decrypt(key, data):
    if len(data) % 16:
        raise ValueError("bad length")
    aes = AES(key)
    return b"".join(aes.dec(b) for b in _blocks(data))


def _ctr(aes, data):
    out = b""
    for n, block in enumerate(_blocks(data)):
        stream = aes.enc(NONCE + (n + 2).to_bytes(4, "big"))
        out += bytes(a ^ b for a, b in zip(block, stream))
    return out


def _tag(aes, cipher):
    h = int.from_bytes(aes.enc(bytes(16)), "big")
    y = 0
    padded = AAD + bytes(-len(AAD) % 16) + cipher + bytes(-len(cipher) % 16)
    padded += (len(AAD) * 8).to_bytes(8, "big") + (len(cipher) * 8).to_bytes(8, "big")
    for block in _blocks(padded):
        x, v, z = y ^ int.from_bytes(block, "big"), h, 0
        for bit in range(127, -1, -1):
            if (x >> bit) & 1:
                z ^= v
            v = (v >> 1) ^ (0xE1 << 120) if v & 1 else v >> 1
        y = z
    first = aes.enc(NONCE + b"\0\0\0\1")
    return bytes(a ^ b for a, b in zip(y.to_bytes(16, "big"), first))


# ---- the dehumidifier ----
def seal(ver, key, obj):
    data = json.dumps(obj, separators=(",", ":")).encode()
    if ver == 1:
        return {"pack": base64.b64encode(ecb_encrypt(key, data)).decode()}
    aes = AES(key)
    cipher = _ctr(aes, data)
    return {"pack": base64.b64encode(cipher).decode(),
            "tag": base64.b64encode(_tag(aes, cipher)).decode()}


def unseal(ver, key, env):
    data = base64.b64decode(env["pack"])
    if ver == 1:
        plain = ecb_decrypt(key, data)
    else:
        aes = AES(key)
        if _tag(aes, data) != base64.b64decode(env["tag"]):
            raise ValueError("wrong tag")
        plain = _ctr(aes, data)
    return json.loads(plain[:plain.rindex(b"}") + 1].decode())


class Silent(Exception):
    pass


class Unit:
    def __init__(self, ip, mac):
        self.ip, self.mac = ip, mac
        self.ver = self.key = None

    def ask(self, ver, key, obj, want, tries=2):
        env = {"cid": "app", "i": 1 if want == "bindok" else 0, "t": "pack", "uid": 0, "tcid": self.mac}
        env.update(seal(ver, key, obj))
        data = json.dumps(env, separators=(",", ":")).encode()
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
            for _ in range(tries):
                s.sendto(data, (self.ip, PORT))
                end = time.monotonic() + 2
                while (left := end - time.monotonic()) > 0:
                    s.settimeout(left)
                    try:
                        reply, addr = s.recvfrom(8192)
                        reply = unseal(ver, key, json.loads(reply.decode()))
                    except socket.timeout:
                        break
                    except (OSError, ValueError, KeyError, TypeError):
                        continue
                    if addr[0] == self.ip and str(reply.get("t", "")).lower() == want:
                        return reply
        return None

    def bind(self):
        for ver in (1, 2, 1, 2):
            r = self.ask(ver, KEYS[ver], {"mac": self.mac, "t": "bind", "uid": 0}, "bindok", 1)
            if r and len(str(r.get("key", ""))) == 16:
                self.ver, self.key = ver, r["key"].encode()
                return
        raise Silent("no answer from the dehumidifier")

    def session(self, obj, want):
        if not self.key:
            self.bind()
        r = self.ask(self.ver, self.key, obj, want)
        if not r:
            self.key = None
            raise Silent("no answer from the dehumidifier")
        return r

    def status(self, *cols):
        r = self.session({"cols": list(cols), "mac": self.mac, "t": "status"}, "dat")
        return dict(zip(r.get("cols") or [], r.get("dat") or []))

    def command(self, values):
        self.session({"mac": self.mac, "opt": list(values), "p": list(values.values()), "t": "cmd"}, "res")


def switch(unit, act):
    """Does one action and checks it. Raises Silent when it did not work."""
    if not act["on"]:
        unit.command({"Pow": 0})
    else:
        mode, first = act.get("mode"), {}
        if mode:
            first["Dmod"] = mode
        if act.get("target") and mode not in (5, 9):
            first["Dwet"] = (act["target"] - 15) // 5
        first["Pow"] = 1                     # power last: it starts with the settings it got
        unit.command(first)
        if act.get("fan") is not None and mode != 5:
            time.sleep(1.5)                  # a new mode sets the fan itself a moment later
            unit.command({"WdSpd": act["fan"]})
    time.sleep(2)
    now = unit.status("Pow", "DwatFul")
    if now.get("Pow") != (1 if act["on"] else 0):
        raise Silent("the dehumidifier did not switch")
    return "on, but the water tank is full" if act["on"] and now.get("DwatFul") else "done"


# ---- what is saved ----
class Bad(ValueError):
    pass


def whole(v, allowed):
    if type(v) is not int or v not in allowed:
        raise Bad("bad value")
    return v


def clean_action(o):
    if type(o.get("on")) is not bool:
        raise Bad("bad value")
    act = {"on": o["on"]}
    if act["on"]:
        for name, allowed in (("mode", (2, 5, 9)), ("target", range(30, 81, 5)), ("fan", (0, 1, 3, 5))):
            if o.get(name) is not None:
                act[name] = whole(o[name], allowed)
    return act


def due_at(hhmm, now):
    """Today's moment for HH:MM on the local clock."""
    t = time.localtime(now)
    return time.mktime((t.tm_year, t.tm_mon, t.tm_mday, int(hhmm[:2]), int(hhmm[3:]), 0, 0, 0, -1))


def day(now):
    return time.strftime("%Y-%m-%d", time.localtime(now))


class Store:
    def __init__(self, folder):
        self.path = os.path.join(folder, "polperro30l.json")
        self.lock = threading.RLock()
        self.data = {"unit": None, "plans": [], "timer": None, "log": [], "next": 1}
        if os.path.exists(self.path):
            with open(self.path, encoding="utf-8") as f:
                self.data.update(json.load(f))
        self.save()                          # stops at once if the folder can't be written

    def save(self):
        tmp = self.path + ".new"
        with open(tmp, "w", encoding="utf-8") as f:
            json.dump(self.data, f, indent=1)
            f.flush()
            os.fsync(f.fileno())
        os.replace(tmp, self.path)

    def log(self, text, ok):
        print(time.strftime("%F %T"), "" if ok else "!", text, flush=True)
        self.data["log"] = ([{"at": int(time.time()), "text": text, "ok": ok}] + self.data["log"])[:20]

    def state(self):
        with self.lock:
            now = time.time()
            return {"app": "polperro30l", "now": time.strftime("%H:%M", time.localtime(now)), "at": int(now),
                    "zone": time.strftime("%Z", time.localtime(now)), **{k: self.data[k] for k in ("unit", "plans", "timer", "log")}}

    def set_unit(self, o):
        ip, mac = str(o.get("ip", "")), re.sub("[:.-]", "", str(o.get("mac", ""))).lower()
        if not re.fullmatch(r"(\d{1,3}\.){3}\d{1,3}", ip) or not re.fullmatch("[0-9a-f]{12}", mac):
            raise Bad("bad address")
        with self.lock:
            if self.data["unit"] != {"ip": ip, "mac": mac}:
                self.data["unit"] = {"ip": ip, "mac": mac}
                self.save()

    def set_plan(self, o):
        at, days = str(o.get("time", "")), o.get("days")
        if not re.fullmatch(r"([01]\d|2[0-3]):[0-5]\d", at) or not isinstance(days, list) or not days:
            raise Bad("bad time or days")
        plan = {"time": at, "days": sorted({whole(d, range(7)) for d in days}), "enabled": o.get("enabled") is not False, **clean_action(o)}
        with self.lock:
            now = time.time()
            plan["last"] = day(now) if due_at(at, now) <= now else ""      # a time that has passed starts tomorrow
            if o.get("id") is None:
                if len(self.data["plans"]) >= 30:
                    raise Bad("too many schedules")
                plan["id"] = self.data["next"]
                self.data["next"] += 1
                self.data["plans"].append(plan)
            else:
                i = next((i for i, p in enumerate(self.data["plans"]) if p["id"] == o["id"]), None)
                if i is None:
                    raise Bad("this schedule is gone")
                plan["id"] = o["id"]
                self.data["plans"][i] = plan
            self.save()

    def drop_plan(self, ident):
        with self.lock:
            self.data["plans"] = [p for p in self.data["plans"] if p["id"] != ident]
            self.save()

    def set_timer(self, o):
        minutes = whole(o.get("minutes"), range(1, 24 * 60 + 1))
        with self.lock:
            self.data["timer"] = {"at": int(time.time()) + minutes * 60, **clean_action(o)}
            self.save()

    def drop_timer(self):
        with self.lock:
            self.data["timer"] = None
            self.save()


class Clock:
    """Finds what is due and does it. One action at a time."""

    def __init__(self, store, run=switch):
        self.store, self.run = store, run
        self.wait = {}                       # what failed -> when to try again
        self.unit = None

    def due(self, now):
        with self.store.lock:
            d, today = self.store.data, day(now)
            jobs = []
            t = d["timer"]
            if t and t["at"] <= now:
                jobs.append((t["at"], "timer", None, dict(t)))
            for p in d["plans"]:
                at = due_at(p["time"], now)
                if p["enabled"] and time.localtime(now).tm_wday in [(x - 1) % 7 for x in p["days"]] and p["last"] != today and at <= now:
                    jobs.append((at, "plan", p["id"], dict(p)))
            return sorted(jobs, key=lambda j: j[0])

    def finish(self, kind, ident, job, now):
        """Marks it done, unless it was changed in the meantime."""
        d = self.store.data
        if kind == "timer":
            if d["timer"] and d["timer"]["at"] == job["at"]:
                d["timer"] = None
        for p in d["plans"]:
            if kind == "plan" and p["id"] == ident and p["time"] == job["time"]:
                p["last"] = day(now)

    def tick(self, now=None):
        now = time.time() if now is None else now
        for at, kind, ident, job in self.due(now):
            key = (kind, ident, at)
            if self.wait.get(key, 0) > now:
                continue
            what = ("Timer" if kind == "timer" else "Schedule " + job["time"]) + (": turn on" if job["on"] else ": turn off")
            late, error, note = now - at > GRACE, None, ""
            with self.store.lock:
                u = self.store.data["unit"]
            if late:
                error = "missed, too late to run"
            elif not u:
                error = "no dehumidifier set"
            else:
                if not self.unit or (self.unit.ip, self.unit.mac) != (u["ip"], u["mac"]):
                    self.unit = Unit(u["ip"], u["mac"])
                try:
                    note = self.run(self.unit, job)
                except (Silent, OSError) as e:
                    error = str(e)
                    if now - at + RETRY <= GRACE:
                        self.wait[key] = now + RETRY
                        print(time.strftime("%F %T"), "!", what, "-", error + ", trying again", flush=True)
                        continue
            self.wait.pop(key, None)
            with self.store.lock:
                self.finish(kind, ident, job, now)
                self.store.log(what + " - " + (error or note), error is None)
                self.store.save()


# ---- web service ----
def handler(store):
    class Web(BaseHTTPRequestHandler):
        timeout = 15

        def log_message(self, *a):
            pass

        def send(self, code, obj):
            b = json.dumps(obj).encode()
            self.send_response(code)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(b)))
            self.end_headers()
            self.wfile.write(b)

        def handle_any(self):
            if self.path == "/health" and self.command == "GET":
                return self.send(200, {"ok": True})
            # A web page in a browser can't add this header without permission, so other sites can't use this service.
            if self.headers.get("X-Polperro30L") != "1":
                return self.send(403, {"error": "Use the Polperro 30L app"})
            try:
                n = int(self.headers.get("Content-Length") or 0)
                if not 0 <= n <= 10000:
                    raise Bad("too big")
                o = json.loads(self.rfile.read(n) or b"{}")
                if not isinstance(o, dict):
                    raise Bad("bad request")
                m = re.fullmatch(r"/api/plan/(\d{1,9})", self.path)
                job = {("GET", "/api/state"): lambda: None, ("PUT", "/api/unit"): lambda: store.set_unit(o),
                       ("PUT", "/api/plan"): lambda: store.set_plan(o), ("PUT", "/api/timer"): lambda: store.set_timer(o),
                       ("DELETE", "/api/timer"): store.drop_timer}.get((self.command, self.path))
                if m and self.command == "DELETE":
                    job = lambda: store.drop_plan(int(m[1]))
                if not job:
                    return self.send(404, {"error": "not found"})
                job()
                self.send(200, store.state())
            except (Bad, ValueError) as e:
                self.send(400, {"error": str(e) if isinstance(e, Bad) else "bad request"})

        do_GET = do_PUT = do_DELETE = handle_any
    return Web


def main():
    store = Store(os.environ.get("DATA", "/data"))
    port = int(os.environ.get("PORT", "8097"))
    web = ThreadingHTTPServer(("", port), handler(store))
    threading.Thread(target=web.serve_forever, daemon=True).start()
    print(time.strftime("%F %T %Z"), "ready on port", port, flush=True)
    clock = Clock(store)
    while True:
        try:
            clock.tick()
        except Exception as e:               # keep the other schedules going
            print("!", repr(e), flush=True)
        time.sleep(2)


if __name__ == "__main__":
    main()
