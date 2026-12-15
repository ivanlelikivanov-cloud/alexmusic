# -*- coding: utf-8 -*-
import sys, json, urllib.request, urllib.parse
sys.path.insert(0, r"F:\projekt\alexmusic")
import yandex_vk_proxy as p

px = p.Proxy()

vid = "t9YNQYywfy4"
print("=== yt_track_stream ===")
res = px.yt_track_stream(vid)
print(json.dumps(res, ensure_ascii=False)[:1200])

print("=== raw clients ===")
clients = [
    {"clientName": "ANDROID_VR", "clientVersion": "1.60.50", "hl": "ru", "gl": "RU",
     "androidSdkVersion": 30, "osName": "Android", "osVersion": "11"},
    {"clientName": "MWEB", "clientVersion": "2.20241203.01.00", "hl": "ru", "gl": "RU"},
]
for c in clients:
    body = json.dumps({"context": {"client": c}, "videoId": vid,
                       "contentCheckOk": True, "racyCheckOk": True})
    text = px._post("https://www.youtube.com/youtubei/v1/player?key=" + p.YT_KEY, body, p.YT_HEADERS)
    try:
        root = json.loads(text)
    except Exception as e:
        print(c["clientName"], "parse exc", e, text[:200])
        continue
    fmts = px._yt_player_formats(root)
    print(c["clientName"], "| status=", (root.get("playabilityStatus") or {}).get("status"),
          "| formats=", len(fmts))
    for f in fmts[:5]:
        print("    itag", f.get("itag"), f.get("mime"), f.get("bitrate"), (f.get("url") or "")[:80])

print("=== watch page parse ===")
html = px._get("https://www.youtube.com/watch?v=" + vid, p.DESKTOP_HEADERS)
print("html len", len(html))
import re
m = re.search(r"ytInitialPlayerResponse\s*=\s*", html)
print("marker:", bool(m))
if m:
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
    print("end:", end)
    if end > 0:
        cand = json.loads(html[start:end])
        fmts = px._yt_player_formats(cand)
        print("formats:", len(fmts))
        for f in fmts[:6]:
            print("    itag", f.get("itag"), f.get("mime"), f.get("bitrate"), (f.get("url") or "")[:90])
