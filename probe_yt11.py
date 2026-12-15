# -*- coding: utf-8 -*-
import sys, json
sys.path.insert(0, r"F:\projekt\alexmusic")
import yandex_vk_proxy as p

px = p.Proxy()
VID = "t9YNQYywfy4"

print("=== individual piped instances ===")
for inst in p.Proxy.PIPED_INSTANCES:
    try:
        d = json.loads(px._get(f"{inst}/streams/{VID}", timeout=15))
        fmts = d.get("audioStreams") or []
        print(inst, "| audioStreams:", len(fmts), "| dur:", d.get("duration"))
        for f in fmts[:2]:
            print("   ", f.get("bitrate"), (f.get("url") or "")[:90])
    except Exception as e:
        print(inst, "EXC", str(e)[:90])

print()
print("=== _yt_piped_stream ===")
res = px._yt_piped_stream(VID)
print(json.dumps(res, ensure_ascii=False, indent=1)[:1200])

print()
print("=== yt_track_stream ===")
res2 = px.yt_track_stream(VID)
print(json.dumps(res2, ensure_ascii=False, indent=1)[:1200])
