#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Offline identity and integrity checks for a locally supplied Android APK."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]

def fingerprint(value):
    if not re.fullmatch(r"(?:[a-fA-F0-9]{64}|(?:[a-fA-F0-9]{2}:){31}[a-fA-F0-9]{2})", value):
        raise ValueError("Invalid public certificate SHA-256")
    return value.replace(":", "").lower()

def one(pattern, text):
    matches = re.findall(pattern, text, re.MULTILINE)
    if len(matches) != 1:
        raise ValueError("Missing or ambiguous package metadata")
    return matches[0]

def inspect_metadata(badging, certificates, gradle, trusted, debug):
    name = one(r"^package: name='([^']+)'", badging)
    version = one(r"^package: .*?versionName='([^']+)'", badging)
    code = one(r"^package: .*?versionCode='([0-9]+)'", badging)
    if name != "org.itsecq.android" or name != one(r"^ +applicationId '([^']+)'", gradle):
        raise ValueError("Package identity mismatch")
    if version != one(r"^ +versionName '([^']+)'", gradle) or code != one(r"^ +versionCode ([0-9]+)$", gradle):
        raise ValueError("Version mismatch")
    for apk_field, build_field in (("sdkVersion", "minSdk"), ("targetSdkVersion", "targetSdk")):
        if one("^"+apk_field+r":'([0-9]+)'", badging) != one("^ +"+build_field+r" ([0-9]+)$", gradle):
            raise ValueError("SDK mismatch")
    if ("application-debuggable" in badging.splitlines()) != debug or "application-testOnly" in badging:
        raise ValueError("Incorrect application build type")
    actual = fingerprint(one(r"^Signer #[0-9]+ certificate SHA-256 digest: (\S+)$", certificates))
    if not debug:
        if actual != fingerprint(trusted or ""):
            raise ValueError("Untrusted signing certificate")
        if "CN=Android Debug" in certificates:
            raise ValueError("Debug certificate")
    return {"package":name, "version":version, "versionCode":int(code),
            "certificateSha256":actual, "check":"debug-fixture" if debug else "owner-certificate-match"}

def digest(path):
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024*1024), b""):
            h.update(chunk)
    return h.hexdigest()

def verify(apk, build_tools, trusted, debug):
    def run(name, *args):
        return subprocess.run([str(build_tools/name), *args, str(apk)], check=True,
                              capture_output=True, text=True, timeout=90).stdout
    before = digest(apk)
    certificates = run("apksigner", "verify", "--verbose", "--print-certs", "--min-sdk-version", "26")
    run("zipalign", "-c", "4")
    badging = run("aapt", "dump", "badging")
    result = inspect_metadata(badging, certificates, (ROOT/"app/build.gradle").read_text(encoding="utf-8"), trusted, debug)
    if before != digest(apk):
        raise ValueError("APK changed during verification")
    result["apkSha256"] = before
    return result

def check_expected_checksum(result, expected):
    if expected is not None:
        if not re.fullmatch(r"[a-fA-F0-9]{64}", expected) or result["apkSha256"] != expected.lower():
            raise ValueError("APK checksum mismatch")
        result["expectedChecksumMatch"] = True
    return result

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--build-tools", type=Path, required=True)
    identity = parser.add_mutually_exclusive_group(required=True)
    identity.add_argument("--certificate-sha256", help="Independently trusted public release certificate digest")
    identity.add_argument("--debug-fixture", action="store_true", help="Debug checks only, no publisher identity assurance")
    parser.add_argument("--expected-apk-sha256", help="Independently recorded SHA-256 of the APK bytes")
    args = parser.parse_args()
    try:
        result = verify(args.apk.resolve(), args.build_tools.resolve(),
                        args.certificate_sha256, args.debug_fixture)
        check_expected_checksum(result, args.expected_apk_sha256)
        print(json.dumps(result, sort_keys=True))
    except (ValueError, OSError, subprocess.SubprocessError) as error:
        print("APK verification failed", type(error).__name__, file=sys.stderr)
        return 1
    return 0

if __name__ == "__main__":
    sys.exit(main())
