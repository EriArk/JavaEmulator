"""Retrieve Wikidata facts and attributed leads from linked Wikipedia articles."""
import json
import re
import unicodedata
import urllib.parse
import urllib.request

from matching import company, score, search_title, shortlist

LANGS = ("en", "ru", "de", "es", "fr", "ja", "pt", "zh")
PLATFORMS = {
    "Java ME": ["J2ME", "Java Platform, Micro Edition", "Java ME platform"],
    "Symbian": ["Symbian OS", "Series 60", "S60"], "N-Gage": ["Nokia N-Gage", "N-Gage (platform)"],
    "Palm OS": ["PalmOS"], "Pocket PC": ["Windows Mobile", "PocketPC"],
    "Flash Lite": ["Adobe Flash Lite"], "iPhone OS": ["iOS"], "Palm webOS": ["webOS"],
    "GamePark GP32": ["GP32", "Game Park 32"], "Watara Supervision": ["Supervision"],
    "Hartung Game Master": ["Game Master"], "MediaTek MRE": ["MRE"], "WIPI / SKVM": ["WIPI", "SKVM"],
    "Arduboy / FX": ["Arduboy", "Arduboy FX"], "Gamebuino Classic": ["Gamebuino"],
}
PROPS = {"developer": "P178", "publisher": "P123", "genre": "P136"}
UA = "AbyssMEGameArchive/1.0 (https://github.com/EriArk/JavaEmulator)"

def norm(text):
    return " ".join(unicodedata.normalize("NFKC", text).casefold().split())

def api(**params):
    return request_json("https://www.wikidata.org/w/api.php", params)


def request_json(endpoint, params):
    query = urllib.parse.urlencode(dict(format="json", maxlag=5, **params))
    request = urllib.request.Request(endpoint + "?" + query, headers={"User-Agent": UA})
    with urllib.request.urlopen(request, timeout=5) as response:
        raw = response.read(5_000_001)
    if len(raw) > 5_000_000:
        raise OSError("Source response too large")
    result = json.loads(raw)
    if "error" in result:
        raise OSError("Source temporarily unavailable")
    return result

def entities(ids, props):
    if not ids:
        return {}
    return api(action="wbgetentities", ids="|".join(sorted(ids)), props=props,
               languages="|".join(LANGS),
               **({"sitefilter":"|".join(lang + "wiki" for lang in LANGS)} if "sitelinks" in props else {}))["entities"]

def values(entity, prop):
    rows = [r for r in entity.get("claims", {}).get(prop, []) if r.get("rank") != "deprecated"]
    preferred = [r for r in rows if r.get("rank") == "preferred"]
    return [r["mainsnak"]["datavalue"]["value"] for r in preferred or rows if "datavalue" in r["mainsnak"]]

def refs(entity, prop):
    return [v["id"] for v in values(entity, prop) if isinstance(v, dict) and "id" in v]

def labels(entity, field="labels"):
    return {lang: v["value"] for lang, v in entity.get(field, {}).items() if isinstance(v, dict)}

def names(entity):
    result = set(map(norm, labels(entity).values()))
    for group in entity.get("aliases", {}).values():
        result.update(norm(v["value"]) for v in group)
    return result

def platform_reference(entity, accepted):
    # Wikidata can omit an edition listed in the linked game's infobox.
    article = entity.get("sitelinks", {}).get("enwiki", {}).get("title")
    if not article:
        return None
    page = request_json("https://en.wikipedia.org/w/api.php", dict(action="query", titles=article,
        prop="revisions", rvprop="content|ids", rvslots="main", rvsection=0, formatversion=2))["query"]["pages"][0]
    for revision in page.get("revisions", []):
        text = revision["slots"]["main"]["content"]
        box = re.search(r"\{\{\s*infobox[ _]+video[ _]+game\b", text, re.I)
        if not box:
            continue
        field = re.search(r"^\s*\|\s*platforms?\s*=([^\n]*(?:\n(?!\s*(?:\||\}\})).+)*)",
                          text[box.end():], re.I | re.M)
        if field and any(re.search(r"(?<!\w)" + re.escape(name) + r"(?!\w)", norm(field[1])) for name in accepted):
            return "https://en.wikipedia.org/w/index.php?oldid=" + str(revision["revid"])
    return None


def lookup(query, choose=None):
    title, platform, vendor, version, lang = query
    def search(term):
        return api(action="wbsearchentities", search=term, language=lang, uselang=lang, limit=12)["search"]
    hits = search(title)
    cleaned = search_title(title)
    if cleaned != norm(title) and not any(score(title, row.get("label", "")) >= .94 for row in hits):
        hits += search(cleaned)
    candidates = entities({r["id"] for r in hits}, "labels|aliases|claims|descriptions|sitelinks")
    scores = {i:max((score(title, n) for n in names(e)), default=0) for i,e in candidates.items()}
    possible = [e for i,e in candidates.items() if scores[i] >= .78]
    ids = sorted({i for e in possible for i in refs(e, "P400")})
    platforms = {}
    for start in range(0, len(ids), 50):
        platforms.update(entities(ids[start:start+50], "labels|aliases"))
    accepted = set(map(norm, [platform] + PLATFORMS.get(platform, [])))
    games = [e for e in possible if any(names(platforms.get(i, {})) & accepted for i in refs(e, "P400"))]
    references = {}
    if not games:
        for e in sorted(possible, key=lambda e: scores[e["id"]], reverse=True)[:3]:
            reference = platform_reference(e, accepted)
            if reference:
                references[e["id"]] = reference
                games.append(e)
    if not games:
        return {"status": "missing"}
    related = sorted({i for e in games for prop in PROPS.values() for i in refs(e, prop)})
    by_id = {}
    for start in range(0, len(related), 50):
        by_id.update(entities(related[start:start + 50], "labels|aliases"))
    if vendor:
        matching = [e for e in games if any(company(vendor) in {company(n) for n in names(by_id.get(i, {}))}
                    for prop in ("P178", "P123") for i in refs(e, prop))]
        if matching:
            games = matching
        elif any(refs(e, "P178") or refs(e, "P123") for e in games):
            return {"status": "ambiguous"}
    if version and len(games) > 1:
        matching = [game for game in games if any(isinstance(value, str) and
                    norm(value) == norm(version) for value in values(game, "P348"))]
        if matching:
            games = matching
    ids = shortlist({g["id"]:scores[g["id"]] for g in games})
    games = [g for g in games if g["id"] in ids]
    if len(games) == 1 and scores[games[0]["id"]] >= .87:
        game = games[0]
    else:
        options = [dict(title=labels(g).get(lang) or labels(g).get("en"), vendor=[
            labels(by_id[i]).get("en") for p in ("P178","P123") for i in refs(g,p) if i in by_id],
            versions=values(g,"P348")) for g in games]
        index = choose(query, options) if choose else None
        if index is None: return {"status":"ambiguous"}
        game = games[index]
    multiple = bool(references.get(game["id"])) or len(set(refs(game, "P400"))) > 1
    # Release statements on a multiplatform entry may describe a different port.
    years = {v["time"][1:5] for v in values(game, "P577")
             if isinstance(v, dict) and v.get("precision", 0) >= 9 and re.match(r"^\+\d{4}-", v.get("time", ""))}
    fields = {key: [labels(by_id[i]) for i in refs(game, prop) if i in by_id]
              for key, prop in PROPS.items()}
    articles = {lang: game["sitelinks"][lang+"wiki"]["title"] for lang in LANGS
                if lang+"wiki" in game.get("sitelinks", {})}
    return {"status": "found", "id": game["id"], "articles": articles, "platform_reference": references.get(game["id"]), "multiple_platforms": multiple, "names": labels(game), "descriptions": labels(game, "descriptions"),
            "fields": fields, "genreIds": list(refs(game, "P136")), "year": next(iter(years)) if len(years) == 1 and not multiple else "",
            "source": "https://www.wikidata.org/wiki/" + game["id"], "revision": game.get("lastrevid", 0)}

# Favor details a player can picture. All selected sentences remain verbatim
# from the same localized article and keep a link to its exact revision.
FEATURE_SECTIONS = {
    "en": ("gameplay", "features"), "ru": ("игровой процесс", "геймплей", "особенности", "факты"),
    "de": ("spielprinzip", "spielmechanik"), "es": ("jugabilidad", "modo de juego"),
    "fr": ("système de jeu", "jouabilité"), "pt": ("jogabilidade", "mecânica de jogo"),
    "ja": ("ゲーム内容", "システム"), "zh": ("玩法", "游戏玩法", "遊戲玩法"),
}


# Words indicating something the reader can actually do in the game.
PLAYER_DETAILS = {
    "en": r"\bplayers?\b|co-op|multiplayer",
    "ru": r"игрок[аиоуе]|вдво[её]м|кооператив",
    "de": r"spieler|mehrspieler", "es": r"jugador|multijugador",
    "fr": r"joueurs?|multijoueur", "pt": r"jogador|multijogador",
    "ja": r"プレイヤー|プレイ人数|対戦", "zh": r"玩家|多人|合作",
}


def sentences(text):
    for part in re.split(r"(?<=[.!?])\s+|(?<=[。！？])\s*|\n+", text):
        part = part.strip()
        if part.endswith(";"):
            part = part[:-1] + "."
        if 12 <= len(part) <= 420 and part.endswith((".", "!", "?", "。", "！", "？")) and not part.endswith("..."):
            yield part


def article_blurb(extract, lang):
    sections = re.split(r"(?m)^={2,}\s*(.*?)\s*={2,}[ \t]*$", extract)
    opening = list(sentences(sections[0]))
    if not opening:
        return ""
    selected = [opening[0]]
    for title, body in zip(sections[1::2], sections[2::2]):
        if norm(title) in FEATURE_SECTIONS[lang]:
            details = [line for line in sentences(body) if line not in selected and
                       len(line) + len(selected[0]) < 650]
            if details:
                # A sentence that names the players and the mechanism is usually
                # more informative than one that just mentions the audience.
                def relevance(line):
                    mentions_player = bool(re.search(PLAYER_DETAILS[lang], line, re.I))
                    concrete = bool(re.search(r"\d|bluetooth|wi-fi|link cable", line, re.I))
                    return (mentions_player, concrete)
                detail = max(details, key=relevance)
                selected.append(detail)
                break
    if len(selected) == 1 and len(opening) > 1 and len(opening[1]) + len(opening[0]) < 650:
        selected.append(opening[1])
    return " ".join(selected)


def edition_blurb(extract, lang, platform):
    # Keep general gameplay and the port-specific statement separate. Names in
    # reference lists and URLs are not editorial statements about an edition.
    sections = re.split(r"(?m)^={2,}\s*(.*?)\s*={2,}[ \t]*$", extract)
    opening = list(sentences(sections[0]))
    if not opening:
        return "", ""
    aliases = [platform, *PLATFORMS.get(platform, [])]
    pattern = r"(?<!\w)(?:" + "|".join(re.escape(name) for name in aliases) + r")(?!\w)"
    narrative = list(opening)
    general = opening[0]
    for title, body in zip(sections[1::2], sections[2::2]):
        if norm(title) in FEATURE_SECTIONS[lang]:
            detail = next(sentences(body), "")
            if detail and detail != general and len(detail) + len(general) < 650:
                general += " " + detail
            narrative.extend(sentences(body))
        elif norm(title) in ("history", "development", "ports", "версии", "разработка", "портирование"):
            narrative.extend(sentences(body))
    edition = next((line for line in narrative if line not in general and re.search(pattern, line, re.I)), "")
    return general, edition


def introduction(record, lang, platform):
    """Use the localized article linked by the confirmed game entity, with revision and attribution."""
    title = record.get("articles", {}).get(lang)
    if not title: return None
    base = "https://" + lang + ".wikipedia.org"
    result = request_json(base + "/w/api.php", dict(action="query", titles=title, prop="extracts|info|pageprops",
        ppprop="disambiguation", explaintext=1, exsectionformat="wiki", redirects=1, formatversion=2))
    for page in result.get("query", {}).get("pages", []):
        extract = page.get("extract", "")[:24000]
        if record.get("multiple_platforms"):
            text, edition = edition_blurb(extract, lang, platform)
        else:
            text, edition = article_blurb(extract, lang), ""
        if not text or "disambiguation" in page.get("pageprops", {}) or not page.get("lastrevid"): continue
        if text:
            return {"text":text,"edition":edition,"title":page["title"],"url":base + "/w/index.php?oldid=" + str(page["lastrevid"])}
    return None
