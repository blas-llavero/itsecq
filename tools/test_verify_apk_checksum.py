# SPDX-License-Identifier: Apache-2.0
"""Offline regression tests; no APK, SDK or signing secrets required."""
import hashlib
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import contextlib
import io
import verify_apk

class ChecksumTests(unittest.TestCase):
    def test_digest_and_expected_match(self):
        with tempfile.TemporaryDirectory() as folder:
            apk = Path(folder) / "fixture.apk"
            apk.write_bytes(b"synthetic fixture")
            expected = hashlib.sha256(b"synthetic fixture").hexdigest()
            result = {"apkSha256": verify_apk.digest(apk)}
            self.assertTrue(verify_apk.check_expected_checksum(result, expected.upper())["expectedChecksumMatch"])
            apk.write_bytes(b"changed fixture")
            with self.assertRaises(ValueError):
                verify_apk.check_expected_checksum({"apkSha256": verify_apk.digest(apk)}, expected)

    def test_malformed_and_optional(self):
        for value in ("", "a"*63, "g"*64, "a"*65, "a"*64+"\n"):
            with self.subTest(value=value), self.assertRaises(ValueError):
                verify_apk.check_expected_checksum({"apkSha256":"a"*64}, value)
        self.assertNotIn("expectedChecksumMatch", verify_apk.check_expected_checksum({"apkSha256":"a"*64}, None))

    def test_cli_mismatch_has_no_success_output(self):
        args = ["verify_apk.py", "fixture.apk", "--build-tools", ".", "--debug-fixture",
                "--expected-apk-sha256", "b"*64]
        out, err = io.StringIO(), io.StringIO()
        with patch("sys.argv", args), patch.object(verify_apk, "verify", return_value={"apkSha256":"a"*64}), contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            self.assertEqual(1, verify_apk.main())
        self.assertEqual("", out.getvalue())
        self.assertIn("APK verification failed", err.getvalue())

if __name__ == "__main__":
    unittest.main()
