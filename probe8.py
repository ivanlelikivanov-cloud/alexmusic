# -*- coding: utf-8 -*-
import urllib.request, urllib.parse, json, ssl, re, sys, base64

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

# --- YOUTUBE: dig into section structure ---
body = json.dumps({"context":{"client":{"clientName":"WEB_REMIX","clientVersion":"1.20250101.00.00","hl":"ru","gl":"RU"}},"query":"daft punk"})
txt = get("https://music.youtube.com/youtubei/v1/search?key=AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8",
          {"Origin":"https://music.youtube.com","Referer":"https://music.youtube.com/","Content-Type":"application/json"}, body)
try:
    root = json.loads(txt)
    tabs = root.get('contents',{}).get('tabbedSearchResultsRenderer',{}).get('tabs',[])
    for tab in tabs[:1]:
        tr = tab.get('tabRenderer',{})
        slr = tr.get('content',{}).get('sectionListRenderer',{})
        secs = slr.get('contents',[]) or slr.get('sections',[])
        out.append("YT sections=%d" % len(secs))
        for i, sec in enumerate(secs[:5]):
            out.append("YT sec[%d] keys=%s" % (i, list(sec.keys())))
            # dump first section fully
            if i == 0:
                out.append("YT sec[0] dump=%s" % json.dumps(sec, ensure_ascii=False)[:5000])
            # look for musicResponsiveListItemRenderer anywhere
            s = json.dumps(sec, ensure_ascii=False)
            if 'musicResponsiveListItemRenderer' in s:
                out.append("YT sec[%d] HAS musicResponsiveListItemRenderer" % i)
                # find it
                idx = s.find('musicResponsiveListItemRenderer')
                out.append("YT sec[%d] sample=%s" % (i, s[max(0,idx-100):idx+2000]))
except Exception as e:
    out.append("YT parse err %s" % e)
    out.append(txt[:3000])

# --- VK: try al_audio.php and mobile ---
# First get the page and find al_audio config
html = get("https://vk.com/audio?q=daft+punk", {"Origin":"https://vk.com","Referer":"https://vk.com/"})
out.append("VK audio page len=%d" % len(html))

# Find al_audio.php calls
al_matches = re.findall(r'al_audio\.php[^"\']*', html)
out.append("VK al_audio refs=%d sample=%s" % (len(al_matches), al_matches[:5] if al_matches else 'none'))

# Find audio-related JSON data in page
# Look for patterns like {"id":123,"owner_id":456
audio_id_pattern = r'\{"id":(\d+),"owner_id":(-?\d+)'
matches = re.findall(audio_id_pattern, html)
out.append("VK id patterns=%d sample=%s" % (len(matches), matches[:10] if matches else 'none'))

# Look for audio data blocks
for pat in ['audio_rows', 'AudioRow', 'audioRow', 'audio_list', 'audioList', '"title":"', '"artist":"', '"duration":', 'storage.wav', 'audio_api_unavailable']:
    cnt = html.count(pat)
    if cnt > 0:
        idx = html.find(pat)
        out.append("VK token '%s' count=%d sample=%s" % (pat, cnt, html[max(0,idx-50):idx+500].replace('\n',' ')[:600]))

# Try al_audio.php directly
al_url = "https://vk.com/al_audio.php?act=load&q=daft+punk&z=audio/search"
al_html = get(al_url, {"Origin":"https://vk.com","Referer":"https://vk.com/","X-Requested-With":"XMLHttpRequest"})
out.append("VK al_audio len=%d head=%s" % (len(al_html), al_html[:2000].replace('\n',' ')))

# Try mobile VK
m_html = get("https://m.vk.com/audio?q=daft+punk", {"User-Agent":"Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36"})
out.append("VK mobile len=%d" % len(m_html))
for pat in ['audio_row', 'storage_url', '"artist"', '"title"', 'al_audio', 'audio/search']:
    cnt = m_html.count(pat)
    if cnt > 0:
        idx = m_html.find(pat)
        out.append("VK mobile token '%s' count=%d sample=%s" % (pat, cnt, m_html[max(0,idx-50):idx+500].replace('\n',' ')[:600]))

# --- SPOTIFY: try embed pages and different search approaches ---
# Album embed worked before, let's try search via embed
sp_embed = get("https://open.spotify.com/embed/search/daft%20punk", None)
out.append("SP embed/search len=%d" % len(sp_embed))
out.append("SP embed/search head=%s" % sp_embed[:2000])

# Try oembed for a known track
sp_oembed = get("https://open.spotify.com/oembed?url=https://open.spotify.com/track/1Xu7rSdycX0Hri6ztWA5Wz", None)
out.append("SP oembed=%s" % sp_oembed[:1000])

# Try Spotify API with anonymous token approach
# First try the web player API
sp_api = get("https://api-partner.spotify.com/pathfinder/v1/query?operationName=fetchSearch&variables=%7B%22searchTerm%22%3A%22daft%20punk%22%2C%22offset%22%3A0%2C%22limit%22%3A10%2C%22includeZeroResults%22%3Atrue%7D&extensions=%7B%22persistedQuery%22%3A%7B%22version%22%3A1%2C%22sha256Hash%22%3A%22c1ee5a5b14e5e1a5b4e5e5a5b14e5e1a5b4e5e5a5b14e5e1a5b4e5e5a5b14e5e%22%7D%7D", None)
out.append("SP pathfinder=%s" % sp_api[:2000])

# Try Spotify search via open.spotify.com with different URL patterns
for url in [
    "https://open.spotify.com/search/daft%20punk/tracks",
    "https://open.spotify.com/search/daft%20punk",
]:
    h = get(url, None)
    out.append("SP %s len=%d" % (url, len(h)))
    # look for track data
    for pat in ['spotify:track:', 'audioPreview', 'trackId', 'uri']:
        cnt = h.count(pat)
        if cnt > 0:
            idx = h.find(pat)
            out.append("  SP token '%s' count=%d sample=%s" % (pat, cnt, h[max(0,idx-50):idx+300].replace('\n',' ')[:400]))

open('probe8_out.txt','w',encoding='utf-8').write('\n'.join(out))
print('done', len(out))
