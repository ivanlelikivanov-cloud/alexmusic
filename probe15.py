# -*- coding: utf-8 -*-
import json, re, traceback, importlib.util, sys

spec = importlib.util.spec_from_file_location("yv", "yandex_vk_proxy.py")
yv = importlib.util.module_from_spec(spec)
spec.loader.exec_module(yv)

p = yv.Proxy()

print("=== SPOTIFY embed HTML slices ===")
html = p._get("https://open.spotify.com/embed/playlist/37i9dQZF1DXcBWIGoYBM5M", yv.SPOTIFY_HEADERS)
i = html.find('"trackList"')
print("trackList idx:", i)
print("--- slice around trackList ---")
print(html[i-200:i+2500])
print("--- coverArt slice ---")
j = html.find('"coverArt"')
print(html[j-100:j+600])
print("-" * 70)

print("=== SPOTIFY track embed ===")
th = p._get("https://open.spotify.com/embed/track/4uLU6hMCjMI75M1A2tKUQC", yv.SPOTIFY_HEADERS)
k = th.find('"audioPreview"')
print("audioPreview idx:", k)
print(th[max(0, k-400):k+900])
print("-" * 70)

print("=== Proxy.spotify_playlist direct ===")
try:
    r = p.spotify_playlist("37i9dQZF1DXcBWIGoYBM5M", limit=5)
    print("result len:", len(r))
    print(json.dumps(r[:2], ensure_ascii=False)[:800])
except Exception:
    traceback.print_exc()
print("-" * 70)

print("=== Proxy.yandex_track_stream direct ===")
try:
    print(json.dumps(p.yandex_track_stream(31421789), ensure_ascii=False)[:600])
except Exception:
    traceback.print_exc()
print("-" * 70)

print("=== Proxy.yandex_search direct ===")
try:
    r = p.yandex_search("землянка", limit=3)
    print("tracks:", len(r["tracks"]), "albums:", len(r["albums"]), "artists:", len(r["artists"]))
    print(json.dumps(r["tracks"][:2], ensure_ascii=False)[:600])
except Exception:
    traceback.print_exc()
