# SPDX-License-Identifier: Apache-2.0
import pathlib
import tempfile
import hashlib
import sys
import unittest
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / "tools"))
import beta_evidence as gate

SHA = "a" * 40
OTHER = "b" * 40

class BetaEvidenceTest(unittest.TestCase):
    def run_fixture(self, sha=SHA, identifier=1):
        return dict(head_sha=sha, head_branch="main", event="push", id=identifier,
                    created_at="2026-12-11T00:00:00Z")

    def test_select_latest_same_commit(self):
        old = self.run_fixture(identifier=1)
        newest = self.run_fixture(identifier=2)
        unrelated = self.run_fixture(OTHER, 3)
        self.assertEqual(gate.select_run({"workflow_runs": [old, newest, unrelated]}, SHA), newest)
        with self.assertRaises(ValueError):
            gate.select_run({"workflow_runs": [unrelated]}, SHA)

    def test_jobs(self):
        required = gate.WORKFLOWS["android-compatibility.yml"]
        run = {"status": "completed", "conclusion": "success"}
        jobs = [{"name": job, "status": "completed", "conclusion": "success",
                 "steps": [{"name": step, "status": "completed", "conclusion": "success"}]}
                for job, step in required.items()]
        self.assertTrue(gate.successful_jobs(run, jobs, required))
        self.assertFalse(gate.successful_jobs(run, jobs[:-1], required))
        jobs[0]["steps"][0]["conclusion"] = "skipped"
        self.assertFalse(gate.successful_jobs(run, jobs, required))

    def test_attempt_artifact(self):
        name = "itsecq-security-attempt-2"
        artifact = {"name": name, "id": 10, "expired": False, "size_in_bytes": 100,
                    "workflow_run": {"id": 1, "head_sha": SHA}}
        payload = {"total_count": 1, "artifacts": [artifact]}
        self.assertEqual(gate.select_artifact(payload, name, SHA, 1), artifact)
        for invalid in (
            {"total_count": 2, "artifacts": [artifact, artifact]},
            {"total_count": 0, "artifacts": []},
            {"total_count": 1, "artifacts": [dict(artifact, expired=True)]},
            {"total_count": 1, "artifacts": [dict(artifact, name="itsecq-security-attempt-1")]},
        ):
            with self.assertRaises(ValueError):
                gate.select_artifact(invalid, name, SHA, 1)
        with self.assertRaises(ValueError):
            gate.select_artifact(payload, name, OTHER, 1)
        with self.assertRaises(ValueError):
            gate.select_artifact(payload, name, SHA, 2)

    def test_delivery_attempt_identity(self):
        report = dict(schema=1, commit=SHA, run=5, attempt=2)
        self.assertEqual("itsecq-test-5-2", gate.delivery_name(report, SHA, 5, 2, False))
        self.assertEqual("itsecq-signed-5-2", gate.delivery_name(report, SHA, 5, 2, True))
        for invalid in [dict(report, attempt=v) for v in (0, -1, True, "2", 1)] + [
                dict(report, commit=OTHER), dict(report, run=6), {}]:
            with self.assertRaises(ValueError):
                gate.delivery_name(invalid, SHA, 5, 2, False)

    def test_downloaded_apk_digest(self):
        with tempfile.TemporaryDirectory() as directory:
            apk = pathlib.Path(directory) / "ITSECQ.apk"
            expected = hashlib.sha256(b"synthetic APK bytes").hexdigest()
            with self.assertRaises(ValueError):
                gate.verify_downloaded_apk(directory, expected)
            apk.write_bytes(b"synthetic APK bytes")
            self.assertEqual(expected, gate.verify_downloaded_apk(directory, expected))
            with self.assertRaises(ValueError):
                gate.verify_downloaded_apk(directory, "invalid")
            apk.write_bytes(b"changed APK bytes")
            with self.assertRaises(ValueError):
                gate.verify_downloaded_apk(directory, expected)

    def test_security(self):
        reports = {name: {"schema": 1, "commit": SHA, "status": "pass", "issues": []}
                   for name in ("static", "manifest")}
        reports["osv"] = {"schema": 1, "commit": SHA, "status": "pass", "matches": [], "packagesChecked": 100}
        reports["debug-apk"] = {"schema": 1, "commit": SHA, "check": "debug-fixture",
                                "package": "org.itsecq.android", "version": "fixture",
                                "versionCode": 1, "expectedChecksumMatch": True,
                                "apkSha256": "c"*64, "certificateSha256": "d"*64}
        self.assertEqual(gate.security_blockers(reports, SHA), [])
        original = reports["debug-apk"].copy()
        for change in ({"commit": OTHER}, {"expectedChecksumMatch": False},
                       {"apkSha256": "invalid"}, {"check": "owner-certificate-match"}):
            reports["debug-apk"] = dict(original, **change)
            self.assertIn("security-debug-apk-not-passed", gate.security_blockers(reports, SHA))
        del reports["debug-apk"]
        self.assertIn("security-debug-apk-not-passed", gate.security_blockers(reports, SHA))
        reports["debug-apk"] = original
        reports["osv"]["status"] = "review-required"
        self.assertIn("security-osv-not-passed", gate.security_blockers(reports, SHA))
        reports["osv"]["status"] = "pass"
        reports["osv"]["matches"] = [{"name": "fixture"}]
        self.assertIn("security-osv-inconsistent", gate.security_blockers(reports, SHA))
        reports["manifest"]["commit"] = OTHER
        self.assertIn("security-manifest-not-passed", gate.security_blockers(reports, SHA))
        del reports["static"]
        self.assertIn("security-static-not-passed", gate.security_blockers(reports, SHA))

if __name__ == "__main__":
    unittest.main()
