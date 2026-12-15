# -*- coding: utf-8 -*-
import json, urllib.request, urllib.parse, ssl, re

ctx = ssl.create_default_context()
H = {
    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36",
    "Origin": "https://www.youtube.com",
    "Referer": "https://www.youtube.com/",
    "Content-Type": "application/json",
}
KEY = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"


def post(url, data):
    req = urllib.request.Request(url, data=json.dumps(data).encode(), headers=H)
    with urllib.request.urlopen(req, context=ctx, timeout=30) as r:
        return json.loads(r.read().decode("utf-8", "replace"))


q = urllib.parse.urlencode({"q": "бас", "limit": 5})
d = json.loads(urllib.request.urlopen("http://192.168.31.105:8485/yt/search?" + q, timeout=30).read())
tracks = d.get("tracks", [])
print("proxy tracks:", len(tracks))
for t in tracks[:3]:
    print(" ", t["id"], "|", t["title"][:30], "| dur=", repr(t.get("duration")), "| artist=", repr(t.get("artist")))

root = post("https://music.youtube.com/youtubei/v1/search?key=" + KEY, {
    "context": {"client": {"clientName": "WEB_REMIX", "clientVersion": "1.20250101.00.00", "hl": "ru", "gl": "RU"}},
    "query": "бас",
})
tabs = root.get("contents", {}).get("tabbedSearchResultsRenderer", {}).get("tabs", [])
secs = []
for tab in tabs:
    slr = tab.get("tabRenderer", {}).get("content", {}).get("sectionListRenderer", {})
    secs.extend(slr.get("contents", []) or [])
print("sections:", len(secs))
shown = 0
for sec in secs:
    items = []
    if "itemSectionRenderer" in sec:
        items = sec["itemSectionRenderer"].get("contents", [])
    shelf = sec.get("musicCardShelfRenderer")
    if shelf:
        items.extend(shelf.get("contents", []))
    for item in items:
        msr = item.get("musicResponsiveListItemRenderer")
        if not msr:
            continue
        shown += 1
        if shown > 2:
            break
        print("=== msr", shown, "keys:", sorted(msr.keys()))
        for i, col in enumerate(msr.get("flexColumns", [])):
            runs = col.get("musicResponsiveListItemFlexColumnRenderer", {}).get("text", {}).get("runs", [])
            print("  col", i, [r.get("text") for r in runs])
        print("  lengthText:", msr.get("lengthText"))
        if shown > 2:
            break

vid = tracks[0]["id"] if tracks else "t9YNQYywfy4"
print("=== player", vid)
for client in [
    {"clientName": "ANDROID_VR", "clientVersion": "1.60.50", "hl": "ru", "gl": "RU", "androidSdkVersion": 30, "osName": "Android", "osVersion": "11"},
    {"clientName": "WEB_REMIX", "clientVersion": "1.20250101.00.00", "hl": "ru", "gl": "RU"},
    {"clientName": "ANDROID", "clientVersion": "19.09.37", "hl": "ru", "gl": "RU", "androidSdkVersion": 30, "osName": "Android", "osVersion": "11"},
]:
    r = post("https://www.youtube.com/youtubei/v1/player?key=" + KEY, {
        "context": {"client": client},
        "videoId": vid,
        "contentCheckOk": True,
        "racyCheckOk": True,
    })
    ps = r.get("playabilityStatus", {})
    sd = r.get("streamingData", {}) or {}
    fmts = sd.get("formats", []) or []
    adap = sd.get("adaptiveFormats", []) or []
    print(client["clientName"], "| status=", ps.get("status"), "| reason=", ps.get("reason"), "| formats=", len(fmts), "| adaptive=", len(adap))
    for f in (fmts + adap)[:6]:
        print("   itag", f.get("itag"), f.get("mimeType"), "bitrate", f.get("bitrate") or f.get("averageBitrate"))
