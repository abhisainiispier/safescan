# SafeScan — Module 4: Malware Detection Engine

## Included
- Separate `:scanner:detection` Android library.
- SHA-256 lookup abstraction backed by Room.
- Known-threat, no-known-match and invalid-hash verdicts.
- Strict TSV signature-feed parser.
- Full-feed validation before database mutation.
- Transactional replacement of one feed source.
- Hilt binding for Room-backed signature lookup.
- Parser and detection unit tests.

## Feed format
One record per line:

```text
sha256<TAB>threat-name<TAB>confidence<TAB>first-seen-epoch-millis
```

Blank lines and lines beginning with `#` are ignored. Confidence values are limited to `known`, `high` and `medium`. The source identifier is supplied by the trusted caller, not the feed contents.

## Update security
The importer validates the complete feed before changing the database. It then replaces one source in a Room transaction. This prevents malformed content from deleting the previous source records.

This module does not download feeds. A future update module must authenticate feed contents (for example, a detached signature verified with a pinned public key), enforce HTTPS, size limits, freshness and rollback protection before importing. A hash list alone is not authenticated.

## Detection meaning
A matching SHA-256 is a known signature match. A non-matching hash means only “No known match”; it does not prove an app or file is safe. Confidence metadata is retained as source information, not converted into a fabricated threat score.

## Test
`./gradlew :scanner:detection:testDebugUnitTest`

## Validation status
Files are committed to GitHub. Gradle compilation and tests have not yet been executed in an Android SDK environment.
