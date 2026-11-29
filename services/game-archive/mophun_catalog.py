"""On-demand fallback for Mophun titles catalogued by Sczther."""
import hashlib
from html.parser import HTMLParser
import re
import threading
import time
import urllib.request

from wikidata import UA, norm
from matching import company, score, shortlist

SOURCE = "https://github.com/ptnnx/Mophun/wiki/Mophun-games-list-by-Sczther"
RAW = "https://raw.githubusercontent.com/wiki/ptnnx/Mophun/Mophun-games-list-by-Sczther.md"
_lock = threading.Lock()
_index = {}
_expires = 0


def title_key(title):
    return " ".join(re.split(r"[\s_‐‑–—-]+", norm(title)))


class CatalogParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.row = []
        self.cell = False
        self.header = False
        self.index = {}

    def handle_starttag(self, tag, attrs):
        if tag == "tr":
            self.row = []
        elif tag == "td":
            self.cell = True
            self.row.append("")

    def handle_data(self, data):
        if self.cell:
            self.row[-1] += data

    def handle_endtag(self, tag):
        if tag == "td":
            self.cell = False
        elif tag == "tr" and len(self.row) >= 6:
            title, _, alias, developer, _, released = (v.strip() for v in self.row[:6])
            if title == "Game Name":
                self.header = alias == "Alternative Names" and developer == "Developer" and released == "Released"
            elif self.header and title and released == "Yes":
                for key in {title_key(title), title_key(alias)} - {""}:
                    self.index.setdefault(key, []).append((title, developer))


def catalog():
    global _index, _expires
    with _lock:
        if time.monotonic() >= _expires:
            req = urllib.request.Request(RAW, headers={"User-Agent": UA})
            with urllib.request.urlopen(req, timeout=5) as response:
                raw = response.read(1_000_001)
            if len(raw) > 1_000_000:
                raise OSError("Oversized Mophun catalog")
            parser = CatalogParser()
            parser.feed(raw.decode("utf-8"))
            parser.close()
            if not parser.index:
                raise OSError("Unrecognized Mophun catalog")
            _index = parser.index
            _expires = time.monotonic() + 86400
        return _index


def lookup(title, vendor, choose=None, version=""):
    entries = catalog()
    scores = {}
    for alias, rows in entries.items():
        similarity = score(title, alias)
        for row in rows:
            scores[row] = max(similarity, scores.get(row, 0))
    matches = shortlist(scores)
    if not matches:
        return {"status": "missing"}
    if vendor:
        matches = [row for row in matches if not row[1] or company(vendor) == company(row[1])]
    if len(matches) == 1 and scores[matches[0]] >= .87:
        name, developer = matches[0]
    else:
        query = (title, "Mophun", vendor, version)
        options = [dict(title=name, vendor=dev) for name, dev in matches]
        index = choose(query, options) if choose and options else None
        if index is None: return {"status":"ambiguous"}
        name, developer = matches[index]
    return {"status": "found", "id": "mophun-" + hashlib.sha256(name.encode()).hexdigest(),
            "names": {"en": name}, "descriptions": {}, "year": "",
            "fields": {"developer": [{"en": developer}] if developer else [], "publisher": [], "genre": []},
            "source": SOURCE, "attribution": "Mophun games list by Sczther"}
