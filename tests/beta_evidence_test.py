# SPDX-License-Identifier: Apache-2.0
import pathlib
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

    def test_security(self):
        reports = {name: {"schema": 1, "commit": SHA, "status": "pass", "issues": []}
                   for name in ("static", "manifest")}
        reports["osv"] = {"schema": 1, "commit": SHA, "status": "pass", "matches": [], "packagesChecked": 100}
        self.assertEqual(gate.security_blockers(reports, SHA), [])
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
