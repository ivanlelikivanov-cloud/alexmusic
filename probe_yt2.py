# -*- coding: utf-8 -*-
import json, ssl, urllib.request, urllib.parse, re, concurrent.futures

ctx = ssl.create_default_context()
H = {
    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36",
    "Origin": "https://www.youtube.com",
    "Referer": "https://www.youtube.com/",
    "Content-Type": "application/json",
}
KEY = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"
VID = "t9YNQYywfy4"


def post(url, data, headers=H):
    req = urllib.request.Request(url, data=json.dumps(data).encode(), headers=headers)
    with urllib.request.urlopen(req, context=ctx, timeout=25) as r:
        return json.loads(r.read().decode("utf-8", "replace"))


def get(url, headers=H):
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, context=ctx, timeout=25) as r:
        return r.read().decode("utf-8", "replace")


clients = [
    {"clientName": "ANDROID_VR", "clientVersion": "1.60.50", "hl": "ru", "gl": "RU", "androidSdkVersion": 30, "osName": "Android", "osVersion": "11"},
    {"clientName": "ANDROID", "clientVersion": "19.09.37", "hl": "ru", "gl": "RU", "androidSdkVersion": 30, "osName": "Android", "osVersion": "11"},
    {"clientName": "IOS", "clientVersion": "19.09.3", "hl": "ru", "gl": "RU", "deviceMake": "Apple", "deviceModel": "iPhone14,3", "osName": "iPhone", "osVersion": "17.1.1.21B91"},
    {"clientName": "TVHTML5_SIMPLY_EMBEDDED_PLAYER", "clientVersion": "2.0", "hl": "ru", "gl": "RU"},
    {"clientName": "WEB_EMBEDDED_PLAYER", "clientVersion": "1.20241203.01.00", "hl": "ru", "gl": "RU"},
    {"clientName": "MWEB", "clientVersion": "2.20241203.01.00", "hl": "ru", "gl": "RU"},
    {"clientName": "WEB_REMIX", "clientVersion": "1.20250101.00.00", "hl": "ru", "gl": "RU"},
]

print("=== youtubei player ===")
for c in clients:
    try:
        r = post("https://www.youtube.com/youtubei/v1/player?key=" + KEY, {
            "context": {"client": c},
            "videoId": VID,
            "contentCheckOk": True,
            "racyCheckOk": True,
        })
    except Exception as e:
        print(c["clientName"], "EXC", e)
        continue
    ps = r.get("playabilityStatus", {}) or {}
    sd = r.get("streamingData", {}) or {}
    fmts = sd.get("formats", []) or []
    adap = sd.get("adaptiveFormats", []) or []
    vd = r.get("videoDetails", {}) or {}
    print(c["clientName"], "| status=", ps.get("status"), "| reason=", ps.get("reason"),
          "| formats=", len(fmts), "| adaptive=", len(adap),
          "| lengthSeconds=", vd.get("lengthSeconds"), "| title=", (vd.get("title") or "")[:30])
    for f in (fmts + adap)[:4]:
        print("    itag", f.get("itag"), f.get("mimeType"), f.get("bitrate") or f.get("averageBitrate"))

print("=== watch page ===")
try:
    html = get("https://www.youtube.com/watch?v=" + VID)
    print("html len", len(html))
    m = re.search(r'"lengthSeconds":"(\d+)"', html)
    print("lengthSeconds regex:", m.group(1) if m else None)
    m2 = re.search(r'"approxDurationMs":"(\d+)"', html)
    print("approxDurationMs:", m2.group(1) if m2 else None)
    m3 = re.search(r'"url":"(https://[^"]+googlevideo[^"]+)"', html)
    print("googlevideo in html:", bool(m3))
except Exception as e:
    print("watch EXC", e)

print("=== piped/invidious ===")
instances = [
    "https://pipedapi.kavin.rocks",
    "https://pipedapi.adminforge.de",
    "https://api.piped.yt",
    "https://pipedapi.drgns.space",
    "https://invidious.nerdvpn.de",
    "https://yewtu.be",
    "https://inv.nadeko.net",
]
for inst in instances:
    try:
        d = json.loads(get(inst + "/streams/" + VID))
        fmts = d.get("audioStreams", []) or []
        print(inst, "| duration=", d.get("duration"), "| audioStreams=", len(fmts),
              "| title=", (d.get("title") or "")[:30])
        for f in fmts[:3]:
            print("    ", f.get("bitrate"), (f.get("url") or "")[:90])
    except Exception as e:
        print(inst, "EXC", str(e)[:120])
