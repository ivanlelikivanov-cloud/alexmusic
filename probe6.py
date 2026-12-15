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

def ctxs(html, pat, n=3, before=200, after=900):
    for m in list(re.finditer(re.escape(pat), html))[:n]:
        s = max(0, m.start() - before); e = min(len(html), m.end() + after)
        print(f'--- {pat} @{m.start()} ---')
        print(html[s:e])
        print()

print('################ VK audio_page: duration/lyrics context ################')
c, html = get('https://vk.com/audio?act=audio_page&q=pop', {'User-Agent': UA, 'Referer': 'https://vk.com/audio', 'X-Requested-With': 'XMLHttpRequest'})
print('HTTP', c, 'LEN', len(html))
ctxs(html, 'duration', 5)
ctxs(html, 'lyrics', 3)
ctxs(html, 'al_audio', 5)

print()
print('################ VK audio_page: look for audio items JSON ################')
# VK часто кладёт данные в вид: <div class="AudioRow__content">... или в JSON внутри
for pat in ['AudioRow', 'audio_row__content', 'AudioSnippet', 'MusicAttachment', 'audio-attachment', 'lyrics_id', 'main_text', 'sub_text', 'data-full', 'audio_full']:
    idxs = [m.start() for m in re.finditer(re.escape(pat), html)]
    print(f'  {pat!r}: {len(idxs)}', idxs[:6])

print()
print('################ VK: /audio6 (старая версия) ################')
c, html = get('https://vk.com/audio6?q=pop', {'User-Agent': UA, 'Referer': 'https://vk.com/'})
print('HTTP', c, 'LEN', len(html))
for pat in ['audio_row', 'AudioRow', 'performer', 'duration', 'lyrics', 'main_text', 'sub_text']:
    idxs = [m.start() for m in re.finditer(re.escape(pat), html)]
    print(f'  {pat!r}: {len(idxs)}', idxs[:6])
ctxs(html, 'audio_row', 3)
ctxs(html, 'performer', 3)

print()
print('################ VK: /feed?act=load_audios ################')
c, text = get('https://vk.com/feed?act=load_audios&al=1&q=pop', {'User-Agent': UA, 'Referer': 'https://vk.com/', 'X-Requested-With': 'XMLHttpRequest'})
print('HTTP', c, 'LEN', len(text))
print(text[:1500].replace(chr(10), ' '))

print()
print('################ SPOTIFY search: application/json script ################')
c, text = get('https://open.spotify.com/search/daft%20punk', {'User-Agent': UA})
print('HTTP', c, 'LEN', len(text))
# показать всё вокруг application/json
ctxs(text, 'application/json', 2, 100, 2000)
# показать все скрипты целиком (короткие)
scripts = re.findall(r'<script[^>]*>(.*?)</script>', text, re.DOTALL)
print('script count:', len(scripts))
for i, s in enumerate(scripts):
    print(f'--- script {i} len={len(s)} ---')
    print(s[:3000])
    print()
