import json
import unittest
from http.client import HTTPConnection
from pathlib import Path
from tempfile import TemporaryDirectory
from threading import Thread

from serve_apk import Handler, ThreadingHTTPServer


class ArtifactTests(unittest.TestCase):
    def setUp(self):
        directory = TemporaryDirectory()
        self.addCleanup(directory.cleanup)

        class TestHandler(Handler):
            apk = Path(directory.name) / "app-debug.apk"

        self.apk = TestHandler.apk
        server = ThreadingHTTPServer(("127.0.0.1", 0), TestHandler)
        thread = Thread(target=server.serve_forever, args=(0.01,))
        thread.start()
        self.addCleanup(server.server_close)
        self.addCleanup(thread.join)
        self.addCleanup(server.shutdown)
        self.client = HTTPConnection(*server.server_address, timeout=3)
        self.addCleanup(self.client.close)

    def get(self, path, expected_status):
        self.client.request("GET", path)
        response = self.client.getresponse()
        self.assertEqual(expected_status, response.status)
        return response.read()

    def test_serves_only_artifact_and_readiness(self):
        data = bytes(range(256)) * 512
        self.apk.write_bytes(data)
        self.assertEqual({"status": "ok"}, json.loads(self.get("/health", 200)))
        self.assertEqual(data, self.get("/app-debug.apk", 200))
        self.get("/serve_apk.py", 404)
        self.get("/../.env", 404)

    def test_missing_or_empty_artifact_is_unavailable(self):
        for ready_path in ("/health", "/app-debug.apk"):
            self.get(ready_path, 503)
        self.apk.touch()
        self.get("/health", 503)
        self.get("/app-debug.apk", 503)
