import tempfile
import unittest
from pathlib import Path

from build_signature_feed import android_signatures, write_feed


class AndroidSignaturesTest(unittest.TestCase):
    def test_keeps_only_android_apk_records(self):
        android_hash = "a" * 64
        windows_hash = "b" * 64
        records = android_signatures({
            "query_status": "ok",
            "data": [
                {
                    "sha256_hash": android_hash,
                    "file_type": "apk",
                    "signature": "Test.Family",
                    "first_seen": "2026-12-29 12:00:00",
                },
                {
                    "sha256_hash": windows_hash,
                    "file_type": "exe",
                    "signature": "Windows.Family",
                },
            ],
        })
        self.assertEqual(list(records), [android_hash])
        self.assertEqual(records[android_hash][0], "Test.Family")
        self.assertEqual(records[android_hash][1], "high")
        self.assertTrue(records[android_hash][2].isdigit())

    def test_accepts_android_mime_type(self):
        sha = "c" * 64
        records = android_signatures({
            "query_status": "ok",
            "data": [{
                "sha256_hash": sha,
                "file_type": "bin",
                "file_type_mime": "application/vnd.android.package-archive",
            }],
        })
        self.assertIn(sha, records)

    def test_rejects_empty_android_dataset(self):
        with self.assertRaisesRegex(RuntimeError, "no valid Android APK"):
            android_signatures({
                "query_status": "ok",
                "data": [{"sha256_hash": "d" * 64, "file_type": "exe"}],
            })

    def test_rejects_invalid_hash(self):
        with self.assertRaisesRegex(RuntimeError, "no valid Android APK"):
            android_signatures({
                "query_status": "ok",
                "data": [{"sha256_hash": "not-a-hash", "file_type": "apk"}],
            })

    def test_writes_metadata_and_tsv(self):
        sha = "e" * 64
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "public" / "signatures.tsv"
            write_feed(
                {sha: ("Test Family", "high", "1767000000000")},
                str(path),
                version=42,
                now_ms=1767000000000,
            )
            lines = path.read_text(encoding="utf-8").splitlines()
        self.assertEqual(lines[0], "# safescan-feed-version=42")
        self.assertEqual(lines[3], sha + "\tTest Family\thigh\t1767000000000")


if __name__ == "__main__":
    unittest.main()
