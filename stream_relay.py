"""Read-only relay for googlevideo streams.

Some phones/ISPs cannot fetch googlevideo URLs directly: the URL is bound to the
IP that generated it (the proxy host), so playback gets HTTP 403. The relay
fetches the audio on this machine and streams the bytes back over the LAN.

Usage: python stream_relay.py [port]   (default 8486)
   GET /relay?url=<urlencoded googlevideo url>
   Range headers are forwarded, so seeking works.
"""

import http.server
import sys
import urllib.error
import urllib.parse
import urllib.request

ALLOWED_SUFFIX = ".googlevideo.com"
CHUNK = 64 * 1024


class RelayHandler(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def do_GET(self):
        self._relay(head=False)

    def do_HEAD(self):
        self._relay(head=True)

    def _relay(self, head):
        parsed = urllib.parse.urlsplit(self.path)
        if parsed.path != "/relay":
            self.send_error(404)
            return
        target = (urllib.parse.parse_qs(parsed.query).get("url") or [""])[0]
        if not target:
            self.send_error(400, "url is required")
            return
        host = (urllib.parse.urlsplit(target).hostname or "").lower()
        if not host.endswith(ALLOWED_SUFFIX):
            self.send_error(403, "host is not allowed")
            return

        headers = {"User-Agent": "Mozilla/5.0"}
        if self.headers.get("Range"):
            headers["Range"] = self.headers["Range"]

        request = urllib.request.Request(target, headers=headers, method="HEAD" if head else "GET")
        try:
            response = urllib.request.urlopen(request, timeout=30, context=None)
        except urllib.error.HTTPError as exc:
            self.send_response(exc.code)
            self.send_header("Content-Length", "0")
            self.send_header("Connection", "close")
            self.end_headers()
            return
        except Exception:
            self.send_error(502, "upstream failed")
            return

        try:
            self.send_response(response.status)
            for name in ("Content-Type", "Content-Length", "Content-Range", "Accept-Ranges", "Last-Modified"):
                value = response.headers.get(name)
                if value:
                    self.send_header(name, value)
            self.send_header("Connection", "close")
            self.end_headers()
            if head:
                return
            while True:
                chunk = response.read(CHUNK)
                if not chunk:
                    break
                self.wfile.write(chunk)
        except (BrokenPipeError, ConnectionResetError):
            pass
        except Exception:
            pass
        finally:
            response.close()

    def log_message(self, fmt, *args):
        pass


def main():
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8486
    server = http.server.ThreadingHTTPServer(("0.0.0.0", port), RelayHandler)
    print(f"stream relay listening on 0.0.0.0:{port}")
    server.serve_forever()


if __name__ == "__main__":
    main()
