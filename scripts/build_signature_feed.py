#!/usr/bin/env python3
"""Build SafeScan's signed Android malware SHA-256 feed from MalwareBazaar.
Only hashes and metadata are retrieved; malware samples are never downloaded.
"""
import datetime as dt
import json
import os
import re
import sys
import urllib.parse
import urllib.request

API_URL = "https://mb-api.abuse.ch/api/v1/"
MAX_RESPONSE_BYTES = 16 * 1024 * 1024
HASH_RE = re.compile(r"^[0-9a-f]{64}$")
ANDROID_FILE_TYPES = {"apk"}
ANDROID_MIME_TYPES = {
    "application/vnd.android.package-archive",
    "application/x-android-package-archive",
}


def parse_time(value):
    if not value:
        return ""
    try:
        parsed = dt.datetime.strptime(value, "%Y-%m-%d %H:%M:%S").replace(tzinfo=dt.timezone.utc)
        return str(int(parsed.timestamp() * 1000))
    except (ValueError, TypeError):
        return ""


def android_signatures(payload):
    if payload.get("query_status") != "ok":
        raise RuntimeError("MalwareBazaar API status: " + str(payload.get("query_status")))
    records = {}
    for item in payload.get("data", []):
        file_type = str(item.get("file_type") or "").strip().lower()
        mime_type = str(item.get("file_type_mime") or "").strip().lower()
        if file_type not in ANDROID_FILE_TYPES and mime_type not in ANDROID_MIME_TYPES:
            continue
        sha256 = str(item.get("sha256_hash") or "").strip().lower()
        if not HASH_RE.fullmatch(sha256):
            continue
        family = re.sub(r"[^A-Za-z0-9_. -]", "", str(item.get("signature") or "").strip())[:120]
        records[sha256] = (family or "Android malware (MalwareBazaar)", "high", parse_time(item.get("first_seen")))
    if not records:
        raise RuntimeError("MalwareBazaar returned no valid Android APK detections; refusing to publish.")
    return records


def fetch_bazaar(api_key):
    body = urllib.parse.urlencode({"query": "recent_detections", "hours": "168"}).encode()
    request = urllib.request.Request(API_URL, data=body, headers={
        "Auth-Key": api_key,
        "User-Agent": "SafeScan-DefinitionBuilder/1.1",
        "Content-Type": "application/x-www-form-urlencoded",
    })
    with urllib.request.urlopen(request, timeout=45) as response:
        raw = response.read(MAX_RESPONSE_BYTES + 1)
    if len(raw) > MAX_RESPONSE_BYTES:
        raise RuntimeError("MalwareBazaar response exceeds the 16 MiB safety limit.")
    try:
        payload = json.loads(raw.decode("utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError) as exc:
        raise RuntimeError("MalwareBazaar returned invalid JSON.") from exc
    return android_signatures(payload)


def write_feed(records, output_path, version, now_ms=None):
    if not records:
        raise RuntimeError("Refusing to write an empty signature feed.")
    now = now_ms or int(dt.datetime.now(dt.timezone.utc).timestamp() * 1000)
    expires = now + 48 * 60 * 60 * 1000
    lines = [
        "# safescan-feed-version=" + str(version),
        "# safescan-generated-at=" + str(now),
        "# safescan-expires-at=" + str(expires),
    ]
    for sha256, (name, confidence, first_seen) in sorted(records.items()):
        safe_name = name.replace("\t", " ").replace("\r", " ").replace("\n", " ")
        lines.append("\t".join((sha256, safe_name, confidence, first_seen)))
    os.makedirs(os.path.dirname(output_path) or ".", exist_ok=True)
    with open(output_path, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("\n".join(lines) + "\n")


def main():
    api_key = os.environ.get("AUTHKEY", "").strip()
    if not api_key:
        raise RuntimeError("AUTHKEY GitHub Actions secret is not configured.")
    version = int(os.environ.get("GITHUB_RUN_NUMBER", "1"))
    if version <= 0:
        raise RuntimeError("GITHUB_RUN_NUMBER must be positive.")
    records = fetch_bazaar(api_key)
    write_feed(records, "public/signatures.tsv", version)
    print("Prepared", len(records), "unique Android APK SHA-256 signatures.")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print("ERROR:", exc, file=sys.stderr)
        sys.exit(1)
