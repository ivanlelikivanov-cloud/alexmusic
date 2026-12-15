# -*- coding: utf-8 -*-
import sys, json, re, ssl, urllib.request
sys.path.insert(0, r"F:\projekt\alexmusic")
import yandex_vk_proxy as p

px = p.Proxy()
VID = "t9YNQYywfy4"

html = px._get("https://www.youtube.com/watch?v=" + VID, p.DESKTOP_HEADERS)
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
print("streamingData keys:", sorted(sd.keys()))
for key in ("formats", "adaptiveFormats"):
    arr = sd.get(key, []) or []
    print("===", key, len(arr))
    for f in arr[:6]:
        print("  itag", f.get("itag"), "| mime", repr(f.get("mimeType")), "| bitrate", f.get("bitrate") or f.get("averageBitrate"),
              "| hasUrl", bool(f.get("url")), "| hasCipher", bool(f.get("signatureCipher")))
        print("     url:", (f.get("url") or "")[:110])

print("=== player_formats() ===")
fmts = px._yt_player_formats(cand)
print("len:", len(fmts))
for f in fmts[:6]:
    print("  ", f.get("itag"), f.get("mime"), f.get("bitrate"), (f.get("url") or "")[:90])

print("=== videoDetails ===")
vd = cand.get("videoDetails", {}) or {}
print({k: vd.get(k) for k in ("videoId", "title", "author", "lengthSeconds")})
print("playability:", (cand.get("playabilityStatus") or {}).get("status"))
