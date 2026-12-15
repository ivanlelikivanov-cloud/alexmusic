# -*- coding: utf-8 -*-
import json, ssl, urllib.request, urllib.parse, re, sys
sys.path.insert(0, r"F:\projekt\alexmusic")

ctx = ssl.create_default_context()
H = {
    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36",
    "Origin": "https://www.youtube.com",
    "Referer": "https://www.youtube.com/",
    "Content-Type": "application/json",
}
KEY = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"
VID = "t9YNQYywfy4"


def get(url, headers=H):
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, context=ctx, timeout=25) as r:
        return r.read().decode("utf-8", "replace")


def post(url, data):
    req = urllib.request.Request(url, data=json.dumps(data).encode(), headers=H)
    try:
        with urllib.request.urlopen(req, context=ctx, timeout=25) as r:
            return json.loads(r.read().decode("utf-8", "replace"))
    except urllib.error.HTTPError as e:
        return {"_http_error": e.code, "_body": e.read().decode("utf-8", "replace")[:300]}


html = get("https://www.youtube.com/watch?v=" + VID)
print("html len", len(html))
m = re.search(r"ytInitialPlayerResponse\s*=\s*", html)
print("marker found:", bool(m), "pos:", m.end() if m else None)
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
        raw = html[start:end]
        print("raw len", len(raw))
        try:
            cand = json.loads(raw)
            print("parsed ok, keys:", sorted(cand.keys())[:15])
            sd = cand.get("streamingData", {}) or {}
            print("formats:", len(sd.get("formats", []) or []), "adaptive:", len(sd.get("adaptiveFormats", []) or []))
            vd = cand.get("videoDetails", {}) or {}
            print("lengthSeconds:", vd.get("lengthSeconds"), "title:", vd.get("title"))
            for f in (sd.get("formats", []) or [])[:5]:
                print("   itag", f.get("itag"), f.get("mimeType"), f.get("bitrate") or f.get("averageBitrate"))
        except Exception as e:
            print("JSON parse EXC:", e)
            print("tail:", raw[-200:])
