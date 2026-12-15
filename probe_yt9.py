# -*- coding: utf-8 -*-
import sys, json, re, urllib.request
sys.path.insert(0, r"F:\projekt\alexmusic")
import yandex_vk_proxy as p

px = p.Proxy()
VID = "t9YNQYywfy4"

html = px._get(f"https://www.youtube.com/watch?v={VID}", p.DESKTOP_HEADERS)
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
abr = sd.get("serverAbrStreamingUrl")
print("abr full:", abr)
print()


def head(url):
    req = urllib.request.Request(url, headers={
        "User-Agent": p.DESKTOP_HEADERS["User-Agent"],
        "Referer": "https://www.youtube.com/",
    })
    with urllib.request.urlopen(req, timeout=30) as r:
        data = r.read(4096)
        return r.headers.get("Content-Type"), len(data), data[:12]


try:
    print("abr as-is:", head(abr))
except Exception as e:
    print("abr as-is EXC", e)

for itag in (251, 140, 249, 139):
    url = abr + ("&" if "?" in abr else "?") + f"itag={itag}"
    try:
        print(f"abr itag={itag}:", head(url))
    except Exception as e:
        print(f"abr itag={itag} EXC", e)

urls = re.findall(r"https://[^\"\\ ]+googlevideo\.com/videoplayback[^\"\\ ]*", html)
print("videoplayback urls:", len(urls))
seen = set()
for u in urls:
    key = u.split("&")[0]
    if key in seen:
        continue
    seen.add(key)
    print(u[:220])
    if len(seen) >= 6:
        break
