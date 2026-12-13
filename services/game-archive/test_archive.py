import concurrent.futures
import json
import os
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import server
import wikidata


def query(**changes):
    return dict(dict(title="Test", platform="Palm OS", vendor="", version="1", language="en"), **changes)


def example():
    return dict(status="found", id="Q100", names={"en":"Test"}, descriptions={"en":"Test game","ru":"Тестовая игра"},
                fields={"developer":[{"en":"Example"}],"genre":[],"publisher":[]},year="",source="https://example.org/ref")


class ArchiveTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        settings = patch.multiple(server, DB=str(Path(tmp.name)/"cache.sqlite"), OVERRIDES=Path(tmp.name))
        settings.start()
        self.addCleanup(settings.stop)
        server.init()

    def test_cold_concurrent_language_and_restart(self):
        with patch.object(server, "lookup", return_value=example()) as source:
            with concurrent.futures.ThreadPoolExecutor(6) as pool:
                results = list(pool.map(server.archive, [query()] * 6))
            self.assertTrue(all(r == results[0] for r in results))
            self.assertIn("Тестовая", server.archive(query(language="ru"))["summary"])
            server.init()
            self.assertEqual(server.archive(query()), results[0])
            source.assert_called_once()
            server.archive(query(platform="N-Gage"))
            server.archive(query(version="2"))
            self.assertEqual(3,source.call_count)

    def test_mophun_filename_matches_only_the_catalogued_edition(self):
        provider = server.mophun_catalog
        parser = provider.CatalogParser()
        for row in (("Game Name", "", "Alternative Names", "Developer", "Web", "Released"),
                    ("Fixture Two", "", "", "Studio", "", "Yes"),
                    ("Fixture Deluxe", "", "", "Studio", "", "Yes")):
            parser.feed("<tr>" + "".join("<td>" + field + "</td>" for field in row) + "</tr>")
        with patch.object(server, "lookup", return_value={"status":"missing"}), patch.object(provider, "catalog", return_value=parser.index):
            card = server.archive(query(title="Fixture-Two", platform="Mophun"))
            self.assertEqual("Studio", card["fields"]["developer"])
            self.assertEqual([provider.SOURCE], card["sources"])
            self.assertEqual("ambiguous", server.archive(query(title="Fixture", platform="Mophun"))["status"])
            self.assertEqual("missing", server.archive(query(title="Fixture-Two", platform="Java ME"))["status"])
            self.assertEqual("ambiguous", provider.lookup("Fixture Two", "Other")["status"])

    def test_approximate_titles_and_platform_evidence(self):
        from matching import score, company
        self.assertGreater(score("Circuit-Dash", "Circuit Dash M.E."), .9)
        self.assertLess(score("Circuit Dash 2", "Circuit Dash 3"), .78)
        self.assertEqual(company("Example Studio, Inc."), company("Example Studio"))
        entity = {"sitelinks":{"enwiki":{"title":"Example"}}}
        text = "{{Infobox video game\n|platforms = [[DOS]], [[J2ME]]\n|developer = Windows\n}}"
        response = {"query":{"pages":[{"revisions":[{"revid":123,"slots":{"main":{"content":text}}}]}]}}
        with patch.object(wikidata, "request_json", return_value=response):
            self.assertTrue(wikidata.platform_reference(entity, {"j2me"}).endswith("oldid=123"))
            self.assertIsNone(wikidata.platform_reference(entity, {"windows"}))

    def test_model_selects_only_a_supplied_candidate(self):
        options = [{"title":"Example Edition"}, {"title":"Example Classics"}]
        query = ("Example Ed.", "Mophun", "", "")
        for value, expected in [(1,1), (-1,None), (2,None), (True,None)]:
            with patch.object(server, "ask_model", return_value={"index":value}):
                self.assertEqual(expected, server.choose_game(query, options))

    def test_unknown_ambiguous_and_transient(self):
        with patch.object(server, "lookup", side_effect=[OSError(),{"status":"missing"},{"status":"ambiguous"}]) as source:
            with self.assertRaises(OSError): server.archive(query())
            for _ in range(2): self.assertEqual("missing",server.archive(query())["status"])
            self.assertEqual("ambiguous",server.archive(query(vendor="Different"))["status"])
            self.assertEqual(3,source.call_count)

    def test_spending_reservations_and_invalid_model_output(self):
        rec = example()
        rec["notes"] = {"en": ["Players swap their boards after each round."]}
        default = server.enrich(rec,"en")
        with patch.dict(os.environ,{"ARCHIVE_AI":"1","ARCHIVE_MONTHLY_MICROUSD":"100000","OPENAI_API_KEY":"test"}):
            from io import BytesIO
            malformed = BytesIO(json.dumps({"choices":[{"message":{"content":'{"indices":[99]}'}}]}).encode())
            with patch.object(server.urllib.request,"urlopen",return_value=malformed) as paid:
                self.assertEqual(default,server.enrich(rec,"en"))
                self.assertEqual(default,server.enrich(rec,"en"))
                paid.assert_called_once()

    def test_correction_and_sparse_fields(self):
        with patch.object(server, "lookup", return_value=example()):
            server.archive(query())
            (server.OVERRIDES/"Q100.json").write_text(json.dumps({"descriptions":{"en":"Corrected."}}))
            changed=server.archive(query())
            self.assertTrue(changed["summary"].startswith("Corrected."))
            self.assertEqual("",changed["fields"]["year"])

    def test_disambiguates_platform_and_conflicting_vendor(self):
        def entity(qid,label,**props):
            return {"id":qid,"labels":{"en":{"value":label}},"claims":{k:[{"mainsnak":{"datavalue":{"value":{"id":v}}}}] for k,v in props.items()}}
        entries = {e["id"]:e for e in [entity("Q1","Test",P400="Q10",P178="Q20"),entity("Q2","Test",P400="Q11"),
                    entity("Q10","Palm OS"),entity("Q11","N-Gage"),entity("Q20","Studio")]}
        with patch.object(wikidata,"api",return_value={"search":[{"id":"Q1"},{"id":"Q2"}]}), patch.object(wikidata,"entities",side_effect=lambda ids,p:{i:entries[i] for i in ids}):
            self.assertEqual("Q1",wikidata.lookup(("Test","Palm OS","Studio","","en"))["id"])
            self.assertEqual("Q2",wikidata.lookup(("Test","N-Gage","","","en"))["id"])
            self.assertEqual("ambiguous",wikidata.lookup(("Test","Palm OS","Other","","en"))["status"])
            self.assertEqual("missing",wikidata.lookup(("Test","Java ME","","","en"))["status"])

    def test_blurb_keeps_a_gameplay_detail_and_skips_reference_lists(self):
        article = ("Example is a puzzle about a lighthouse. It was released in 2005.\n"
                   "== Gameplay ==\nYou turn mirrors to guide the beam across the bay.\n"
                   "== References ==\nAn unrelated headline.")
        self.assertEqual("Example is a puzzle about a lighthouse. You turn mirrors to guide the beam across the bay.",
                         wikidata.article_blurb(article, "en"))
        self.assertEqual("Test game.", server.enrich(example(), "en"))

    def test_shared_game_history_preserves_port_context(self):
        article = ("Example is a free puzzler. A Symbian port includes a hundred levels.\n"
                   "== Gameplay ==\nPlayers line up colored stones.\n"
                   "== References ==\nA review for Palm OS appeared in 2004.")
        general, edition = wikidata.edition_blurb(article, "en", "Symbian")
        self.assertIn("Players line up colored stones.", general)
        self.assertEqual("A Symbian port includes a hundred levels.", edition)
        self.assertEqual("", wikidata.edition_blurb(article, "en", "Palm OS")[1])
        rec = dict(example(), multiple_platforms=True)
        lead = {"text": general, "edition": edition, "title":"Example", "url":"https://example.org/1"}
        with patch.object(server, "lookup", return_value=rec), patch.object(server, "introduction", return_value=lead):
            card = server.archive(query(platform="Symbian"))
        self.assertIn("About the game\n", card["summary"])
        self.assertIn("\n\nSymbian\n" + edition, card["summary"])
        self.assertEqual("", card["fields"]["year"])

    def test_localized_article_attribution_and_source_failure(self):
        rec = example()
        lead = {"text":"An example introduction.", "title":"Example", "url":"https://en.wikipedia.org/w/index.php?oldid=1"}
        with patch.object(server, "lookup", return_value=rec), patch.object(server, "introduction", side_effect=[lead,OSError()]):
            card = server.archive(query())
            self.assertEqual(lead["text"],card["summary"])
            self.assertIn(lead["url"],card["sources"])
            self.assertIn("CC BY-SA",card["attribution"])
            other = server.archive(query(language="ru"))
            self.assertTrue(other["summary"].startswith("Тестовая"))
            self.assertEqual([rec["source"]],other["sources"])


class GenreTests(unittest.TestCase):
    setUp = ArchiveTests.setUp

    def test_cache_migration_and_corrections(self):
        rec = example()
        rec["fields"]["genre"] = [{"en": "Puzzle video game"}, {"en": "FPS"}]
        key = server.digest(["card-editorial-2", rec, "Palm OS", "en"])
        server.cached(key, lambda: {"summary": "Already reviewed"}, lambda _: 120)
        with patch.object(server,"lookup",return_value=rec) as lookup, patch.object(server,"ask_model") as ai:
            self.assertEqual(["puzzle-game","first-person-shooter"],server.archive(query())["genres"])
            self.assertEqual("Already reviewed",server.archive(query())["summary"])
            (server.OVERRIDES / "Q100.json").write_text('{"genres":["snake","arcade"]}')
            self.assertEqual(["snake","arcade"],server.archive(query(language="de"))["genres"])
            lookup.assert_called_once()
            ai.assert_not_called()

    def test_evidence_and_budget(self):
        from genres import classify
        rec = example()
        quote = "push crates onto marked tiles"
        text = "In each room the player must push crates onto marked tiles to unlock the door."
        def good(*_):
            return {"tags":["sokoban"],"quote":quote}
        self.assertEqual("inferred", classify(rec,text,good)["genreSource"])
        for bad in ({"tags":["invented"],"quote":quote},{"tags":["snake"],"quote":"not in the evidence"},
                    {"tags":["snake"]}, {"tags":[{}],"quote":quote}):
            self.assertFalse(classify(rec,text,lambda *_:bad)["genres"])
        self.assertFalse(classify({"status":"ambiguous"},text,good)["genres"])
        self.assertFalse(classify(dict(rec,multiple_platforms=True),text,good)["genres"])
        self.assertFalse(classify(rec,"",good)["genres"])
        with patch.dict(os.environ,ARCHIVE_AI="1",OPENAI_API_KEY="test",ARCHIVE_MONTHLY_MICROUSD="0"), \
             patch.object(server,"reserve",wraps=server.reserve) as reserve, patch("urllib.request.urlopen") as network:
            self.assertFalse(classify(rec,text,server.ask_model)["genres"])
            reserve.assert_called_once()
            network.assert_not_called()

    def test_taxonomy(self):
        import genres
        self.assertEqual(17,len(genres.groups))
        self.assertEqual(337,len(genres.labels))
        for group in genres.groups:
            for child in group["genres"]:
                self.assertEqual(group["id"],genres.parents[child["id"]])
                for alias in child.get("aliases",[]):
                    # A short alias may also be the parent ID (RPG).
                    resolved = genres.aliases[genres.normalize(alias)]
                    self.assertIn(resolved,[child["id"],group["id"]])
        self.assertEqual("shooters",genres.parents[genres.aliases["fps"]])
        self.assertEqual("puzzle-game", genres.classify(dict(example(),genreIds=["Q54767"]),"",None)["genres"][0])
        root = Path(__file__).resolve().parents[2]/"archive/packages"
        localized = json.loads((root/"genre-labels.json").read_bytes())
        self.assertEqual(set(localized),set(wikidata.LANGS)-{"en"})
        for words in localized.values():
            self.assertEqual(set(genres.labels),set(words))
            self.assertTrue(all(name.strip() for label in words.values() for name in label.split(";")))
        for game in json.loads((root/"baseline.json").read_bytes())["games"]:
            self.assertTrue(game["genres"] and set(game["genres"]) <= set(genres.labels))


if __name__ == "__main__":
    unittest.main()
