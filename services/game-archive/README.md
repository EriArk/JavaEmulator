# On-demand game archive

**Game information** displays installed metadata immediately. After the player enables online information, the app posts the original game title, platform, vendor, version and interface language to `/v1/card`. The Android client renders the response and keeps it available offline. The service starts with an empty database. Installing or importing a library does not queue lookups.

Run `python3 server.py` with Python 3 in this directory. By default the service listens on loopback port 18764 and persists data in `game-archive.sqlite`. Set `ARCHIVE_DB` to a persistent writable file when deploying. Use one service process. The default Android endpoint is `https://abyssme-archive.abysstail.art/v1/card`. The named Cloudflare Tunnel runs under the archive service account and forwards the exact card and signed package catalogue paths to the loopback listener. Both user systemd services are enabled at boot. The phone connects directly over the internet. To target a different service, configure an HTTPS reverse proxy and build with `-PgameArchiveUrl=https://your-host/v1/card`. For a private USB test, `-PgameArchiveDebugUrl` can point to a forwarded loopback port.

The server ranks catalog titles and aliases by spelling, spacing and edition suffixes, and keeps different numbered sequels distinct. It checks the requested platform in Wikidata or the linked English game article’s platform field. Publisher, developer and available version information help distinguish editions. For a confirmed edition with a linked localized article, the service pairs its opening with a short detail from the gameplay or features section when available. For a game released on several platforms, the card labels shared background separately and can quote a sentence that names the matched platform. The release year for the port remains unknown unless supported. Developer, publisher and year have dedicated fields. If the evidence is sparse, the paragraph stays short. Responses include the source, article revision and license when applicable. Coverage varies by platform and language. Missing and ambiguous entries have separate display states. Source failures may be retried.

If Wikidata has no matching Mophun edition, the service checks the [Mophun games list by Sczther](https://github.com/ptnnx/Mophun/wiki/Mophun-games-list-by-Sczther). The service ranks released titles and aliases within the Mophun catalog. It returns the source and available developer credit. The source index is reused in memory for a day. Game cards are still created individually on request.

SQLite shares each resolved identity and localized result between clients. Positive entries expire after 30 days and negative entries after one day. Identical concurrent misses share a lookup. Maintainers can correct a resolved entity by placing an override named after its Wikidata ID in `ARCHIVE_CORRECTIONS`. Supported keys are descriptions, fields, year, notes and source. Existing offline copies refresh on their normal schedule.

Wikimedia lookups work without an OpenAI key. When enabled, OpenAI can resolve a short list of source-backed candidates and select summary excerpts. An invalid or inconclusive selection leaves the match ambiguous. The deployed systemd service reads optional settings from the service account’s private `~/.config/abyssme/game-archive.env` on restart. To enable it, configure `ARCHIVE_AI=1`, a server-only `OPENAI_API_KEY`, and a monthly allowance in `ARCHIVE_MONTHLY_MICROUSD` (one million units per US dollar). The server reserves 100,000 units per attempt in SQLite. Reservations are conservative spending controls, not billing measurements. Missing configuration, exhausted allowance and invalid model output fall back to the source summary.

Run the backend checks with `python3 -m unittest discover -s services/game-archive` from the repository root. Android's GameArchiveLoadingTest exercises the shared template against a delayed test endpoint.

## Genre metadata

A found schema 1 card also carries `genres` (an array of stable IDs) and
`genreSource` (`curated`, `source`, `inferred` or `unknown`). Missing and
ambiguous lookups retain their existing status. An empty list has no implicit
“other” tag. Deploy `genres.py` and the unchanged
[`game-genre-taxonomy.json`](../../design-concepts/game-genre-taxonomy.json)
beside `server.py`. The source tree uses that same file directly.

A correction for a confirmed record can set `"genres": ["sokoban", "logic-puzzle"]`
or an empty list. Otherwise the server checks Wikidata P136 identifiers and
exact labels/aliases, including labels saved before the ID field existed.
Only when those fail can the existing optional model choose canonical IDs
from a sourced description or cached excerpt for a confirmed single-platform
record. The answer must include a verbatim excerpt. This check validates the
quotation, not the accuracy of the model's interpretation. The genre cache
shares confirmed records across languages without invalidating cached reviews.
The same request size cap, AI switch and spending reservations apply.

Android keeps manual choices locally, including an explicit empty override.
The filter reads local data. Only an explicit batch request with online game
information enabled can scan a collection for missing reviews. Requests use
the ordinary five-field card query. The client checks saved cards, deduplicates
queries within the job, spaces requests by at least 2.2 seconds and retries
transport failures twice with backoff. Cancellation stops subsequent lookups.
