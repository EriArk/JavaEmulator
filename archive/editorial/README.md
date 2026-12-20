# Reading room · editorial rules

Start at [the journal](PROGRESS.md). Historical data lives with the exhibits, tours and game catalogue. Evidence files here explain the selection and limits of facts. Do not regenerate edited prose from older replacement lists or web snapshots.

1. Ask a question about this object. Try a local-language manual, catalogue, maker, author or contemporary test. Read the passage and compare dates, editions and scope. Trace a retelling to its speaker where possible. Record the edition, byline or publisher, language, date if known, URL, locator, supported claims and uncertainty. Distinguish contemporary reporting from a first-person interview, a later recollection and reverse engineering. Leave unknown quantities unknown.
2. Start with something the visitor can see, hear or do. The case label should stand on its own, normally in 60–100 English words. Relate the software rules and business to a developer's or player's choices. Give a specific model its own portrait. For a self-contained machine a continuous story works. Use short paragraphs with useful subheads. Reduce scope when evidence runs out. Avoid interchangeable endings, invented memories and unmeasured claims about popularity.
3. Read a route as a whole. One scene per stop, usually 40–80 words. The guide can direct attention. Preserve sequence, IDs, links and optional play even when a game is absent. Distinguish a historical edition from a modern port or an original archive game. Check the controls against the actual version.
4. Work in the eight shared languages and the two additional website languages together. Keep Arabic and Hebrew under `web/` with the same exhibit IDs, section order, source indices and stop IDs. Compare proper names, numbers, units, dates, quotations, speaker and degree of certainty. Translate for meaning and rhythm. Keep the source's original title in its own language. A complete field set is a structural check. Do not describe it as native review.
5. Treat photo evidence, illustration references, game licences and historical sources separately. Use source labels that remain meaningful offline. Never import a picture solely because a page provided a fact. Preserve licence terms and attribution. Direct corrections to the existing feedback channel with an ID, a precise suggested change and evidence.
6. Check the canonical data, built assets, signed updates, public HTML and a cached device independently. Track source, build, deployment and review states separately. Never describe an unpublished draft as live.

## Local checks

Run these commands at the repository root after editing the museum.

```sh
node archive/platform-history/validate.mjs
python3 -B tools/archive/test_museum_edition.py
python3 -B tools/archive/test_museum_coverage.py
```

For a release, export to an empty work directory with
`python3 -B tools/archive/museum_edition.py --complete --web --json "$work/edition.json" --assets "$work/assets"`.
Compare the results with the signed records, APK and the website. Keep
the export and the app on the same revision. Record real rendered checks
separately from schema tests.
