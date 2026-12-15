# -*- coding: utf-8 -*-
import sys, json, re, subprocess, urllib.request
sys.path.insert(0, r"F:\projekt\alexmusic")
import yandex_vk_proxy as p

px = p.Proxy()
VID = "t9YNQYywfy4"

PIPED = [
    "https://pipedapi.kavin.rocks",
    "https://pipedapi.adminforge.de",
    "https://api.piped.private.coffee",
    "https://pipedapi.ducks.party",
    "https://piped-api.privacy.com.de",
    "https://pipedapi.reallyaweso.me",
    "https://pipedapi.orangenet.cc",
    "https://pipedapi.leptons.xyz",
    "https://pipedapi.drgns.space",
    "https://api.piped.yt",
]

print("=== piped instances ===")
working = []
for inst in PIPED:
    for attempt in range(2):
        try:
            raw = px._get(f"{inst}/streams/{VID}", timeout=15)
            try:
                d = json.loads(raw)
            except Exception as e:
                print(inst, "try", attempt, "NON-JSON:", str(e)[:50], "| head:", raw[:50].replace(chr(10), " "))
                continue
            fmts = d.get("audioStreams") or []
            print(inst, "| audioStreams:", len(fmts), "| dur:", d.get("duration"))
            if fmts:
                working.append((inst, d))
            break
        except Exception as e:
            print(inst, "try", attempt, "EXC", str(e)[:70])

print()
print("=== verify best stream url ===")
if working:
    inst, d = working[0]
    fmts = d.get("audioStreams") or []
    best = max(fmts, key=lambda f: f.get("bitrate") or 0)
    url = best.get("url")
    print("using", inst, "bitrate", best.get("bitrate"))
    req = urllib.request.Request(url, headers={
        "User-Agent": p.DESKTOP_HEADERS["User-Agent"],
        "Referer": "https://www.youtube.com/",
    })
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            data = r.read(4096)
            print("stream OK:", r.status, r.headers.get("Content-Type"), len(data), data[:8])
    except Exception as e:
        print("stream EXC:", str(e)[:100])

print()
print("=== serverAbrStreamingUrl ===")
html = px._get(f"https://www.youtube.com/watch?v={VID}", p.DESKTOP_HEADERS)
m = re.search(r"ytInitialPlayerResponse\s*=\s*", html)
start = m.end()
depth = 0
in_str = False
esc = False
end = -1
for k in range(start, len(html)):
    c = html[k]
    if in_str:
        if esc:
            esc = False
        elif c == "\\":
            esc = True
        elif c == '"':
            in_str = False
        continue
    if c == '"':
        in_str = True
    elif c == "{":
        depth += 1
    elif c == "}":
        depth -= 1
        if depth == 0:
            end = k + 1
            break
cand = json.loads(html[start:end])
sd = cand.get("streamingData", {}) or {}
abr = sd.get("serverAbrStreamingUrl")
print("abr present:", bool(abr))
if abr:
    for label, extra in [("plain", ""), ("range", "&range=0-"), ("rn", "&rn=1")]:
        u = abr + extra
        req = urllib.request.Request(u, headers={
            "User-Agent": p.DESKTOP_HEADERS["User-Agent"],
            "Referer": "https://www.youtube.com/",
        })
        try:
            with urllib.request.urlopen(req, timeout=30) as r:
                data = r.read(2048)
                print(label, "->", r.status, r.headers.get("Content-Type"), len(data), data[:8])
        except Exception as e:
            print(label, "-> EXC", str(e)[:80])

print()
print("=== videoplayback urls in html ===")
urls = re.findall(r"https://[^\"\\ ]+googlevideo\.com/videoplayback[^\"\\ ]*", html)
seen = set()
for u in urls:
    key = u.split("&")[0]
    if key in seen:
        continue
    seen.add(key)
    print(u[:200])
    if len(seen) >= 5:
        break

print()
print("=== yt-dlp availability ===")
try:
    out = subprocess.run([sys.executable, "-m", "yt_dlp", "--version"], capture_output=True, text=True, timeout=30)
    print("yt-dlp:", out.stdout.strip() or out.stderr.strip()[:100])
except Exception as e:
    print("yt-dlp EXC:", str(e)[:100])
