# SPDX-License-Identifier: Apache-2.0
import contextlib
import importlib.util
import io
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("collector", Path(__file__).resolve().parents[1] / "collectors" / "inventory.py")
c = importlib.util.module_from_spec(spec)
spec.loader.exec_module(c)

class CollectorTests(unittest.TestCase):
    def test_linux_parsers(self):
        rows = list(c.parse_dpkg("installed\tpython3\t3.12.1\nconfig-files\told\t1\nbad\n"))
        self.assertEqual(rows, [{"type": "library", "name": "python3", "version": "3.12.1"}])
        self.assertEqual(list(c.parse_rpm("openssl\t3.0-1\n"))[0]["version"], "3.0-1")
    def test_linux_command_format(self):
        with patch.object(c.os.path, "isfile", side_effect=lambda p: p != "/usr/bin/rpm"), patch.object(c, "command", return_value="installed\tfoo\t1\n") as cmd:
            rows, sources = c.linux_rows()
        self.assertEqual(sources, ["dpkg"])
        self.assertEqual(rows[0]["name"], "foo")
        self.assertEqual(cmd.call_args.args[0][-1], "-f=${db:Status-Status}\t${Package}\t${Version}\n")
    def test_invalid_fields_and_dedup(self):
        self.assertIsNone(c.component("bad\nname", "1"))
        self.assertNotIn("version", c.component("x", "\u202e1"))
        a = c.component("Example", "1")
        self.assertEqual(c.select([a, a, None, c.component("other", "2")], "example"), ([a], 1))
    def test_python_coordinates_opt_in(self):
        class Dist:
            metadata = {"Name": "Example_Package"}
            version = "1.2+local"
        with patch.object(c.importlib.metadata, "distributions", return_value=[Dist()]):
            self.assertNotIn("purl", c.python_rows(False)[0])
            self.assertEqual(c.python_rows(True)[0]["purl"], "pkg:pypi/example-package@1.2%2Blocal")
    def test_local_export_and_no_overwrite(self):
        with tempfile.TemporaryDirectory() as d:
            target = Path(d) / "inventory.json"
            c.write_inventory(target, [c.component("example", "1")])
            data = json.loads(target.read_text())
            self.assertEqual(data["bomFormat"], "CycloneDX")
            self.assertEqual(data["specVersion"], "1.6")
            self.assertEqual(set(data), {"bomFormat", "specVersion", "version", "components"})
            with self.assertRaises(FileExistsError):
                c.write_inventory(target, [c.component("other", "2")])
            self.assertEqual(json.loads(target.read_text()), data)
            with self.assertRaises(ValueError):
                c.write_inventory(Path(d) / "large.json", [c.component("x", "1")] * 2001)
    def test_authorization_and_main(self):
        with tempfile.TemporaryDirectory() as d, contextlib.redirect_stderr(io.StringIO()), contextlib.redirect_stdout(io.StringIO()):
            target = Path(d) / "inventory.json"
            with self.assertRaises(SystemExit):
                c.main(["--output", str(target)])
            self.assertFalse(target.exists())
            with patch.object(c.sys, "platform", "linux"), patch.object(c, "linux_rows", return_value=([c.component("example", "1")], ["fixture"])):
                self.assertEqual(c.main(["--authorized", "--output", str(target)]), 0)
                self.assertEqual(c.main(["--authorized", "--output", str(target)]), 1)
            self.assertTrue(target.exists())

if __name__ == "__main__":
    unittest.main()
