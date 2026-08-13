"""Milestone 0 verification stub: receives "Minecraft -> external API" calls.

The aisoccer mod POSTs a JSON event to this endpoint when the server starts
and whenever an Action is applied
(minecraft-mod/src/main/java/com/aisoccer/mod/poc/ExternalApiNotifier.java).
Run this *before* starting the Minecraft server so the outbound calls have
something to land on.

Usage:
    python ai/tools/event_listener.py
    python ai/tools/event_listener.py --port 8765
"""
from __future__ import annotations

import argparse
import json
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


class EventHandler(BaseHTTPRequestHandler):
    def log_message(self, format: str, *args) -> None:
        return  # silence default access log; we print structured events instead

    def do_POST(self) -> None:
        length = int(self.headers.get("Content-Length", "0"))
        raw = self.rfile.read(length) if length else b"{}"
        try:
            payload = json.loads(raw.decode("utf-8"))
        except json.JSONDecodeError:
            payload = {"raw": raw.decode("utf-8", errors="replace")}

        ts = datetime.now(timezone.utc).isoformat(timespec="seconds")
        print(f"[{ts}] {self.path} <- {payload}")

        body = b'{"received": true}'
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8765)
    args = parser.parse_args()

    server = ThreadingHTTPServer((args.host, args.port), EventHandler)
    print(f"Listening for Minecraft -> external API events on http://{args.host}:{args.port} (Ctrl+C to stop)")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
