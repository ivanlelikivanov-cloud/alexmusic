import urllib.request, urllib.error, urllib.parse, json, ssl, re, sys

ctx = ssl.create_default_context()
UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36'
MUA = 'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36'

def get(url, headers=None, timeout=30):
    req = urllib.request.Request(url, headers=headers or {'User-Agent': UA})
    try:
        with urllib.request.urlopen(req, context=ctx, timeout=timeout) as r:
            return r.status, r.read().decode('utf-8', 'replace')
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode('utf-8', 'replace')
    except Exception as e:
        return -1, str(e)

def post(url, data, headers=None, timeout=30):
    req = urllib.request.Request(url, data=data.encode('utf-8'), headers=headers or {'User-Agent': UA})
    try:
        with urllib.request.urlopen(req, context=ctx, timeout=timeout) as r:
            return r.status, r.read().decode('utf-8', 'replace')
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode('utf-8', 'replace')
    except Exception as e:
        return -1, str(e)

print('################ VK desktop audio search ################')
code, html = get('https://vk.com/audio/search?q=pop', {'User-Agent': UA, 'Referer': 'https://vk.com/'})
print('HTTP', code, 'LEN', len(html))
# Look for embedded JSON blobs
for pat in ['audio.search', 'audio/search', '"items"', 'owner_id', '"aid"', 'lyrics_id', 'main_loader', 'aria', 'AudioPage', 'curAudio', 'audio_page']:
    idxs = [m.start() for m in re.finditer(re.escape(pat), html)]
    print(f'  pattern {pat!r}: {len(idxs)} hits', idxs[:5])
# Find script tags with JSON
scripts = re.findall(r'<script[^>]*>(.*?)</script>', html, re.DOTALL)
print('  script count:', len(scripts))
for i, s in enumerate(scripts):
    if 'owner_id' in s or '"aid"' in s or 'audio' in s.lower():
        print(f'  --- script {i} len={len(s)} ---')
        print(s[:1500])
        print()

print()
print('################ VK mobile audio ################')
code, html = get('https://m.vk.com/audio?q=pop', {'User-Agent': MUA, 'Referer': 'https://vk.com/'})
print('HTTP', code, 'LEN', len(html))
for pat in ['owner_id', '"aid"', 'data-audio', 'AudioPage', 'audio.search', '"items"', 'curAudio']:
    idxs = [m.start() for m in re.finditer(re.escape(pat), html)]
    print(f'  pattern {pat!r}: {len(idxs)} hits', idxs[:5])
scripts = re.findall(r'<script[^>]*>(.*?)</script>', html, re.DOTALL)
print('  script count:', len(scripts))
for i, s in enumerate(scripts):
    if 'owner_id' in s or 'aid' in s or 'audio' in s.lower():
        print(f'  --- script {i} len={len(s)} ---')
        print(s[:1500])
        print()

print()
print('################ VK API web.api.vk.com ################')
for u in [
    'https://web.api.vk.com/method/audio.search?q=pop&count=3&v=5.199',
    'https://api.vk.com/method/audio.search?q=pop&count=3&v=5.199&https=1',
]:
    code, text = get(u, {'User-Agent': UA, 'Referer': 'https://vk.com/'})
    print('===', u, 'HTTP', code)
    print(text[:800])
    print()

print()
print('################ YouTube search structure ################')
yt_headers = {'User-Agent': UA, 'Origin': 'https://music.youtube.com', 'Referer': 'https://music.youtube.com/', 'Content-Type': 'application/json'}
yt_body = json.dumps({'context': {'client': {'clientName': 'WEB_REMIX', 'clientVersion': '1.20250101.00.00', 'hl': 'ru', 'gl': 'RU'}}, 'query': 'pop'})
code, text = post('https://music.youtube.com/youtubei/v1/search?key=AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8', yt_body, yt_headers)
print('HTTP', code, 'LEN', len(text))
try:
    root = json.loads(text)
    contents = root.get('contents', {})
    print('contents keys:', list(contents.keys()))
    tabs = contents.get('tabbedSearchResultsRenderer', {}).get('tabs', [])
    print('tabs count:', len(tabs))
    for ti, tab in enumerate(tabs):
        tr = tab.get('tabRenderer', {})
        print(f'  tab {ti}: title={tr.get("title")!r}')
        content = tr.get('content', {})
        print('    content keys:', list(content.keys()))
        # sectionListRenderer
        slr = content.get('sectionListRenderer', {})
        sections = slr.get('sections', [])
        print('    sections:', len(sections))
        for si, sec in enumerate(sections[:3]):
            isr = sec.get('itemSectionRenderer', {})
            items = isr.get('contents', [])
            print(f'      section {si}: itemSectionRenderer items={len(items)}')
            for ii, item in enumerate(items[:4]):
                print(f'        item {ii} keys:', list(item.keys()))
                # musicRowContextRenderer
                mrc = item.get('musicRowContextRenderer')
                if mrc:
                    print('          musicRowContextRenderer title:', mrc.get('title'))
                    print('          subtitle:', mrc.get('subtitle'))
                    print('          thumbnail keys:', list(mrc.get('thumbnail', {}).keys()) if mrc.get('thumbnail') else None)
                    print('          navigationEndpoint:', list(mrc.get('navigationEndpoint', {}).keys()) if mrc.get('navigationEndpoint') else None)
                msr = item.get('musicShelfRenderer')
                if msr:
                    print('          musicShelfRenderer title:', msr.get('title'))
                    print('          contents count:', len(msr.get('contents', [])))
                    if msr.get('contents'):
                        print('          first content keys:', list(msr['contents'][0].keys()))
                msrmr = item.get('musicShelfMusicRowRenderer')
                if msrmr:
                    print('          musicShelfMusicRowRenderer contents:', len(msrmr.get('contents', [])))
                    if msrmr.get('contents'):
                        print('          first content keys:', list(msrmr['contents'][0].keys()))
except Exception as e:
    print('parse error:', e)
    print(text[:2000])

print()
print('################ Spotify options ################')
import base64
# Option 1: try different known client credential pairs
pairs = [
    ('4dc97e5118084d50a319b729a03513e7', '99d32e3054194a218894878cd1b08b6b'),
    ('06bc2aa1e24a4e2a87c1e5c1e5c1e5c1', '06bc2aa1e24a4e2a87c1e5c1e5c1e5c1'),
]
for cid, csec in pairs:
    auth = base64.b64encode(f'{cid}:{csec}'.encode()).decode()
    code, text = post('https://accounts.spotify.com/api/token', 'grant_type=client_credentials', {'User-Agent': UA, 'Authorization': 'Basic ' + auth, 'Content-Type': 'application/x-www-form-urlencoded'})
    print(f'=== pair {cid}: HTTP {code}')
    print(text[:400])
    print()

# Option 2: open.spotify.com embed / oembed
code, text = get('https://open.spotify.com/oembed?url=https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC', {'User-Agent': UA})
print('=== oembed HTTP', code)
print(text[:600])
print()

# Option 3: get_track_data
code, text = get('https://open.spotify.com/get_track_data?uri=spotify:track:4uLU6hMCjMI75M1A2tKUQC', {'User-Agent': UA})
print('=== get_track_data HTTP', code)
print(text[:800])
print()

# Option 4: embed API
code, text = get('https://open.spotify.com/embed/track/4uLU6hMCjMI75M1A2tKUQC', {'User-Agent': UA})
print('=== embed HTTP', code, 'LEN', len(text))
# look for preview_url or audio
for pat in ['preview_url', 'audio', 'OPEN_SPOTIFY', 'trackList', 'preview']:
    idxs = [m.start() for m in re.finditer(re.escape(pat), text)]
    print(f'  pattern {pat!r}: {len(idxs)} hits', idxs[:3])
