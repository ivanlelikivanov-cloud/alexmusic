# -*- coding: utf-8 -*-
import urllib.request, urllib.error, json, ssl, importlib.util, traceback

spec = importlib.util.spec_from_file_location("yv", "yandex_vk_proxy.py")
yv = importlib.util.module_from_spec(spec)
spec.loader.exec_module(yv)
p = yv.Proxy()

print("=== Yandex search: структура ===")
for stype in ("track", "album", "artist"):
    d = p.yandex_request("/search", {
        "text": "дафт панк", "type": stype, "page": 0, "noclear": "true",
        "with-tracks": "1", "lr": 213, "lang": "ru",
    })
    r = d.get("result", {})
    print("---", stype, "---")
    print("  result keys:", list(r.keys())[:20])
    for key in ("tracks", "albums", "artists", "searchResults", "mosaics", "best"):
        v = r.get(key)
        if v is None:
            continue
        if isinstance(v, list):
            print("  %s: list len=%d" % (key, len(v)))
            if v:
                print("     first keys:", list(v[0].keys())[:20] if isinstance(v[0], dict) else v[0])
        elif isinstance(v, dict):
            print("  %s: dict keys=%s" % (key, list(v.keys())[:20]))
            for k2, v2 in v.items():
                if isinstance(v2, list):
                    print("     %s: list len=%d" % (k2, len(v2)))
                    if v2 and isinstance(v2[0], dict):
                        print("        first keys:", list(v2[0].keys())[:20])
    print()

print("=== Яндекс чарт: структура ===")
d = p.yandex_request("/landing3/chart")
chart = d.get("result", {}).get("chart", {})
print("chart keys:", list(chart.keys()))
print("tracks:", len(chart.get("tracks", [])))
print()

print("=== YouTube: реальные результаты поиска ===")
res = p.yt_search("daft punk get lucky", limit=8)
if isinstance(res, dict):
    print("ERROR:", res)
else:
    for t in res:
        print(" ", t.get("id"), "|", t.get("title"), "|", t.get("artist"), "|", t.get("duration"))
print()

print("=== YouTube: поток по видео ID ===")
for vid in ["4D7u5KF7SP8", "HCfPhZQz2CE"]:
    info = p.yt_track_stream(vid)
    print(vid, "->", json.dumps(info, ensure_ascii=False)[:400])
print()

print("=== YouTube: сырой ответ плеера ===")
body = json.dumps({
    "context": {"client": {"clientName": "WEB_REMIX", "clientVersion": "1.20250101.00.00", "hl": "ru", "gl": "RU"}},
    "videoId": "4D7u5KF7SP8",
    "contentCheckOk": True,
    "racyCheckOk": True,
})
text = p._post("https://music.youtube.com/youtubei/v1/player?key=" + yv.YT_KEY, body, yv.YT_HEADERS)
try:
    root = json.loads(text)
    ps = root.get("playabilityStatus", {})
    print("playabilityStatus:", ps.get("status"), ps.get("reason"))
    sd = root.get("streamingData", {}) or {}
    print("streamingData keys:", list(sd.keys()))
    print("formats:", len(sd.get("formats", []) or []))
    print("adaptiveFormats:", len(sd.get("adaptiveFormats", []) or []))
    for f in (sd.get("formats", []) or [])[:5]:
        print("   itag", f.get("itag"), f.get("mimeType", "")[:40], f.get("bitrate") or f.get("averageBitrate"), (f.get("url") or "")[:70])
    for f in (sd.get("adaptiveFormats", []) or [])[:8]:
        print("   A itag", f.get("itag"), f.get("mimeType", "")[:40], f.get("bitrate") or f.get("averageBitrate"), (f.get("url") or "")[:70])
except Exception:
    traceback.print_exc()
    print(text[:800])
print()

print("=== VK: поиск через iTunes/Deezer ===")
res = p.vk_search_audio("дафт панк", limit=5)
for t in res:
    print(" ", t.get("source"), t.get("id"), "|", t.get("title"), "|", t.get("artist"), "|", (t.get("url") or "")[:60])
print()

print("=== Spotify: чарты ===")
res = p.spotify_trending()
print("trending:", len(res))
for t in res[:5]:
    print(" ", t.get("playlist"), t.get("id"), "|", t.get("title"), "|", (t.get("stream") or "")[:60])
