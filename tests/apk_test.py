# SPDX-License-Identifier: Apache-2.0
import pathlib
import sys
import unittest
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / "tools"))
from verify_apk import inspect_metadata

BUILD = """    applicationId 'org.itsecq.android'
    minSdk 26
    targetSdk 35
    versionCode 123
    versionName '1.2.3'
"""
BADGE = """package: name='org.itsecq.android' versionCode='123' versionName='1.2.3'
sdkVersion:'26'
targetSdkVersion:'35'
"""
CERT = "Signer #1 certificate SHA-256 digest: " + "ab"*32 + "\n"

class ApkTest(unittest.TestCase):
    def test_owner_identity(self):
        r = inspect_metadata(BADGE, CERT, BUILD, ":".join(["AB"]*32), False)
        self.assertEqual(r["check"],"owner-certificate-match")

    def test_reject_ambiguous_or_untrusted_signer(self):
        for cert, trusted in ((CERT,None),(CERT,"cd"*32),("", "ab"*32),(CERT+CERT,"ab"*32),
                              (CERT+"Signer #1 certificate DN: CN=Android Debug","ab"*32)):
            with self.assertRaises(ValueError):
                inspect_metadata(BADGE,cert,BUILD,trusted,False)

    def test_reject_package_drift(self):
        for change in ("org.itsecq.android","123","1.2.3","26","35"):
            with self.assertRaises(ValueError):
                inspect_metadata(BADGE.replace(change,"0"),CERT,BUILD,"ab"*32,False)

    def test_debug_is_separate(self):
        debug = BADGE+"application-debuggable\n"
        self.assertEqual(inspect_metadata(debug,CERT,BUILD,None,True)["check"],"debug-fixture")
        with self.assertRaises(ValueError):
            inspect_metadata(debug,CERT,BUILD,"ab"*32,False)
        with self.assertRaises(ValueError):
            inspect_metadata(BADGE,CERT,BUILD,None,True)

if __name__ == "__main__":
    unittest.main()
