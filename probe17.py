# -*- coding: utf-8 -*-
import urllib.request, json, ssl, importlib.util, traceback

spec = importlib.util.spec_from_file_location("yv", "yandex_vk_proxy.py")
yv = importlib.util.module_from_spec(spec)
spec.loader.exec_module(yv)
p = yv.Proxy()

print("=== YT_HEADERS ===")
print(json.dumps(yv.YT_HEADERS, ensure_ascii=False, indent=2))

print("=== _post raw ===")
body = json.dumps({
    "context": {"client": {"clientName": "ANDROID_VR", "clientVersion": "1.60.50", "hl": "ru", "gl": "RU",
                            "androidSdkVersion": 30, "osName": "Android", "osVersion": "11"}},
    "videoId": "4D7u5KF7SP8",
    "contentCheckOk": True,
    "racyCheckOk": True,
})
text = p._post("https://www.youtube.com/youtubei/v1/player?key=" + yv.YT_KEY, body, yv.YT_HEADERS)
print("len:", len(text))
print("head:", text[:300])
try:
    root = json.loads(text)
    ps = root.get("playabilityStatus", {})
    sd = root.get("streamingData", {}) or {}
    print("status:", ps.get("status"), ps.get("reason"))
    print("formats:", len(sd.get("formats", []) or []), "adaptive:", len(sd.get("adaptiveFormats", []) or []))
except Exception:
    traceback.print_exc()

print("=== yt_track_stream ===")
info = p.yt_track_stream("4D7u5KF7SP8")
print(json.dumps(info, ensure_ascii=False)[:500])

print("=== _yt_player_formats ===")
fmts = p._yt_player_formats(root)
print("count:", len(fmts))
for f in fmts[:5]:
    print("  ", f)
