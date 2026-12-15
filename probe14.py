# -*- coding: utf-8 -*-
import urllib.request, urllib.error, json, re, ssl

ctx = ssl.create_default_context()
H = {
    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36",
    "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
    "Accept-Language": "en-US,en;q=0.9",
}

def get(url, headers=None, timeout=30):
    req = urllib.request.Request(url, headers=headers or H)
    try:
        with urllib.request.urlopen(req, context=ctx, timeout=timeout) as r:
            return r.status, r.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode("utf-8", "replace")
    except Exception as e:
        return -1, "EXC: %s" % e

print("=== SPOTIFY embed playlist ===")
for url in [
    "https://open.spotify.com/embed/playlist/37i9dQZF1DXcBWIGoYBM5M",
    "https://open.spotify.com/embed/playlist/37i9dQZF1DX0XUsuxWHRQd",
    "https://open.spotify.com/embed/track/4uLU6hMCjMI75M1A2tKUQC",
]:
    st, body = get(url)
    print("%-70s status=%s len=%d" % (url, st, len(body)))
    print("   trackList idx:", body.find('"trackList"'), " audioPreview idx:", body.find('"audioPreview"'), " coverArt idx:", body.find('"coverArt"'))
    print("   head:", body[:200].replace("\n", " "))
    m = re.search(r'"trackList":(\[.*?\]),"entityType"', body, re.S)
    print("   regex1 match:", bool(m))
    if m:
        try:
            tl = json.loads(m.group(1))
            print("   tracks:", len(tl))
            if tl:
                print("   sample keys:", list(tl[0].keys()))
                print("   sample:", json.dumps(tl[0], ensure_ascii=False)[:400])
        except Exception as e:
            print("   json err:", e)
    print("-" * 70)

print("=== YANDEX search ===")
YH = dict(H)
YH["Origin"] = "https://music.yandex.ru"
YH["Referer"] = "https://music.yandex.ru/"
YH["X-Requested-With"] = "XMLHttpRequest"
for url in [
    "https://api.music.yandex.net/search?text=%D0%B7%D0%B5%D0%BC%D0%BB%D1%8F%D0%BD%D0%BA%D0%B0&type=track&page=0&noclear=true&with-tracks=1&lr=213&lang=ru",
    "https://api.music.yandex.net/search?text=daft+punk&type=track&page=0&noclear=true&with-tracks=1&lr=213&lang=ru",
]:
    st, body = get(url, YH)
    print("status=%s len=%d" % (st, len(body)))
    print("   head:", body[:300].replace("\n", " "))
    print("-" * 70)

print("=== LOCAL proxy recheck ===")
for u in ["/yandex/search?q=%D0%B7%D0%B5%D0%BC%D0%BB%D1%8F%D0%BD%D0%BA%D0%B0&limit=2", "/spotify/trending", "/spotify/playlist/37i9dQZF1DXcBWIGoYBM5M"]:
    st, body = get("http://localhost:8485" + u, timeout=60)
    print("%-60s status=%s len=%d" % (u, st, len(body)))
    print("   ", body[:400].replace("\n", " "))
    print("-" * 70)
