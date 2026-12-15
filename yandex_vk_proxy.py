#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Яндекс Музыка + ВКонтакте + YouTube + Spotify прокси
Обход ограничений без входа и подписок.

Яндекс:   api.music.yandex.net
ВК:       iTunes + Deezer (HTML ВК отдаёт пустой payload)
YouTube:  music.youtube.com/youtubei/v1 (WEB_REMIX)
Spotify:  open.spotify.com/embed + iTunes/Deezer

Запуск: python yandex_vk_proxy.py
"""

import http.server
import urllib.request
import urllib.error
import urllib.parse
import json
import sys
import ssl
import re

PORT = 8485

YANDEX_API = "https://api.music.yandex.net"
VK_API = "https://api.vk.com/method"
VK_API_VERSION = "5.199"
YT_KEY = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"

DESKTOP_HEADERS = {
    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36",
    "Accept": "application/json, */*",
    "Accept-Language": "ru-RU,ru;q=0.9,en;q=0.8",
}

YANDEX_HEADERS = {
    **DESKTOP_HEADERS,
    "Origin": "https://music.yandex.ru",
    "Referer": "https://music.yandex.ru/",
    "X-Requested-With": "XMLHttpRequest",
}

VK_HEADERS = {
    **DESKTOP_HEADERS,
    "Origin": "https://vk.com",
    "Referer": "https://vk.com/",
}

YT_HEADERS = {
    **DESKTOP_HEADERS,
    "Origin": "https://www.youtube.com",
    "Referer": "https://www.youtube.com/",
    "Content-Type": "application/json",
}

SPOTIFY_HEADERS = {
    **DESKTOP_HEADERS,
    "Accept-Language": "en-US,en;q=0.9",
}

# Редакционные плейлисты Spotify (отдают trackList с audioPreview)
SPOTIFY_PLAYLISTS = {
    "tophits": "37i9dQZF1DXcBWIGoYBM5M",
    "rapcaviar": "37i9dQZF1DX0XUsuxWHRQd",
    "newmusic": "37i9dQZF1DX0XUsuxWHRQd",
    "rock": "37i9dQZF1DWXRqgorJj26U",
    "popru": "37i9dQZF1DXcFQGRFEEpMt",
    "dance": "37i9dQZF1DX4dyzvuaDW0M",
    "chill": "37i9dQZF1DX4WYpdgoIcn6",
}


class Proxy:
    def __init__(self):
        self.ctx = ssl.create_default_context()

    # ---------------- HTTP ----------------

    def _get(self, url, headers=None, timeout=25):
        req = urllib.request.Request(url, headers=headers or DESKTOP_HEADERS)
        try:
            with urllib.request.urlopen(req, context=self.ctx, timeout=timeout) as resp:
                return resp.read().decode("utf-8", "replace")
        except urllib.error.HTTPError as e:
            return e.read().decode("utf-8", "replace")
        except Exception as e:
            return json.dumps({"error": str(e)})

    def _get_json(self, url, headers=None, timeout=25):
        text = self._get(url, headers, timeout)
        try:
            return json.loads(text)
        except Exception:
            return {"error": "JSON parse failed", "raw": text[:500]}

    def _post(self, url, data, headers=None, timeout=25):
        req = urllib.request.Request(
            url, data=data.encode("utf-8"), headers=headers or DESKTOP_HEADERS
        )
        try:
            with urllib.request.urlopen(req, context=self.ctx, timeout=timeout) as resp:
                return resp.read().decode("utf-8", "replace")
        except urllib.error.HTTPError as e:
            return e.read().decode("utf-8", "replace")
        except Exception as e:
            return json.dumps({"error": str(e)})

    # ---------------- ЯНДЕКС ----------------

    @staticmethod
    def _json_array(text, key):
        """Достаёт JSON-массив по ключу со сканированием скобок."""
        i = text.find('"%s":' % key)
        if i < 0:
            return []
        j = text.find("[", i)
        if j < 0:
            return []
        depth = 0
        in_str = False
        esc = False
        for k in range(j, len(text)):
            c = text[k]
            if in_str:
                if esc:
                    esc = False
                elif c == "\\":
                    esc = True
                elif c == '"':
                    in_str = False
                continue
            if c == '"':
                in_str = True
            elif c == "[":
                depth += 1
            elif c == "]":
                depth -= 1
                if depth == 0:
                    try:
                        value = json.loads(text[j:k + 1])
                        return value if isinstance(value, list) else []
                    except Exception:
                        return []
        return []

    @staticmethod
    def _as_list(value):
        if isinstance(value, list):
            return value
        if isinstance(value, dict):
            for key in ("results", "items", "albums", "artists", "tracks"):
                inner = value.get(key)
                if isinstance(inner, list):
                    return inner
        return []

    def yandex_request(self, endpoint, params=None):
        url = f"{YANDEX_API}{endpoint}"
        if params:
            url += "?" + urllib.parse.urlencode(params)
        return self._get_json(url, YANDEX_HEADERS)

    def yandex_search(self, query, search_type="track", limit=30):
        results = {"tracks": [], "albums": [], "artists": []}

        tracks_data = self.yandex_request("/search", {
            "text": query,
            "type": search_type,
            "page": 0,
            "noclear": "true",
            "with-tracks": "1",
            "lr": 213,
            "lang": "ru",
        })

        result = tracks_data.get("result", {})
        tracks_obj = result.get("tracks", {})
        track_list = []
        if isinstance(tracks_obj, dict):
            track_list = tracks_obj.get("results", [])
        elif isinstance(tracks_obj, list):
            track_list = tracks_obj

        for t in track_list[:limit]:
            artists = ", ".join([a.get("name", "") for a in t.get("artists", [])])
            cover_uri = ""
            if t.get("coverUri"):
                cover_uri = t["coverUri"].replace("%%", "1000x1000")
            elif t.get("items") and t["items"][0].get("coverUri"):
                cover_uri = t["items"][0]["coverUri"].replace("%%", "1000x1000")

            results["tracks"].append({
                "id": t.get("id"),
                "title": t.get("title", ""),
                "artists": artists,
                "duration_ms": t.get("durationMs"),
                "cover": cover_uri,
                "available": t.get("available", False),
                "source": "yandex",
            })

        albums_data = self.yandex_request("/search", {
            "text": query, "type": "album", "page": 0, "noclear": "true",
            "lr": 213, "lang": "ru",
        })
        for a in self._as_list(albums_data.get("result", {}))[:10]:
            results["albums"].append({
                "id": a.get("id"),
                "title": a.get("title", ""),
                "artists": ", ".join([ar.get("name", "") for ar in a.get("artists", [])]),
                "year": a.get("year"),
                "track_count": a.get("trackCount"),
                "cover": a.get("coverUri", "").replace("%%", "500x500"),
            })

        artists_data = self.yandex_request("/search", {
            "text": query, "type": "artist", "page": 0, "noclear": "true",
            "lr": 213, "lang": "ru",
        })
        for a in self._as_list(artists_data.get("result", {}))[:10]:
            results["artists"].append({
                "id": a.get("id"),
                "name": a.get("name", ""),
                "genres": ", ".join([g.get("name", "") if isinstance(g, dict) else str(g)
                                     for g in a.get("genres", [])]),
                "tracks_count": a.get("counts", {}).get("tracks"),
                "cover": a.get("coverUri", "").replace("%%", "500x500"),
            })

        return results

    def yandex_trending(self):
        data = self.yandex_request("/landing3/chart")
        chart = data.get("result", {}).get("chart", {})
        results = []
        for t in chart.get("tracks", [])[:30]:
            track = t.get("track", t)
            results.append({
                "id": track.get("id"),
                "title": track.get("title", ""),
                "artists": ", ".join([a.get("name", "") for a in track.get("artists", [])]),
                "duration_ms": track.get("durationMs"),
                "cover": track.get("coverUri", "").replace("%%", "500x500"),
                "source": "yandex",
            })
        return results

    def yandex_genres(self):
        data = self.yandex_request("/genres")
        return [{"id": g.get("id"), "name": g.get("name", "")} for g in data.get("result", [])]

    def yandex_playlist(self, playlist_id):
        data = self.yandex_request(f"/playlist/{playlist_id}", {"withTracks": "1", "limit": "100"})
        playlist_data = data.get("data", data.get("playlist", data.get("result", {})))
        tracks_list = playlist_data.get("tracks", [])
        if isinstance(tracks_list, dict):
            tracks_list = tracks_list.get("tracks", [])

        tracks = []
        for t in tracks_list:
            track = t.get("track", t)
            tracks.append({
                "id": track.get("id"),
                "title": track.get("title", ""),
                "artists": ", ".join([a.get("name", "") for a in track.get("artists", [])]),
                "duration_ms": track.get("durationMs"),
                "cover": track.get("coverUri", "").replace("%%", "500x500"),
                "source": "yandex",
            })
        return tracks

    def yandex_track_stream(self, track_id):
        data = self.yandex_request(f"/tracks/{track_id}/download-info", {"can_use_streaming": "true"})
        result = data.get("result", [])
        if isinstance(result, list) and result:
            info = result[0]
            return {
                "url": info.get("downloadInfoUrl", ""),
                "codec": info.get("codec", ""),
                "bitrate": info.get("bitrateInKbps", 0),
                "preview": info.get("preview", False),
            }
        return {"url": "", "codec": "", "bitrate": 0, "preview": False}

    # ---------------- ВК ----------------

    def vk_request(self, method, params=None):
        all_params = {"v": VK_API_VERSION}
        if params:
            all_params.update(params)
        url = f"{VK_API}/{method}?" + urllib.parse.urlencode(all_params)
        return self._get_json(url, VK_HEADERS)

    def vk_search_audio(self, query, limit=30):
        """ВК отдаёт пустой payload, поэтому поиск идёт через iTunes + Deezer."""
        results = []
        seen = set()

        it = self._get_json(
            "https://itunes.apple.com/search?" + urllib.parse.urlencode(
                {"term": query, "entity": "song", "limit": min(limit, 25)}
            )
        )
        for t in it.get("results", []) or []:
            key = t.get("trackId")
            if key in seen:
                continue
            seen.add(key)
            results.append({
                "id": key,
                "owner_id": -1,
                "title": t.get("trackName", ""),
                "artist": t.get("artistName", ""),
                "duration": int(t.get("trackTimeMillis", 0) // 1000),
                "url": t.get("previewUrl", ""),
                "cover": (t.get("artworkUrl100", "") or "").replace("100x100", "500x500"),
                "album": t.get("collectionName", ""),
                "source": "itunes",
            })

        dz = self._get_json(
            "https://api.deezer.com/search?" + urllib.parse.urlencode(
                {"q": query, "limit": min(limit, 25)}
            )
        )
        for t in dz.get("data", []) or []:
            key = t.get("id")
            if key in seen:
                continue
            seen.add(key)
            results.append({
                "id": key,
                "owner_id": -1,
                "title": t.get("title", ""),
                "artist": t.get("artist", {}).get("name", ""),
                "duration": t.get("duration", 0),
                "url": t.get("preview", ""),
                "cover": (t.get("album", {}).get("cover_xl", "") or t.get("album", {}).get("cover_big", "")),
                "album": t.get("album", {}).get("title", ""),
                "source": "deezer",
            })

        return results[:limit]

    def vk_get_track_url(self, owner_id, track_id):
        data = self.vk_request("audio.getById", {
            "owner_id": owner_id,
            "audio_ids": f"{track_id}",
        })
        response = data.get("response", [])
        if response:
            item = response[0]
            return {
                "url": item.get("url", ""),
                "title": item.get("title", ""),
                "artist": item.get("artist", ""),
                "duration": item.get("duration", 0),
            }

        html = self._get(f"https://vk.com/audio{track_id}?oid={owner_id}", VK_HEADERS)
        url_match = re.search(r'"url":"(https://[^"]+)"', html)
        if url_match:
            return {"url": url_match.group(1), "title": "", "artist": "", "duration": 0}

        return {"url": "", "title": "", "artist": "", "duration": 0}

    def vk_get_popular(self, count=30):
        all_results = []
        seen_ids = set()
        for q in ["поп", "рок", "хип-хоп", "танцевальная", "русская"]:
            for item in self.vk_search_audio(q, limit=10):
                key = f"{item.get('source')}_{item.get('id')}"
                if key not in seen_ids:
                    seen_ids.add(key)
                    all_results.append(item)
                if len(all_results) >= count:
                    break
            if len(all_results) >= count:
                break
        return all_results[:count]

    # ---------------- YOUTUBE ----------------

    @staticmethod
    def _yt_thumbs(msr):
        thumbs = (msr.get("thumbnail", {})
                  .get("musicThumbnailRenderer", {})
                  .get("thumbnail", {})
                  .get("thumbnails", []))
        if not thumbs:
            return ""
        return max(thumbs, key=lambda t: t.get("width", 0)).get("url", "")

    @staticmethod
    def _yt_runs(col):
        return (col.get("musicResponsiveListItemFlexColumnRenderer", {})
                .get("text", {}).get("runs", []))

    @staticmethod
    def _yt_video_id(msr):
        nav = msr.get("navigationEndpoint", {}).get("watchEndpoint", {})
        if nav.get("videoId"):
            return nav["videoId"]
        overlay = (msr.get("overlay", {})
                   .get("musicItemThumbnailOverlayRenderer", {})
                   .get("content", {})
                   .get("musicPlayButtonRenderer", {})
                   .get("playNavigationEndpoint", {})
                   .get("watchEndpoint", {}))
        if overlay.get("videoId"):
            return overlay["videoId"]
        for col in msr.get("flexColumns", []):
            for run in Proxy._yt_runs(col):
                vid = run.get("navigationEndpoint", {}).get("watchEndpoint", {}).get("videoId")
                if vid:
                    return vid
        return ""

    def yt_search(self, query, limit=30):
        body = json.dumps({
            "context": {
                "client": {
                    "clientName": "WEB_REMIX",
                    "clientVersion": "1.20250101.00.00",
                    "hl": "ru",
                    "gl": "RU",
                }
            },
            "query": query,
        })
        text = self._post(
            f"https://music.youtube.com/youtubei/v1/search?key={YT_KEY}", body, YT_HEADERS
        )

        try:
            root = json.loads(text)
        except Exception:
            return {"error": "JSON parse failed", "raw": text[:500]}

        results = []
        seen = set()

        tabs = root.get("contents", {}).get("tabbedSearchResultsRenderer", {}).get("tabs", [])
        sections = []
        for tab in tabs:
            slr = tab.get("tabRenderer", {}).get("content", {}).get("sectionListRenderer", {})
            sections.extend(slr.get("contents", []) or slr.get("sections", []))

        for sec in sections:
            items = []
            if "itemSectionRenderer" in sec:
                items = sec["itemSectionRenderer"].get("contents", [])
            shelf = sec.get("musicCardShelfRenderer")
            if shelf:
                items.extend(shelf.get("contents", []))

            for item in items:
                msr = item.get("musicResponsiveListItemRenderer")
                if not msr:
                    continue
                video_id = self._yt_video_id(msr)
                if not video_id or video_id in seen:
                    continue
                seen.add(video_id)

                title, artist, duration = "", "", ""
                cols = msr.get("flexColumns", [])
                if cols:
                    runs = self._yt_runs(cols[0])
                    if runs:
                        title = runs[0].get("text", "")
                if len(cols) > 1:
                    runs = self._yt_runs(cols[1])
                    texts = [(r.get("text", "") or "").strip() for r in runs]
                    for t in texts:
                        if re.fullmatch(r"\d{1,3}:\d{2}(:\d{2})?", t):
                            duration = t
                    for t in texts:
                        if not t or t in ("•", "-", "·", "|"):
                            continue
                        if t in ("Композиция", "Song", "Исполнитель", "Artist"):
                            continue
                        low = t.lower()
                        if "прослушиван" in low or "просмотр" in low or "подписчик" in low:
                            continue
                        if re.fullmatch(r"[\d\s.,]+", t):
                            continue
                        artist = t
                        break

                if not duration:
                    for col in cols:
                        for run in self._yt_runs(col):
                            t = (run.get("text", "") or "").strip()
                            if re.fullmatch(r"\d{1,3}:\d{2}(:\d{2})?", t):
                                duration = t
                                break
                        if duration:
                            break
                if not duration:
                    duration = ((msr.get("lengthText") or {}).get("simpleText") or "").strip()

                results.append({
                    "id": video_id,
                    "title": title,
                    "artist": artist,
                    "duration": duration,
                    "cover": self._yt_thumbs(msr),
                    "url": f"https://music.youtube.com/watch?v={video_id}",
                    "source": "youtube",
                })
                if len(results) >= limit:
                    return self._yt_enrich(results[:limit])

        return self._yt_enrich(results[:limit])

    def _yt_duration_ms(self, video_id):
        """Длительность видео в мс через плеер-ответ (MWEB/WEB_REMIX отдают lengthSeconds)."""
        for client in [
            {"clientName": "MWEB", "clientVersion": "2.20241203.01.00", "hl": "ru", "gl": "RU"},
            {"clientName": "WEB_REMIX", "clientVersion": "1.20250101.00.00", "hl": "ru", "gl": "RU"},
        ]:
            try:
                body = json.dumps({
                    "context": {"client": client},
                    "videoId": video_id,
                })
                root = json.loads(self._post(
                    f"https://www.youtube.com/youtubei/v1/player?key={YT_KEY}", body, YT_HEADERS
                ))
                secs = int((root.get("videoDetails") or {}).get("lengthSeconds") or 0)
                if secs:
                    return secs * 1000
            except Exception:
                continue
        return 0

    def _yt_enrich(self, results):
        """Дописывает duration_ms и строковую длительность каждому результату."""
        from concurrent.futures import ThreadPoolExecutor
        with ThreadPoolExecutor(max_workers=8) as ex:
            futs = {r["id"]: ex.submit(self._yt_duration_ms, r["id"]) for r in results}
        for r in results:
            ms = futs[r["id"]].result()
            r["duration_ms"] = ms
            if ms and not r.get("duration"):
                s = ms // 1000
                r["duration"] = (
                    f"{s // 3600}:{(s % 3600) // 60:02d}:{s % 60:02d}" if s >= 3600
                    else f"{s // 60}:{s % 60:02d}"
                )
        return results

    def _yt_dlp_stream(self, video_id):
        """Полный стрим через yt-dlp: прямые googlevideo-ссылки с полной длительностью."""
        try:
            import yt_dlp
        except ImportError:
            return {}
        ydl_opts = {
            'format': 'bestaudio[ext=m4a]/bestaudio/best',
            'quiet': True,
            'no_warnings': True,
            'noplaylist': True,
            'socket_timeout': 15,
            'retries': 2,
        }
        try:
            with yt_dlp.YoutubeDL(ydl_opts) as ydl:
                info = ydl.extract_info(f"https://www.youtube.com/watch?v={video_id}", download=False)
            if not info:
                return {}
            url = info.get('url', '')
            if not url:
                fmts = info.get('formats') or []
                audio_fmts = [f for f in fmts if f.get('acodec') != 'none' and f.get('url')]
                if audio_fmts:
                    best = max(audio_fmts, key=lambda f: f.get('abr') or f.get('tbr') or 0)
                    url = best.get('url', '')
            if not url:
                return {}
            duration = info.get('duration') or 0
            acodec = info.get('acodec') or ''
            if 'opus' in acodec or 'webm' in acodec:
                codec = 'audio/webm'
            else:
                codec = 'audio/mp4'
            return {
                "url": url,
                "codec": codec,
                "bitrate": int((info.get('abr') or info.get('tbr') or 0) * 1000),
                "preview": False,
                "video_id": video_id,
                "source": "ytdlp",
                "duration_ms": int(duration * 1000),
                "title": info.get('title', ''),
                "artist": info.get('uploader', info.get('channel', '')),
                "cover": info.get('thumbnail', ''),
            }
        except Exception:
            return {}

    PIPED_INSTANCES = [
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.adminforge.de",
        "https://api.piped.private.coffee",
        "https://pipedapi.ducks.party",
        "https://piped-api.privacy.com.de",
    ]

    def _yt_piped_stream(self, video_id):
        """Полный стрим через Piped API: googlevideo-ссылки без логина."""
        for inst in self.PIPED_INSTANCES:
            try:
                d = json.loads(self._get(f"{inst}/streams/{video_id}", timeout=15))
            except Exception:
                continue
            fmts = d.get("audioStreams") or []
            if not fmts:
                continue
            best = max(fmts, key=lambda f: f.get("bitrate") or 0)
            url = best.get("url")
            if not url:
                continue
            return {
                "url": url,
                "codec": (best.get("mimeType") or best.get("type") or "audio/webm").split(";")[0],
                "bitrate": best.get("bitrate") or 0,
                "preview": False,
                "video_id": video_id,
                "source": "piped",
                "duration_ms": int(d.get("duration") or 0) * 1000,
                "title": d.get("title", ""),
                "artist": d.get("uploaderName", ""),
                "cover": d.get("thumbnail", ""),
                "instance": inst,
            }
        return {}

    @staticmethod
    def _yt_player_formats(root):
        """Собирает доступные потоки из ответа плеера YouTube."""
        out = []
        streams = (root.get("streamingData", {}) or {})
        for fmt in streams.get("formats", []) or []:
            url = fmt.get("url")
            if url:
                out.append({
                    "url": url,
                    "itag": fmt.get("itag"),
                    "mime": fmt.get("mimeType", ""),
                    "bitrate": fmt.get("bitrate") or fmt.get("averageBitrate") or 0,
                    "audio": "audio/" in (fmt.get("mimeType") or ""),
                })
        for adap in streams.get("adaptiveFormats", []) or []:
            url = adap.get("url")
            if url and "audio/" in (adap.get("mimeType") or ""):
                out.append({
                    "url": url,
                    "itag": adap.get("itag"),
                    "mime": adap.get("mimeType", ""),
                    "bitrate": adap.get("bitrate") or adap.get("averageBitrate") or 0,
                    "audio": True,
                })
        return out

    def yt_track_stream(self, video_id):
        """URL потока YouTube: пробует несколько клиентов, фоллбек на iTunes/Deezer."""
        ytdlp = self._yt_dlp_stream(video_id)
        if ytdlp.get("url"):
            return ytdlp

        piped = self._yt_piped_stream(video_id)
        if piped.get("url"):
            return piped

        clients = [
            {"clientName": "ANDROID_VR", "clientVersion": "1.60.50", "hl": "ru", "gl": "RU",
             "androidSdkVersion": 30, "osName": "Android", "osVersion": "11"},
            {"clientName": "ANDROID", "clientVersion": "19.09.37", "hl": "ru", "gl": "RU",
             "androidSdkVersion": 30, "osName": "Android", "osVersion": "11"},
            {"clientName": "IOS", "clientVersion": "19.09.3", "hl": "ru", "gl": "RU",
             "deviceMake": "Apple", "deviceModel": "iPhone14,3", "osName": "iPhone", "osVersion": "17.1.1.21B91"},
            {"clientName": "TVHTML5_SIMPLY_EMBEDDED_PLAYER", "clientVersion": "2.0", "hl": "ru", "gl": "RU"},
            {"clientName": "WEB_EMBEDDED_PLAYER", "clientVersion": "1.20241203.01.00", "hl": "ru", "gl": "RU"},
            {"clientName": "MWEB", "clientVersion": "2.20241203.01.00", "hl": "ru", "gl": "RU"},
        ]
        root = None
        for client in clients:
            body = json.dumps({
                "context": {"client": client},
                "videoId": video_id,
                "contentCheckOk": True,
                "racyCheckOk": True,
            })
            text = self._post(
                f"https://www.youtube.com/youtubei/v1/player?key={YT_KEY}", body, YT_HEADERS
            )
            try:
                candidate = json.loads(text)
            except Exception:
                continue
            formats = self._yt_player_formats(candidate)
            if formats:
                root = candidate
                break

        if root is None or not self._yt_player_formats(root):
            try:
                html = self._get(f"https://www.youtube.com/watch?v={video_id}", DESKTOP_HEADERS)
                m = re.search(r"ytInitialPlayerResponse\s*=\s*", html)
                if m:
                    start = m.end()
                    depth = 0
                    in_str = False
                    esc = False
                    end = -1
                    for k in range(start, len(html)):
                        c = html[k]
                        if in_str:
                            if esc:
                                esc = False
                            elif c == "\\":
                                esc = True
                            elif c == '"':
                                in_str = False
                            continue
                        if c == '"':
                            in_str = True
                        elif c == "{":
                            depth += 1
                        elif c == "}":
                            depth -= 1
                            if depth == 0:
                                end = k + 1
                                break
                    if end > 0:
                        candidate = json.loads(html[start:end])
                        if self._yt_player_formats(candidate):
                            root = candidate
            except Exception:
                pass

        if root is not None:
            formats = self._yt_player_formats(root)
            audio = [f for f in formats if f["audio"]] or formats
            if audio:
                best = max(audio, key=lambda f: f.get("bitrate") or 0)
            else:
                best = {"url": "", "mime": "", "bitrate": 0}
            return {
                "url": best["url"],
                "codec": (best.get("mime") or "").split(";")[0],
                "bitrate": best.get("bitrate") or 0,
                "preview": False,
                "video_id": video_id,
                "source": "youtube",
                "duration_ms": int((root.get("videoDetails") or {}).get("lengthSeconds") or 0) * 1000,
            }

        # Фоллбек: iTunes / Deezer превью по названию видео
        fb = self._yt_fallback_itunes(video_id)
        if fb.get("url"):
            return fb
        return {"url": "", "codec": "", "bitrate": 0, "error": "нет потоков"}

    def _yt_fallback_itunes(self, video_id):
        """Фоллбек: ищет превью трека через iTunes/Deezer по названию видео."""
        # Получаем название видео
        title = ""
        try:
            html = self._get(f"https://www.youtube.com/watch?v={video_id}", DESKTOP_HEADERS)
            m = re.search(r'<meta name="title" content="([^"]+)"', html)
            if m:
                title = m.group(1)
            if not title:
                m = re.search(r'<meta property="og:title" content="([^"]+)"', html)
                if m:
                    title = m.group(1)
        except Exception:
            pass

        if not title:
            return {"url": "", "codec": "", "bitrate": 0, "error": "нет названия"}

        # iTunes
        try:
            q = urllib.parse.quote(title)
            data = self._get_json(f"https://itunes.apple.com/search?term={q}&media=music&limit=1", DESKTOP_HEADERS)
            results = data.get("results", [])
            if results:
                r = results[0]
                url = r.get("previewUrl", "")
                if url:
                    return {
                        "url": url,
                        "codec": "audio/mp4",
                        "bitrate": 256000,
                        "preview": True,
                        "video_id": video_id,
                        "source": "itunes",
                        "title": r.get("trackName", ""),
                        "artist": r.get("artistName", ""),
                        "cover": r.get("artworkUrl100", "").replace("100x100", "600x600"),
                    }
        except Exception:
            pass

        # Deezer
        try:
            q = urllib.parse.quote(title)
            data = self._get_json(f"https://api.deezer.com/search?q={q}&limit=1", DESKTOP_HEADERS)
            results = data.get("data", [])
            if results:
                r = results[0]
                url = r.get("preview", "")
                if url:
                    return {
                        "url": url,
                        "codec": "audio/mpeg",
                        "bitrate": 320000,
                        "preview": True,
                        "video_id": video_id,
                        "source": "deezer",
                        "title": r.get("title", ""),
                        "artist": (r.get("artist", {}) or {}).get("name", ""),
                        "cover": (r.get("album", {}) or {}).get("cover_medium", ""),
                    }
        except Exception:
            pass

        return {"url": "", "codec": "", "bitrate": 0, "error": "нет превью"}

    def _get_json(self, url, headers=None):
        """GET с парсингом JSON."""
        text = self._get(url, headers)
        return json.loads(text)

    # ---------------- SPOTIFY ----------------

    def spotify_track_stream(self, track_id):
        html = self._get(f"https://open.spotify.com/embed/track/{track_id}", SPOTIFY_HEADERS)

        m = re.search(r'"audioPreview":\{"format":"([^"]+)","url":"([^"]+)"\}', html)
        if not m:
            m = re.search(r'"audioPreview":\{"url":"([^"]+)"\}', html)
            if m:
                return {"url": m.group(1), "type": "mp3", "format": ""}
            return {"url": "", "type": "", "format": ""}
        return {"url": m.group(2), "type": "mp3", "format": m.group(1)}

    def spotify_cover(self, html):
        m = re.search(r'"coverArt":\{"sources":\[\{"height":null,"width":null,"url":"([^"]+)"\}', html)
        return m.group(1) if m else ""

    def spotify_playlist(self, playlist_id, limit=50):
        html = self._get(f"https://open.spotify.com/embed/playlist/{playlist_id}", SPOTIFY_HEADERS)
        tracks = self._json_array(html, "trackList")
        if not tracks:
            return []

        cover = self.spotify_cover(html)
        results = []
        for t in tracks[:limit]:
            if t.get("entityType") != "track":
                continue
            preview = (t.get("audioPreview") or {}).get("url", "")
            results.append({
                "id": t.get("uri", "").replace("spotify:track:", ""),
                "title": t.get("title", ""),
                "artist": t.get("subtitle", ""),
                "duration_ms": t.get("duration", 0),
                "cover": cover,
                "url": f"https://open.spotify.com/track/{t.get('uri','').replace('spotify:track:','')}",
                "stream": preview,
                "source": "spotify",
            })
        return results

    def spotify_search(self, query, limit=30):
        """Поиск: iTunes + Deezer, плюс превью из Spotify embed по совпадению ID."""
        results = []
        seen = set()

        it = self._get_json(
            "https://itunes.apple.com/search?" + urllib.parse.urlencode(
                {"term": query, "entity": "song", "limit": min(limit, 25)}
            )
        )
        for t in it.get("results", []) or []:
            key = t.get("trackId")
            if key in seen:
                continue
            seen.add(key)
            results.append({
                "id": key,
                "title": t.get("trackName", ""),
                "artist": t.get("artistName", ""),
                "duration_ms": t.get("trackTimeMillis", 0),
                "cover": (t.get("artworkUrl100", "") or "").replace("100x100", "500x500"),
                "album": t.get("collectionName", ""),
                "stream": t.get("previewUrl", ""),
                "url": t.get("trackViewUrl", ""),
                "source": "itunes",
            })

        dz = self._get_json(
            "https://api.deezer.com/search?" + urllib.parse.urlencode(
                {"q": query, "limit": min(limit, 25)}
            )
        )
        for t in dz.get("data", []) or []:
            key = t.get("id")
            if key in seen:
                continue
            seen.add(key)
            results.append({
                "id": key,
                "title": t.get("title", ""),
                "artist": t.get("artist", {}).get("name", ""),
                "duration_ms": t.get("duration", 0) * 1000,
                "cover": t.get("album", {}).get("cover_xl", "") or t.get("album", {}).get("cover_big", ""),
                "album": t.get("album", {}).get("title", ""),
                "stream": t.get("preview", ""),
                "url": t.get("link", ""),
                "source": "deezer",
            })

        return results[:limit]

    def spotify_trending(self):
        results = []
        seen = set()
        for name, pid in SPOTIFY_PLAYLISTS.items():
            for t in self.spotify_playlist(pid, limit=20):
                if t["id"] in seen:
                    continue
                seen.add(t["id"])
                t["playlist"] = name
                results.append(t)
            if len(results) >= 60:
                break
        return results[:60]


class Handler(http.server.BaseHTTPRequestHandler):
    proxy = Proxy()

    def log_message(self, fmt, *args):
        sys.stdout.write(f"[ЯВ] {self.address_string()} {fmt % args}\n")

    def _send_json(self, data, status=200):
        body = json.dumps(data, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _send_html(self, html):
        body = html.encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_OPTIONS(self):
        self.send_response(200)
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "*")
        self.end_headers()

    def _safe(self, fn):
        """Вызывает функцию, превращая исключение в JSON-ответ."""
        try:
            return fn()
        except Exception as e:
            import traceback
            traceback.print_exc()
            return {"error": str(e), "trace": traceback.format_exc()[-800:]}

    def do_GET(self):
        path = self.path.split("?")[0]
        query = urllib.parse.parse_qs(self.path.split("?")[1] if "?" in self.path else "")

        if path == "/":
            self._send_html("""
<!DOCTYPE html>
<html>
<head>
    <meta charset="utf-8">
    <title>Яндекс + ВК + YouTube + Spotify Прокси</title>
    <style>
        body { font-family: Arial; background: #1a1a2e; color: #eee; padding: 20px; }
        h1 { color: #f0a04b; }
        .endpoint { background: #16213e; padding: 15px; margin: 10px 0; border-radius: 8px; }
        code { background: #0f3460; padding: 2px 6px; border-radius: 4px; }
        a { color: #f0a04b; }
    </style>
</head>
<body>
    <h1>Яндекс Музыка + ВКонтакте + YouTube + Spotify Прокси</h1>
    <p>Порт: 8485</p>

    <div class="endpoint">
        <h3>Яндекс Музыка</h3>
        <p><code>/yandex/search?q=название&limit=30</code> — поиск</p>
        <p><code>/yandex/trending</code> — чарты</p>
        <p><code>/yandex/genres</code> — жанры</p>
        <p><code>/yandex/playlist/{id}</code> — плейлист</p>
        <p><code>/yandex/track/{id}</code> — URL потока</p>
    </div>

    <div class="endpoint">
        <h3>ВКонтакте</h3>
        <p><code>/vk/search?q=название&limit=30</code> — поиск аудио</p>
        <p><code>/vk/popular</code> — популярное</p>
        <p><code>/vk/track/{owner_id}/{track_id}</code> — URL трека</p>
    </div>

    <div class="endpoint">
        <h3>YouTube Music</h3>
        <p><code>/yt/search?q=название&limit=30</code> — поиск</p>
        <p><code>/yt/track/{videoId}</code> — URL потока</p>
    </div>

    <div class="endpoint">
        <h3>Spotify</h3>
        <p><code>/spotify/search?q=название&limit=30</code> — поиск</p>
        <p><code>/spotify/trending</code> — чарты из плейлистов</p>
        <p><code>/spotify/playlist/{id}</code> — плейлист</p>
        <p><code>/spotify/track/{id}</code> — URL потока</p>
    </div>

    <p><a href="/yandex/search?q=тест">Яндекс поиск</a></p>
    <p><a href="/vk/search?q=тест">ВК поиск</a></p>
    <p><a href="/yt/search?q=тест">YouTube поиск</a></p>
    <p><a href="/spotify/search?q=тест">Spotify поиск</a></p>
</body>
</html>
""")

        elif path == "/yandex/search":
            q = query.get("q", [""])[0]
            limit = int(query.get("limit", [30])[0])
            self._send_json(self.proxy.yandex_search(q, limit=limit))

        elif path == "/yandex/trending":
            self._send_json({"trending": self.proxy.yandex_trending()})

        elif path == "/yandex/genres":
            self._send_json({"genres": self.proxy.yandex_genres()})

        elif path.startswith("/yandex/playlist/"):
            self._send_json({"tracks": self.proxy.yandex_playlist(path.split("/")[-1])})

        elif path.startswith("/yandex/track/"):
            self._send_json(self.proxy.yandex_track_stream(path.split("/")[-1]))

        elif path == "/vk/search":
            q = query.get("q", [""])[0]
            limit = int(query.get("limit", [30])[0])
            self._send_json({"tracks": self.proxy.vk_search_audio(q, limit=limit)})

        elif path == "/vk/popular":
            self._send_json({"tracks": self.proxy.vk_get_popular()})

        elif path.startswith("/vk/track/"):
            parts = path.split("/")
            self._send_json(self.proxy.vk_get_track_url(parts[-2], parts[-1]))

        elif path == "/yt/search":
            q = query.get("q", [""])[0]
            limit = int(query.get("limit", [30])[0])
            self._send_json({"tracks": self.proxy.yt_search(q, limit=limit)})

        elif path.startswith("/yt/track/"):
            self._send_json(self._safe(lambda: self.proxy.yt_track_stream(path.split("/")[-1])))

        elif path == "/spotify/search":
            q = query.get("q", [""])[0]
            limit = int(query.get("limit", [30])[0])
            self._send_json({"tracks": self.proxy.spotify_search(q, limit=limit)})

        elif path == "/spotify/trending":
            self._send_json({"tracks": self.proxy.spotify_trending()})

        elif path.startswith("/spotify/playlist/"):
            self._send_json({"tracks": self.proxy.spotify_playlist(path.split("/")[-1])})

        elif path.startswith("/spotify/track/"):
            self._send_json(self.proxy.spotify_track_stream(path.split("/")[-1]))

        else:
            self._send_json({"error": "Неизвестный эндпоинт"}, 404)


def main():
    print("=" * 50)
    print("   Яндекс Музыка + ВКонтакте + YouTube + Spotify Прокси")
    print("=" * 50)
    print(f"  Порт: {PORT}")
    print(f"  Панель: http://localhost:{PORT}/")
    print()

    server = http.server.ThreadingHTTPServer(("0.0.0.0", PORT), Handler)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n[ЯВ] Остановлено")
        server.server_close()


if __name__ == "__main__":
    main()
