# SPDX-License-Identifier: Apache-2.0
import pathlib
import sys
import tempfile
import unittest
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / "tools"))
import security_checks as check

class SecurityChecksTest(unittest.TestCase):
    def test_python_ast(self):
        self.assertEqual(check.python_source_issues("import json\njson.loads('{}')\n"), [])
        self.assertTrue(check.python_source_issues("import subprocess\nsubprocess.run('fixture', shell=True)\n"))
        self.assertTrue(check.python_source_issues("import ssl\nssl._create_unverified_context()\n"))
        self.assertTrue(check.python_source_issues("import pickle\npickle.loads(b'fixture')\n"))

    def test_merged_manifest(self):
        xml = '''<manifest xmlns:android="http://schemas.android.com/apk/res/android">
        <uses-permission android:name="android.permission.INTERNET"/>
        <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE"/>
        <application android:allowBackup="false" android:usesCleartextTraffic="false">
        <activity android:name="org.itsecq.android.MainActivity" android:exported="true"/>
        <activity android:name="org.itsecq.android.AuthReturnActivity" android:exported="true"/>
        </application></manifest>'''
        with tempfile.TemporaryDirectory() as directory:
            p = pathlib.Path(directory) / "manifest.xml"
            p.write_text(xml, encoding="utf-8")
            self.assertEqual(check.manifest_checks(p, "fixture"), [])
            p.write_text(xml.replace('allowBackup="false"', 'allowBackup="true"'), encoding="utf-8")
            self.assertTrue(check.manifest_checks(p, "fixture"))

    def test_inventory(self):
        data = {"schema": 1, "scopes": sorted(check.SCOPES),
                "components": [{"scope": "build-root", "name": "com.android.tools.build:gradle", "version": "8.7.3"}]}
        self.assertEqual(len(check.inventory(data)), 1)
        data["components"][0]["version"] = "1.+"
        # Dynamic version selectors must not be used as resolved versions.
        data["components"][0]["version"] = "[1,2]"
        with self.assertRaises(ValueError):
            check.inventory(data)

    def test_secret_patterns(self):
        fixture = "gh" + "p_" + "A" * 36
        self.assertTrue(any(p.search(fixture) for p in check.SECRET_PATTERNS))
        self.assertFalse(any(p.search("example.invalid") for p in check.SECRET_PATTERNS))

    def test_pagination(self):
        calls = []
        def fetch(queries):
            calls.append(queries)
            if len(calls) == 1:
                return {"results": [{"vulns": [{"id": "TEST-1"}], "next_page_token": "next"}]}
            self.assertEqual(queries[0]["page_token"], "next")
            return {"results": [{"vulns": [{"id": "TEST-1"}, {"id": "TEST-2"}]}]}
        result = check.scan({("a:b", "1"): {"runtime-debug"}}, fetch)
        self.assertEqual(result[0]["advisories"], ["TEST-1", "TEST-2"])

    def test_incomplete(self):
        packages = {("a:b", "1"): {"test"}}
        for response in [{"results": []}, {"results": [{"error": "invalid"}]},
                         {"results": [{"next_page_token": "repeat"}]},
                         {"results": [{"vulns": [{"id": "../bad"}]}]}]:
            with self.assertRaises(ValueError):
                check.scan(packages, lambda _: response)

    def test_empty(self):
        self.assertEqual(check.scan({("a:b", "1"): {"test"}}, lambda _: {"results": [{}]}), [])

if __name__ == "__main__":
    unittest.main()
