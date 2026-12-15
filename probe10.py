# -*- coding: utf-8 -*-
import urllib.request, urllib.parse, json, ssl, re, base64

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
VKH = {"Origin": "https://vk.com", "Referer": "https://vk.com/"}

# ============ VK: искать где лежат аудио-данные ============
# 1. Десктопная страница аудио — ищем JSON-блоки
html = get("https://vk.com/audio?q=daft+punk", VKH)
out.append("VK desktop len=%d" % len(html))

# Ищем все <script> с JSON
scripts = re.findall(r'<script[^>]*>(.*?)</script>', html, re.S)
out.append("VK scripts=%d" % len(scripts))
for i, s in enumerate(scripts):
    s2 = s.strip()
    if 'audio' in s2.lower() and len(s2) > 200:
        out.append("VK script %d len=%d head=%s" % (i, len(s2), s2[:400].replace('\n',' ')))
        # ищем конкретные паттерны
        for pat in ['"owner_id"', '"artist"', '"title"', 'storage', 'duration', 'lyc', 'Ar_']:
            c = s2.count(pat)
            if c:
                idx = s2.find(pat)
                out.append("   VK s%d '%s' count=%d sample=%s" % (i, pat, c, s2[max(0,idx-80):idx+300].replace('\n',' ')[:400]))

# 2. al_audio.php с разными act
for act in ['load', 'search', 'load_audio', 'search_audio', 'get', 'load_section', 'get_audio']:
    u = "https://vk.com/al_audio.php?al=1&act=%s&q=daft+punk" % act
    t = get(u, {**VKH, "X-Requested-With": "XMLHttpRequest"})
    has_audio = ('"artist"' in t) or ('storage' in t) or ('"title"' in t)
    out.append("VK al act=%s len=%d has_audio=%s head=%s" % (act, len(t), has_audio, t[:600].replace('\n',' ')))

# 3. мобильный API
m = get("https://m.vk.com/al_audio.php?al=1&act=load&q=daft+punk", {"User-Agent": DESK["User-Agent"]})
out.append("VK m.al len=%d head=%s" % (len(m), m[:800].replace('\n',' ')))

# 4. аудио5
a5 = get("https://vk.com/audio5?q=daft+punk", VKH)
out.append("VK audio5 len=%d" % len(a5))
for pat in ['"artist"', 'storage', '"title"', 'owner_id']:
    c = a5.count(pat)
    if c:
        idx = a5.find(pat)
        out.append("VK audio5 '%s' count=%d sample=%s" % (pat, c, a5[max(0,idx-80):idx+300].replace('\n',' ')[:400]))

# 5. VK API без токена — какие методы работают
for method, params in [
    ("utils.getServerTime", {}),
    ("audio.search", {"q": "daft punk", "count": 5, "v": "5.199"}),
    ("audio.get", {"owner_id": "-1", "count": 5, "v": "5.199"}),
    ("audio.getById", {"audio_ids": "1", "v": "5.199"}),
]:
    u = "https://api.vk.com/method/%s?%s" % (method, urllib.parse.urlencode(params))
    r = get(u, VKH)
    out.append("VK API %s len=%d head=%s" % (method, len(r), r[:400].replace('\n',' ')))

# ============ SPOTIFY ============
# 1. Токен с разными productType
for pt in ['web_player', 'embed', 'spotify-player', 'mobile']:
    t = get("https://open.spotify.com/get_access_token?reason=transport&productType=%s" % pt)
    out.append("SP token pt=%s len=%d head=%s" % (pt, len(t), t[:300]))

# 2. Попробуем получить токен через другой путь
t2 = get("https://open.spotify.com/get_access_token", {"User-Agent": DESK["User-Agent"]})
out.append("SP token plain len=%d head=%s" % (len(t2), t2[:300]))

# 3. Embed плейлиста
for pl in ["37i9dQZF1DXcBWIGoYBM5M", "37i9dQZF1DX0XUsuxWHRQd"]:
    e = get("https://open.spotify.com/embed/playlist/%s" % pl)
    out.append("SP embed/playlist/%s len=%d" % (pl, len(e)))
    for pat in ['spotify:track:', 'audioPreview', '"title"', '"subtitle"']:
        c = e.count(pat)
        if c:
            idx = e.find(pat)
            out.append("   SP pl '%s' count=%d sample=%s" % (pat, c, e[max(0,idx-50):idx+400].replace('\n',' ')[:450]))

# 4. iTunes search (запасной источник с превью)
it = get("https://itunes.apple.com/search?term=daft+punk&entity=song&limit=5")
out.append("SP itunes len=%d head=%s" % (len(it), it[:600]))

# 5. Deezer search
dz = get("https://api.deezer.com/search?q=daft+punk&limit=5")
out.append("SP deezer len=%d head=%s" % (len(dz), dz[:600]))

open('probe10_out.txt','w',encoding='utf-8').write('\n'.join(out))
print('done', len(out))