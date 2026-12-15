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

def ctxs(html, pat, n=3, before=200, after=700):
    for m in list(re.finditer(re.escape(pat), html))[:n]:
        s = max(0, m.start() - before); e = min(len(html), m.end() + after)
        print(f'--- {pat} @{m.start()} ---')
        print(html[s:e])
        print()

print('################ VK desktop /audio?act=audio_page ################')
c, html = get('https://vk.com/audio?act=audio_page&q=pop', {'User-Agent': UA, 'Referer': 'https://vk.com/audio', 'X-Requested-With': 'XMLHttpRequest'})
print('HTTP', c, 'LEN', len(html))
for pat in ['audio_rows', 'AudioRow', 'audio_row', 'MusicAttachment', 'music_attachment', 'performer', 'duration', 'lyrics', '-2', 'al_audio']:
    idxs = [m.start() for m in re.finditer(re.escape(pat), html)]
    print(f'  {pat!r}: {len(idxs)}', idxs[:6])
ctxs(html, 'audio_row', 3)
ctxs(html, 'MusicAttachment', 2)
ctxs(html, 'performer', 3)

print()
print('################ VK mobile /audio?q=pop ################')
c, html = get('https://m.vk.com/audio?q=pop', {'User-Agent': MUA, 'Referer': 'https://vk.com/'})
print('HTTP', c, 'LEN', len(html))
for pat in ['AudioPage', 'audio_row', 'MusicRow', 'music-row', 'performer', 'duration', 'lyrics', 'al_audio', 'AudioSnippet']:
    idxs = [m.start() for m in re.finditer(re.escape(pat), html)]
    print(f'  {pat!r}: {len(idxs)}', idxs[:6])
ctxs(html, 'AudioPage', 2)
ctxs(html, 'performer', 3)

print()
print('################ VK m.vk.com/audio1 ################')
c, html = get('https://m.vk.com/audio1?q=pop', {'User-Agent': MUA, 'Referer': 'https://m.vk.com/audio'})
print('HTTP', c, 'LEN', len(html))
for pat in ['audio_row', 'AudioRow', 'performer', 'duration', 'lyrics', 'MusicRow']:
    idxs = [m.start() for m in re.finditer(re.escape(pat), html)]
    print(f'  {pat!r}: {len(idxs)}', idxs[:6])
ctxs(html, 'audio_row', 3)

print()
print('################ SPOTIFY search page full structure ################')
c, text = get('https://open.spotify.com/search/daft%20punk', {'User-Agent': UA})
print('HTTP', c, 'LEN', len(text))
# find all script tags with JSON
scripts = re.findall(r'<script[^>]*>(.*?)</script>', text, re.DOTALL)
print('script count:', len(scripts))
for i, s in enumerate(scripts):
    if 'track' in s.lower() or 'encore' in s.lower() or 'search' in s.lower():
        print(f'--- script {i} len={len(s)} ---')
        print(s[:2000])
        print()

print()
print('################ SPOTIFY embed track preview ################')
c, text = get('https://open.spotify.com/embed/track/4uLU6hMCjMI75M1A2tKUQC', {'User-Agent': UA})
print('HTTP', c, 'LEN', len(text))
ctxs(text, 'audioPreview', 2, 100, 400)
ctxs(text, 'mp3-preview', 2, 100, 300)

print()
print('################ SPOTIFY embed album/playlist ################')
for u in [
    'https://open.spotify.com/embed/album/1DFixLWuPkv3KT3TnV35m3',
    'https://open.spotify.com/embed/playlist/37i9dQZF1DX0XInS47yiW8',
]:
    c, text = get(u, {'User-Agent': UA})
    print('===', u, 'HTTP', c, 'LEN', len(text))
    for pat in ['audioPreview', 'mp3-preview', 'spotify:track:', 'trackList', '"tracks"']:
        idxs = [m.start() for m in re.finditer(re.escape(pat), text)]
        print(f'  {pat!r}: {len(idxs)}', idxs[:5])
    ctxs(text, 'mp3-preview', 2, 100, 300)
