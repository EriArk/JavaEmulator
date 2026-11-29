"""Compare catalog titles while keeping different numbered games distinct."""
import difflib
import re
import unicodedata


def search_title(value):
    value = re.sub(r"(?<=[a-z])(?=[A-Z])", " ", value)
    value = re.sub(r"\(tm\)|[™®]", "", value, flags=re.I)
    return " ".join(re.findall(r"[^\W_]+", unicodedata.normalize("NFKC", value).casefold()))


def score(left, right):
    left, right = search_title(left), search_title(right)
    if left == right and left:
        return 1.0
    def base(title):
        return re.sub(r"\s+(?:mobile edition|m e|j2me edition)$", "", title).replace(" ", "")
    a, b = base(left), base(right)
    if a == b and a:
        return .98
    if min(len(a), len(b)) < 5 or re.findall(r"\d+", a) != re.findall(r"\d+", b):
        return 0.0
    numerals = r"\b(?:ii|iii|iv|v|vi|vii|viii|ix|x)\b"
    if re.findall(numerals, left) != re.findall(numerals, right):
        return 0.0
    return difflib.SequenceMatcher(None, a, b, autojunk=False).ratio()


def company(name):
    name = re.split(r"\s+(?:/|brought by\b)|/", name, maxsplit=1, flags=re.I)[0]
    return re.sub(r"(?:\s+(?:incorporated|inc|limited|ltd|llc|sa|gmbh|ab|corp))+$", "", search_title(name))


def shortlist(entries):
    if not entries:
        return []
    best = max(entries.values())
    return [key for key, value in entries.items() if value >= max(.78, best - .045)]
