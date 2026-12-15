import urllib.request, urllib.error, urllib.parse, json, ssl, re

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

def ctxs(html, pat, n=3, before=200, after=600):
    for m in list(re.finditer(re.escape(pat), html))[:n]:
        s = max(0, m.start() - before); e = min(len(html), m.end() + after)
        print(f'--- {pat} @{m.start()} ---')
        print(html[s:e])
        print()

print('################ VK desktop /audio/search ################')
code, html = get('https://vk.com/audio/search?q=pop', {'User-Agent': UA, 'Referer': 'https://vk.com/'})
print('HTTP', code, 'LEN', len(html))
for pat in ['al_audio', 'act=load', 'audio/search', 'AudioPage', 'lyrics_id', 'storage_url', '"duration"', 'owner_id', 'audio_rows', 'repopulate', 'performer']:
    idxs = [m.start() for m in re.finditer(re.escape(pat), html)]
    print(f'  {pat!r}: {len(idxs)}', idxs[:6])
ctxs(html, 'storage_url', 3)
ctxs(html, '"duration"', 3)

print()
print('################ VK al_audio.php ################')
for u in [
    'https://vk.com/al_audio.php?act=load_audios&al=1&g=0',
    'https://vk.com/al_audio.php?act=reload_audios&al=1&g=0',
    'https://vk.com/al_audio.php?al=1&act=load_section&section=all',
    'https://vk.com/al_audio.php?al=1&act=search&q=pop',
]:
    code, text = get(u, {'User-Agent': UA, 'Referer': 'https://vk.com/audio', 'X-Requested-With': 'XMLHttpRequest'})
    print('===', u, 'HTTP', code, 'LEN', len(text))
    print(text[:900].replace(chr(10), ' '))
    print()

print('################ VK mobile /audio ################')
code, html = get('https://m.vk.com/audio?q=pop', {'User-Agent': MUA, 'Referer': 'https://vk.com/'})
print('HTTP', code, 'LEN', len(html))
for pat in ['storage_url', '"duration"', 'owner_id', 'al_audio', 'AudioPage', 'audio_rows']:
    idxs = [m.start() for m in re.finditer(re.escape(pat), html)]
    print(f'  {pat!r}: {len(idxs)}', idxs[:6])
ctxs(html, 'storage_url', 3)

print()
print('################ YouTube musicResponsiveListItemRenderer ################')
yt_headers = {'User-Agent': UA, 'Origin': 'https://music.youtube.com', 'Referer': 'https://music.youtube.com/', 'Content-Type': 'application/json'}
yt_body = json.dumps({'context': {'client': {'clientName': 'WEB_REMIX', 'clientVersion': '1.20250101.00.00', 'hl': 'ru', 'gl': 'RU'}}, 'query': 'daft punk'})
code, text = post('https://music.youtube.com/youtubei/v1/search?key=AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8', yt_body, yt_headers)
print('HTTP', code, 'LEN', len(text))
try:
    root = json.loads(text)
    tabs = root.get('contents', {}).get('tabbedSearchResultsRenderer', {}).get('tabs', [])
    for tab in tabs:
        tr = tab.get('tabRenderer', {})
        content = tr.get('content', {})
        slr = content.get('sectionListRenderer', {})
        sections = slr.get('sections') or slr.get('contents') or []
        print('sections:', len(sections))
        found = 0
        for sec in sections:
            for key in ('itemSectionRenderer', 'musicShelfRenderer', 'musicCardShelfRenderer'):
                node = sec.get(key)
                if not node:
                    continue
                items = node.get('contents', [])
                for item in items:
                    msr = item.get('musicResponsiveListItemRenderer')
                    if msr and found < 2:
                        found += 1
                        print(f'--- msr #{found} ---')
                        print(json.dumps(msr, ensure_ascii=False)[:3000])
                        print()
except Exception as e:
    print('parse error:', e)
    print(text[:1500])

print()
print('################ Spotify search embed ################')
for u in [
    'https://open.spotify.com/embed/search/daft%20punk',
    'https://open.spotify.com/search/daft%20punk',
    'https://open.spotify.com/embed/search/daft+punk',
]:
    code, text = get(u, {'User-Agent': UA})
    print('===', u, 'HTTP', code, 'LEN', len(text))
    for pat in ['spotify:track:', 'audioPreview', 'mp3-preview', '"title"', 'trackList', 'data-encore']:
        idxs = [m.start() for m in re.finditer(re.escape(pat), text)]
        print(f'  {pat!r}: {len(idxs)}', idxs[:5])
    ctxs(text, 'spotify:track:', 2, 200, 400)
    ctxs(text, 'audioPreview', 2, 100, 300)
