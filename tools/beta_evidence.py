#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Read-only same-commit evidence check; never publishes a release."""
import argparse
import datetime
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
    return blockers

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
            jobs = gh_json(f"repos/{repo}/actions/runs/{run_id}/attempts/{attempt}/jobs?per_page=100")
            passed = successful_jobs(run, jobs["jobs"], required) and jobs["total_count"] == len(required)
            result["runs"][workflow] = {"id": run_id, "attempt": attempt, "passed": passed}
            if not passed:
                blockers.append(workflow + "-not-passed")
            elif workflow == "android.yml":
                main = run_id
        except Exception as error:
            blockers.append(workflow + "-evidence-unavailable")
            result["runs"][workflow] = {"errorType": type(error).__name__}
    if main is not None:
        try:
            with tempfile.TemporaryDirectory() as directory:
                subprocess.run(["gh", "run", "download", str(main), "--repo", repo, "--name", "itsecq-security",
                                "--dir", directory], check=True, timeout=90, stdout=subprocess.DEVNULL)
                reports = {}
                for name in ("static", "manifest", "osv"):
                    path = pathlib.Path(directory) / (name + ".json")
                    if path.is_file() and not path.is_symlink() and path.stat().st_size <= 2 * 1024 * 1024:
                        reports[name] = json.loads(path.read_text(encoding="utf-8"))
                blockers.extend(security_blockers(reports, sha))
                osv = reports.get("osv", {})
                matches = osv.get("matches")
                if isinstance(matches, list):
                    result["advisoryMatches"] = len(matches)
                result["packagesChecked"] = osv.get("packagesChecked")
                result["securityStatus"] = osv.get("status")
        except Exception as error:
            blockers.append("security-report-unavailable")
            result["securityErrorType"] = type(error).__name__
    else:
        blockers.append("security-evidence-unavailable")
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
