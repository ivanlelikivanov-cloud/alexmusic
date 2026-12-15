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
            return r.read().decode('utf-8', 'replace')
    except Exception as e:
        return 'ERR ' + str(e)

out = []
VKH = {"Origin": "https://vk.com", "Referer": "https://vk.com/"}

# ============ VK ============
# 1. Десктопная страница аудио — ищем где данные
html = get("https://vk.com/audio?q=daft+punk", VKH)
out.append("VK desktop len=%d" % len(html))

# Все скрипты
scripts = re.findall(r'<script[^>]*>(.*?)</script>', html, re.S)
out.append("VK scripts=%d" % len(scripts))
for i, s in enumerate(scripts):
    s2 = s.strip()
    if len(s2) > 500:
        out.append("VK script %d len=%d head=%s" % (i, len(s2), s2[:300].replace('\n', ' ')))
        for pat in ['"artist"', 'storage', '"title"', 'owner_id', 'duration', '"url"', 'audio_row', 'AudioRow']:
            c = s2.count(pat)
            if c:
                idx = s2.find(pat)
                out.append("   s%d '%s' count=%d sample=%s" % (i, pat, c, s2[max(0,idx-80):idx+400].replace('\n', ' ')[:500]))

# Ищем блоки с данными в HTML
for pat in ['window.__', 'window.vk', 'window.ssg', 'var audio', 'audioData', 'AudioRow', 'audio_row', 'al_audio', 'legacy_content']:
    c = html.count(pat)
    if c:
        idx = html.find(pat)
        out.append("VK global '%s' count=%d sample=%s" % (pat, c, html[max(0,idx-50):idx+600].replace('\n', ' ')[:700]))

# 2. al_audio.php с разными параметрами
for params in [
    "al=1&act=load&q=daft+punk&owner_id=-1&count=30&offset=0",
    "al=1&act=load&q=daft+punk&count=30",
    "al=1&act=search&q=daft+punk&count=30",
    "al=1&act=load&section=all&q=daft+punk",
    "al=1&act=load&q=daft+punk&need_walls=0&is_recommended=0",
]:
    u = "https://vk.com/al_audio.php?" + params
    t = get(u, {**VKH, "X-Requested-With": "XMLHttpRequest"})
    out.append("VK al %s len=%d head=%s" % (params, len(t), t[:1000].replace('\n', ' ')))
    for pat in ['"artist"', 'storage', '"title"', 'owner_id', 'duration', 'payload', 'audio']:
        c = t.count(pat)
        if c:
            i = t.find(pat)
            out.append("   '%s' count=%d sample=%s" % (pat, c, t[max(0,i-80):i+400].replace('\n', ' ')[:500]))

# 3. Мобильная версия
m = get("https://m.vk.com/audio?q=daft+punk", {"User-Agent": DESK["User-Agent"]})
out.append("VK mobile len=%d" % len(m))
for pat in ['"artist"', 'storage', '"title"', 'owner_id', 'duration', 'audio_row', 'AudioRow', 'al_audio']:
    c = m.count(pat)
    if c:
        i = m.find(pat)
        out.append("VK m '%s' count=%d sample=%s" % (pat, c, m[max(0,i-80):i+400].replace('\n', ' ')[:500]))

# 4. Страница трека
tr = get("https://vk.com/audio-1_1", VKH)
out.append("VK track page len=%d" % len(tr))
for pat in ['"artist"', 'storage', '"title"', 'owner_id', 'duration', 'audio_row', 'AudioRow']:
    c = tr.count(pat)
    if c:
        i = tr.find(pat)
        out.append("VK tr '%s' count=%d sample=%s" % (pat, c, tr[max(0,i-80):i+400].replace('\n', ' ')[:500]))

# 5. VK API с разными версиями и параметрами
for v in ["5.199", "5.131", "5.101"]:
    u = "https://api.vk.com/method/audio.search?q=daft+punk&count=5&v=" + v
    r = get(u, VKH)
    out.append("VK API v=%s len=%d head=%s" % (v, len(r), r[:400].replace('\n', ' ')))

# 6. VK BFF
u = "https://web.api.vk.com/method/audio.search?q=daft+punk&count=5&v=5.199"
r = get(u, VKH)
out.append("VK BFF len=%d head=%s" % (len(r), r[:400].replace('\n', ' ')))

# ============ SPOTIFY ============
# 1. Токен с разными заголовками
for hdr in [
    {"Accept": "application/json"},
    {"Accept": "*/*", "Referer": "https://open.spotify.com/"},
    {"Accept": "application/json", "Origin": "https://open.spotify.com", "Referer": "https://open.spotify.com/"},
]:
    t = get("https://open.spotify.com/get_access_token?reason=transport&productType=web_player", hdr)
    out.append("SP token hdr=%s len=%d head=%s" % (hdr, len(t), t[:400]))

# 2. Токен с разных хостов
for host in [
    "https://open.spotify.com/get_access_token?reason=transport&productType=web_player",
    "https://spotify.com/get_access_token?reason=transport&productType=web_player",
    "https://embed.spotify.com/get_access_token?reason=transport&productType=embed",
]:
    t = get(host)
    out.append("SP host %s len=%d head=%s" % (host, len(t), t[:400]))

# 3. Поиск через HTML — декодируем все base64 скрипты
sh = get("https://open.spotify.com/search/daft%20punk")
out.append("SP search html len=%d" % len(sh))
for i, m2 in enumerate(re.finditer(r'<script([^>]*)>(.*?)</script>', sh, re.S)):
    attrs, body = m2.group(1), m2.group(2).strip()
    out.append("SP script %d attrs=%s len=%d head=%s" % (i, attrs[:120], len(body), body[:200]))
    if body and not body.startswith('{') and not body.startswith('['):
        try:
            dec = base64.b64decode(body + '==').decode('utf-8', 'replace')
            out.append("   SP script %d b64 decoded len=%d head=%s" % (i, len(dec), dec[:400]))
            if 'spotify:track:' in dec:
                out.append("   SP script %d HAS TRACKS sample=%s" % (i, dec[:2000]))
        except Exception as e:
            out.append("   SP script %d b64 fail %s" % (i, e))

# 4. Embed плейлиста — работает
for pl in ["37i9dQZF1DXcBWIGoYBM5M", "37i9dQZF1DX0XUsuxWHRQd"]:
    e = get("https://open.spotify.com/embed/playlist/" + pl)
    out.append("SP embed/playlist/%s len=%d" % (pl, len(e)))
    for pat in ['spotify:track:', 'audioPreview', '"title"', '"subtitle"', 'coverArt']:
        c = e.count(pat)
        if c:
            i = e.find(pat)
            out.append("   SP pl '%s' count=%d sample=%s" % (pat, c, e[max(0,i-50):i+500].replace('\n', ' ')[:600]))

# 5. Embed трека
for tid in ["1Xu7rSdycX0Hri6ztWA5Wz", "0KZi2EIPlUGzm75Mcp9MGo"]:
    e = get("https://open.spotify.com/embed/track/" + tid)
    out.append("SP embed/track/%s len=%d" % (tid, len(e)))
    m3 = re.search(r'"audioPreview":\{"format":"([^"]+)","url":"([^"]+)"\}', e)
    if m3:
        out.append("   SP preview format=%s url=%s" % (m3.group(1), m3.group(2)))
    m4 = re.search(r'"coverArt":\{"sources":\[\{"height":null,"width":null,"url":"([^"]+)"\}', e)
    if m4:
        out.append("   SP cover=%s" % m4.group(1))

# 6. iTunes и Deezer как запасные
it = get("https://itunes.apple.com/search?term=daft+punk&entity=song&limit=5")
out.append("SP itunes len=%d head=%s" % (len(it), it[:800]))

dz = get("https://api.deezer.com/search?q=daft+punk&limit=5")
out.append("SP deezer len=%d head=%s" % (len(dz), dz[:800]))

open('probe13_out.txt', 'w', encoding='utf-8').write('\n'.join(out))
print('done', len(out))
