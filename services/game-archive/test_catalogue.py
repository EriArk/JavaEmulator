"""The package endpoint serves the reviewed envelope verbatim and does not need the metadata backend."""
from http.client import HTTPConnection
from http.server import ThreadingHTTPServer
import os
from pathlib import Path
import tempfile
from threading import Thread
import unittest
from unittest.mock import patch

from server import Handler


class CatalogueEndpointTest(unittest.TestCase):
    def setUp(self):
        self.http = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        self.thread = Thread(target=self.http.serve_forever, daemon=True)
        self.thread.start()

    def tearDown(self):
        self.http.shutdown()
        self.thread.join()
        self.http.server_close()

    def get(self, path="/v1/packages/catalogue"):
        connection = HTTPConnection(*self.http.server_address, timeout=2)
        try:
            connection.request("GET", path)
            response = connection.getresponse()
            return response.status, response.read()
        finally:
            connection.close()

    def test_serves_exact_bytes(self):
        manifest = Path(__file__).resolve().parents[2] / "archive/packages/catalogue.signed.json"
        with patch.dict(os.environ, ARCHIVE_SIGNED_CATALOGUE=str(manifest)):
            self.assertEqual((200, manifest.read_bytes()), self.get())
            self.assertEqual(404, self.get("/v1/packages/other")[0])

    def test_missing_or_oversize_never_masquerades_as_valid(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "catalogue"
            with patch.dict(os.environ, ARCHIVE_SIGNED_CATALOGUE=str(path)):
                self.assertEqual(503, self.get()[0])
                with path.open("wb") as f:
                    f.truncate(4 * 1024 * 1024 + 1)
                self.assertEqual(503, self.get()[0])
