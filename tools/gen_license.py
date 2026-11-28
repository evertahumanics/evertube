#!/usr/bin/env python3
"""evertube license generator.

Issues a device-bound license code and prints the entry to append to
docs/licenses.json (pushing it publishes the license via GitHub Pages).

    python3 tools/gen_license.py --device <ANDROID_ID>
    python3 tools/gen_license.py --device <ANDROID_ID> --count 5   # batch

The code is canonicalized by the app before hashing: upper-cased, dashes and
spaces removed. Keep the CODE itself safe — anyone holding it can activate
the bound device.
"""
import argparse
import hashlib
import secrets
import json
import sys

ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"  # no I, O, 0, 1


def sha256_hex(value: str) -> str:
    return hashlib.sha256(value.encode("utf-8")).hexdigest()


def make_code() -> str:
    raw = "".join(secrets.choice(ALPHABET) for _ in range(20))
    return "-".join(raw[i:i + 4] for i in range(0, len(raw), 4))


def canonical(code: str) -> str:
    return code.replace("-", "").replace(" ", "").strip().upper()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--device", required=True, help="the TV's device ID (shown on the license screen)")
    parser.add_argument("--count", type=int, default=1, help="generate several codes for the same device")
    args = parser.parse_args()

    device_hash = sha256_hex(args.device.strip())
    entries = []
    for _ in range(args.count):
        code = make_code()
        code_hash = sha256_hex(canonical(code))
        entries.append({"c": code_hash, "d": device_hash})
        print(f"CODE : {code}")

    print("\nAppend to docs/licenses.json:")
    print(json.dumps(entries, indent=2))


if __name__ == "__main__":
    sys.exit(main())
