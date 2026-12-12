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
    def test_npm_direct_metadata_and_opt_in(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d).resolve()
            modules = root / "node_modules"
            def package(relative, name, version="1.2.3", **extra):
                directory = modules / relative
                directory.mkdir(parents=True)
                (directory / "package.json").write_text(json.dumps(dict(name=name, version=version, **extra)), encoding="utf-8")
            package("example", "example")
            package("@scope/pkg", "@scope/pkg", "2.0.0-beta.1+local")
            package("private", "private", private=True)
            package("alias", "different")
            package("example/node_modules/nested", "nested")
            package("non-semver", "non-semver", "custom")
            package(".hidden", ".hidden")
            (modules / ".bin").mkdir()
            (root / "package-lock.json").write_text('{"packages":{"node_modules/absent":{"version":"1.0.0"}}}')
            rows, skipped = c.select(c.npm_rows(root, True), "")
            by_name = {r["name"]: r for r in rows}
            self.assertEqual(set(by_name), {"example", "@scope/pkg", "private", "non-semver"})
            self.assertEqual(by_name["example"]["purl"], "pkg:npm/example@1.2.3")
            self.assertEqual(by_name["@scope/pkg"]["purl"], "pkg:npm/%40scope/pkg@2.0.0-beta.1%2Blocal")
            self.assertNotIn("purl", by_name["private"])
            self.assertNotIn("purl", by_name["non-semver"])
            self.assertEqual(skipped, 1)
            self.assertTrue(all("purl" not in row for row in c.npm_rows(root, False) if row))
            target = root / "export.json"
            with contextlib.redirect_stdout(io.StringIO()), patch.object(c, "linux_rows", side_effect=AssertionError("Machine inventory not requested")):
                self.assertEqual(c.main(["--authorized","--npm-project",str(root),"--npm-purls","--output",str(target)]),0)
            self.assertEqual(len(json.loads(target.read_text())["components"]),4)

    def test_npm_links_and_limits(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d).resolve()
            modules = root / "node_modules"
            modules.mkdir()
            outside = root / "outside"
            outside.mkdir()
            (outside / "package.json").write_text('{"name":"link","version":"1.0.0"}')
            try:
                (modules / "link").symlink_to(outside, target_is_directory=True)
            except (OSError, NotImplementedError):
                self.skipTest("Symlink creation unavailable")
            self.assertEqual(c.npm_rows(root, True), [None])
            ordinary = modules / "ordinary"
            ordinary.mkdir()
            (ordinary / "package.json").symlink_to(outside / "package.json")
            self.assertEqual(c.npm_rows(root, True), [None, None])
            with patch.object(c, "NPM_ENTRY_LIMIT", 1):
                with self.assertRaises(ValueError):
                    c.npm_rows(root, True)
            (ordinary / "package.json").unlink()
            (ordinary / "package.json").write_text(" " * 129 * 1024)
            with self.assertRaises(ValueError):
                c.npm_rows(root, True)
            (ordinary / "package.json").write_text('{"name":"ordinary","name":"ordinary","version":"1.0.0"}')
            with self.assertRaises(ValueError):
                c.npm_rows(root, True)

    def test_npm_option_validation(self):
        with contextlib.redirect_stderr(io.StringIO()):
            with self.assertRaises(SystemExit):
                c.main(["--authorized","--npm-purls","--output","unused.json"])
            with self.assertRaises(SystemExit):
                c.main(["--authorized","--npm-project","unused","--python-packages","--output","unused.json"])

    def test_docker_metadata_only(self):
        digest = "sha256:" + "a"*64
        ident = "b"*64
        payloads = {
            c.DOCKER_PATHS[0]: [{"Id": digest, "RepoTags": ["example:1", "example:2"], "Labels": {"fixture": "excluded"}},
                                {"Id": "sha256:" + "c"*64, "RepoTags": ["<none>:<none>"]}],
            c.DOCKER_PATHS[1]: [{"Id": ident, "ImageID": digest, "Names": ["/not-exported"],
                                 "Command": "not-exported", "Mounts": [{"Source": "not-exported"}]}]
        }
        seen = []
        def fetch(path):
            seen.append(path)
            return payloads[path]
        rows = c.docker_rows(fetch)
        self.assertEqual(seen, list(c.DOCKER_PATHS))
        self.assertEqual(len(rows), 4)
        self.assertEqual(rows[0], {"type": "container", "name": "Image: example:1", "version": digest})
        self.assertEqual(rows[-1], {"type": "container", "name": "Container: " + ident, "version": digest})
        self.assertNotIn("not-exported", json.dumps(rows))
        self.assertTrue(all("purl" not in row for row in rows))
        payloads[c.DOCKER_PATHS[1]][0]["ImageID"] = "unknown"
        self.assertNotIn("version", c.docker_rows(fetch)[-1])
        payloads[c.DOCKER_PATHS[0]][0]["Id"] = "invalid"
        with self.assertRaises(ValueError):
            c.docker_rows(fetch)

    def test_docker_endpoint_and_cli(self):
        with patch.object(c, "LocalDockerConnection") as conn:
            with self.assertRaises(ValueError):
                c.docker_list("/containers/create")
            conn.assert_not_called()
        with tempfile.TemporaryDirectory() as d, contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(io.StringIO()):
            target = Path(d) / "docker.json"
            with patch.object(c, "docker_rows", return_value=[c.component("Image: test:1", "sha256:" + "a"*64, "container")]) as collect:
                with self.assertRaises(SystemExit):
                    c.main(["--docker-local","--output",str(target)])
                with self.assertRaises(SystemExit):
                    c.main(["--authorized","--docker-local","--python-packages","--output",str(target)])
                collect.assert_not_called()
                self.assertEqual(c.main(["--authorized","--docker-local","--output",str(target)]),0)
                collect.assert_called_once()
            self.assertEqual(len(json.loads(target.read_text())["components"]),1)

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
