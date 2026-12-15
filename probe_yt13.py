# -*- coding: utf-8 -*-
import json, urllib.request

UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"
VID = "t9YNQYywfy4"

def get(url, timeout=15):
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read().decode("utf-8", "replace")

print("=== piped instances list ===")
try:
    raw = get("https://piped-instances.kavin.rocks/")
    arr = json.loads(raw)
    ok = []
    for it in arr:
        api = it.get("api_url") or ""
        if api:
            ok.append(api)
    print("count:", len(ok))
    for a in ok[:12]:
        print("  ", a)
    print("--- probing ---")
    for a in ok[:12]:
        try:
            d = json.loads(get(a + "/streams/" + VID, timeout=12))
            fm = d.get("audioStreams") or []
            print(a, "-> audio", len(fm), "dur", d.get("duration"), "err", d.get("error"))
        except Exception as e:
            print(a, "EXC", str(e)[:70])
except Exception as e:
    print("piped list EXC", str(e)[:120])
