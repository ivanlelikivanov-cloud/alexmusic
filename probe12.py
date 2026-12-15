# -*- coding: utf-8 -*-
import urllib.request, urllib.parse, json, ssl, re

ctx = ssl.create_default_context()
DESK = {"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36",
        "Accept-Language": "ru-RU,ru;q=0.9,en;q=0.8"}
GOOG = {"User-Agent": "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)"}

def get(url, headers=None, data=None):
    h = dict(DESK)
    if headers: h.update(headers)
    req = urllib.request.Request(url, headers=h, data=data.encode('utf-8') if data else None)
    try:
        with urllib.request.urlopen(req, context=ctx, timeout=25) as r:
            return r.read().decode('utf-8', 'replace')
    except Exception as e:
        return 'ERR ' + str(e)

out = []
VKH = {"Origin": "https://vk.com", "Referer": "https://vk.com/"}

# ============ VK: POST-варианты al_audio.php ============
# VK BFF: POST на al_audio.php с form-data
post_variants = [
    ("https://vk.com/al_audio.php", {"al": "1", "act": "load", "q": "daft punk", "owner_id": "-1", "count": "30", "offset": "0"}),
    ("https://vk.com/al_audio.php?al=1", {"act": "load", "q": "daft punk", "count": "30"}),
    ("https://vk.com/al_audio.php", {"al": "1", "method": "audio.search", "q": "daft punk", "count": "30", "v": "5.199"}),
    ("https://vk.com/al_audio.php", {"al": "1", "act": "search", "q": "daft punk", "need_walls": "0"}),
    ("https://m.vk.com/al_audio.php", {"al": "1", "act": "load", "q": "daft punk", "count": "30"}),
]
for url, params in post_variants:
    body = urllib.parse.urlencode(params)
    t = get(url, {**VKH, "X-Requested-With": "XMLHttpRequest", "Content-Type": "application/x-www-form-urlencoded"}, body)
    out.append("VK POST %s params=%s len=%d head=%s" % (url, params, len(t), t[:1200].replace('\n', ' ')))
    for pat in ['"artist"', 'storage', '"title"', 'owner_id', 'payload', 'audio']:
        c = t.count(pat)
        if c:
            i = t.find(pat)
            out.append("   '%s' count=%d sample=%s" % (pat, c, t[max(0, i-80):i+400].replace('\n', ' ')[:500]))

# VK: страница трека — там может быть URL
for u in ["https://vk.com/audio-1_1", "https://vk.com/audiocatalog"]:
    h = get(u, VKH)
    out.append("VK %s len=%d" % (u, len(h)))

# VK: поиск через section=audio в обычном поиске
for u in ["https://vk.com/search?q=daft+punk", "https://vk.com/search?c%5Bq%5D=daft+punk&c%5Ba%5D=1"]:
    h = get(u, VKH)
    out.append("VK %s len=%d" % (u, len(h)))
    for pat in ['"artist"', 'storage', 'audio', 'owner_id']:
        c = h.count(pat)
        if c:
            i = h.find(pat)
            out.append("   '%s' count=%d sample=%s" % (pat, c, h[max(0, i-80):i+300].replace('\n', ' ')[:400]))

# VK: попробуем получить токен через логин-страницу (анонимный)
tok = get("https://login.vk.com/?act=login", VKH)
out.append("VK login len=%d" % len(tok))
m = re.findall(r'name="("?(?:lx|recaptcha|ip_h|lg_h|_form_name)"?)"[^>]*value="([^"]*)"', tok)
out.append("VK login fields=%s" % m[:10])

# VK: api.vk.com с заголовком X-Client
for hdr in [{"X-Client": "android"}, {"X-Client": "web"}, {"X-Client-Version": "5.199"}]:
    u = "https://api.vk.com/method/audio.search?q=daft+punk&count=5&v=5.199"
    r = get(u, {**VKH, **hdr})
    out.append("VK API hdr=%s len=%d head=%s" % (hdr, len(r), r[:300].replace('\n', ' ')))

# ============ SPOTIFY ============
# Googlebot UA на поиск
sh = get("https://open.spotify.com/search/daft%20punk", GOOG)
out.append("SP googlebot len=%d" % len(sh))
for pat in ['spotify:track:', 'audioPreview', 'ab67616d0000', 'trackList', 'data-testid', 'searchResult']:
    c = sh.count(pat)
    if c:
        i = sh.find(pat)
        out.append("SP gb '%s' count=%d sample=%s" % (pat, c, sh[max(0, i-100):i+500].replace('\n', ' ')[:600]))

# Токен с разных хостов
for host in ["https://open.spotify.com/get_access_token?reason=transport&productType=web_player",
             "https://spotify.com/get_access_token?reason=transport&productType=web_player",
             "https://api.spotify.com/v1/me/player",
             "https://embed.spotify.com/get_access_token"]:
    t = get(host, GOOG)
    out.append("SP host %s len=%d head=%s" % (host, len(t), t[:300]))

# API с токеном из предыдущего шага (если есть)
access = ""
t = get("https://open.spotify.com/get_access_token?reason=transport&productType=web_player", GOOG)
try:
    access = json.loads(t).get("accessToken", "")
except Exception:
    pass
out.append("SP access=%s" % access[:60])

if access:
    api = get("https://api.spotify.com/v1/search?q=daft+punk&type=track&limit=10", {"Authorization": "Bearer " + access})
    out.append("SP api len=%d head=%s" % (len(api), api[:1500]))

# Pathfinder с токеном
q = urllib.parse.quote(json.dumps({"searchTerm": "daft punk", "offset": 0, "limit": 10, "includeZeroResults": True}))
pf = get("https://api-partner.spotify.com/pathfinder/v1/query?operationName=fetchSearch&variables=" + q + "&extensions=%7B%22persistedQuery%22%3A%7B%22version%22%3A1%7D%7D",
         {"Authorization": "Bearer " + access} if access else None)
out.append("SP pathfinder len=%d head=%s" % (len(pf), pf[:1500]))

# Embed трека — превью
for tid in ["1Xu7rSdycX0Hri6ztWA5Wz", "0KZi2EIPlUGzm75Mcp9MGo"]:
    e = get("https://open.spotify.com/embed/track/" + tid)
    out.append("SP embed/track/%s len=%d" % (tid, len(e)))
    m2 = re.search(r'"audioPreview":\{"format":"([^"]+)","url":"([^"]+)"\}', e)
    if m2:
        out.append("   SP preview format=%s url=%s" % (m2.group(1), m2.group(2)))
    m3 = re.search(r'"coverArt":\{"sources":\[\{"height":null,"width":null,"url":"([^"]+)"\}', e)
    if m3:
        out.append("   SP cover=%s" % m3.group(1))

open('probe12_out.txt', 'w', encoding='utf-8').write('\n'.join(out))
print('done', len(out))
