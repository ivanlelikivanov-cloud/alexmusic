# -*- coding: utf-8 -*-
import urllib.request, urllib.parse, json, ssl, re, sys

ctx = ssl.create_default_context()
DESK = {"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36",
        "Accept-Language": "ru-RU,ru;q=0.9,en;q=0.8"}

def get(url, headers=None, data=None):
    h = dict(DESK)
    if headers: h.update(headers)
    req = urllib.request.Request(url, headers=h, data=data.encode('utf-8') if data else None)
    try:
        with urllib.request.urlopen(req, context=ctx, timeout=25) as r:
            return r.read().decode('utf-8','replace')
    except Exception as e:
        return 'ERR ' + str(e)

out = []

# --- YOUTUBE ---
body = json.dumps({"context":{"client":{"clientName":"WEB_REMIX","clientVersion":"1.20250101.00.00","hl":"ru","gl":"RU"}},"query":"daft punk"})
txt = get("https://music.youtube.com/youtubei/v1/search?key=AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8",
          {"Origin":"https://music.youtube.com","Referer":"https://music.youtube.com/","Content-Type":"application/json"}, body)
out.append("YT len=%d" % len(txt))
try:
    root = json.loads(txt)
    tabs = root.get('contents',{}).get('tabbedSearchResultsRenderer',{}).get('tabs',[])
    out.append("YT tabs=%d" % len(tabs))
    for tab in tabs[:1]:
        tr = tab.get('tabRenderer',{})
        slr = tr.get('content',{}).get('sectionListRenderer',{})
        secs = slr.get('contents',[]) or slr.get('sections',[])
        out.append("YT sections=%d" % len(secs))
        for sec in secs[:1]:
            items = sec.get('itemSectionRenderer',{}).get('contents',[])
            out.append("YT items=%d" % len(items))
            for it in items[:2]:
                out.append("YT item keys=%s" % list(it.keys()))
                msr = it.get('musicResponsiveListItemRenderer')
                if msr:
                    out.append("YT msr keys=%s" % list(msr.keys()))
                    out.append("YT msr dump=%s" % json.dumps(msr, ensure_ascii=False)[:3000])
except Exception as e:
    out.append("YT parse err %s" % e)
    out.append(txt[:2000])

# --- VK ---
for u in ["https://vk.com/audio?q=daft+punk", "https://vk.com/audio/search?q=daft%20punk"]:
    html = get(u, {"Origin":"https://vk.com","Referer":"https://vk.com/"})
    out.append("VK %s len=%d" % (u, len(html)))
    for pat in ['audio_row','storage_url','"artist"','al_audio','Ar_iaudio','audio/search','lyc']: 
        out.append("  VK token %s count=%d" % (pat, html.count(pat)))
    idx = html.find('audio')
    out.append("VK sample around 'audio': %s" % html[max(0,idx-200):idx+2500].replace('\n',' '))

# --- SPOTIFY ---
html = get("https://open.spotify.com/search/daft%20punk", SPOTIFY_HEADERS if False else None)
out.append("SPOTIFY len=%d" % len(html))
for pat in ['spotify:track:','audioPreview','data-testid','__NEXT_DATA__','<script']:
    out.append("  SP token %s count=%d" % (pat, html.count(pat)))
scripts = re.findall(r'<script[^>]*>(.*?)</script>', html, re.S)
out.append("SP scripts=%d" % len(scripts))
for i,s in enumerate(scripts):
    s2 = s.strip()
    if s2.startswith('{') or s2.startswith('['):
        out.append("SP script %d raw json len=%d head=%s" % (i, len(s2), s2[:300]))
        if 'track' in s2[:20000]:
            out.append("SP script %d has track, sample=%s" % (i, s2[:2000]))
    elif len(s2) > 500:
        try:
            dec = __import__('base64').b64decode(s2 + '==').decode('utf-8','replace')
            out.append("SP script %d b64 decoded len=%d head=%s" % (i, len(dec), dec[:300]))
            if 'spotify:track:' in dec:
                out.append("SP script %d b64 HAS TRACKS sample=%s" % (i, dec[:3000]))
        except Exception as e:
            out.append("SP script %d b64 fail %s len=%d" % (i, e, len(s2)))

open('probe7_out.txt','w',encoding='utf-8').write('\n'.join(out))
print('done', len(out))
