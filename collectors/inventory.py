#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Local, read-only software inventory exporter for ITSECQ. Python 3.9+."""
import argparse
import importlib.metadata
import json
import os
from pathlib import Path
import plistlib
import re
import subprocess
import sys
import unicodedata
from urllib.parse import quote

MAX_COMPONENTS = 2000
MAX_BYTES = 4 * 1024 * 1024

def clean(value, limit):
    if not isinstance(value, str):
        return ""
    value = value.strip()
    if len(value.encode("utf-16-le", errors="surrogatepass")) // 2 > limit:
        return ""
    if any(unicodedata.category(c) in ("Cc", "Cf", "Cs") for c in value):
        return ""
    return value

def component(name, version, kind="application", purl=""):
    name, version = clean(name, 100), clean(version, 80)
    if not name:
        return None
    row = {"type": kind, "name": name}
    if version:
        row["version"] = version
    if purl and version:
        row["purl"] = purl
    return row

def command(args):
    # Fixed executable paths; no shell, user-provided arguments or environment secrets in output.
    result = subprocess.run(args, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,
                            timeout=30, check=True, env={"PATH": "/usr/bin:/bin", "LC_ALL": "C"})
    if len(result.stdout) > 16 * 1024 * 1024:
        raise ValueError("Package-manager output exceeds collection limit")
    return result.stdout.decode("utf-8", errors="strict")

def parse_dpkg(data):
    for line in data.splitlines():
        fields = line.split("\t")
        if len(fields) == 3 and fields[0] == "installed":
            yield component(fields[1], fields[2], "library")

def parse_rpm(data):
    for line in data.splitlines():
        fields = line.split("\t")
        if len(fields) == 2:
            yield component(fields[0], fields[1], "library")

def linux_rows():
    rows, sources = [], []
    dpkg = "/usr/bin/dpkg-query"
    rpm = "/usr/bin/rpm"
    if os.path.isfile(dpkg) and os.path.isfile("/var/lib/dpkg/status"):
        rows.extend(parse_dpkg(command([dpkg, "-W", "-f=${db:Status-Status}\t${Package}\t${Version}\n"])))
        sources.append("dpkg")
    if os.path.isfile(rpm):
        rows.extend(parse_rpm(command([rpm, "-qa", "--qf", "%{NAME}\t%{VERSION}-%{RELEASE}\n"])))
        sources.append("rpm")
    if not sources:
        raise ValueError("No supported Linux package inventory found")
    return rows, sources

def windows_rows():
    import winreg
    rows = []
    path = r"SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall"
    successful = 0
    for view in (winreg.KEY_WOW64_64KEY, winreg.KEY_WOW64_32KEY):
        try:
            root = winreg.OpenKey(winreg.HKEY_LOCAL_MACHINE, path, 0, winreg.KEY_READ | view)
        except FileNotFoundError:
            continue
        with root:
            count = winreg.QueryInfoKey(root)[0]
            for i in range(count):
                try:
                    key = winreg.EnumKey(root, i)
                    with winreg.OpenKey(root, key, 0, winreg.KEY_READ | view) as item:
                        name = winreg.QueryValueEx(item, "DisplayName")[0]
                        try:
                            version = winreg.QueryValueEx(item, "DisplayVersion")[0]
                        except FileNotFoundError:
                            version = ""
                        rows.append(component(name, version))
                except FileNotFoundError:
                    # Entry without a display name or removed during enumeration.
                    continue
            successful += 1
    if not successful:
        raise ValueError("No supported machine-wide Windows uninstall registry view")
    return rows, ["Windows machine-wide uninstall registry"]

def mac_rows():
    rows, sources = [], []
    for root in (Path("/Applications"), Path("/System/Applications"),
                 Path("/Applications/Utilities"), Path("/System/Applications/Utilities")):
        if not root.is_dir() or root.is_symlink():
            continue
        sources.append("macOS application bundles")
        for app in root.iterdir():
            if app.suffix != ".app" or app.is_symlink() or not app.is_dir():
                continue
            info = app / "Contents" / "Info.plist"
            if info.is_symlink() or info.parent.is_symlink() or not info.is_file():
                continue
            if info.stat().st_size > 1024 * 1024:
                raise ValueError("Application metadata exceeds collection limit")
            with info.open("rb") as f:
                data = plistlib.load(f)
            if isinstance(data, dict):
                name = data.get("CFBundleDisplayName") or data.get("CFBundleName") or app.stem
                version = data.get("CFBundleShortVersionString") or data.get("CFBundleVersion") or ""
                rows.append(component(name, version))
    if not sources:
        raise ValueError("No supported macOS application directories found")
    return rows, sorted(set(sources))

def python_rows(include_purls):
    rows = []
    for dist in importlib.metadata.distributions():
        name, version = clean(dist.metadata.get("Name"), 100), clean(dist.version, 80)
        purl = ""
        if include_purls and re.fullmatch(r"[A-Za-z0-9](?:[A-Za-z0-9._-]*[A-Za-z0-9])?", name) and re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._:+~-]{0,79}", version):
            normalized = re.sub(r"[-_.]+", "-", name).lower()
            purl = "pkg:pypi/" + normalized + "@" + quote(version, safe="")
        rows.append(component(name, version, "library", purl))
    return rows

def select(rows, pattern):
    # Exact tuple deduplication within this source only; never assert physical identity.
    unique = {}
    skipped = 0
    for row in rows:
        if row is None:
            skipped += 1
            continue
        if pattern and pattern.casefold() not in row["name"].casefold():
            continue
        key = (row["type"], row["name"], row.get("version", ""), row.get("purl", ""))
        unique[key] = row
    return [unique[key] for key in sorted(unique)], skipped

def write_inventory(path, rows):
    if not rows:
        raise ValueError("No matching software records")
    if len(rows) > MAX_COMPONENTS:
        raise ValueError("Over 2000 records; narrow the inventory with --match")
    payload = (json.dumps({"bomFormat": "CycloneDX", "specVersion": "1.6",
                           "version": 1, "components": rows},
                          ensure_ascii=True, indent=2) + "\n").encode("utf-8")
    if len(payload) > MAX_BYTES:
        raise ValueError("Inventory exceeds the ITSECQ import size limit")
    # Exclusive creation; POSIX owner-only permissions; Windows inherits directory ACL.
    fd = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(fd, "wb") as stream:
        stream.write(payload)

def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--authorized", action="store_true", help="Confirm authorization for this local inventory")
    parser.add_argument("--output", required=True, help="New local JSON file (will not overwrite)")
    parser.add_argument("--match", default="", help="Optional case-insensitive literal software-name filter")
    parser.add_argument("--python-packages", action="store_true", help="Also list packages visible to this Python interpreter")
    parser.add_argument("--python-purls", action="store_true", help="Include candidate PyPI coordinates; may be private; review before disclosure")
    args = parser.parse_args(argv)
    if not args.authorized:
        parser.error("Explicit local inventory authorization is required")
    if args.python_purls and not args.python_packages:
        parser.error("--python-purls requires --python-packages")
    try:
        if sys.platform == "win32":
            rows, sources = windows_rows()
        elif sys.platform == "darwin":
            rows, sources = mac_rows()
        elif sys.platform.startswith("linux"):
            rows, sources = linux_rows()
        else:
            raise ValueError("Unsupported operating system")
        if args.python_packages:
            rows.extend(python_rows(args.python_purls))
            sources.append("Current Python environment")
        rows, skipped = select(rows, args.match)
        write_inventory(args.output, rows)
        print("Sources: " + ", ".join(sources))
        print(f"Exported: {len(rows)}; invalid/missing names skipped: {skipped}")
        if len(rows) > 100:
            print("ITSECQ currently accepts only 100 total assets per worksheet; select a subset.")
        if args.python_purls:
            print("Review candidate PyPI coordinates: private packages must not be sent to public services.")
        return 0
    except (OSError, ValueError, subprocess.SubprocessError, UnicodeError, plistlib.InvalidFileException):
        # Do not expose paths, registry entries or raw command output in errors.
        print("Collection failed: source unavailable, invalid data, output already exists, or inventory limit exceeded. Check local permissions, use a new output file, and narrow with --match if necessary.", file=sys.stderr)
        return 1

if __name__ == "__main__":
    sys.exit(main())
