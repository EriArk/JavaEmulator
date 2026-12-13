"""Canonical, edition-scoped metadata. Source text never includes the search title."""
import json
import re
import unicodedata
from pathlib import Path

HERE = Path(__file__).resolve().parent
spec = HERE / "game-genre-taxonomy.json"
if not spec.exists():
    spec = HERE.parents[1] / "design-concepts" / spec.name
groups = json.loads(spec.read_bytes())["groups"]
labels = {}
aliases = {}
parents = {}


def normalize(text):
    return " ".join(re.findall(r"\w+", unicodedata.normalize("NFKC", text).casefold()))


for group in groups:
    for entry in [group, *group["genres"]]:
        code = entry["id"]
        if code in labels:
            raise ValueError(code)
        labels[code] = entry["label"]
        parents[code] = group["id"]
        for name in [code, entry["label"], *entry.get("aliases", [])]:
            aliases.setdefault(normalize(name), code)

aliases.update({"role playing video game": "role-playing", "role playing game": "role-playing",
                "shooting": "shooters", "shooter": "shooters", "racing game": "racing",
                "platform game": "platformer", "platform": "platformer", "action game": "action",
                "sports game": "sports-game", "puzzle game": "puzzle-game"})
# Wikidata P136. Keep IDs separate from translated labels for new records.
WIKIDATA = {"Q828322": "platformer", "Q54767": "puzzle-game", "Q4282636": "shooters",
            "Q270948": "action", "Q744038": "role-playing", "Q860750": "racing",
            "Q185029": "first-person-shooter", "Q23916": "adventure-game",
            "Q343568": "action-adventure", "Q380266": "third-person-shooter",
            "Q1422746": "action-rpg", "Q472055": "strategy-game", "Q868217": "sports-game",
            "Q1610017": "simulation-game", "Q846224": "fighting", "Q1044478": "shoot-em-up",
            "Q2632782": "rhythm-game"}


def classify(record, summary, ask):
    if record.get("status") != "found":
        return {"genres": [], "genreSource": "unknown"}
    if "genres" in record:
        tags = record["genres"]
        if isinstance(tags, list) and all(isinstance(t, str) and t in labels for t in tags):
            return {"genres": list(dict.fromkeys(tags)), "genreSource": "curated"}
    tags = [WIKIDATA.get(q) for q in record.get("genreIds", [])]
    for field in record["fields"].get("genre", []):
        for raw in field.values():
            tag = aliases.get(normalize(raw)) or aliases.get(normalize(re.sub(r"\s+video game$", " game", raw, flags=re.I)))
            if tag:
                tags.append(tag)
                break
    tags = list(dict.fromkeys(tag for tag in tags if tag in labels))
    if tags:
        return {"genres": tags, "genreSource": "source"}
    # Only confirmed, single-platform evidence. No inference from a bare lookup or year.
    if not record.get("multiple_platforms") and record.get("source"):
        evidence = [record.get("descriptions", {}).get("en", ""), summary]
        for text in dict.fromkeys(evidence):
            if len(text.strip()) < 48:
                continue
            schema = {"type": "object", "properties": {
                "tags": {"type": "array", "items": {"type": "string", "enum": list(labels)}},
                "quote": {"type": "string"}}, "required": ["tags", "quote"], "additionalProperties": False}
            excerpt = text[:850]
            result = ask("Select up to four genre IDs only for gameplay explicitly described. "
                         "Supply a short exact supporting gameplay quote. If uncertain return empty tags and quote.",
                         excerpt, schema)
            quote, ids = result.get("quote"), result.get("tags")
            if (isinstance(quote, str) and len(quote.strip()) >= 12 and quote in excerpt
                    and isinstance(ids, list) and 0 < len(ids) <= 4
                    and all(isinstance(t, str) and t in labels for t in ids)):
                return {"genres": list(dict.fromkeys(ids)), "genreSource": "inferred", "genreEvidence": quote}
            break
    return {"genres": [], "genreSource": "unknown"}
