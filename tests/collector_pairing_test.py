# SPDX-License-Identifier: Apache-2.0
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest

spec = importlib.util.spec_from_file_location("pairing", Path(__file__).resolve().parents[1] / "collectors" / "serve_inventory.py")
p = importlib.util.module_from_spec(spec)
spec.loader.exec_module(p)

class PairingTests(unittest.TestCase):
    def test_ip(self):
        for ip in ("10.1.2.3", "172.16.0.1", "172.31.0.1", "192.168.1.2"):
            self.assertTrue(p.private_ip(ip))
        for ip in ("127.0.0.1", "172.32.0.1", "8.8.8.8", "192.168.01.1", "0.0.0.0", "localhost", "::1"):
            self.assertFalse(p.private_ip(ip))
    def test_token(self):
        token = "a" * 64
        self.assertTrue(p.authorized("/inventory", "Bearer " + token, token))
        self.assertFalse(p.authorized("/inventory?x=1", "Bearer " + token, token))
        self.assertFalse(p.authorized("/inventory", "Bearer " + "b" * 64, token))
        self.assertFalse(p.authorized("/inventory", "é", token))
    def test_inventory(self):
        with tempfile.TemporaryDirectory() as d:
            f = Path(d) / "inventory.json"
            f.write_text(json.dumps({"bomFormat":"CycloneDX","specVersion":"1.6","components":[{"name":"example"}]}), encoding="utf-8")
            self.assertEqual(p.read_inventory(f), f.read_bytes())
            f.write_text("{}", encoding="utf-8")
            with self.assertRaises(ValueError):
                p.read_inventory(f)

if __name__ == "__main__":
    unittest.main()
