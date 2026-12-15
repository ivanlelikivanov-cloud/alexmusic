# -*- coding: utf-8 -*-
import urllib.request, urllib.error, json, sys

BASE = "http://localhost:8485"
URLS = [
    "/yandex/search?q=%D0%B7%D0%B5%D0%BC%D0%BB%D1%8F%D0%BD%D0%BA%D0%B0&limit=2",
    "/yandex/trending",
    "/vk/search?q=daft+punk&limit=2",
    "/vk/popular",
    "/yt/search?q=daft+punk&limit=2",
    "/spotify/search?q=daft+punk&limit=2",
    "/spotify/trending",
    "/spotify/playlist/37i9dQZF1DXcBWIGoYBM5M",
]

for u in URLS:
    try:
        with urllib.request.urlopen(BASE + u, timeout=60) as r:
            body = r.read().decode("utf-8", "replace")
        print("OK   %-60s len=%d" % (u, len(body)))
        print("     " + body[:600].replace("\n", " "))
    except urllib.error.HTTPError as e:
        print("ERR  %-60s %s" % (u, e.code))
        print("     " + e.read().decode("utf-8", "replace")[:400])
    except Exception as e:
        print("FAIL %-60s %s" % (u, e))
    print("-" * 70)
