# -*- coding: utf-8 -*-
import urllib.request, json, ssl, importlib.util, traceback

spec = importlib.util.spec_from_file_location("yv", "yandex_vk_proxy.py")
yv = importlib.util.module_from_spec(spec)
spec.loader.exec_module(yv)
p = yv.Proxy()

vid = "4D7u5KF7SP8"
clients = [
    {"clientName": "ANDROID_VR", "clientVersion": "1.60.50", "hl": "ru", "gl": "RU",
     "androidSdkVersion": 30, "osName": "Android", "osVersion": "11"},
    {"clientName": "WEB_REMIX", "clientVersion": "1.20250101.00.00", "hl": "ru", "gl": "RU"},
    {"clientName": "MWEB", "clientVersion": "2.20250101.00.00", "hl": "ru", "gl": "RU"},
]
for client in clients:
    body = json.dumps({
        "context": {"client": client},
        "videoId": vid,
        "contentCheckOk": True,
        "racyCheckOk": True,
    })
    text = p._post("https://www.youtube.com/youtubei/v1/player?key=" + yv.YT_KEY, body, yv.YT_HEADERS)
    print("=== client", client["clientName"], "raw len", len(text))
    try:
        root = json.loads(text)
    except Exception:
        print("parse fail:", text[:300])
        continue
    ps = root.get("playabilityStatus", {}) or {}
    sd = root.get("streamingData", {}) or {}
    fmts = (sd.get("formats") or []) + (sd.get("adaptiveFormats") or [])
    print("  status:", ps.get("status"), "| reason:", (ps.get("reason") or "")[:60], "| formats:", len(fmts))
    if fmts:
        for f in fmts[:4]:
            print("   itag", f.get("itag"), (f.get("mimeType") or "")[:40], f.get("bitrate") or f.get("averageBitrate"), (f.get("url") or "")[:70])
        break

print()
print("=== yt_track_stream ===")
print(json.dumps(p.yt_track_stream(vid), ensure_ascii=False)[:600])

print()
print("=== _yt_player_formats ===")
body = json.dumps({
    "context": {"client": clients[0]},
    "videoId": vid,
    "contentCheckOk": True,
    "racyCheckOk": True,
})
root = json.loads(p._post("https://www.youtube.com/youtubei/v1/player?key=" + yv.YT_KEY, body, yv.YT_HEADERS))
fmts = p._yt_player_formats(root)
print("count:", len(fmts))
for f in fmts[:6]:
    print("  ", json.dumps(f, ensure_ascii=False)[:200])
