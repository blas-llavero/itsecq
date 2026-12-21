#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Read-only same-commit evidence check; never publishes a release."""
import argparse
import datetime
import hashlib
import json
import pathlib
import re
import subprocess
import tempfile

WORKFLOWS = {
    "android.yml": {"build": "Android API 35 emulator smoke tests"},
    "android-compatibility.yml": {
        "compatibility (26)": "Run isolated Android smoke checks",
        "compatibility (29)": "Run isolated Android smoke checks",
        "compatibility (30)": "Run isolated Android smoke checks",
    },
}

def select_run(payload, sha):
    runs = [r for r in payload["workflow_runs"] if r.get("head_sha") == sha
            and r.get("head_branch") == "main" and r.get("event") in ("push", "workflow_dispatch")]
    if not runs:
        raise ValueError("No matching workflow run")
    return max(runs, key=lambda r: (r["created_at"], r["id"]))

def successful_jobs(run, jobs, required):
    if run.get("status") != "completed" or run.get("conclusion") != "success":
        return False
    if len(jobs) != len(required) or {job.get("name") for job in jobs} != set(required):
        return False
    for job in jobs:
        if job.get("status") != "completed" or job.get("conclusion") != "success":
            return False
        steps = [s for s in job.get("steps", []) if s.get("name") == required[job["name"]]]
        if len(steps) != 1 or steps[0].get("status") != "completed" or steps[0].get("conclusion") != "success":
            return False
    return True

def security_blockers(reports, sha):
    blockers = []
    for name in ("static", "manifest", "osv"):
        report = reports.get(name, {})
        if report.get("schema") != 1 or report.get("commit") != sha or report.get("status") != "pass":
            blockers.append("security-" + name + "-not-passed")
        elif name == "osv":
            if report.get("matches") != [] or type(report.get("packagesChecked")) is not int or report["packagesChecked"] < 1:
                blockers.append("security-osv-inconsistent")
        elif report.get("issues") != []:
            blockers.append("security-" + name + "-inconsistent")
    apk = reports.get("debug-apk", {})
    if not (apk.get("schema") == 1 and apk.get("commit") == sha
            and apk.get("check") == "debug-fixture" and apk.get("package") == "org.itsecq.android"
            and apk.get("expectedChecksumMatch") is True
            and type(apk.get("versionCode")) is int and apk["versionCode"] > 0
            and isinstance(apk.get("version"), str) and apk["version"]
            and all(isinstance(apk.get(key), str) and re.fullmatch(r"[a-f0-9]{64}", apk[key])
                    for key in ("apkSha256", "certificateSha256"))):
        blockers.append("security-debug-apk-not-passed")
    return blockers

def select_artifact(payload, name, sha, run_id, max_bytes=8 * 1024 * 1024):
    artifacts = payload.get("artifacts", [])
    matches = [a for a in artifacts if a.get("name") == name]
    if payload.get("total_count") != 1 or len(matches) != 1:
        raise ValueError("Missing or ambiguous attempt artifact")
    artifact = matches[0]
    run = artifact.get("workflow_run") or {}
    if (artifact.get("expired") is not False or run.get("head_sha") != sha
            or run.get("id") != run_id or type(artifact.get("id")) is not int
            or not 0 < artifact.get("size_in_bytes", 0) <= max_bytes):
        raise ValueError("Invalid attempt artifact")
    return artifact

def delivery_name(report, sha, number, attempt, signed):
    if (report.get("schema") != 1 or report.get("commit") != sha
            or any(type(v) is not int or v < 1 for v in (number, attempt, report.get("run"), report.get("attempt")))
            or report["run"] != number or report["attempt"] != attempt):
        raise ValueError("Invalid delivery identity")
    kind = "signed" if signed else "test"
    return f"itsecq-{kind}-{number}-{attempt}"

def verify_downloaded_apk(directory, expected):
    apk = pathlib.Path(directory) / "ITSECQ.apk"
    if not apk.is_file() or apk.is_symlink() or not 0 < apk.stat().st_size <= 64 * 1024 * 1024:
        raise ValueError("Invalid downloaded APK")
    if not isinstance(expected, str) or not re.fullmatch(r"[a-f0-9]{64}", expected):
        raise ValueError("Invalid expected APK digest")
    digest = hashlib.sha256()
    with apk.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    if digest.hexdigest() != expected:
        raise ValueError("Downloaded APK checksum mismatch")
    return digest.hexdigest()

def gh_json(endpoint):
    return json.loads(subprocess.check_output(["gh", "api", endpoint], text=True, timeout=60))

def check(repo, sha):
    result = {"schema": 1, "commit": sha, "checkedUtc": datetime.datetime.now(datetime.timezone.utc).isoformat(),
              "runs": {}, "blockers": [], "manualRequirements": [
                  "Review complete source coverage and remaining security risks",
                  "Validate physical devices, full UI flows, offline behaviour and interruption recovery",
                  "Verify release signing, installation and upgrade, and distribution policy",
                  "Record human approval before release"]}
    blockers = result["blockers"]
    main = None
    for workflow, required in WORKFLOWS.items():
        try:
            run = select_run(gh_json(f"repos/{repo}/actions/workflows/{workflow}/runs?head_sha={sha}&per_page=100"), sha)
            run_id, attempt = int(run["id"]), int(run["run_attempt"])
            # Include unchanged successful jobs after partial reruns.
            jobs = gh_json(f"repos/{repo}/actions/runs/{run_id}/jobs?filter=latest&per_page=100")
            passed = successful_jobs(run, jobs["jobs"], required) and jobs["total_count"] == len(required)
            result["runs"][workflow] = {"id": run_id, "attempt": attempt, "passed": passed}
            if not passed:
                blockers.append(workflow + "-not-passed")
            elif workflow == "android.yml":
                main = (run_id, attempt, run["run_number"])
        except Exception as error:
            blockers.append(workflow + "-evidence-unavailable")
            result["runs"][workflow] = {"errorType": type(error).__name__}
    if main is not None:
        try:
            run_id, attempt, number = main
            artifact_name = f"itsecq-security-attempt-{attempt}"
            listing = gh_json(f"repos/{repo}/actions/runs/{run_id}/artifacts?name={artifact_name}&per_page=100")
            artifact = select_artifact(listing, artifact_name, sha, run_id)
            result["securityArtifact"] = {"id": artifact["id"], "name": artifact_name}
            with tempfile.TemporaryDirectory() as directory:
                subprocess.run(["gh", "run", "download", str(run_id), "--repo", repo, "--name", artifact_name,
                                "--dir", directory], check=True, timeout=90, stdout=subprocess.DEVNULL)
                reports = {}
                for name in ("static", "manifest", "osv", "debug-apk", "delivery", "signed-apk"):
                    path = pathlib.Path(directory) / (name + ".json")
                    if path.is_file() and not path.is_symlink() and path.stat().st_size <= 2 * 1024 * 1024:
                        reports[name] = json.loads(path.read_text(encoding="utf-8"))
                blockers.extend(security_blockers(reports, sha))
                result["debugApk"] = reports.get("debug-apk", {})
                osv = reports.get("osv", {})
                matches = osv.get("matches")
                if isinstance(matches, list):
                    result["advisoryMatches"] = len(matches)
                result["packagesChecked"] = osv.get("packagesChecked")
                result["securityStatus"] = osv.get("status")
            if not blockers:
                delivery = reports["delivery"]
                name = delivery_name(delivery, sha, number, attempt, "signed-apk" in reports)
                if "signed-apk" in reports and reports["signed-apk"]["apkSha256"] != delivery["apkSha256"]:
                    raise ValueError("Signed package mismatch")
                listing = gh_json(f"repos/{repo}/actions/runs/{run_id}/artifacts?name={name}&per_page=100")
                artifact = select_artifact(listing, name, sha, run_id, max_bytes=64 * 1024 * 1024)
                with tempfile.TemporaryDirectory() as directory:
                    subprocess.run(["gh", "run", "download", str(run_id), "--repo", repo, "--name", name,
                                    "--dir", directory], check=True, timeout=90, stdout=subprocess.DEVNULL)
                    digest = verify_downloaded_apk(directory, delivery["apkSha256"])
                result["downloadedApk"] = {"name": name, "id": artifact["id"], "apkSha256": digest}

        except Exception as error:
            blockers.append("security-report-unavailable")
            result["securityErrorType"] = type(error).__name__
    else:
        blockers.append("security-evidence-unavailable")
    for workflow, selected in result["runs"].items():
        if not selected.get("passed"):
            continue
        try:
            latest = select_run(gh_json(f"repos/{repo}/actions/workflows/{workflow}/runs?head_sha={sha}&per_page=100"), sha)
            if (latest["id"] != selected["id"] or latest["run_attempt"] != selected["attempt"]
                    or latest.get("status") != "completed" or latest.get("conclusion") != "success"):
                blockers.append(workflow + "-evidence-changed")
        except Exception:
            blockers.append(workflow + "-recheck-unavailable")
    result["status"] = "blocked" if blockers else "automated-evidence-pass"
    return result

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--repo", required=True)
    parser.add_argument("--sha", required=True)
    parser.add_argument("--report", type=pathlib.Path, required=True)
    args = parser.parse_args()
    if not re.fullmatch(r"[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+", args.repo) or not re.fullmatch(r"[0-9a-f]{40}", args.sha):
        parser.error("Invalid repository or commit")
    result = check(args.repo, args.sha)
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print("Beta evidence:", result["status"])
    for blocker in result["blockers"]:
        print("Blocker:", blocker)
    return 1 if result["blockers"] else 0

if __name__ == "__main__":
    raise SystemExit(main())
