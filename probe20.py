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

for i in range(4):
    print(f"--- attempt {i} ---")
    for client in clients:
        body = json.dumps({
            "context": {"client": client},
            "videoId": vid,
            "contentCheckOk": True,
            "racyCheckOk": True,
        })
        try:
            text = p._post(f"https://www.youtube.com/youtubei/v1/player?key={yv.YT_KEY}", body, yv.YT_HEADERS)
        except Exception as e:
            print("  _post EXC", client["clientName"], e)
            continue
        try:
            root = json.loads(text)
        except Exception:
            print("  parse fail", client["clientName"], text[:120])
            continue
        ps = root.get("playabilityStatus", {}) or {}
        sd = root.get("streamingData", {}) or {}
        nf = len(sd.get("formats", []) or [])
        na = len(sd.get("adaptiveFormats", []) or [])
        fmts = p._yt_player_formats(root)
        print(f"  {client['clientName']:12} status={ps.get('status')} reason={(ps.get('reason') or '')[:40]!r} formats={nf} adaptive={na} picked={len(fmts)}")
    print()

print("=== yt_track_stream x3 ===")
for i in range(3):
    r = p.yt_track_stream(vid)
    print(i, json.dumps(r, ensure_ascii=False)[:220])
