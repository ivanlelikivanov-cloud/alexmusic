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

def ctxs(html, pat, n=3, before=200, after=700):
    for m in list(re.finditer(re.escape(pat), html))[:n]:
        s = max(0, m.start() - before); e = min(len(html), m.end() + after)
        print(f'--- {pat} @{m.start()} ---')
        print(html[s:e])
        print()

print('################ SPOTIFY search page structure ################')
code, text = get('https://open.spotify.com/search/daft%20punk', {'User-Agent': UA})
print('HTTP', code, 'LEN', len(text))
for pat in ['/track/', 'open.spotify.com', 'encore', '__NEXT_DATA__', 'application/json', 'data-testid', '37i9', 'audio']:
    idxs = [m.start() for m in re.finditer(re.escape(pat), text)]
    print(f'  {pat!r}: {len(idxs)}', idxs[:6])
ctxs(text, '/track/', 4, 150, 350)
ctxs(text, '__NEXT_DATA__', 2, 100, 1200)

print()
print('################ SPOTIFY dcs.spotify / api endpoints ################')
for u in [
    'https://api-partner.spotify.com/pathfinder/v1/query?operationName=searchDesktop&variables=%7B%22searchInput%22%3A%22daft%20punk%22%2C%22offset%22%3A0%2C%22limit%22%3A10%2C%22includeAudiobooksAndEpisodes%22%3Atrue%7D&extensions=%7B%7D',
    'https://api.spotify.com/v1/search?q=daft%20punk&type=track&limit=5',
    'https://open.spotify.com/get_explicit_content?uri=spotify:track:4uLU6hMCjMI75M1A2tKUQC',
]:
    c, t = get(u, {'User-Agent': UA, 'Accept': 'application/json'})
    print('===', u[:90], 'HTTP', c, 'LEN', len(t))
    print(t[:700].replace(chr(10), ' '))
    print()

print('################ VK al_audio variants ################')
for u in [
    'https://vk.com/al_audio.php?al=1&act=load_audios&section=all&offset=0&count=20',
    'https://vk.com/al_audio.php?act=load_section&al=1&section=search&q=pop',
    'https://vk.com/al_audio.php?al=1&act=search_audio&q=pop&offset_0_=0',
    'https://vk.com/audio?act=audio_page&q=pop',
    'https://vk.com/feed?section=search&q=pop',
]:
    c, t = get(u, {'User-Agent': UA, 'Referer': 'https://vk.com/audio', 'X-Requested-With': 'XMLHttpRequest'})
    print('===', u, 'HTTP', c, 'LEN', len(t))
    print(t[:1200].replace(chr(10), ' '))
    print()

print('################ VK mobile al_audio ################')
for u in [
    'https://m.vk.com/al_audio.php?al=1&act=search&q=pop',
    'https://m.vk.com/al_audio.php?al=1&act=load_audios&g=0',
    'https://m.vk.com/audio1?q=pop',
]:
    c, t = get(u, {'User-Agent': MUA, 'Referer': 'https://m.vk.com/audio', 'X-Requested-With': 'XMLHttpRequest'})
    print('===', u, 'HTTP', c, 'LEN', len(t))
    print(t[:1200].replace(chr(10), ' '))
    print()

print('################ VK public search via audio API without token ################')
for u in [
    'https://api.vk.com/method/audio.search?q=pop&count=5&v=5.131&access_token=',
    'https://vk.com/al_audio.php?al=1&acts=1&index=0&all=1&add_to=none&owner_id=-1&only=0&q=pop',
]:
    c, t = get(u, {'User-Agent': UA, 'Referer': 'https://vk.com/'})
    print('===', u, 'HTTP', c, 'LEN', len(t))
    print(t[:900].replace(chr(10), ' '))
    print()
