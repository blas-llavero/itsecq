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
import stat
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


# Read the installed metadata, not dependency ranges or a lockfile. Do not
# resolve npm links, run package lifecycle scripts or traverse nested trees.
NPM_NAME = re.compile(r"(?:@[a-z0-9][a-z0-9_-]*(?:\.[a-z0-9_-]+)*/)?[a-z0-9][a-z0-9_-]*(?:\.[a-z0-9_-]+)*")
NPM_SCOPE = re.compile(r"@[a-z0-9][a-z0-9_-]*(?:\.[a-z0-9_-]+)*")
NPM_VERSION = re.compile(r"(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)(?:-[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?(?:\+[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?")
NPM_FILE_LIMIT = 128 * 1024
NPM_TOTAL_LIMIT = 16 * 1024 * 1024
NPM_ENTRY_LIMIT = 4000

def local_kind(path, kind):
    try:
        info = path.lstat()
    except FileNotFoundError:
        return False
    # Windows junctions and other reparse points are excluded too.
    if stat.S_ISLNK(info.st_mode) or getattr(info, "st_file_attributes", 0) & 0x400:
        return False
    return kind(info.st_mode)

def strict_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError("Duplicate JSON field")
        result[key] = value
    return result

def reject_constant(_value):
    raise ValueError("Invalid JSON constant")

def npm_rows(project, include_purls):
    root = Path(project).absolute()
    if ".." in root.parts or not all(local_kind(p, stat.S_ISDIR) for p in (root, *root.parents)):
        raise ValueError("Project must be an ordinary directory")
    modules = root / "node_modules"
    if not local_kind(modules, stat.S_ISDIR):
        raise ValueError("No ordinary node_modules directory")
    rows = []
    visited = 0
    total_bytes = 0

    def entries(directory):
        nonlocal visited
        for path in directory.iterdir():
            visited += 1
            if visited > NPM_ENTRY_LIMIT:
                raise ValueError("npm directory entry limit")
            yield path

    def read_package(directory, expected):
        nonlocal total_bytes
        if not local_kind(directory, stat.S_ISDIR):
            rows.append(None)
            return
        metadata = directory / "package.json"
        if not local_kind(metadata, stat.S_ISREG):
            rows.append(None)
            return
        with metadata.open("rb") as stream:
            raw = stream.read(NPM_FILE_LIMIT + 1)
        total_bytes += len(raw)
        if len(raw) > NPM_FILE_LIMIT or total_bytes > NPM_TOTAL_LIMIT:
            raise ValueError("npm metadata size limit")
        data = json.loads(raw.decode("utf-8"), object_pairs_hook=strict_object,
                          parse_constant=reject_constant)
        if not isinstance(data, dict) or data.get("name") != expected:
            # Aliases or mismatched directory identities are not inferred.
            rows.append(None)
            return
        name, version = clean(expected, 100), clean(data.get("version"), 80)
        if not name or not version:
            rows.append(None)
            return
        purl = ""
        if include_purls and data.get("private", False) is False and NPM_VERSION.fullmatch(version):
            purl = "pkg:npm/" + quote(name, safe="/") + "@" + quote(version, safe="")
        rows.append(component(name, version, "library", purl))

    for entry in entries(modules):
        if entry.name.startswith("."):
            continue
        if NPM_SCOPE.fullmatch(entry.name):
            if not local_kind(entry, stat.S_ISDIR):
                rows.append(None)
                continue
            for child in entries(entry):
                expected = entry.name + "/" + child.name
                if NPM_NAME.fullmatch(expected) and len(expected) <= 100:
                    read_package(child, expected)
                else:
                    rows.append(None)
        elif NPM_NAME.fullmatch(entry.name) and len(entry.name) <= 100:
            read_package(entry, entry.name)
        else:
            rows.append(None)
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
    parser.add_argument("--npm-project", help="Inventory only direct installed node_modules metadata in this authorized project directory")
    parser.add_argument("--npm-purls", action="store_true", help="Include candidate npm coordinates; review before disclosure")
    args = parser.parse_args(argv)
    if not args.authorized:
        parser.error("Explicit local inventory authorization is required")
    if args.python_purls and not args.python_packages:
        parser.error("--python-purls requires --python-packages")
    if args.npm_purls and not args.npm_project:
        parser.error("--npm-purls requires --npm-project")
    if args.npm_project and (args.python_packages or args.python_purls):
        parser.error("Use separate exports for npm projects and machine/Python inventory")
    try:
        if args.npm_project:
            rows, sources = npm_rows(args.npm_project, args.npm_purls), ["Selected npm project (direct installed metadata)"]
        elif sys.platform == "win32":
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
        print(f"Exported: {len(rows)}; invalid/missing/unsupported records skipped: {skipped}")
        if len(rows) > 100:
            print("ITSECQ currently accepts only 100 total assets per worksheet; select a subset.")
        if args.python_purls:
            print("Review candidate PyPI coordinates: private packages must not be sent to public services.")
        if args.npm_project:
            print("Direct package metadata only; no nested, linked or workspace package coverage guarantee.")
        if args.npm_purls:
            print("Review candidate npm coordinates: private packages must not be sent to public services.")
        return 0
    except (OSError, ValueError, subprocess.SubprocessError, UnicodeError, plistlib.InvalidFileException, RecursionError):
        # Do not expose paths, registry entries or raw command output in errors.
        print("Collection failed: source unavailable, invalid data, output already exists, or inventory limit exceeded. Check local permissions, use a new output file, and narrow with --match if necessary.", file=sys.stderr)
        return 1

if __name__ == "__main__":
    sys.exit(main())
