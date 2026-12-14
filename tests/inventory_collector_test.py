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

    def test_kubernetes_snapshot(self):
        digest = "sha256:" + "a"*64
        pod = {"apiVersion":"v1","kind":"Pod","metadata":{"namespace":"fixture","name":"not-exported"},
               "spec":{"containers":[{"name":"app","image":"app:new","env":[{"value":"not-exported"}]}],
                       "initContainers":[{"name":"init","image":"init:1"}],
                       "ephemeralContainers":[{"name":"debug","image":"debug:1"}]},
               "status":{"containerStatuses":[{"name":"app","image":"app:old","imageID":"docker-pullable://registry/app@"+digest}],
                         "initContainerStatuses":[{"name":"init","image":"init:1","imageID":"unknown"}]}}
        snapshot = {"apiVersion":"v1","kind":"PodList","metadata":{},"items":[pod]}
        with tempfile.TemporaryDirectory() as d:
            root = Path(d).resolve()
            source = root / "pods.json"
            target = root / "inventory.json"
            source.write_text(json.dumps(snapshot))
            rows, skipped = c.select(c.kubernetes_rows(source,"fixture"),"")
            self.assertEqual(skipped,0)
            by_name = {r["name"]:r for r in rows}
            self.assertEqual(set(by_name), {"K8s declared: app:new","K8s declared: init:1","K8s declared: debug:1",
                                            "K8s observed: app:old","K8s observed: init:1"})
            self.assertEqual(by_name["K8s observed: app:old"]["version"],digest)
            self.assertNotIn("version",by_name["K8s declared: app:new"])
            self.assertNotIn("version",by_name["K8s observed: init:1"])
            self.assertNotIn("not-exported",json.dumps(rows))
            self.assertTrue(all("purl" not in row for row in rows))
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(c.main(["--authorized","--kubernetes-pods",str(source),"--kubernetes-namespace","fixture","--output",str(target)]),0)
            self.assertEqual(len(json.loads(target.read_text())["components"]),5)
            with self.assertRaises(ValueError):
                c.kubernetes_rows(source,"other")
            snapshot["kind"]="List"
            source.write_text(json.dumps(snapshot))
            self.assertEqual(len(c.kubernetes_rows(source,"fixture")),5)
            snapshot["metadata"]["continue"]="next"
            source.write_text(json.dumps(snapshot))
            with self.assertRaises(ValueError):
                c.kubernetes_rows(source,"fixture")
            snapshot["metadata"]={}
            pod["status"]["containerStatuses"][0]["name"]="unknown"
            source.write_text(json.dumps(snapshot))
            with self.assertRaises(ValueError):
                c.kubernetes_rows(source,"fixture")
            with patch.object(c,"MAX_BYTES",16):
                with self.assertRaises(ValueError):
                    c.kubernetes_rows(source,"fixture")

    def test_kubernetes_options_and_ids(self):
        with contextlib.redirect_stderr(io.StringIO()):
            with self.assertRaises(SystemExit):
                c.main(["--authorized","--kubernetes-pods","unused","--output","unused.json"])
            with self.assertRaises(SystemExit):
                c.main(["--authorized","--kubernetes-pods","unused","--kubernetes-namespace","fixture","--docker-local","--output","unused.json"])
        self.assertEqual(c.k8s_digest("containerd://sha256:"+"f"*64),"sha256:"+"f"*64)
        self.assertEqual(c.k8s_digest("sha256:invalid"),"")
        self.assertEqual(c.k8s_image("https://example.invalid/image"),"")
        self.assertEqual(c.k8s_image("registry.example:5000/app:1"),"registry.example:5000/app:1")

    def test_java_maven_tree(self):
        def node(name, version="1.2.3", scope="compile", **extra):
            return dict(groupId="org.example", artifactId=name, version=version,
                        scope=scope, type="jar", **extra)
        root = node("project", scope="", children=[
            node("direct", children=[node("transitive")]),
            node("test-only", scope="test"),
            node("classified", classifier="tests"),
            node("snapshot", version="2.0-SNAPSHOT"),
            node("range", version="[1,2)"),
        ])
        with tempfile.TemporaryDirectory() as d:
            base = Path(d).resolve()
            source = base / "tree.json"
            target = base / "export.json"
            source.write_text(json.dumps(root))
            rows, skipped = c.select(c.maven_rows(source,"compile",True),"")
            by_name = {r["name"]:r for r in rows}
            self.assertEqual(set(by_name), {"org.example:direct","org.example:transitive","org.example:classified","org.example:snapshot"})
            self.assertEqual(skipped,1)
            self.assertEqual(by_name["org.example:transitive"]["purl"],"pkg:maven/org.example/transitive@1.2.3")
            self.assertNotIn("purl",by_name["org.example:classified"])
            self.assertNotIn("purl",by_name["org.example:snapshot"])
            self.assertTrue(all("purl" not in r for r in c.maven_rows(source,"compile",False) if r))
            self.assertEqual(c.maven_rows(source,"test",False),[c.component("org.example:test-only","1.2.3","library")])
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(c.main(["--authorized","--maven-tree",str(source),"--java-scope","compile","--java-purls","--output",str(target)]),0)
            self.assertEqual(len(json.loads(target.read_text())["components"]),4)
            root["children"][0]["children"]="bad"
            source.write_text(json.dumps(root))
            with self.assertRaises(ValueError):
                c.maven_rows(source,"compile",True)

    def test_java_gradle_report(self):
        root = {"schema":1,"scopes":["runtime","test"],
                "components":[{"scope":"runtime","name":"org.example:lib","version":"2.1"},
                              {"scope":"test","name":"org.example:testlib","version":"3.0"},
                              {"scope":"runtime","name":"org.example:dynamic","version":"1.+"}]}
        with tempfile.TemporaryDirectory() as d:
            source = Path(d).resolve() / "deps.json"
            source.write_text(json.dumps(root))
            rows = c.gradle_rows(source,"runtime",True)
            self.assertEqual(rows[0]["purl"],"pkg:maven/org.example/lib@2.1")
            self.assertIsNone(rows[1])
            self.assertNotIn("purl", c.gradle_rows(source,"runtime",False)[0])
            with self.assertRaises(ValueError):
                c.gradle_rows(source,"missing",True)
            root["components"][1]["scope"]="unknown"
            source.write_text(json.dumps(root))
            with self.assertRaises(ValueError):
                c.gradle_rows(source,"runtime",True)
            with patch.object(c,"MAX_BYTES",16):
                with self.assertRaises(ValueError):
                    c.gradle_rows(source,"runtime",True)

    def test_sbt_resolved_modules(self):
        def entry(version, evicted=False, **extra):
            return {"module":{"organization":"org.example","name":"codec_2.13",
                              "revision":version, **extra},"evicted":evicted}
        modules = [entry("1.0",True), entry("2.0"), entry("1.+"), entry("3-SNAPSHOT"),
                   entry("4", explicitArtifacts=[{"classifier":"sources"}]), entry("5", isChanging=True)]
        root = {"configurations":[{"configuration":{"name":"compile"},"modules":modules},
                                  {"configuration":"test","modules":[entry("9")]}]}
        with tempfile.TemporaryDirectory() as d:
            source = Path(d).resolve() / "update.json"
            target = source.parent / "export.json"
            source.write_text(json.dumps(root))
            rows = c.sbt_rows(source,"compile",True)
            self.assertEqual(len(rows),5)
            self.assertEqual(rows[0]["purl"],"pkg:maven/org.example/codec_2.13@2.0")
            self.assertIsNone(rows[1])
            self.assertTrue(all("purl" not in row for row in rows[2:]))
            args = ["--authorized","--sbt-report",str(source),"--java-scope","compile","--output",str(target)]
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(c.main(args),0)
            exported = json.loads(target.read_text())["components"]
            self.assertEqual({r["version"] for r in exported},{"2.0","3-SNAPSHOT","4","5"})
            self.assertTrue(all("purl" not in r for r in exported))
            with contextlib.redirect_stderr(io.StringIO()):
                for flags in (["--gradle-inventory","x"],["--docker-local"],["--bundler-lock","x"]):
                    with self.assertRaises(SystemExit):
                        c.main(args+flags)
            with self.assertRaises(ValueError):
                c.sbt_rows(source,"missing",False)
            with patch.object(c,"MAX_COMPONENTS",6), self.assertRaises(ValueError):
                c.sbt_rows(source,"compile",False)
            for bad in ({"module":{}},entry("2","false")):
                modules[0]=bad
                source.write_text(json.dumps(root))
                with self.assertRaises(ValueError):
                    c.sbt_rows(source,"compile",True)

    def test_java_option_validation(self):
        with contextlib.redirect_stderr(io.StringIO()):
            for args in (["--maven-tree","unused"],["--java-scope","test"],
                         ["--java-purls"],["--maven-tree","a","--gradle-inventory","b","--java-scope","test"],
                         ["--maven-tree","a","--java-scope","test","--docker-local"]):
                with self.assertRaises(SystemExit):
                    c.main(["--authorized","--output","unused.json"]+args)

    def test_pip_report(self):
        with tempfile.TemporaryDirectory() as d:
            source = Path(d).resolve() / "pip.json"
            target = source.parent / "export.json"
            source.write_text(json.dumps([
                {"name":"Example_Package","version":"1.2+local"},
                {"name":"Editable","version":"2.0","editable_project_location":"/private/path"},
                {"name":"bad","version":None}
            ]))
            rows = c.pip_report_rows(source, True)
            self.assertEqual(rows[0]["purl"],"pkg:pypi/example-package@1.2%2Blocal")
            self.assertNotIn("purl",rows[1])
            self.assertNotIn("purl",c.pip_report_rows(source,False)[0])
            self.assertIsNone(rows[2])
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(c.main(["--authorized","--pip-report",str(source),"--output",str(target)]),0)
            self.assertNotIn("/private/path",target.read_text())
            source.write_text('[{"name":"a","name":"b","version":"1"}]')
            with self.assertRaises(ValueError):
                c.pip_report_rows(source,False)
            source.write_text("{}")
            with self.assertRaises(ValueError):
                c.pip_report_rows(source,False)
            with contextlib.redirect_stderr(io.StringIO()):
                with self.assertRaises(SystemExit):
                    c.main(["--authorized","--pip-report",str(source),"--docker-local","--output",str(target)])

    def test_conda_report(self):
        with tempfile.TemporaryDirectory() as d:
            source = Path(d).resolve() / "conda.json"
            target = source.parent / "export.json"
            source.write_text(json.dumps([
                {"name":"numpy","version":"2.1","build_string":"private-build","channel":"https://private.invalid/token"},
                {"name":"numpy","version":"2.1","channel":"other"},
                {"name":"bad/name","version":"1"},
                {"name":"missing"}
            ]))
            rows, skipped = c.select(c.conda_report_rows(source),"")
            self.assertEqual(rows,[c.component("Conda: numpy","2.1","library")])
            self.assertEqual(skipped,2)
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(c.main(["--authorized","--conda-report",str(source),"--output",str(target)]),0)
            self.assertNotIn("private",target.read_text())
            self.assertNotIn("purl",target.read_text())
            with contextlib.redirect_stderr(io.StringIO()):
                with self.assertRaises(SystemExit):
                    c.main(["--authorized","--conda-report",str(source),"--pip-report",str(source),"--output",str(target)])
            source.write_text('[{"name":"a","name":"b","version":"1"}]')
            with self.assertRaises(ValueError):
                c.conda_report_rows(source)
            source.write_text("{}")
            with self.assertRaises(ValueError):
                c.conda_report_rows(source)
            with patch.object(c,"MAX_BYTES",1):
                with self.assertRaises(ValueError):
                    c.conda_report_rows(source)

    def test_nuget_report(self):
        with tempfile.TemporaryDirectory() as d:
            source = Path(d).resolve() / "nuget.json"
            target = source.parent / "export.json"
            data = {"version":1,"projects":[{"path":"/private/project.csproj","frameworks":[
                {"framework":"net8.0","topLevelPackages":[{"id":"Example.Lib","requestedVersion":"*","resolvedVersion":"1.2.3"}],
                 "transitivePackages":[{"id":"Other","resolvedVersion":"2.0.0-beta.1"},{"id":"Unresolved","requestedVersion":"*"}]},
                {"framework":"net9.0","topLevelPackages":[{"id":"Different","resolvedVersion":"3.0.0"}]}
            ]}]}
            source.write_text(json.dumps(data))
            rows = c.nuget_report_rows(source,"net8.0",True)
            self.assertEqual(rows[0]["purl"],"pkg:nuget/Example.Lib@1.2.3")
            self.assertEqual(rows[1]["version"],"2.0.0-beta.1")
            self.assertIsNone(rows[2])
            self.assertNotIn("purl",c.nuget_report_rows(source,"net8.0",False)[0])
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(c.main(["--authorized","--nuget-report",str(source),"--nuget-framework","net8.0","--output",str(target)]),0)
            self.assertNotIn("private",target.read_text())
            self.assertNotIn("Different",target.read_text())
            with self.assertRaises(ValueError):
                c.nuget_report_rows(source,"net7.0",False)
            data["projects"].append(data["projects"][0])
            source.write_text(json.dumps(data))
            with self.assertRaises(ValueError):
                c.nuget_report_rows(source,"net8.0",False)
            with contextlib.redirect_stderr(io.StringIO()):
                with self.assertRaises(SystemExit):
                    c.main(["--authorized","--nuget-report",str(source),"--output",str(target)])

    def test_composer_lock(self):
        with tempfile.TemporaryDirectory() as d:
            source = Path(d).resolve() / "composer.lock"
            target = source.parent / "export.json"
            data = {"packages":[{"name":"example/lib","version":"v1.2.3","source":{"url":"https://private.invalid/token"}},
                                 {"name":"example/dev","version":"dev-main"},{"name":"invalid","version":"1"}],
                    "packages-dev":[{"name":"example/test","version":"2.0.0"}]}
            source.write_text(json.dumps(data))
            rows = c.composer_rows(source,"production",True)
            self.assertEqual(rows[0]["purl"],"pkg:composer/example/lib@v1.2.3")
            self.assertNotIn("purl",rows[1])
            self.assertIsNone(rows[2])
            self.assertNotIn("purl",c.composer_rows(source,"production",False)[0])
            self.assertEqual(c.composer_rows(source,"development",False)[0]["name"],"example/test")
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(c.main(["--authorized","--composer-lock",str(source),"--composer-scope","production","--output",str(target)]),0)
            self.assertNotIn("private",target.read_text())
            self.assertNotIn("example/test",target.read_text())
            with contextlib.redirect_stderr(io.StringIO()):
                for extra in ([],["--composer-scope","production","--docker-local"]):
                    with self.assertRaises(SystemExit):
                        c.main(["--authorized","--composer-lock",str(source),"--output",str(target)]+extra)
            data["packages-dev"] = {}
            source.write_text(json.dumps(data))
            with self.assertRaises(ValueError):
                c.composer_rows(source,"production",False)

    def test_go_report(self):
        with tempfile.TemporaryDirectory() as d:
            source = Path(d).resolve() / "modules.json"
            target = source.parent / "export.json"
            data = [{"Path":"example.invalid/main","Main":True},
                    {"Path":"example.invalid/lib","Version":"v1.2.3","Dir":"/private/path"},
                    {"Path":"example.invalid/indirect","Version":"v0.0.0-20260101000000-abcdef123456","Indirect":True},
                    {"Path":"example.invalid/replaced","Version":"v1.0.0","Replace":{"Path":"../private"}},
                    {"Path":"example.invalid/bad","Version":"latest"}]
            source.write_text("\n".join(json.dumps(item) for item in data))
            rows = c.go_report_rows(source,True)
            self.assertEqual(rows[0]["purl"],"pkg:golang/example.invalid/lib@v1.2.3")
            self.assertEqual(rows[1]["version"],"v0.0.0-20260101000000-abcdef123456")
            self.assertEqual(rows[2:],[None,None])
            self.assertNotIn("purl",c.go_report_rows(source,False)[0])
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(c.main(["--authorized","--go-report",str(source),"--output",str(target)]),0)
            self.assertNotIn("private",target.read_text())
            self.assertNotIn("replaced",target.read_text())
            source.write_text('{"Path":"a","Path":"b"}')
            with self.assertRaises(ValueError):
                c.go_report_rows(source,False)
            source.write_text('{"Error":{"Err":"unavailable"}}')
            with self.assertRaises(ValueError):
                c.go_report_rows(source,False)
            with contextlib.redirect_stderr(io.StringIO()):
                for extra in (["--go-purls"],["--go-report",str(source),"--docker-local"]):
                    with self.assertRaises(SystemExit):
                        c.main(["--authorized","--output",str(target)]+extra)

    def test_cargo_report(self):
        with tempfile.TemporaryDirectory() as d:
            source = Path(d).resolve() / "cargo.json"
            target = source.parent / "export.json"
            data = {"version":1,"workspace_members":["main"],"resolve":{"nodes":[{"id":i} for i in ("main","lib","fork","local")]},
                    "packages":[{"id":"main","name":"main","version":"1.0.0","source":None},
                                {"id":"lib","name":"example","version":"1.2.3","source":"registry+https://github.com/rust-lang/crates.io-index"},
                                {"id":"fork","name":"example","version":"1.2.3","source":"git+https://private.invalid/repo"},
                                {"id":"local","name":"local","version":"1.0.0","source":None}]}
            source.write_text(json.dumps(data))
            rows = c.cargo_report_rows(source,True)
            self.assertEqual(rows[0]["purl"],"pkg:cargo/example@1.2.3")
            self.assertEqual(rows[1]["name"],"Cargo other source: example")
            self.assertNotIn("purl",rows[1])
            self.assertIsNone(rows[2])
            self.assertNotIn("purl",c.cargo_report_rows(source,False)[0])
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(c.main(["--authorized","--cargo-report",str(source),"--output",str(target)]),0)
            self.assertNotIn("private",target.read_text())
            data["resolve"] = None
            source.write_text(json.dumps(data))
            with self.assertRaises(ValueError):
                c.cargo_report_rows(source,False)
            with contextlib.redirect_stderr(io.StringIO()):
                for extra in (["--cargo-purls"],["--cargo-report",str(source),"--docker-local"]):
                    with self.assertRaises(SystemExit):
                        c.main(["--authorized","--output",str(target)]+extra)

    def test_cpp_reports(self):
        with tempfile.TemporaryDirectory() as d:
            base = Path(d).resolve()
            source = base / "conan.json"
            target = base / "export.json"
            source.write_text(json.dumps({"graph":{"nodes":{
                "0":{"recipe":"Consumer","context":"host","ref":"main/1"},
                "1":{"context":"host","ref":"example/1.2.3#abcdef"},
                "2":{"context":"build","ref":"tool/2.0"},
                "3":{"context":"host","ref":"private/1.0@user/channel"}
            }}}))
            self.assertEqual(c.conan_rows(source,"host"),[c.component("Conan: example","1.2.3","library"),None])
            self.assertEqual(c.conan_rows(source,"build"),[c.component("Conan: tool","2.0","library")])
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(c.main(["--authorized","--conan-report",str(source),"--conan-context","host","--output",str(target)]),0)
            self.assertNotIn("private",target.read_text())
            status = base / "status"
            status.write_text("Package: example\nVersion: 1.2.3\nPort-Version: 2\nArchitecture: x64-linux\nStatus: install ok installed\n\n"
                              "Package: example\nFeature: extra\nArchitecture: x64-linux\nStatus: install ok installed\n\n"
                              "Package: other\nVersion: 2\nArchitecture: arm64-linux\nStatus: install ok installed\n")
            self.assertEqual(c.vcpkg_rows(status,"x64-linux"),[c.component("vcpkg: example","1.2.3#2","library")])
            self.assertEqual(c.vcpkg_rows(status,"arm64-linux"),[c.component("vcpkg: other","2","library")])
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(c.main(["--authorized","--vcpkg-status",str(status),"--vcpkg-triplet","x64-linux","--output",str(base/"vcpkg.json")]),0)
            status.write_text("Package: a\nPackage: b\n")
            with self.assertRaises(ValueError):
                c.vcpkg_rows(status,"x64-linux")
            with contextlib.redirect_stderr(io.StringIO()):
                with self.assertRaises(SystemExit):
                    c.main(["--authorized","--vcpkg-status",str(status),"--output",str(target)])

    def test_renv_lock(self):
        with tempfile.TemporaryDirectory() as d:
            source = Path(d).resolve() / "renv.lock"
            target = source.parent / "export.json"
            data = {"Packages":{
                "example":{"Package":"example","Version":"1.2-3","Source":"Repository","Repository":"CRAN"},
                "fork":{"Package":"fork","Version":"2.0","Source":"GitHub","RemoteUrl":"https://private.invalid/repo"},
                "custom":{"Package":"custom","Version":"1.0","Source":"Repository","Repository":"CRAN","RemoteUrl":"https://private.invalid/"},
                "bad":{"Package":"different","Version":"1.0"}
            }}
            source.write_text(json.dumps(data))
            rows = c.renv_rows(source,True)
            self.assertEqual(rows[0]["purl"],"pkg:cran/example@1.2-3")
            self.assertEqual(rows[1]["name"],"R other source: fork")
            self.assertNotIn("purl",rows[1])
            self.assertNotIn("purl",rows[2])
            self.assertIsNone(rows[3])
            self.assertNotIn("purl",c.renv_rows(source,False)[0])
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(c.main(["--authorized","--renv-lock",str(source),"--output",str(target)]),0)
            self.assertNotIn("private",target.read_text())
            source.write_text('{"Packages":{"x":{},"x":{}}}')
            with self.assertRaises(ValueError):
                c.renv_rows(source,False)
            with contextlib.redirect_stderr(io.StringIO()):
                for extra in (["--renv-purls"],["--renv-lock",str(source),"--docker-local"]):
                    with self.assertRaises(SystemExit):
                        c.main(["--authorized","--output",str(target)]+extra)

    def test_bundler_lock(self):
        with tempfile.TemporaryDirectory() as d:
            source = Path(d).resolve() / "Gemfile.lock"
            target = source.parent / "export.json"
            source.write_text("GEM\n  remote: https://rubygems.org/\n  specs:\n    example (1.2.3)\n      child (>= 1)\n    native (2.0-x86_64-linux)\n\nGIT\n  remote: https://private.invalid/repo\n  specs:\n    fork (1.0)\n\nDEPENDENCIES\n  example\n")
            rows = c.bundler_rows(source,True)
            self.assertEqual(rows[0]["purl"],"pkg:gem/example@1.2.3")
            self.assertEqual(rows[1]["version"],"2.0-x86_64-linux")
            self.assertNotIn("purl",rows[1])
            self.assertEqual(rows[2]["name"],"Ruby other source: fork")
            self.assertNotIn("purl",rows[2])
            self.assertNotIn("purl",c.bundler_rows(source,False)[0])
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(c.main(["--authorized","--bundler-lock",str(source),"--output",str(target)]),0)
            self.assertNotIn("private",target.read_text())
            with patch.object(c,"MAX_COMPONENTS",1):
                with self.assertRaises(ValueError):
                    c.bundler_rows(source,False)
            with contextlib.redirect_stderr(io.StringIO()):
                for extra in (["--bundler-purls"],["--bundler-lock",str(source),"--docker-local"]):
                    with self.assertRaises(SystemExit):
                        c.main(["--authorized","--output",str(target)]+extra)

    def test_auto_report_formats(self):
        cases = {
            "Package.resolved": '{"version":3,"pins":[{"identity":"sample","location":"confidential_marker_42","state":{"version":"1.0"}},{"identity":"branch","state":{"branch":"main"}}]}',
            "pub-deps.json": '{"root":"confidential_marker_42","packages":[{"name":"confidential_marker_42","version":"2.0"},{"name":"sample","version":"1.0"}]}',
            "plan.json": '{"install-plan":[{"type":"configured","style":"local","pkg-name":"confidential_marker_42","pkg-version":"2"},{"type":"pre-existing","pkg-name":"sample","pkg-version":"1.0"}]}',
            "cpanfile.snapshot": "# carton snapshot format: version 1.0\nDISTRIBUTIONS\n  sample-1.0\n    pathname: confidential_marker_42\n",
            "mix.lock": '%{\n  "sample": {:hex, :sample, "1.0", "confidential_marker_42", [:mix], [], "hexpm", "confidential_marker_42"},\n}\n',
            "stack-deps.txt": "sample 1.0\n",
            "rebar.lock": '{"1.2", [{<<"sample">>,{pkg,<<"sample">>,<<"1.0">>},0}]}.',
            "luarocks.tsv": "sample\t1.0\tinstalled\t/confidential_marker_42/path\n",
            "pip-list.json": '[{"name":"sample","version":"1.0","location":"confidential_marker_42"}]',
            "Gemfile.lock": "GEM\n  remote: https://rubygems.org/\n  specs:\n    sample (1.0)\n",
        }
        if c.sys.version_info >= (3,11):
            cases["Manifest.toml"] = 'manifest_format = "2.0"\n[[deps.sample]]\nversion = "1.0"\npath = "confidential_marker_42"\n'
        with tempfile.TemporaryDirectory() as d, patch.object(c,"command",side_effect=AssertionError):
            for name, content in cases.items():
                with self.subTest(name=name), contextlib.redirect_stdout(io.StringIO()) as out:
                    source = Path(d).resolve() / name
                    target = source.with_name(name+".cdx.json")
                    source.write_text(content)
                    self.assertEqual(c.main(["--authorized","--local-report",str(source),"--output",str(target)]),0)
                    self.assertEqual(json.loads(target.read_text())["components"],[c.component("sample","1.0","library")])
                    self.assertNotIn("confidential_marker_42",out.getvalue()+target.read_text())

    def test_auto_report_boundaries(self):
        with tempfile.TemporaryDirectory() as d, contextlib.redirect_stderr(io.StringIO()), patch.object(c,"linux_rows",side_effect=AssertionError):
            source = Path(d).resolve() / "unknown.json"
            target = source.with_name("export.json")
            source.write_text('{"version":1,"object":{"pins":[{"package":"Example","state":{"version":"1.2"}}]}}')
            args = ["--output",str(target)]
            for flags in (["--local-report",str(source)],["--authorized","--local-report",""],
                          ["--authorized","--format","swift"],["--authorized","--local-report",str(source),"--python-packages"]):
                with self.assertRaises(SystemExit):
                    c.main(args+flags)
            args += ["--authorized","--local-report",str(source)]
            self.assertEqual(c.main(args),1)
            self.assertFalse(target.exists())
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(c.main(args+["--format","swift"]),0)
            with patch.object(c,"MAX_BYTES",4), self.assertRaises(ValueError):
                c.local_report(source,"swift")
            with patch.object(c,"MAX_COMPONENTS",0), self.assertRaises(ValueError):
                c.local_report(source,"swift")
            for kind, content in (("swift",'{"version":2,"version":3,"pins":[]}'),("pub","{}"),
                                  ("cabal",'{"install-plan":[null]}'),("hex","invalid"),("cpan","invalid")):
                source.write_text(content)
                with self.assertRaises(ValueError):
                    c.local_report(source,kind)

    def test_representative_private_provenance_dedup_and_worksheet_limit(self):
        """One redacted fixture covers the remaining collector acceptance risks."""
        with tempfile.TemporaryDirectory() as d:
            root = Path(d).resolve()
            modules = root / "node_modules"
            modules.mkdir()
            for name, private in (("public-example", False), ("private-example", True)):
                package = modules / name
                package.mkdir()
                (package / "package.json").write_text(json.dumps({
                    "name": name,
                    "version": "1.2.3",
                    "private": private,
                    "repository": "https://confidential.invalid/redacted",
                }), encoding="utf-8")

            rows = c.npm_rows(root, True)
            rows.extend([c.component("public-example", "1.2.3", "library",
                                     "pkg:npm/public-example@1.2.3")]
                        + [c.component(f"synthetic-{index:03d}", "1.0", "library")
                           for index in range(100)])
            selected, skipped = c.select(rows, "")
            by_name = {row["name"]: row for row in selected}
            self.assertEqual(skipped, 0)
            self.assertEqual(len(selected), 102)
            self.assertEqual(by_name["public-example"]["purl"],
                             "pkg:npm/public-example@1.2.3")
            self.assertNotIn("purl", by_name["private-example"])

            target = root / "representative.cdx.json"
            with patch.object(c, "npm_rows", return_value=rows), \
                    contextlib.redirect_stdout(io.StringIO()) as output:
                self.assertEqual(c.main(["--authorized", "--npm-project", str(root),
                                         "--npm-purls", "--output", str(target)]), 0)
            exported = target.read_text(encoding="utf-8")
            notice = output.getvalue()
            self.assertIn("Sources: Selected npm project (direct installed metadata)", notice)
            self.assertIn("only 100 total assets per worksheet", notice)
            self.assertIn("Review candidate npm coordinates", notice)
            self.assertNotIn("confidential.invalid", exported + notice)
            self.assertEqual(len(json.loads(exported)["components"]), 102)

    def test_representative_dependency_group_acceptance(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d).resolve()
            cases = []

            pip = root / "pip.json"
            pip.write_text(json.dumps([
                {"name":"public-python","version":"1.2.3"},
                {"name":"private-python","version":"2.0",
                 "editable_project_location":"/confidential/project"},
            ]), encoding="utf-8")
            cases.append((
                ["--pip-report",str(pip),"--pip-report-purls"],
                "Local pip list report",
                "pkg:pypi/public-python@1.2.3",
                "private-python",
            ))

            cargo = root / "cargo.json"
            cargo.write_text(json.dumps({
                "version":1,"workspace_members":["workspace"],
                "resolve":{"nodes":[{"id":"workspace"},{"id":"public"},{"id":"private"}]},
                "packages":[
                    {"id":"workspace","name":"workspace","version":"1.0.0","source":None},
                    {"id":"public","name":"public-crate","version":"1.2.3",
                     "source":"sparse+https://index.crates.io/"},
                    {"id":"private","name":"private-crate","version":"2.0.0",
                     "source":"git+https://confidential.invalid/private"},
                ],
            }), encoding="utf-8")
            cases.append((
                ["--cargo-report",str(cargo),"--cargo-purls"],
                "Local Cargo metadata report",
                "pkg:cargo/public-crate@1.2.3",
                "Cargo other source: private-crate",
            ))

            gradle = root / "gradle.json"
            gradle.write_text(json.dumps({
                "schema":1,"scopes":["runtime"],
                "components":[
                    {"scope":"runtime","name":"org.example:public-lib","version":"3.0",
                     "repository":"https://confidential.invalid/token"},
                    {"scope":"runtime","name":"org.example:public-lib","version":"3.0"},
                ],
            }), encoding="utf-8")
            cases.append((
                ["--gradle-inventory",str(gradle),"--java-scope","runtime","--java-purls"],
                "Gradle resolved module report",
                "pkg:maven/org.example/public-lib@3.0",
                "org.example:public-lib",
            ))

            for index,(flags,source_label,public_purl,private_name) in enumerate(cases):
                with self.subTest(source=source_label):
                    target=root/f"group-{index}.json"
                    with contextlib.redirect_stdout(io.StringIO()) as output:
                        self.assertEqual(c.main(["--authorized","--output",str(target)]+flags),0)
                    text=target.read_text(encoding="utf-8")
                    rows=json.loads(text)["components"]
                    self.assertIn("Sources: "+source_label,output.getvalue())
                    self.assertIn(public_purl,text)
                    self.assertIn(private_name,text)
                    self.assertNotIn("confidential",text+output.getvalue())
                    if source_label != "Gradle resolved module report":
                        private=next(row for row in rows if row["name"]==private_name)
                        self.assertNotIn("purl",private)
                    else:
                        self.assertEqual(len(rows),1)

    def test_representative_scoped_jvm_and_dotnet_exports(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d).resolve()
            maven = root / "maven.json"
            maven.write_text(json.dumps({
                "groupId":"org.example","artifactId":"root","version":"1.0","type":"jar",
                "children":[
                    {"groupId":"org.example","artifactId":"lib","version":"2.0","type":"jar","scope":"runtime","children":[],"repository":"https://confidential.invalid/token"},
                    {"groupId":"org.example","artifactId":"classified","version":"2.0","type":"jar","classifier":"tests","scope":"runtime"},
                    {"groupId":"org.example","artifactId":"excluded","version":"1.0","type":"jar","scope":"test"}
                ]}), encoding="utf-8")
            sbt = root / "sbt.json"
            sbt.write_text(json.dumps({"configurations":[
                {"configuration":{"name":"compile"},"modules":[
                    {"evicted":False,"module":{"organization":"org.example","name":"lib_2.13","revision":"2.0"},"artifacts":[["jar","/confidential/path"]]},
                    {"evicted":True,"module":{"organization":"org.example","name":"excluded","revision":"1.0"}},
                    {"evicted":False,"module":{"organization":"org.example","name":"changing","revision":"2.0","isChanging":True}}
                ]},
                {"configuration":"test","modules":[{"evicted":False,"module":{"organization":"org.example","name":"excluded","revision":"3.0"}}]}
            ]}), encoding="utf-8")
            nuget = root / "nuget.json"
            nuget.write_text(json.dumps({"version":1,"projects":[{"path":"/confidential/project.csproj","frameworks":[
                {"framework":"net8.0","topLevelPackages":[{"id":"Example.Lib","resolvedVersion":"1.2.3"}],"transitivePackages":[{"id":"Example.Other","resolvedVersion":"2.0.0"}]},
                {"framework":"net9.0","topLevelPackages":[{"id":"excluded","resolvedVersion":"3.0.0"}]}
            ]}]}), encoding="utf-8")
            cases = [
                (["--maven-tree",str(maven),"--java-scope","runtime"],"--java-purls","Maven dependency tree","pkg:maven/org.example/lib@2.0","org.example:classified"),
                (["--sbt-report",str(sbt),"--java-scope","compile"],"--java-purls","Scala/sbt resolved modules","pkg:maven/org.example/lib_2.13@2.0","org.example:changing"),
                (["--nuget-report",str(nuget),"--nuget-framework","net8.0"],"--nuget-purls","Local NuGet package report","pkg:nuget/Example.Lib@1.2.3",None),
            ]
            for index,(flags,opt,label,purl,unmapped) in enumerate(cases):
                for enabled in (False,True):
                    with self.subTest(source=label,purls=enabled):
                        target = root / f"export-{index}-{enabled}.json"
                        with contextlib.redirect_stdout(io.StringIO()) as output:
                            self.assertEqual(c.main(["--authorized","--output",str(target)]+flags+([opt] if enabled else [])),0)
                        exported = target.read_text(encoding="utf-8")
                        rows = json.loads(exported)["components"]
                        self.assertEqual(len(rows),2)
                        self.assertIn("Sources: "+label,output.getvalue())
                        self.assertNotIn("confidential",exported+output.getvalue())
                        self.assertNotIn("excluded",exported)
                        if enabled:
                            self.assertIn(purl,exported)
                        else:
                            self.assertTrue(all("purl" not in row for row in rows))
                        if unmapped:
                            self.assertNotIn("purl",next(row for row in rows if row["name"]==unmapped))

    def test_representative_lock_and_go_exports(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d).resolve()
            composer = root / "composer.lock"
            composer.write_text(json.dumps({"packages":[
                {"name":"example/lib","version":"1.2.3","source":{"url":"https://confidential.invalid/token"}},
                {"name":"example/branch","version":"dev-main"}],
                "packages-dev":[{"name":"example/excluded","version":"1.0"}]}),encoding="utf-8")
            go = root / "go.json"
            go.write_text("\n".join(json.dumps(item) for item in [
                {"Path":"example.invalid/main","Main":True},
                {"Path":"example.invalid/lib","Version":"v1.2.3","Dir":"/confidential/path"},
                {"Path":"example.invalid/indirect","Version":"v2.0.0","Indirect":True},
                {"Path":"example.invalid/excluded","Version":"v1.0.0","Replace":{"Path":"/confidential/fork"}}
            ]),encoding="utf-8")
            renv = root / "renv.lock"
            renv.write_text(json.dumps({"Packages":{
                "example":{"Package":"example","Version":"1.2-3","Source":"Repository","Repository":"CRAN"},
                "fork":{"Package":"fork","Version":"2.0","Source":"GitHub","RemoteUrl":"https://confidential.invalid/token"}
            }}),encoding="utf-8")
            bundler = root / "Gemfile.lock"
            bundler.write_text("GEM\n  remote: https://rubygems.org/\n  specs:\n    example (1.2.3)\n      excluded (>= 1)\n\nGIT\n  remote: https://confidential.invalid/token\n  specs:\n    fork (2.0)\n",encoding="utf-8")
            cases = [
                (["--composer-lock",str(composer),"--composer-scope","production"],"--composer-purls","Local Composer lock (production)","pkg:composer/example/lib@1.2.3","example/branch"),
                (["--go-report",str(go)],"--go-purls","Local Go module report","pkg:golang/example.invalid/lib@v1.2.3",None),
                (["--renv-lock",str(renv)],"--renv-purls","Local renv lock","pkg:cran/example@1.2-3","R other source: fork"),
                (["--bundler-lock",str(bundler)],"--bundler-purls","Local Bundler lock","pkg:gem/example@1.2.3","Ruby other source: fork"),
            ]
            for index,(flags,opt,label,purl,unmapped) in enumerate(cases):
                for enabled in (False,True):
                    with self.subTest(source=label,purls=enabled):
                        target = root / f"lock-{index}-{enabled}.json"
                        with contextlib.redirect_stdout(io.StringIO()) as output:
                            self.assertEqual(c.main(["--authorized","--output",str(target)]+flags+([opt] if enabled else [])),0)
                        exported = target.read_text(encoding="utf-8")
                        rows = json.loads(exported)["components"]
                        self.assertEqual(len(rows),2)
                        self.assertIn("Sources: "+label,output.getvalue())
                        self.assertNotIn("confidential",exported+output.getvalue())
                        self.assertNotIn("excluded",exported)
                        if enabled:
                            self.assertIn(purl,exported)
                        else:
                            self.assertTrue(all("purl" not in row for row in rows))
                        if unmapped:
                            self.assertNotIn("purl",next(row for row in rows if row["name"]==unmapped))

    def test_representative_auto_report_privacy_and_dedup(self):
        cases = [
            ("Package.resolved","swift",json.dumps({"version":3,"pins":[
                {"identity":"sample","location":"https://confidential.invalid/token","state":{"version":"1.2.3","revision":"abcdef"}},
                {"identity":"sample","state":{"version":"1.2.3"}},
                {"identity":"excluded","state":{"branch":"main"}}]})),
            ("pub-deps.json","pub",json.dumps({"root":"excluded","packages":[
                {"name":"excluded","version":"1.0","kind":"root"},
                {"name":"sample","version":"1.2.3","source":"hosted","description":"https://confidential.invalid/token"},
                {"name":"sample","version":"1.2.3"}]})),
            ("plan.json","cabal",json.dumps({"install-plan":[
                {"type":"configured","style":"local","pkg-name":"excluded","pkg-version":"1.0"},
                {"type":"configured","style":"global","pkg-name":"sample","pkg-version":"1.2.3","pkg-src":{"path":"/confidential/path"}},
                {"type":"pre-existing","pkg-name":"sample","pkg-version":"1.2.3"}]})),
            ("cpanfile.snapshot","cpan","# carton snapshot format: version 1.0\nDISTRIBUTIONS\n  sample-1.2.3\n    pathname: confidential/path\n  sample-1.2.3\n"),
            ("mix.lock","hex",'%{\n  "sample": {:hex, :sample, "1.2.3", "confidential", [:mix], [], "hexpm"},\n  "alias": {:hex, :sample, "1.2.3", "hash", [:mix], [], "hexpm"},\n  "excluded": {:git, "https://confidential.invalid/token", "abcdef"},\n}\n'),
            ("rebar.lock","rebar",'{"1.2", [{<<"sample">>,{pkg,<<"sample">>,<<"1.2.3">>},0},{<<"alias">>,{pkg,<<"sample">>,<<"1.2.3">>},0},{<<"excluded">>,{git,"https://confidential.invalid/token"},0}]}.'),
            ("stack-deps.txt","stack","sample 1.2.3\nsample 1.2.3\n"),
            ("luarocks.tsv","luarocks","sample\t1.2.3\tinstalled\t/confidential/path\nsample\t1.2.3\tinstalled\t/another/path\nexcluded\t1.0\tavailable\t/confidential/path\n"),
        ]
        if c.sys.version_info >= (3,11):
            cases.append(("Manifest.toml","julia",'manifest_format = "2.0"\n[[deps.sample]]\nversion = "1.2.3"\npath = "/confidential/path"\n[[deps.sample]]\nversion = "1.2.3"\n'))
        with tempfile.TemporaryDirectory() as d, patch.object(c,"command",side_effect=AssertionError):
            root = Path(d).resolve()
            for filename,kind,content in cases:
                source = root / filename
                source.write_text(content,encoding="utf-8")
                for mode in ("auto","explicit"):
                    with self.subTest(format=kind,mode=mode):
                        target = root / (kind+"-"+mode+".json")
                        flags = ["--format",kind] if mode=="explicit" else []
                        with contextlib.redirect_stdout(io.StringIO()) as output:
                            self.assertEqual(c.main(["--authorized","--local-report",str(source),"--output",str(target)]+flags),0)
                        exported = target.read_text(encoding="utf-8")
                        self.assertEqual(json.loads(exported)["components"],[c.component("sample","1.2.3","library")])
                        self.assertIn("Sources: Local report ("+kind+")",output.getvalue())
                        self.assertNotIn("confidential",exported+output.getvalue())
                        self.assertNotIn("excluded",exported)
                        self.assertNotIn('"purl"',exported)

    def test_representative_infrastructure_exports(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d).resolve()
            conan = root / "graph.json"
            conan.write_text(json.dumps({"graph":{"nodes":{
                "0":{"recipe":"Consumer","context":"host","ref":"excluded/1"},
                "1":{"context":"host","ref":"sample/1.2.3#abcdef","package_folder":"/confidential/path"},
                "2":{"context":"host","ref":"sample/1.2.3#123abc"},
                "3":{"context":"build","ref":"excluded/1"}
            }}}),encoding="utf-8")
            status = root / "status"
            record = "Package: sample\nVersion: 1.2.3\nPort-Version: 2\nArchitecture: x64-linux\nStatus: install ok installed\nDescription: confidential\n\n"
            status.write_text(record+record+"Package: excluded\nVersion: 1\nArchitecture: arm64-linux\nStatus: install ok installed\n",encoding="utf-8")
            conda = root / "conda.json"
            conda.write_text(json.dumps([{"name":"sample","version":"1.2.3","channel":"https://confidential.invalid/token"},{"name":"sample","version":"1.2.3"}]),encoding="utf-8")
            pods = root / "pods.json"
            pod = {"apiVersion":"v1","kind":"Pod","metadata":{"namespace":"fixture","name":"confidential"},"spec":{"containers":[{"name":"app","image":"sample:1","env":[{"name":"TOKEN","value":"confidential"}]}]}}
            pods.write_text(json.dumps({"apiVersion":"v1","kind":"PodList","metadata":{},"items":[pod,pod]}),encoding="utf-8")
            cases = [
                (["--conan-report",str(conan),"--conan-context","host"],"Local Conan graph",c.component("Conan: sample","1.2.3","library")),
                (["--vcpkg-status",str(status),"--vcpkg-triplet","x64-linux"],"Local vcpkg installed status",c.component("vcpkg: sample","1.2.3#2","library")),
                (["--conda-report",str(conda)],"Local conda list report",c.component("Conda: sample","1.2.3","library")),
                (["--kubernetes-pods",str(pods),"--kubernetes-namespace","fixture"],"Local Kubernetes pod snapshot",{"type":"container","name":"K8s declared: sample:1"}),
            ]
            for index,(flags,label,expected) in enumerate(cases):
                with self.subTest(source=label), patch.object(c,"command",side_effect=AssertionError):
                    target = root / f"infra-{index}.json"
                    with contextlib.redirect_stdout(io.StringIO()) as output:
                        self.assertEqual(c.main(["--authorized","--output",str(target)]+flags),0)
                    exported = target.read_text(encoding="utf-8")
                    self.assertEqual(json.loads(exported)["components"],[expected])
                    self.assertIn("Sources: "+label,output.getvalue())
                    self.assertNotIn("confidential",exported+output.getvalue())
                    self.assertNotIn("excluded",exported)
                    self.assertNotIn('"purl"',exported)
            digest = "sha256:"+"a"*64
            seen = []
            def fetch(path):
                seen.append(path)
                if path == c.DOCKER_PATHS[0]:
                    return [{"Id":digest,"RepoTags":["sample:1","sample:1"],"Labels":{"private":"confidential"}}]
                if path == c.DOCKER_PATHS[1]:
                    return []
                raise AssertionError("Unexpected Docker endpoint")
            actual = c.docker_rows
            target = root / "docker.json"
            with patch.object(c,"docker_rows",side_effect=lambda:actual(fetch)), contextlib.redirect_stdout(io.StringIO()) as output:
                self.assertEqual(c.main(["--authorized","--docker-local","--output",str(target)]),0)
            self.assertEqual(seen,list(c.DOCKER_PATHS))
            exported = target.read_text(encoding="utf-8")
            self.assertEqual(json.loads(exported)["components"],[{"type":"container","name":"Image: sample:1","version":digest}])
            self.assertIn("Sources: Local Docker Engine",output.getvalue())
            self.assertNotIn("confidential",exported+output.getvalue())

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
