import unittest
from unittest.mock import patch

import platform_catalogue as cat


class Arm64DownloadTest(unittest.TestCase):
    tag = "v1.2.3-rc.20"
    releases = "https://github.com/EriArk/JavaEmulator/releases"
    apk = f"{releases}/download/{tag}/AbyssME-1.2.3-rc.20.apk"
    prefix = "| Public ARM64 | 89 | 45 | "
    row = prefix + f"[ARM64 APK]({apk}) |"
    action = f"[Download AbyssME RC 20 for ARM64]({apk})"

    def test_other_releases_and_assets_are_independent(self):
        other = (f"[ARMv7]({self.releases}/download/v1.0.0-rc.11/AbyssME-1.0.0-rc.11-armv7.apk)\n"
                 f"[Prerelease]({self.releases}/tag/v1.2.3-rc.19)\n"
                 f"[Compare ARM64]({self.releases}/download/v1.2.3-rc.19/AbyssME-1.2.3-rc.19.apk)\n"
                 f"[Sources]({self.releases}/download/v1.2.3-rc.19/AbyssME-1.2.3-rc.19-platform-sources.zip)\n")
        cat.check_arm64_downloads(self.tag, other + self.row + "\r\n", other + self.action)

    def test_stale_or_missing_apk_in_either_document(self):
        for replacement in (self.apk.replace(self.tag, "v1.2.3-rc.19"),
                            self.apk.replace("20.apk", "19.apk"),
                            self.apk.replace("rc.20", "rc.19"),
                            self.apk + ".sha256", None):
            with self.subTest(replacement=replacement):
                row = self.row.replace(self.apk, replacement) if replacement else self.prefix + "— |"
                guide = self.action.replace(self.apk, replacement) if replacement else ""
                # A matching URL elsewhere must not mask a broken download action.
                with self.assertRaisesRegex(ValueError, "README.md"):
                    cat.check_arm64_downloads(self.tag, row + "\n" + self.action, self.action)
                with self.assertRaisesRegex(ValueError, "docs/releases/"):
                    cat.check_arm64_downloads(self.tag, self.row, guide + f"\n[Comparison]({self.apk})")


class CatalogueTest(unittest.TestCase):
    def test_standalone_handhelds_do_not_require_legacy_mame(self):
        flags = {line.split("=")[0]: False for line in
                 (cat.ROOT / cat.CATALOGUE / "tester.properties").read_text().splitlines() if "=" in line}
        _, base = cat.registry(flags)
        flags["GAMEKING_PROBE"] = True
        _, standalone = cat.registry(flags)
        self.assertEqual(standalone - base, {15, 28, 29, 37, 38, 41, 42, 43, 52, 53})
        flags["MAME_HANDHELDS_PROBE"] = True
        _, combined = cat.registry(flags)
        self.assertEqual(combined, standalone)
        flags["GAMEKING_PROBE"] = False
        self.assertEqual(cat.registry(flags)[1], base)

    def test_new_tester_shelf_requires_curation_and_stays_out_of_public(self):
        files = {
            "LibraryQuery.java": 'String[] PLATFORMS = {"All platforms","First","Second","Example"};',
            "LibraryNavigation.java": "boolean available(int id) { return id == 1 || id == 2"
                                      " || (id == 3 && BuildConfig.EXAMPLE_PROBE); }",
        }
        curated = "[Games]\n1\tFirst\n2\tSecond\n"
        published = {"arm64": [1, 2], "armv7": [1], "display": "Fixture"}
        with patch.object(cat, "source", lambda path, rev: files[path.name]):
            with self.assertRaisesRegex(ValueError, "Missing build gate EXAMPLE"):
                cat.registry({})
            labels, disabled = cat.registry({"EXAMPLE_PROBE": False})
            cat.categories(curated, labels, disabled)
            labels, enabled = cat.registry({"EXAMPLE_PROBE": True})
        with self.assertRaisesRegex(ValueError, "missing .*3"):
            cat.categories(curated, labels, enabled)
        groups = cat.categories(curated + "[Example category]\n3\tExample\n", labels, enabled)
        readme = ("intro\n<!-- release-summary:start -->\nold\n<!-- release-summary:end -->\n"
                  "image\n<!-- platform-catalog:start -->\nold\n<!-- platform-catalog:end -->\ncredits")
        updated = cat.render(readme, groups, published, enabled, 5)
        self.assertIn("| **Example category** (1) | — | Example |", updated)
        self.assertIn("Public ARM64 (2) | Additional tester platforms (1)", updated)
        self.assertIn("**3 platforms**", updated)
        for marker in ("release-summary", "platform-catalog"):
            readme = cat.replace_section(readme, marker, [])
            updated = cat.replace_section(updated, marker, [])
        self.assertEqual(readme, updated)

    def test_duplicate_stale_and_filter_ids_rejected(self):
        for rows in ("1\tGame\n1\tGame", "0\tAll platforms", "1\tOld name", "2\tGame"):
            with self.subTest(rows=rows), self.assertRaises(ValueError):
                cat.categories("[Games]\n" + rows, ["All platforms", "Game"], {1})

    def test_damaged_markers_do_not_allow_overwriting_prose(self):
        for text in ("untouched", "<!-- a:end -->text<!-- a:start -->",
                     "<!-- a:start --><!-- a:start -->text<!-- a:end -->"):
            with self.subTest(text=text), self.assertRaises(ValueError):
                cat.replace_section(text, "a", ["replacement"])

    def test_invalid_public_snapshot_rejected(self):
        for ids in ([], [0, 1], [1, 1], [2, 1]):
            with self.subTest(ids=ids), self.assertRaises(ValueError):
                cat.inventory({"arm64": ids}, "arm64")

    def test_crlf_is_preserved(self):
        text = "intro\r\n<!-- a:start -->\r\nold\r\n<!-- a:end -->\r\nfooter\r\n"
        self.assertEqual(text.replace("old", "new"), cat.replace_section(text, "a", ["new"]))


if __name__ == "__main__":
    unittest.main()
