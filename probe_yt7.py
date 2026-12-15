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
print("serverAbrStreamingUrl:", sd.get("serverAbrStreamingUrl"))
print("expiresInSeconds:", sd.get("expiresInSeconds"))
print("formats:", len(sd.get("formats", []) or []))
for f in (sd.get("formats", []) or [])[:4]:
    print("  itag", f.get("itag"), "| keys", sorted(f.keys()))

ar = sd.get("adaptiveFormats", []) or []
audio = [f for f in ar if (f.get("mimeType") or "").startswith("audio/")]
print("audio count:", len(audio))
for f in audio:
    print("  itag", f.get("itag"), f.get("mimeType"), "contentLength", f.get("contentLength"),
          "approxDurationMs", f.get("approxDurationMs"), "initRange", f.get("initRange"),
          "indexRange", f.get("indexRange"))

print("=== try android vr player with params ===")
body = json.dumps({
    "context": {"client": {"clientName": "ANDROID_VR", "clientVersion": "1.60.50", "hl": "ru", "gl": "RU",
                            "androidSdkVersion": 30, "osName": "Android", "osVersion": "11"}},
    "videoId": VID,
    "contentCheckOk": True,
    "racyCheckOk": True,
})
text = px._post("https://www.youtube.com/youtubei/v1/player?key=" + p.YT_KEY, body, p.YT_HEADERS)
root = json.loads(text)
print("status:", (root.get("playabilityStatus") or {}).get("status"))
sd2 = root.get("streamingData", {}) or {}
print("serverAbr:", sd2.get("serverAbrStreamingUrl"))
print("formats:", len(sd2.get("formats", []) or []))
print("adaptive:", len(sd2.get("adaptiveFormats", []) or []))
for f in (sd2.get("adaptiveFormats", []) or [])[:4]:
    print("  itag", f.get("itag"), f.get("mimeType"), "url?", bool(f.get("url")),
          "cipher?", bool(f.get("signatureCipher")), "keys", sorted(f.keys()))
