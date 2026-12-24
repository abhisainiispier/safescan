# Module 14 – Signed feed versioning and expiry

## Implemented
- Signed feed metadata requires a positive monotonically increasing version, generation timestamp, and expiry timestamp.
- Metadata is parsed only after the detached signature verifies, so the metadata itself is authenticated.
- Expired feeds and feeds generated too far in the future are rejected.
- A durable local version/generation checkpoint rejects replayed or older releases.
- The checkpoint is committed only after the signature set has been successfully replaced.
- Added parser tests for valid and missing metadata.

## Publisher format
The publisher must prepend these lines to the TSV and sign the complete resulting UTF-8 file:
```
# safescan-feed-version=12
# safescan-generated-at=1760000000000
# safescan-expires-at=1760600000000
```
The remaining rows use the existing four-column TSV schema.

## Operational note
The app's private SharedPreferences checkpoint is local rollback protection, not hardware-backed anti-rollback. Clearing app data resets it. A production release should also consider a signed recovery/key-rotation protocol and a trusted time strategy.
