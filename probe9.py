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

# ================= VK =================
VKH = {"Origin": "https://vk.com", "Referer": "https://vk.com/"}

html = get("https://vk.com/audio?q=daft+punk", VKH)
out.append("VK page len=%d" % len(html))

# все упоминания al_audio.php с контекстом
for m in re.finditer(r'al_audio\.php', html):
    i = m.start()
    out.append("VK al_audio ctx: %s" % html[max(0,i-300):i+300].replace('\n',' '))

# ищем JSON-блоки с аудио
for pat in ['"title"', '"artist"', '"duration"', 'storage', 'audio_api_unavailable', 'lyc', 'Ar_', 'audio/search', 'search?q=', 'section=audio']:
    cnt = html.count(pat)
    if cnt:
        i = html.find(pat)
        out.append("VK token '%s' count=%d sample=%s" % (pat, cnt, html[max(0,i-100):i+400].replace('\n',' ')[:500]))

# пробуем разные варианты al_audio.php
variants = [
    "https://vk.com/al_audio.php?al=1&act=load&q=daft+punk",
    "https://vk.com/al_audio.php?act=load&al=1&q=daft+punk&z=audio/search",
    "https://vk.com/al_audio.php?al=1&act=search&q=daft+punk",
    "https://vk.com/al_audio.php?al=1&act=load&offset=0&count=30&q=daft+punk",
]
for u in variants:
    t = get(u, {**VKH, "X-Requested-With": "XMLHttpRequest"})
    out.append("VK %s len=%d head=%s" % (u, len(t), t[:1500].replace('\n',' ')))
    for pat in ['"title"', '"artist"', 'storage', 'payload', 'audio']:
        c = t.count(pat)
        if c:
            i = t.find(pat)
            out.append("   VK al token '%s' count=%d sample=%s" % (pat, c, t[max(0,i-100):i+500].replace('\n',' ')[:600]))

# мобильная версия
m_html = get("https://m.vk.com/audio?q=daft+punk", {"User-Agent": "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36"})
out.append("VK mobile len=%d" % len(m_html))
for pat in ['audio', 'title', 'artist', 'duration', 'storage', 'al_audio', 'payload']:
    c = m_html.count(pat)
    if c:
        i = m_html.find(pat)
        out.append("VK mobile token '%s' count=%d sample=%s" % (pat, c, m_html[max(0,i-100):i+500].replace('\n',' ')[:600]))

# ================= SPOTIFY =================
# 1. Анонимный токен веб-плеера
tok = get("https://open.spotify.com/get_access_token?reason=transport&productType=web_player")
out.append("SP token raw len=%d head=%s" % (len(tok), tok[:800]))
access = ""
try:
    access = json.loads(tok).get("accessToken", "")
except Exception:
    pass
out.append("SP accessToken=%s" % access[:80])

# 2. Pathfinder с токеном
q = urllib.parse.quote(json.dumps({"searchTerm": "daft punk", "offset": 0, "limit": 10, "includeZeroResults": True}))
pf = get("https://api-partner.spotify.com/pathfinder/v1/query?operationName=fetchSearch&variables=" + q + "&extensions=%7B%22persistedQuery%22%3A%7B%22version%22%3A1%7D%7D",
         {"Authorization": "Bearer " + access} if access else None)
out.append("SP pathfinder len=%d head=%s" % (len(pf), pf[:2000]))

# 3. api.spotify.com/v1/search с токеном
api = get("https://api.spotify.com/v1/search?q=daft+punk&type=track&limit=10",
          {"Authorization": "Bearer " + access} if access else None)
out.append("SP api len=%d head=%s" % (len(api), api[:2000]))

# 4. HTML поиска — ищем где результаты
sh = get("https://open.spotify.com/search/daft%20punk")
out.append("SP search html len=%d" % len(sh))
for pat in ['spotify:track:', 'ab67616d0000', 'data-testid', 'searchResult', 'trackList', 'uri', 'embed']:
    c = sh.count(pat)
    if c:
        i = sh.find(pat)
        out.append("SP token '%s' count=%d sample=%s" % (pat, c, sh[max(0,i-150):i+600].replace('\n',' ')[:700]))

# все скрипты с атрибутами
for i, m in enumerate(re.finditer(r'<script([^>]*)>(.*?)</script>', sh, re.S)):
    attrs, body = m.group(1), m.group(2).strip()
    out.append("SP script %d attrs=%s len=%d head=%s" % (i, attrs[:120], len(body), body[:200]))

open('probe9_out.txt','w',encoding='utf-8').write('\n'.join(out))
print('done', len(out))
