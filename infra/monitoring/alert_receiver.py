"""Log Alertmanager notifications and optionally forward them to a webhook."""

import json
import os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.request import Request, urlopen


class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        if self.path != "/alerts":
            self.send_error(404)
            return
        try:
            length = int(self.headers.get("Content-Length", "0"))
            if length <= 0 or length > 1_000_000:
                self.send_error(413)
                return
            data = self.rfile.read(length)
            payload = json.loads(data)
            print(json.dumps({"status": payload.get("status"), "alerts": payload.get("alerts", [])}), flush=True)
            webhook = os.getenv("ALERT_WEBHOOK_URL")
            if webhook:
                request = Request(webhook, data=data, headers={"Content-Type": "application/json"}, method="POST")
                with urlopen(request, timeout=10) as response:
                    if not 200 <= response.status < 300:
                        raise RuntimeError(f"Webhook returned HTTP {response.status}")
        except Exception as error:
            print(f"Alert delivery failed: {error}", flush=True)
            self.send_error(502)
            return
        self.send_response(204)
        self.end_headers()


if __name__ == "__main__":
    ThreadingHTTPServer(("0.0.0.0", 8090), Handler).serve_forever()
