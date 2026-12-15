# -*- coding: utf-8 -*-
import urllib.request, json, ssl, importlib.util, traceback

spec = importlib.util.spec_from_file_location("yv", "yandex_vk_proxy.py")
yv = importlib.util.module_from_spec(spec)
spec.loader.exec_module(yv)
p = yv.Proxy()

vid = "4D7u5KF7SP8"
client = {"clientName": "ANDROID_VR", "clientVersion": "1.60.50", "hl": "ru", "gl": "RU",
          "androidSdkVersion": 30, "osName": "Android", "osVersion": "11"}
body = json.dumps({
    "context": {"client": client},
    "videoId": vid,
    "contentCheckOk": True,
    "racyCheckOk": True,
})
text = p._post("https://www.youtube.com/youtubei/v1/player?key=" + yv.YT_KEY, body, yv.YT_HEADERS)
root = json.loads(text)

print("=== root keys ===")
print(list(root.keys()))

print("\n=== streamingData keys ===")
sd = root.get("streamingData", {}) or {}
print(list(sd.keys()))

print("\n=== formats count ===")
print("formats:", len(sd.get("formats", []) or []))
print("adaptiveFormats:", len(sd.get("adaptiveFormats", []) or []))

print("\n=== first format structure ===")
fmts = sd.get("formats", []) or []
if fmts:
    print(json.dumps(fmts[0], ensure_ascii=False, indent=2)[:800])

print("\n=== first adaptive format structure ===")
adap = sd.get("adaptiveFormats", []) or []
if adap:
    print(json.dumps(adap[0], ensure_ascii=False, indent=2)[:800])

print("\n=== _yt_player_formats ===")
fmts = p._yt_player_formats(root)
print("count:", len(fmts))
if fmts:
    for f in fmts[:3]:
        print("  ", json.dumps(f, ensure_ascii=False)[:200])
