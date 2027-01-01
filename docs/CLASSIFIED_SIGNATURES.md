# Classified research signature integration

SafeScan downloads two independently signed SHA-256 feeds from the
`research-latest` release in
`abhisainiispier/safescan-malware-db`:

- `research-malicious-signatures.tsv`
- `research-benign-signatures.tsv`

These are dataset-labelled research indicators. They are not independent
forensic confirmations and do not replace the existing trusted malware feed.

## Update and trust flow

1. WorkManager downloads both TSV files and both detached signature files over
   HTTPS. Downloads are size-limited and run off the UI thread.
2. SafeScan verifies each exact feed byte sequence using the pinned RSA public
   key already shipped with the app. The private key remains in GitHub Actions.
3. SafeScan parses the signed feed headers and checks that both files have the
   same version, generation time and expiry. Expired, future-dated, stale or
   rolled-back releases are rejected.
4. Every data row must have four tab-separated fields: SHA-256, display label,
   `dataset_label`, and the signed generation timestamp. Invalid hashes,
   unsupported basis tokens, duplicate hashes and invalid labels are rejected.
5. The app rejects a release containing the same hash in both classifications.
6. Only after both feeds pass every check are their records installed together
   in one Room transaction. A failed download, signature, metadata, parse or
   database operation leaves the previous complete classified snapshot intact.

## Local representation

Classified research records are stored in the separate `classified_signatures`
Room table. Its composite primary key is SHA-256 plus classification, so the
research feed cannot overwrite the existing production malware signature table.
A version-1 to version-2 Room migration creates the new table without deleting
existing scan history or signatures.

## Scan decision

For every calculated SHA-256 digest:

1. Check the existing trusted malware signatures.
2. Check the dataset-labelled malicious research signatures.
3. If neither malicious source matches, check the dataset-labelled benign
   signatures.
4. Otherwise return no known match.

A malicious match always wins. A benign match is saved as
`KNOWN_BENIGN` and shown as a dataset-labelled benign match. It is not
presented as proof that an APK or file is safe. A hash miss is also not proof
of safety. Missing or stale definitions remain a separate unavailable state.

For split APKs, SafeScan reports an app as known benign only when all inspected
APK splits have benign matches and none are unknown or unreadable. Any
malicious split takes priority.

## Limits

SHA-256 matching detects exact byte-for-byte matches only. Repacked or modified
files have different hashes. Source labels may be wrong or stale, and the
dataset does not guarantee coverage of all Android malware. The existing
permission audit and other scan checks remain independent of these feeds.
