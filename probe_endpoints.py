import urllib.request, urllib.error, urllib.parse, json, hashlib, base64, hmac, ssl, time

ctx = ssl.create_default_context()
UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36'

def get(url, headers=None, timeout=25):
    req = urllib.request.Request(url, headers=headers or {'User-Agent': UA})
    try:
        with urllib.request.urlopen(req, context=ctx, timeout=timeout) as r:
            return r.status, r.read().decode('utf-8', 'replace')
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode('utf-8', 'replace')
    except Exception as e:
        return -1, str(e)

def post(url, data, headers=None, timeout=25):
    req = urllib.request.Request(url, data=data.encode('utf-8'), headers=headers or {'User-Agent': UA})
    try:
        with urllib.request.urlopen(req, context=ctx, timeout=timeout) as r:
            return r.status, r.read().decode('utf-8', 'replace')
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode('utf-8', 'replace')
    except Exception as e:
        return -1, str(e)

def show(name, url, headers=None, limit=700):
    code, text = get(url, headers)
    print('===', name, 'HTTP', code, 'LEN', len(text))
    print(text[:limit].replace(chr(10), ' '))
    print()
    return code, text

yheaders = {'User-Agent': UA, 'Referer': 'https://music.yandex.ru/', 'Origin': 'https://music.yandex.ru', 'X-Requested-With': 'XMLHttpRequest', 'Accept': 'application/json, */*'}

show('yandex search', 'https://api.music.yandex.net/search?text=' + urllib.parse.quote('поп') + '&type=track&page=0&noclear=true&with-tracks=1&lr=213&lang=ru', yheaders, 1200)
show('yandex landing chart', 'https://api.music.yandex.net/landing3/chart', yheaders, 1200)
show('yandex track download', 'https://api.music.yandex.net/tracks/153543716/download', yheaders, 500)
show('yandex track download-info plain', 'https://api.music.yandex.net/tracks/153543716/download-info?can_use_streaming=true', yheaders, 900)

secret = b'7tvSmFbyf5hJnIHhCimDDD'
ts = str(int(time.time()))
track_id = '153543716'
for quality in ['nq', 'lq', 'lossless']:
    for codecs in ['mp3', 'aac']:
        for transport in ['raw', 'default']:
            data = ts + track_id + quality + codecs + transport
            sign = base64.b64encode(hmac.new(secret, data.encode(), hashlib.sha256).digest()).decode().rstrip('=')
            url = 'https://api.music.yandex.net/tracks/' + track_id + '/download-info?can_use_streaming=true&ts=' + ts + '&sign=' + sign + '&quality=' + quality + '&codecs=' + codecs + '&transport=' + transport
            code, text = get(url, yheaders, 20)
            print('=== yandex signed', quality, codecs, transport, 'HTTP', code, 'LEN', len(text))
            print(text[:500].replace(chr(10), ' '))

vkheaders = {'User-Agent': UA, 'Referer': 'https://vk.com/', 'Accept': 'application/json, */*'}
show('vk audio.search no token v5.95', 'https://api.vk.com/method/audio.search?q=pop&count=3&v=5.95', vkheaders, 700)
show('vk audio.search no token v5.199', 'https://api.vk.com/method/audio.search?q=pop&count=3&v=5.199', vkheaders, 700)
show('vk audio.get community no token', 'https://api.vk.com/method/audio.get?owner_id=-17&count=3&v=5.199', vkheaders, 700)
show('vk server time', 'https://api.vk.com/method/utils.getServerTime?v=5.199', vkheaders, 300)

for base in ['https://api.vkplay.ru/play/vk', 'https://api.vkplay.ru/play/v1', 'https://api.vkplay.ru/v1', 'https://api.vkplay.ru/play']:
    show('vkplay ' + base + ' search', base + '/search?q=pop&limit=5&type=track', vkheaders, 500)
    show('vkplay ' + base + ' charts', base + '/charts?type=track&limit=5', vkheaders, 500)

show('vk web audio search', 'https://vk.com/audio/search?q=pop', vkheaders, 1200)
show('vk mobile audio', 'https://m.vk.com/audio?q=pop', {'User-Agent': 'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36', 'Referer': 'https://vk.com/'}, 1200)

spotify_headers = {'User-Agent': UA, 'Content-Type': 'application/x-www-form-urlencoded'}
auth = base64.b64encode(b'4dc97e5118084d50a319b729a03513e7:99d32e3054194a218894878cd1b08b6b').decode()
spotify_headers['Authorization'] = 'Basic ' + auth
code, text = post('https://accounts.spotify.com/api/token', 'grant_type=client_credentials', spotify_headers, 20)
print('=== spotify token HTTP', code, 'LEN', len(text))
print(text[:700].replace(chr(10), ' '))
print()
token = ''
try:
    token = json.loads(text).get('access_token', '')
except Exception:
    token = ''
if token:
    show('spotify search', 'https://api.spotify.com/v1/search?q=pop&type=track&limit=5&market=RU', {'User-Agent': UA, 'Authorization': 'Bearer ' + token, 'Accept': 'application/json'}, 1200)
    show('spotify playlist', 'https://api.spotify.com/v1/playlists/37i9dQZF1DX0XInS47yiW8/tracks?limit=5&market=RU', {'User-Agent': UA, 'Authorization': 'Bearer ' + token, 'Accept': 'application/json'}, 1200)

yt_headers = {'User-Agent': UA, 'Origin': 'https://music.youtube.com', 'Referer': 'https://music.youtube.com/', 'Content-Type': 'application/json'}
yt_body = json.dumps({'context': {'client': {'clientName': 'WEB_REMIX', 'clientVersion': '1.20250101.00.00', 'hl': 'ru', 'gl': 'RU'}}, 'query': 'pop'})
code, text = post('https://music.youtube.com/youtubei/v1/search?key=AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8', yt_body, yt_headers, 25)
print('=== youtube search WEB_REMIX HTTP', code, 'LEN', len(text))
print(text[:1200].replace(chr(10), ' '))
print()
yt_body_web = json.dumps({'context': {'client': {'clientName': 'WEB', 'clientVersion': '1.20250101.00.00', 'hl': 'ru', 'gl': 'RU'}}, 'query': 'pop'})
code, text = post('https://music.youtube.com/youtubei/v1/search?key=AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8', yt_body_web, yt_headers, 25)
print('=== youtube search WEB HTTP', code, 'LEN', len(text))
print(text[:1200].replace(chr(10), ' '))
