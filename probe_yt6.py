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
        elif c == "\\\\":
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
ar = sd.get("adaptiveFormats", []) or []
print("total adaptive:", len(ar))
for i, f in enumerate(ar):
    print(i, "itag", f.get("itag"), "| mime", f.get("mimeType"), "| keys", sorted(f.keys()))

print("=== audio-ish full dump ===")
for f in ar:
    if f.get("itag") in (251, 140, 249, 139, 325, 328, 141):
        print(json.dumps(f, ensure_ascii=False)[:1500])
        print("---")
