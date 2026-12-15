# -*- coding: utf-8 -*-
import sys, json, re, ssl, urllib.request
sys.path.insert(0, r"F:\projekt\alexmusic")
import yandex_vk_proxy as p

px = p.Proxy()
VID = "t9YNQYywfy4"

html = px._get("https://www.youtube.com/watch?v=" + VID, p.DESKTOP_HEADERS)
print("html len", len(html))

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

raw = html[start:end]
cand = json.loads(raw)
sd = cand.get("streamingData", {}) or {}
print("streamingData keys:", sorted(sd.keys()))
print("raw slice around streamingData:")
i = raw.find('"streamingData"')
print(raw[i:i + 1200])

print("=== googlevideo urls in html ===")
for u in re.findall(r"https://[^\"\\ ]+googlevideo[^\"\\ ]+", html)[:5]:
    print(u[:160])

print("=== itag 251 occurrences ===")
for mm in re.finditer(r"\"itag\":251", html):
    print(html[mm.start() - 200: mm.start() + 600].replace("\\n", " ")[:800])
    print("---")
    break

print("=== player clients ===")
for c in [
    {"clientName": "WEB", "clientVersion": "2.20241203.01.00", "hl": "ru", "gl": "RU"},
    {"clientName": "ANDROID_VR", "clientVersion": "1.60.50", "hl": "ru", "gl": "RU", "androidSdkVersion": 30, "osName": "Android", "osVersion": "11"},
    {"clientName": "MWEB", "clientVersion": "2.20241203.01.00", "hl": "ru", "gl": "RU"},
]:
    body = json.dumps({"context": {"client": c}, "videoId": VID, "contentCheckOk": True, "racyCheckOk": True})
    text = px._post("https://www.youtube.com/youtubei/v1/player?key=" + p.YT_KEY, body, p.YT_HEADERS)
    try:
        root = json.loads(text)
    except Exception as e:
        print(c["clientName"], "parse exc", e, text[:200])
        continue
    sd2 = root.get("streamingData", {}) or {}
    ar = sd2.get("adaptiveFormats", []) or []
    fmts = sd2.get("formats", []) or []
    print(c["clientName"], "| status=", (root.get("playabilityStatus") or {}).get("status"),
          "| sd keys=", sorted(sd2.keys()), "| formats=", len(fmts), "| adaptive=", len(ar))
    for f in ar[:3]:
        print("    itag", f.get("itag"), f.get("mimeType"), "url?", bool(f.get("url")), "cipher?", bool(f.get("signatureCipher")))
