# -*- coding: utf-8 -*-
import urllib.request, urllib.parse, json, ssl, re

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

# 1. Пробуем разные URL для поиска аудио
urls = [
    "https://vk.com/audio?q=daft+punk",
    "https://vk.com/audio-1_1",
    "https://vk.com/audio-2000000001_1",
    "https://vk.com/audiocatalog?q=daft+punk",
    "https://vk.com/audios-1",
    "https://vk.com/audio5?q=daft+punk",
    "https://vk.com/feed?section=audio&q=daft+punk",
    "https://vk.com/search?q=daft+punk&section=people",
]
for u in urls:
    h = get(u, VKH)
    out.append("VK %s len=%d" % (u, len(h)))
    for pat in ['"artist"', 'storage', '"title"', 'owner_id', 'audio_row', 'duration']:
        c = h.count(pat)
        if c:
            i = h.find(pat)
            out.append("   '%s' count=%d sample=%s" % (pat, c, h[max(0,i-80):i+300].replace('\n',' ')[:400]))

# 2. Пробуем API с разными версиями
for v in ["5.199", "5.131", "5.101", "5.95"]:
    u = "https://api.vk.com/method/audio.search?q=daft+punk&count=5&v=" + v
    r = get(u, VKH)
    out.append("VK API v=%s len=%d head=%s" % (v, len(r), r[:300].replace('\n',' ')))

# 3. Пробуем через web.api.vk.com
u = "https://web.api.vk.com/method/audio.search?q=daft+punk&count=5&v=5.199"
r = get(u, VKH)
out.append("VK web.api len=%d head=%s" % (len(r), r[:400].replace('\n',' ')))

# 4. Пробуем через m.vk.com с разными параметрами
for u in [
    "https://m.vk.com/audio?q=daft+punk",
    "https://m.vk.com/audio-1_1",
    "https://m.vk.com/audiocatalog?q=daft+punk",
]:
    h = get(u, {"User-Agent": DESK["User-Agent"]})
    out.append("VK m %s len=%d" % (u, len(h)))
    for pat in ['"artist"', 'storage', '"title"', 'owner_id', 'audio']:
        c = h.count(pat)
        if c:
            i = h.find(pat)
            out.append("   '%s' count=%d sample=%s" % (pat, c, h[max(0,i-80):i+300].replace('\n',' ')[:400]))

# 5. Ищем в HTML десктопной страницы все JSON-блоки
html = get("https://vk.com/audio?q=daft+punk", VKH)
out.append("VK desktop len=%d" % len(html))

# Ищем все <script> с JSON
scripts = re.findall(r'<script[^>]*>(.*?)</script>', html, re.S)
out.append("VK scripts=%d" % len(scripts))

# Ищем блоки с данными
for i, s in enumerate(scripts):
    s2 = s.strip()
    if len(s2) > 1000 and ('audio' in s2.lower() or 'artist' in s2.lower()):
        out.append("VK script %d len=%d head=%s" % (i, len(s2), s2[:500].replace('\n',' ')))
        # Ищем конкретные паттерны
        for pat in ['"artist"', 'storage', '"title"', 'owner_id', 'duration', '"url"']:
            c = s2.count(pat)
            if c:
                idx = s2.find(pat)
                out.append("   s%d '%s' count=%d sample=%s" % (i, pat, c, s2[max(0,idx-80):idx+400].replace('\n',' ')[:500]))

# 6. Ищем данные в window.vk или других глобальных объектах
for pat in ['window.vk', 'window.ssg', 'window.__', 'var audio', 'audioData']:
    c = html.count(pat)
    if c:
        i = html.find(pat)
        out.append("VK global '%s' count=%d sample=%s" % (pat, c, html[max(0,i-50):i+500].replace('\n',' ')[:600]))

# 7. Пробуем получить аудио через конкретные ID
# Сначала найдём какие-то ID в HTML
id_matches = re.findall(r'audio[-_]?(\d+)[-_](\d+)', html)
out.append("VK audio id matches=%d sample=%s" % (len(id_matches), id_matches[:10] if id_matches else 'none'))

# Пробуем al_audio.php с разными параметрами
for params in [
    "al=1&act=load&owner_id=-1&audio_ids=1",
    "al=1&act=load&owner_id=2000000001&count=10",
    "al=1&act=search&q=daft+punk&offset=0&count=30",
    "al=1&act=load_audio&q=daft+punk",
]:
    u = "https://vk.com/al_audio.php?" + params
    t = get(u, {**VKH, "X-Requested-With": "XMLHttpRequest"})
    out.append("VK al %s len=%d head=%s" % (params, len(t), t[:800].replace('\n',' ')))

open('probe11_out.txt','w',encoding='utf-8').write('\n'.join(out))
print('done', len(out))
