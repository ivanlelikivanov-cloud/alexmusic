import urllib.request, urllib.error, urllib.parse, json, ssl, re, base64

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

print('################ VK desktop HTML around items ################')
code, html = get('https://vk.com/audio/search?q=pop', {'User-Agent': UA, 'Referer': 'https://vk.com/'})
print('HTTP', code, 'LEN', len(html))
# Show context around each "items" occurrence
for m in re.finditer(re.escape('"items"'), html):
    start = max(0, m.start() - 100)
    end = min(len(html), m.end() + 400)
    print(f'--- items at {m.start()} ---')
    print(html[start:end])
    print()

print()
print('################ VK mobile HTML around items ################')
code, html = get('https://m.vk.com/audio?q=pop', {'User-Agent': MUA, 'Referer': 'https://vk.com/'})
print('HTTP', code, 'LEN', len(html))
for m in re.finditer(re.escape('"items"'), html):
    start = max(0, m.start() - 100)
    end = min(len(html), m.end() + 400)
    print(f'--- items at {m.start()} ---')
    print(html[start:end])
    print()

print()
print('################ YouTube sectionListRenderer structure ################')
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
        print(f'tab {ti}: title={tr.get("title")!r}')
        content = tr.get('content', {})
        print('  content keys:', list(content.keys()))
        slr = content.get('sectionListRenderer', {})
        print('  sectionListRenderer keys:', list(slr.keys()))
        sections = slr.get('sections', [])
        contents_key = slr.get('contents', [])
        print('  sections count:', len(sections))
        print('  contents count:', len(contents_key))
        # Try both
        items_list = sections if sections else contents_key
        for si, sec in enumerate(items_list[:5]):
            print(f'  --- item {si} keys:', list(sec.keys()))
            isr = sec.get('itemSectionRenderer', {})
            if isr:
                items = isr.get('contents', [])
                print(f'    itemSectionRenderer contents: {len(items)}')
                for ii, item in enumerate(items[:3]):
                    print(f'      item {ii} keys:', list(item.keys()))
                    # Print first few keys/values
                    for k, v in list(item.items())[:5]:
                        if isinstance(v, dict):
                            print(f'        {k}: dict keys={list(v.keys())[:10]}')
                        elif isinstance(v, list):
                            print(f'        {k}: list len={len(v)}')
                        else:
                            print(f'        {k}: {str(v)[:100]}')
            msr = sec.get('musicShelfRenderer', {})
            if msr:
                print(f'    musicShelfRenderer title={msr.get("title")!r} contents={len(msr.get("contents", []))}')
            msrmr = sec.get('musicShelfMusicRowRenderer', {})
            if msrmr:
                print(f'    musicShelfMusicRowRenderer contents={len(msrmr.get("contents", []))}')
except Exception as e:
    print('parse error:', e)
    import traceback
    traceback.print_exc()

print()
print('################ Spotify embed page preview ################')
code, text = get('https://open.spotify.com/embed/track/4uLU6hMCjMI75M1A2tKUQC', {'User-Agent': UA})
print('HTTP', code, 'LEN', len(text))
# Find preview-related content
for pat in ['preview', 'audio', 'mp3', 'ogg', 'stream', 'track']:
    idxs = [m.start() for m in re.finditer(re.escape(pat), text, re.IGNORECASE)]
    print(f'  pattern {pat!r}: {len(idxs)} hits', idxs[:5])
# Show context around 'preview'
for m in re.finditer(re.escape('preview'), text, re.IGNORECASE):
    start = max(0, m.start() - 50)
    end = min(len(text), m.end() + 200)
    print(f'--- preview at {m.start()} ---')
    print(text[start:end])
    print()

print()
print('################ Spotify oembed for search ################')
# Try oembed for a playlist or album
code, text = get('https://open.spotify.com/oembed?url=https://open.spotify.com/playlist/37i9dQZF1DX0XInS47yiW8', {'User-Agent': UA})
print('HTTP', code, 'LEN', len(text))
print(text[:800])

print()
print('################ Spotify embed playlist ################')
code, text = get('https://open.spotify.com/embed/playlist/37i9dQZF1DX0XInS47yiW8', {'User-Agent': UA})
print('HTTP', code, 'LEN', len(text))
for pat in ['preview', 'trackList', 'items', 'audio']:
    idxs = [m.start() for m in re.finditer(re.escape(pat), text, re.IGNORECASE)]
    print(f'  pattern {pat!r}: {len(idxs)} hits', idxs[:5])
# Show a chunk
print(text[8000:9000])
