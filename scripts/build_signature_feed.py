#!/usr/bin/env python3
"""Build SafeScan's signed SHA-256 feed. Never downloads malware samples."""
import csv
import datetime as dt
import json
import os
import re
import sys
import urllib.parse
import urllib.request

API_URL = "https://mb-api.abuse.ch/api/v1/"
HASH_RE = re.compile(r"^[0-9a-fA-F]{64}$")
SOURCE_ID = "safescan-combined"

def fetch_bazaar(api_key):
    body = urllib.parse.urlencode({"query": "recent_detections", "hours": "168"}).encode()
    req = urllib.request.Request(API_URL, data=body, headers={
        "Auth-Key": api_key,
        "User-Agent": "SafeScan-DefinitionBuilder/1.0",
        "Content-Type": "application/x-www-form-urlencoded",
    })
    with urllib.request.urlopen(req, timeout=45) as response:
        payload = json.loads(response.read(16 * 1024 * 1024).decode("utf-8"))
    if payload.get("query_status") != "ok":
        raise RuntimeError("MalwareBazaar API status: " + str(payload.get("query_status")))
    result = {}
    for item in payload.get("data", []):
        # Limit this source to Android package/dex formats; do not classify Windows malware as Android.
        file_type = str(item.get("file_type", "")).lower()
        mime = str(item.get("file_type_mime", "")).lower()
        if file_type not in {"apk", "dex"} and "android" not in mime:
            continue
        sha = str(item.get("sha256_hash", "")).lower()
        if not HASH_RE.fullmatch(sha):
            continue
        family = re.sub(r"[^A-Za-z0-9_. -]", "", str(item.get("signature") or "MalwareBazaar detection"))[:120]
        first_seen = parse_time(item.get("first_seen"))
        result[sha] = (family or "MalwareBazaar detection", "high", first_seen)
    return result

def parse_time(value):
    if not value:
        return ""
    try:
        return str(int(dt.datetime.strptime(value, "%Y-%m-%d %H:%M:%S").replace(tzinfo=dt.timezone.utc).timestamp() * 1000))
    except (ValueError, TypeError):
        return ""

def fetch_droidware(path):
    result = {}
    if not os.path.isfile(path):
        raise RuntimeError("Dataset file missing: " + path)
    with open(path, newline="", encoding="utf-8-sig") as handle:
        reader = csv.DictReader(handle)
        if not {"Sha256", "Label"}.issubset(reader.fieldnames or []):
            raise RuntimeError("Droidware CSV must contain Sha256 and Label columns")
        for row in reader:
            if str(row.get("Label", "")).strip() != "1":
                continue
            sha = str(row.get("Sha256", "")).strip().lower()
            if HASH_RE.fullmatch(sha):
                result[sha] = ("Droidware Android malware dataset", "known", "")
    if not result:
        raise RuntimeError("No valid malicious hashes found in Droidware CSV")
    return result

def main():
    api_key = os.environ.get("AUTHKEY", "").strip()
    if not api_key:
        raise RuntimeError("AUTHKEY secret is not configured")
    dataset_path = os.environ.get("DROIDWARE_CSV", "data/Droidware_Android_Malware_Dataset.csv")
    records = fetch_droidware(dataset_path)
    records.update(fetch_bazaar(api_key))
    now = int(dt.datetime.now(dt.timezone.utc).timestamp() * 1000)
    expires = now + 48 * 60 * 60 * 1000
    version = int(os.environ.get("GITHUB_RUN_NUMBER", "1"))
    os.makedirs("public", exist_ok=True)
    out = ["# safescan-feed-version=" + str(version),
           "# safescan-generated-at=" + str(now),
           "# safescan-expires-at=" + str(expires)]
    for sha, (name, confidence, first_seen) in sorted(records.items()):
        out.append("\t".join((sha, name.replace("\t", " "), confidence, first_seen)))
    with open("public/signatures.tsv", "w", encoding="utf-8", newline="\n") as handle:
        handle.write("\n".join(out) + "\n")
    print("Prepared", len(records), "unique SHA-256 signatures")

if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print("ERROR:", exc, file=sys.stderr)
        sys.exit(1)
