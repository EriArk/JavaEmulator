"""Check the README against the published inventory and the working tester registry."""
import argparse
import csv
import difflib
import json
import re
import sqlite3
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAVA = Path("app/src/main/java/ru/playsoftware/j2meloader")
CATALOGUE = Path("docs/catalogue")


def source(path, revision):
    if revision:
        return subprocess.check_output(
            ["git", "show", f"{revision}:{path.as_posix()}"], cwd=ROOT, text=True
        )
    return (ROOT / path).read_text(encoding="utf-8")


def match(pattern, text, description):
    found = re.search(pattern, text, re.S)
    if not found:
        raise ValueError(f"Cannot read {description}")
    return found[1]


def registry(flags, revision=None):
    query = source(JAVA / "applist/LibraryQuery.java", revision)
    array = match(r'\bPLATFORMS\s*=\s*\{([^}]*)\}', query, "platform array")
    labels = json.loads(f"[{array}]")
    if labels[0] != "All platforms" or len(labels) != len(set(labels)):
        raise ValueError("Expected a single All platforms filter at ID 0 and unique shelf names")

    nav = source(JAVA / "applist/LibraryNavigation.java", revision)
    expr = match(r'boolean\s+available\(int id\)\s*\{\s*return\s+([^;]+);', nav, "availability predicate")

    def constant(ref):
        path = Path("app/src/main/java", *ref[1].split(".")).with_suffix(".java")
        return match(rf'\bint\s+{ref[2]}\s*=\s*(\d+)\s*;', source(path, revision), ref[0])

    def flag(ref):
        if ref[1] not in flags:
            raise ValueError(f"Missing build gate {ref[1]}")
        return "1" if flags[ref[1]] else "0"

    expr = re.sub(r'(ru\.[\w.]+)\.([A-Z_]+)\b', constant, expr)
    expr = re.sub(r'BuildConfig\.(\w+)', flag, expr)
    # The gallery predicate uses only integer comparisons and boolean operators.
    # Reject any new Java construct until its semantics are accounted for.
    if not re.fullmatch(r'(?:\s|\bid\b|\d+|\(|\)|==|!=|>=|<=|<|>|&&|\|\|)+', expr):
        raise ValueError("Unsupported gallery predicate: review LibraryNavigation.available")
    predicate = re.sub(r'\bid\b', ':id', expr).replace("&&", " AND ").replace("||", " OR ")
    db = sqlite3.connect(":memory:")
    try:
        enabled = {i for i in range(1, len(labels))
                   if db.execute("SELECT " + predicate, {"id": i}).fetchone()[0]}
    finally:
        db.close()
    return labels, enabled


def check_ids(expected, actual, description):
    if expected != actual:
        raise ValueError(f"{description}: missing {sorted(expected - actual)}, extra {sorted(actual - expected)}")


def inventory(published, abi):
    ids = published[abi]
    if not ids or any(type(i) is not int or i < 1 for i in ids) or ids != sorted(set(ids)):
        raise ValueError(f"Invalid or duplicate shelf IDs in published {abi}")
    return set(ids)


def categories(text, labels, enabled):
    groups = {}
    listed = set()
    display_names = set()
    group = None
    for line in text.splitlines():
        if not line or line.startswith("#"):
            continue
        if line.startswith("[") and line.endswith("]"):
            group = line[1:-1]
            if group in groups:
                raise ValueError(f"Duplicate category {group}")
            groups[group] = []
            continue
        fields = line.split("\t")
        if group is None or len(fields) not in (2, 3):
            raise ValueError(f"Invalid catalogue entry {line!r}")
        i, name = int(fields[0]), fields[-1]
        if not 0 < i < len(labels) or fields[1] != labels[i]:
            raise ValueError(f"Stale shelf ID or registry label: {line}")
        if i in listed or name in display_names:
            raise ValueError(f"Duplicate shelf ID or label: {line}")
        listed.add(i)
        display_names.add(name)
        groups[group].append((i, name))
    check_ids(enabled, listed, "Curated tester catalogue")
    return groups


def check_resources(path, labels, tester, planned, roadmap):
    methods = {"none", "bundled", "manual", "conditional", "companion", "unresolved"}
    seen = set()
    with path.open(encoding="utf-8", newline="") as stream:
        rows = csv.DictReader(stream, delimiter="\t")
        if rows.fieldnames != ["key", "platform", "provisioning", "dependency", "evidence"]:
            raise ValueError("Invalid system resource inventory columns")
        for row in rows:
            key = row["key"]
            if None in row or not all(row.values()) or key in seen or row["provisioning"] not in methods:
                raise ValueError(f"Invalid system resource row: {key}")
            if key.isdecimal():
                i = int(key)
                if i not in tester or row["platform"] != labels[i]:
                    raise ValueError(f"Stale system resource shelf: {key}")
            elif (key != "planned-" + row["platform"].casefold().replace(" ", "-")
                  or row["platform"].casefold() not in roadmap.casefold()):
                raise ValueError(f"Unknown planned platform: {key}")
            if not (ROOT / row["evidence"]).is_file():
                raise ValueError(f"Missing resource evidence: {row['evidence']}")
            seen.add(key)
    check_ids({str(i) for i in tester}, {key for key in seen if key.isdecimal()}, "System resource shelves")
    if len(seen) != planned:
        raise ValueError(f"System resource inventory has {len(seen)} rows, expected {planned}")


def replace_section(text, name, lines):
    start, end = (f"<!-- {name}:{side} -->" for side in ("start", "end"))
    if text.count(start) != 1 or text.count(end) != 1 or text.index(start) >= text.index(end):
        raise ValueError(f"Expected one ordered pair of {name} markers")
    before, tail = text.split(start)
    old, after = tail.split(end)
    newline = "\r\n" if old.startswith("\r\n") else "\n"
    return before + start + newline + newline.join(lines) + newline + end + after


def render(text, groups, published, tester, planned):
    public = inventory(published, "arm64")
    if not public <= tester or not inventory(published, "armv7") <= public:
        raise ValueError("Review the edition columns: the current editions are no longer nested")
    remaining = planned - len(tester)
    if remaining < 0:
        raise ValueError("Roadmap total is smaller than tester inventory")
    summary = ["| Public ARM64 | Combined ARM64 tester | Development roadmap |",
               "| :---: | :---: | :---: |",
               f"| **{len(public)} platforms** | **{len(tester)} platforms** | **{planned} planned platforms** |",
               f"| {published['display']} | Experimental development build | {remaining} remaining |"]
    table = [f"| Category | Public ARM64 ({len(public)}) | Additional tester platforms ({len(tester-public)}) |",
             "| --- | --- | --- |"]
    for category, entries in groups.items():
        columns = [" · ".join(name for i, name in entries if i in ids) or "—"
                   for ids in (public, tester - public)]
        table.append(f"| **{category}** ({len(entries)}) | {columns[0]} | {columns[1]} |")
    return replace_section(replace_section(text, "release-summary", summary), "platform-catalog", table)


def config_flags(config):
    return {name: value == "true" for name, value in
            re.findall(r'\bboolean\s+(\w+)\s*=\s*(true|false)\s*;', config)}


def tester_flags(data):
    properties = (data / "tester.properties").read_text().splitlines()
    flags = {}
    for line in properties:
        if line and not line.startswith("#"):
            key, value = line.split("=")
            if value not in ("true", "false") or key in flags:
                raise ValueError(f"Invalid tester gate: {line}")
            flags[key] = value == "true"
    return flags


def check_arm64_downloads(tag, download, guide):
    apk = f"https://github.com/EriArk/JavaEmulator/releases/download/{tag}/AbyssME-{tag[1:]}.apk"
    # Only the public row and the guide's download action advertise the current APK.
    row = match(r"(?m)^\| Public ARM64 \| ([^\r\n]*)", download, "Public ARM64 download row")
    if not re.search(rf"\[[^\]\n]+\]\({re.escape(apk)}\)", row):
        raise ValueError(f"Expected the README.md Public ARM64 download link to point to {apk}")
    if not re.search(rf"\[Download\b[^\]\n]*\bARM64\b[^\]\n]*\]\({re.escape(apk)}\)", guide):
        raise ValueError(f"Expected the Public ARM64 download link in docs/releases/{tag}.md to point to {apk}")


def run(args):
    data = ROOT / CATALOGUE
    published = json.loads((data / "published.json").read_text(encoding="utf-8"))
    flags = tester_flags(data)
    labels, tester = registry(flags)
    if args.tester_config:
        check_ids(tester, registry(config_flags(args.tester_config.read_text(encoding="utf-8")))[1], "Combined BuildConfig")
    if args.release_configs:
        for abi, path in zip(("arm64", "armv7"), args.release_configs):
            config = path.read_text(encoding="utf-8")
            build_type = match(r'\bBUILD_TYPE\s*=\s*"([^"]+)"', config, "build type")
            version = match(r'\bVERSION_NAME\s*=\s*"([^"]+)"', config, "APK version")
            release = published.get(f"{abi}_release", published)
            if build_type != "release" or "v" + version != release["tag"]:
                raise ValueError(f"{abi} BuildConfig does not match its published release {release['tag']}")
            old_labels, ids = registry(config_flags(config), release["revision"])
            check_ids(inventory(published, abi), ids, f"Published {abi} at {release['revision']}")
            if any(i >= len(labels) or labels[i] != old_labels[i] for i in ids):
                raise ValueError("Published shelf IDs have changed identity; review the catalogue")

    groups = categories((data / "shelves.tsv").read_text(encoding="utf-8"), labels, tester)
    roadmap = (ROOT / "docs/PLATFORM_ISSUES.md").read_text(encoding="utf-8")
    planned = int(match(r'\bof (\d+) planned shelves\b', roadmap, "roadmap total"))
    check_resources(data / "system-resources.tsv", labels, tester, planned, roadmap)
    readme = ROOT / "README.md"
    text = readme.read_bytes().decode("utf-8")
    updated = render(text, groups, published, tester, planned)
    if updated != text:
        if args.write:
            readme.write_bytes(updated.encode("utf-8"))
        else:
            raise ValueError("".join(difflib.unified_diff(text.splitlines(True), updated.splitlines(True),
                                                          "README.md", "expected README.md")))
    public = inventory(published, "arm64")
    armv7 = inventory(published, "armv7")
    # Outside the markers the author controls the wording. Report stale download guidance.
    download = match(r"(?:^|\n)## Download\r?\n(.*?)(?:\n## |$)", updated, "Download section")
    for row, content in (("Public ARM64", str(len(public))), ("Combined tester", str(len(tester))),
                         ("Public ARMv7", " and ".join(labels[i] for i in sorted(armv7)))):
        if not re.search(rf'^\| {row} \| {re.escape(content)}(?:,| \|)', download, re.M):
            raise ValueError(f"Review the authored {row} download row; expected {content}")
    guide = f"docs/releases/{published['tag']}.md"
    if f"({guide})" not in download:
        raise ValueError("Review the release notes link in the Download section")
    check_arm64_downloads(published["tag"], download, (ROOT / guide).read_text(encoding="utf-8"))
    print(f"{published['tag']}: {len(public)} public ARM64, {len(armv7)} ARMv7; "
          f"{len(tester-public)} additional tester shelves, {len(tester)} total.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write", action="store_true", help="regenerate only the two marked README sections")
    parser.add_argument("--tester-config", type=Path, help="verify against the combined generated BuildConfig.java")
    parser.add_argument("--release-configs", type=Path, nargs=2, metavar=("ARM64", "ARMV7"),
                        help="replay published inventories with generated configs and the pinned Git revision for each ABI")
    try:
        run(parser.parse_args())
    except (ValueError, OSError, subprocess.CalledProcessError, sqlite3.Error) as error:
        sys.exit(str(error))
