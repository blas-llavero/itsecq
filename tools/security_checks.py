#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Targeted repository policy and public Maven advisory checks; no secret values logged."""
import argparse
import datetime
import json
import pathlib
import re
import subprocess
import sys
import urllib.request
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[1]
ANDROID = "{http://schemas.android.com/apk/res/android}"
SCOPES = {"runtime-debug", "runtime-release", "test", "build-root", "build-app"}
COORD = re.compile(r"[A-Za-z0-9_.-]+:[A-Za-z0-9_.-]+")
VERSION = re.compile(r"[A-Za-z0-9][A-Za-z0-9_.+~-]{0,199}")
ADVISORY = re.compile(r"[A-Za-z0-9][A-Za-z0-9_.-]{0,119}")
# Specific high-confidence formats, not a general entropy detector.
SECRET_PATTERNS = [
    re.compile(r"-----BEGIN (?:RSA |EC |DSA |OPENSSH |ENCRYPTED )?PRIVATE KEY-----"),
    re.compile(r"\b(?:ghp_|gho_|ghu_|ghs_|ghr_)[A-Za-z0-9]{36,255}\b"),
    re.compile(r"\bgithub_pat_[A-Za-z0-9_]{40,255}\b"),
    re.compile(r"\b(?:AKIA|ASIA)[A-Z0-9]{16}\b"),
    re.compile(r"\bsk-(?:proj-|svcacct-)?[A-Za-z0-9_-]{32,255}\b"),
]
DANGEROUS_JAVA = re.compile(r"\b(?:setDefaultHostnameVerifier|setDefaultSSLSocketFactory|setWebContentsDebuggingEnabled)\s*\(")
KEY_SUFFIXES = {".jks", ".keystore", ".p12", ".pfx", ".key"}
ALLOWED_BINARY = {"app/src/main/res/drawable-nodpi/itsecq_icon.webp", "app/src/main/res/drawable-nodpi/itsecq_logo.webp"}

def static_checks(root):
    issues = []
    def add(rule, path, line=None):
        entry = {"rule": rule, "file": path}
        if line is not None:
            entry["line"] = line
        issues.append(entry)
    raw = subprocess.check_output(["git", "ls-files", "-z"], cwd=root)
    for path in raw.decode("utf-8").split("\0"):
        if not path:
            continue
        file = root / path
        if file.is_symlink() or not file.is_file():
            add("unexpected-tracked-file", path)
            continue
        if file.suffix.lower() in KEY_SUFFIXES or (file.name.startswith(".env") and file.name != ".env.example"):
            add("sensitive-file", path)
        if file.stat().st_size > 2 * 1024 * 1024:
            add("unreviewed-large-file", path)
            continue
        if path in ALLOWED_BINARY:
            continue
        try:
            content = file.read_text(encoding="utf-8")
        except UnicodeError:
            add("unreviewed-binary", path)
            continue
        for line_no, line in enumerate(content.splitlines(), 1):
            if any(pattern.search(line) for pattern in SECRET_PATTERNS):
                add("potential-secret", path, line_no)
            if path.startswith("app/src/main/") and path.endswith(".java") and DANGEROUS_JAVA.search(line):
                add("unsafe-global-platform-setting", path, line_no)
            if path.startswith(".github/workflows/"):
                match = re.match(r"\s*(?:-\s*)?uses:\s*([^\s#]+)", line)
                if match and not re.fullmatch(r"[^@]+@[0-9a-f]{40}", match[1]):
                    add("unpinned-action", path, line_no)
    manifest_path = "app/src/main/AndroidManifest.xml"
    manifest = ET.parse(root / manifest_path).getroot()
    application = manifest.find("application")
    if application is None:
        add("missing-application", manifest_path)
    else:
        for name in ("allowBackup", "usesCleartextTraffic"):
            if application.get(ANDROID + name) != "false":
                add("manifest-" + name, manifest_path)
        if application.get(ANDROID + "debuggable") not in (None, "false"):
            add("manifest-debuggable", manifest_path)
        if application.get(ANDROID + "networkSecurityConfig") is not None:
            add("review-network-security-override", manifest_path)
        exported = set()
        for component in application:
            if component.tag not in ("activity", "activity-alias", "service", "receiver", "provider"):
                continue
            if component.get(ANDROID + "exported") == "true":
                exported.add(component.get(ANDROID + "name"))
            elif component.get(ANDROID + "exported") != "false":
                add("implicit-export", manifest_path)
        if exported != {".MainActivity", ".AuthReturnActivity"}:
            add("exported-component-change", manifest_path)
    permissions = {x.get(ANDROID + "name") for x in manifest if x.tag.startswith("uses-permission")}
    if permissions != {"android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE"}:
        add("permission-change", manifest_path)
    return issues

def inventory(data):
    if data.get("schema") != 1 or set(data.get("scopes", [])) != SCOPES:
        raise ValueError("inventory scope")
    rows = data.get("components")
    if not isinstance(rows, list) or len(rows) > 5000:
        raise ValueError("inventory size")
    packages = {}
    for row in rows:
        scope, name, version = row["scope"], row["name"], row["version"]
        if scope not in SCOPES or not COORD.fullmatch(name) or not VERSION.fullmatch(version):
            raise ValueError("inventory coordinate")
        packages.setdefault((name, version), set()).add(scope)
    if not any(name == "com.android.tools.build:gradle" and "build-root" in scopes
               for (name, _), scopes in packages.items()):
        raise ValueError("missing build plugin")
    return packages

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        raise ValueError("unexpected redirect")

def fetch_osv(queries):
    body = json.dumps({"queries": queries}).encode("utf-8")
    request = urllib.request.Request("https://api.osv.dev/v1/querybatch", data=body,
                                     headers={"Content-Type": "application/json", "Accept": "application/json"},
                                     method="POST")
    # Default HTTPS verification; no configured proxy or redirect.
    opener = urllib.request.build_opener(NoRedirect(), urllib.request.ProxyHandler({}))
    with opener.open(request, timeout=30) as response:
        if response.status != 200:
            raise ValueError("HTTP status")
        raw = response.read(4 * 1024 * 1024 + 1)
    if len(raw) > 4 * 1024 * 1024:
        raise ValueError("response limit")
    return json.loads(raw.decode("utf-8"))

def scan(packages, fetch=fetch_osv):
    found = {key: set() for key in packages}
    keys = sorted(packages)
    for start in range(0, len(keys), 100):
        pending = [(key, "", set()) for key in keys[start:start+100]]
        for _ in range(5):
            if not pending:
                break
            queries = []
            for (name, version), token, _seen in pending:
                query = {"package": {"ecosystem": "Maven", "name": name}, "version": version}
                if token:
                    query["page_token"] = token
                queries.append(query)
            result = fetch(queries)
            results = result.get("results")
            if not isinstance(results, list) or len(results) != len(pending):
                raise ValueError("OSV response count")
            following = []
            for (key, _, seen), row in zip(pending, results):
                if not isinstance(row, dict) or set(row) - {"vulns", "next_page_token"}:
                    raise ValueError("OSV response shape")
                vulns = row.get("vulns", [])
                if not isinstance(vulns, list) or len(vulns) > 10000:
                    raise ValueError("OSV vulnerability list")
                for vuln in vulns:
                    aid = vuln.get("id")
                    if not isinstance(aid, str) or not ADVISORY.fullmatch(aid):
                        raise ValueError("OSV advisory")
                    found[key].add(aid)
                token = row.get("next_page_token", "")
                if not isinstance(token, str) or len(token) > 8192 or (token and token in seen):
                    raise ValueError("OSV pagination")
                if token:
                    seen.add(token)
                    following.append((key, token, seen))
            pending = following
        if pending:
            raise ValueError("OSV pagination incomplete")
    return [{"name": name, "version": version, "scopes": sorted(packages[(name, version)]),
             "advisories": sorted(ids)}
            for (name, version), ids in sorted(found.items()) if ids]

def write_report(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("mode", choices=["static", "dependencies"])
    parser.add_argument("--inventory", type=pathlib.Path)
    parser.add_argument("--report", type=pathlib.Path, required=True)
    args = parser.parse_args()
    report = {"schema": 1, "checkedUtc": datetime.datetime.now(datetime.timezone.utc).isoformat(),
              "commit": subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip()}
    try:
        if args.mode == "static":
            report["issues"] = static_checks(ROOT)
            report["status"] = "blocked" if report["issues"] else "pass"
        else:
            if args.inventory is None or args.inventory.stat().st_size > 2 * 1024 * 1024:
                raise ValueError("inventory missing or oversized")
            packages = inventory(json.loads(args.inventory.read_text(encoding="utf-8")))
            report["packagesChecked"] = len(packages)
            report["matches"] = scan(packages)
            runtime = [r for r in report["matches"] if any(s.startswith("runtime-") for s in r["scopes"])]
            report["status"] = "blocked" if runtime else "review-required" if report["matches"] else "pass"
    except Exception as error:
        # Never print arbitrary exception strings: they may contain remote or sensitive data.
        report["status"] = "incomplete"
        report["errorType"] = type(error).__name__
    write_report(args.report, report)
    print("Security check:", args.mode, report["status"])
    if report["status"] == "review-required":
        print("::warning::Build/test dependency advisories require review before beta or stable.")
    return 0 if report["status"] in ("pass", "review-required") else 1

if __name__ == "__main__":
    sys.exit(main())
