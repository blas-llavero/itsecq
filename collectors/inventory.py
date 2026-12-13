#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Local, read-only software inventory exporter for ITSECQ. Python 3.9+."""
import argparse
import importlib.metadata
import http.client
import json
import os
from pathlib import Path
import plistlib
import re
import subprocess
import stat
import socket
import sys
import unicodedata
from urllib.parse import quote

MAX_COMPONENTS = 2000
MAX_BYTES = 4 * 1024 * 1024

def clean(value, limit):
    if not isinstance(value, str):
        return ""
    value = value.strip()
    if len(value.encode("utf-16-le", errors="surrogatepass")) // 2 > limit:
        return ""
    if any(unicodedata.category(c) in ("Cc", "Cf", "Cs") for c in value):
        return ""
    return value

def component(name, version, kind="application", purl=""):
    name, version = clean(name, 100), clean(version, 80)
    if not name:
        return None
    row = {"type": kind, "name": name}
    if version:
        row["version"] = version
    if purl and version:
        row["purl"] = purl
    return row

def command(args):
    # Fixed executable paths; no shell, user-provided arguments or environment secrets in output.
    result = subprocess.run(args, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,
                            timeout=30, check=True, env={"PATH": "/usr/bin:/bin", "LC_ALL": "C"})
    if len(result.stdout) > 16 * 1024 * 1024:
        raise ValueError("Package-manager output exceeds collection limit")
    return result.stdout.decode("utf-8", errors="strict")

def parse_dpkg(data):
    for line in data.splitlines():
        fields = line.split("\t")
        if len(fields) == 3 and fields[0] == "installed":
            yield component(fields[1], fields[2], "library")

def parse_rpm(data):
    for line in data.splitlines():
        fields = line.split("\t")
        if len(fields) == 2:
            yield component(fields[0], fields[1], "library")

def linux_rows():
    rows, sources = [], []
    dpkg = "/usr/bin/dpkg-query"
    rpm = "/usr/bin/rpm"
    if os.path.isfile(dpkg) and os.path.isfile("/var/lib/dpkg/status"):
        rows.extend(parse_dpkg(command([dpkg, "-W", "-f=${db:Status-Status}\t${Package}\t${Version}\n"])))
        sources.append("dpkg")
    if os.path.isfile(rpm):
        rows.extend(parse_rpm(command([rpm, "-qa", "--qf", "%{NAME}\t%{VERSION}-%{RELEASE}\n"])))
        sources.append("rpm")
    if not sources:
        raise ValueError("No supported Linux package inventory found")
    return rows, sources

def windows_rows():
    import winreg
    rows = []
    path = r"SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall"
    successful = 0
    for view in (winreg.KEY_WOW64_64KEY, winreg.KEY_WOW64_32KEY):
        try:
            root = winreg.OpenKey(winreg.HKEY_LOCAL_MACHINE, path, 0, winreg.KEY_READ | view)
        except FileNotFoundError:
            continue
        with root:
            count = winreg.QueryInfoKey(root)[0]
            for i in range(count):
                try:
                    key = winreg.EnumKey(root, i)
                    with winreg.OpenKey(root, key, 0, winreg.KEY_READ | view) as item:
                        name = winreg.QueryValueEx(item, "DisplayName")[0]
                        try:
                            version = winreg.QueryValueEx(item, "DisplayVersion")[0]
                        except FileNotFoundError:
                            version = ""
                        rows.append(component(name, version))
                except FileNotFoundError:
                    # Entry without a display name or removed during enumeration.
                    continue
            successful += 1
    if not successful:
        raise ValueError("No supported machine-wide Windows uninstall registry view")
    return rows, ["Windows machine-wide uninstall registry"]

def mac_rows():
    rows, sources = [], []
    for root in (Path("/Applications"), Path("/System/Applications"),
                 Path("/Applications/Utilities"), Path("/System/Applications/Utilities")):
        if not root.is_dir() or root.is_symlink():
            continue
        sources.append("macOS application bundles")
        for app in root.iterdir():
            if app.suffix != ".app" or app.is_symlink() or not app.is_dir():
                continue
            info = app / "Contents" / "Info.plist"
            if info.is_symlink() or info.parent.is_symlink() or not info.is_file():
                continue
            if info.stat().st_size > 1024 * 1024:
                raise ValueError("Application metadata exceeds collection limit")
            with info.open("rb") as f:
                data = plistlib.load(f)
            if isinstance(data, dict):
                name = data.get("CFBundleDisplayName") or data.get("CFBundleName") or app.stem
                version = data.get("CFBundleShortVersionString") or data.get("CFBundleVersion") or ""
                rows.append(component(name, version))
    if not sources:
        raise ValueError("No supported macOS application directories found")
    return rows, sorted(set(sources))

def python_rows(include_purls):
    rows = []
    for dist in importlib.metadata.distributions():
        name, version = clean(dist.metadata.get("Name"), 100), clean(dist.version, 80)
        purl = ""
        if include_purls and re.fullmatch(r"[A-Za-z0-9](?:[A-Za-z0-9._-]*[A-Za-z0-9])?", name) and re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._:+~-]{0,79}", version):
            normalized = re.sub(r"[-_.]+", "-", name).lower()
            purl = "pkg:pypi/" + normalized + "@" + quote(version, safe="")
        rows.append(component(name, version, "library", purl))
    return rows


# Read the installed metadata, not dependency ranges or a lockfile. Do not
# resolve npm links, run package lifecycle scripts or traverse nested trees.
NPM_NAME = re.compile(r"(?:@[a-z0-9][a-z0-9_-]*(?:\.[a-z0-9_-]+)*/)?[a-z0-9][a-z0-9_-]*(?:\.[a-z0-9_-]+)*")
NPM_SCOPE = re.compile(r"@[a-z0-9][a-z0-9_-]*(?:\.[a-z0-9_-]+)*")
NPM_VERSION = re.compile(r"(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)(?:-[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?(?:\+[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?")
NPM_FILE_LIMIT = 128 * 1024
NPM_TOTAL_LIMIT = 16 * 1024 * 1024
NPM_ENTRY_LIMIT = 4000

def local_kind(path, kind):
    try:
        info = path.lstat()
    except FileNotFoundError:
        return False
    # Windows junctions and other reparse points are excluded too.
    if stat.S_ISLNK(info.st_mode) or getattr(info, "st_file_attributes", 0) & 0x400:
        return False
    return kind(info.st_mode)

def strict_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError("Duplicate JSON field")
        result[key] = value
    return result

def reject_constant(_value):
    raise ValueError("Invalid JSON constant")

def npm_rows(project, include_purls):
    root = Path(project).absolute()
    if ".." in root.parts or not all(local_kind(p, stat.S_ISDIR) for p in (root, *root.parents)):
        raise ValueError("Project must be an ordinary directory")
    modules = root / "node_modules"
    if not local_kind(modules, stat.S_ISDIR):
        raise ValueError("No ordinary node_modules directory")
    rows = []
    visited = 0
    total_bytes = 0

    def entries(directory):
        nonlocal visited
        for path in directory.iterdir():
            visited += 1
            if visited > NPM_ENTRY_LIMIT:
                raise ValueError("npm directory entry limit")
            yield path

    def read_package(directory, expected):
        nonlocal total_bytes
        if not local_kind(directory, stat.S_ISDIR):
            rows.append(None)
            return
        metadata = directory / "package.json"
        if not local_kind(metadata, stat.S_ISREG):
            rows.append(None)
            return
        with metadata.open("rb") as stream:
            raw = stream.read(NPM_FILE_LIMIT + 1)
        total_bytes += len(raw)
        if len(raw) > NPM_FILE_LIMIT or total_bytes > NPM_TOTAL_LIMIT:
            raise ValueError("npm metadata size limit")
        data = json.loads(raw.decode("utf-8"), object_pairs_hook=strict_object,
                          parse_constant=reject_constant)
        if not isinstance(data, dict) or data.get("name") != expected:
            # Aliases or mismatched directory identities are not inferred.
            rows.append(None)
            return
        name, version = clean(expected, 100), clean(data.get("version"), 80)
        if not name or not version:
            rows.append(None)
            return
        purl = ""
        if include_purls and data.get("private", False) is False and NPM_VERSION.fullmatch(version):
            purl = "pkg:npm/" + quote(name, safe="/") + "@" + quote(version, safe="")
        rows.append(component(name, version, "library", purl))

    for entry in entries(modules):
        if entry.name.startswith("."):
            continue
        if NPM_SCOPE.fullmatch(entry.name):
            if not local_kind(entry, stat.S_ISDIR):
                rows.append(None)
                continue
            for child in entries(entry):
                expected = entry.name + "/" + child.name
                if NPM_NAME.fullmatch(expected) and len(expected) <= 100:
                    read_package(child, expected)
                else:
                    rows.append(None)
        elif NPM_NAME.fullmatch(entry.name) and len(entry.name) <= 100:
            read_package(entry, entry.name)
        else:
            rows.append(None)
    return rows


# Fixed local Engine endpoints. Never use DOCKER_HOST, contexts, TCP or SSH.
DOCKER_SOCKET = "/var/run/docker.sock"
DOCKER_PATHS = ("/v1.44/images/json", "/v1.44/containers/json?all=1")
DOCKER_LIMIT = 4 * 1024 * 1024
DOCKER_ID = re.compile(r"sha256:[a-f0-9]{64}")
DOCKER_CONTAINER_ID = re.compile(r"[a-f0-9]{64}")

class LocalDockerConnection(http.client.HTTPConnection):
    def __init__(self):
        super().__init__("localhost", timeout=10)

    def connect(self):
        # Socket access is privileged. Never acquire or change permissions.
        if not sys.platform.startswith("linux") or not stat.S_ISSOCK(os.stat(DOCKER_SOCKET).st_mode):
            raise ValueError("Local Linux Docker socket required")
        self.sock = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
        try:
            self.sock.settimeout(self.timeout)
            self.sock.connect(DOCKER_SOCKET)
        except Exception:
            self.sock.close()
            raise

def docker_list(path):
    if path not in DOCKER_PATHS:
        raise ValueError("Unsupported Docker endpoint")
    conn = LocalDockerConnection()
    try:
        conn.request("GET", path, headers={"Accept": "application/json", "Connection": "close"})
        with conn.getresponse() as response:
            if response.status != 200:
                raise ValueError("Docker inventory unavailable")
            raw = response.read(DOCKER_LIMIT + 1)
        if len(raw) > DOCKER_LIMIT:
            raise ValueError("Docker response limit")
        rows = json.loads(raw.decode("utf-8"), object_pairs_hook=strict_object,
                          parse_constant=reject_constant)
        if not isinstance(rows, list) or len(rows) > MAX_COMPONENTS:
            raise ValueError("Docker list shape or count")
        return rows
    finally:
        conn.close()

def docker_rows(fetch=docker_list):
    images, containers = (fetch(path) for path in DOCKER_PATHS)
    rows = []
    # The Engine image ID identifies local content, not a software version
    # or the registry manifest digest. Never map it to public CPE/PURL.
    for image in images:
        if not isinstance(image, dict):
            raise ValueError("Invalid image record")
        image_id = image.get("Id")
        if not isinstance(image_id, str) or not DOCKER_ID.fullmatch(image_id):
            raise ValueError("Invalid image identifier")
        tags = image.get("RepoTags")
        if tags is None:
            tags = []
        if not isinstance(tags, list) or len(tags) > 100:
            raise ValueError("Invalid image tags")
        valid = [tag for tag in tags if isinstance(tag, str) and tag != "<none>:<none>"
                 and clean(tag, 88) == tag and tag]
        # One row per tag; untagged/oversize names retain content ID only.
        if valid:
            for tag in sorted(set(valid)):
                rows.append(component("Image: " + tag, image_id, "container"))
        else:
            rows.append(component("Image: untagged", image_id, "container"))
        if len(rows) > MAX_COMPONENTS:
            raise ValueError("Docker output count")
    for item in containers:
        if not isinstance(item, dict):
            raise ValueError("Invalid container record")
        ident, image_id = item.get("Id"), item.get("ImageID")
        if not isinstance(ident, str) or not DOCKER_CONTAINER_ID.fullmatch(ident):
            raise ValueError("Invalid container identifier")
        # Export a container ID instead of name, labels, commands or mounts.
        # A missing/unrecognized image ID remains unknown, not guessed.
        version = image_id if isinstance(image_id, str) and DOCKER_ID.fullmatch(image_id) else ""
        rows.append(component("Container: " + ident, version, "container"))
        if len(rows) > MAX_COMPONENTS:
            raise ValueError("Docker output count")
    return rows


# Offline PodList import only. Never invoke kubectl or load kubeconfig.
K8S_NAMESPACE = re.compile(r"[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")
K8S_IMAGE = re.compile(r"[A-Za-z0-9][A-Za-z0-9._:/@-]{0,85}")
K8S_GROUPS = (("containers", "containerStatuses"),
              ("initContainers", "initContainerStatuses"),
              ("ephemeralContainers", "ephemeralContainerStatuses"))

def k8s_array(obj, key, required=False):
    if not isinstance(obj, dict):
        raise ValueError("Invalid Kubernetes object")
    rows = obj.get(key, None if required else [])
    if not isinstance(rows, list) or len(rows) > MAX_COMPONENTS:
        raise ValueError("Invalid Kubernetes array")
    return rows

def k8s_image(value):
    return value if isinstance(value, str) and K8S_IMAGE.fullmatch(value) and "://" not in value else ""

def k8s_digest(value):
    # The reported identifier may be a local image ID or repository digest.
    # Do not assert which, or treat either as an installed software version.
    if not isinstance(value, str) or len(value) > 512:
        return ""
    match = re.fullmatch(r"(?:(?:docker-pullable|docker|containerd|cri-o)://)?(?:[A-Za-z0-9][A-Za-z0-9._:/-]*@)?(sha256:[a-f0-9]{64})", value)
    return match.group(1) if match else ""

def kubernetes_rows(path, namespace):
    if not K8S_NAMESPACE.fullmatch(namespace):
        raise ValueError("An exact Kubernetes namespace is required")
    source = Path(path).absolute()
    if ".." in source.parts or not all(local_kind(p, stat.S_ISDIR) for p in source.parents) or not local_kind(source, stat.S_ISREG):
        raise ValueError("Ordinary local JSON file required")
    with source.open("rb") as stream:
        raw = stream.read(MAX_BYTES + 1)
    if not raw or len(raw) > MAX_BYTES:
        raise ValueError("Kubernetes input size")
    root = json.loads(raw.decode("utf-8"), object_pairs_hook=strict_object,
                      parse_constant=reject_constant)
    if not isinstance(root, dict) or root.get("apiVersion") != "v1" or root.get("kind") not in ("PodList", "List"):
        raise ValueError("Expected v1 PodList or List")
    metadata = root.get("metadata", {})
    if not isinstance(metadata, dict) or metadata.get("continue", "") != "":
        raise ValueError("Incomplete Kubernetes list")
    pods = k8s_array(root, "items", True)
    rows = []
    count = 0

    def append(row):
        nonlocal count
        count += 1
        if count > MAX_COMPONENTS:
            raise ValueError("Kubernetes observation limit")
        rows.append(row)

    for pod in pods:
        if not isinstance(pod, dict) or pod.get("kind") != "Pod" or pod.get("apiVersion") != "v1":
            raise ValueError("Unexpected list item")
        meta = pod.get("metadata")
        if not isinstance(meta, dict) or meta.get("namespace") != namespace:
            raise ValueError("Pod outside authorized namespace")
        spec, status = pod.get("spec"), pod.get("status", {})
        if not isinstance(spec, dict) or not isinstance(status, dict):
            raise ValueError("Invalid pod spec/status")
        for spec_key, status_key in K8S_GROUPS:
            names = set()
            for item in k8s_array(spec, spec_key, spec_key == "containers"):
                if not isinstance(item, dict):
                    raise ValueError("Invalid container spec")
                name = item.get("name")
                if not isinstance(name, str) or not K8S_NAMESPACE.fullmatch(name) or name in names:
                    raise ValueError("Invalid container name")
                names.add(name)
                image = k8s_image(item.get("image"))
                append(component("K8s declared: " + image, "", "container") if image else None)
            observed = set()
            for item in k8s_array(status, status_key):
                if not isinstance(item, dict):
                    raise ValueError("Invalid container status")
                name = item.get("name")
                if not isinstance(name, str) or name not in names or name in observed:
                    raise ValueError("Unexpected container status")
                observed.add(name)
                image = k8s_image(item.get("image"))
                digest = k8s_digest(item.get("imageID"))
                # Keep status separate from spec; they can disagree during updates.
                append(component("K8s observed: " + image, digest, "container") if image else None)
    return rows


# Import already-resolved dependency reports; no build execution or repository access.
JAVA_SEGMENT = re.compile(r"[A-Za-z0-9_][A-Za-z0-9_-]*(?:\.[A-Za-z0-9_][A-Za-z0-9_-]*)*")
JAVA_VERSION = re.compile(r"[A-Za-z0-9][A-Za-z0-9._:+~-]{0,79}")
JAVA_SCOPE = re.compile(r"[A-Za-z0-9][A-Za-z0-9_.-]{0,79}")
MAVEN_SCOPES = ("compile", "runtime", "test", "provided", "system", "import")

def report_text(path):
    source = Path(path).absolute()
    if ".." in source.parts or not all(local_kind(p, stat.S_ISDIR) for p in source.parents) or not local_kind(source, stat.S_ISREG):
        raise ValueError("Ordinary local report required")
    with source.open("rb") as stream:
        raw = stream.read(MAX_BYTES + 1)
    if not raw or len(raw) > MAX_BYTES:
        raise ValueError("Local report size")
    return raw.decode("utf-8")

def java_report(path):
    root = json.loads(report_text(path), object_pairs_hook=strict_object,
                      parse_constant=reject_constant)
    if not isinstance(root, dict):
        raise ValueError("Java report object required")
    return root

def java_component(group, artifact, version, include_purls):
    if (not isinstance(group, str) or not isinstance(artifact, str)
            or not JAVA_SEGMENT.fullmatch(group) or not JAVA_SEGMENT.fullmatch(artifact)
            or len(group) + len(artifact) + 1 > 100
            or not isinstance(version, str) or not JAVA_VERSION.fullmatch(version)
            or version.upper() in ("LATEST", "RELEASE")
            or version.startswith("latest.") or version.endswith("+")):
        return None
    # Snapshots and system/classified/nonstandard artifacts must not be
    # silently mapped to a public release with a different identity.
    purl = ""
    if include_purls and not version.upper().endswith("-SNAPSHOT"):
        purl = "pkg:maven/" + group + "/" + artifact + "@" + quote(version, safe="")
    return component(group + ":" + artifact, version, "library", purl)

def maven_rows(path, scope, include_purls):
    if scope not in MAVEN_SCOPES:
        raise ValueError("Exact Maven dependency scope required")
    root = java_report(path)
    if not all(isinstance(root.get(k), str) and root[k] for k in ("groupId", "artifactId", "version", "type")) or root.get("scope", "") != "":
        raise ValueError("Expected Maven dependency tree root")
    if "children" not in root or not isinstance(root["children"], list):
        raise ValueError("Maven dependency tree required")
    stack = [(root, 0)]
    rows = []
    visited = 0
    while stack:
        node, depth = stack.pop()
        visited += 1
        if visited > MAX_COMPONENTS + 1 or depth > 40 or not isinstance(node, dict):
            raise ValueError("Maven tree structure or limit")
        children = node.get("children", [])
        if not isinstance(children, list) or len(children) > MAX_COMPONENTS:
            raise ValueError("Maven child list")
        if len(stack) + len(children) + visited > MAX_COMPONENTS + 1:
            raise ValueError("Maven tree count")
        stack.extend((child, depth + 1) for child in reversed(children))
        if depth == 0:
            continue
        if node.get("scope") not in MAVEN_SCOPES or not isinstance(node.get("type"), str):
            raise ValueError("Invalid Maven dependency scope or type")
        if node["scope"] != scope:
            continue
        # Unclassified jar/aar coordinates only. Do not equate POMs,
        # system artifacts or classifiers with the ordinary public package.
        mapped = include_purls and node["type"] in ("jar", "aar") and node.get("classifier", "") == "" and scope not in ("system", "import")
        rows.append(java_component(node.get("groupId"), node.get("artifactId"),
                                   node.get("version"), mapped))
    return rows

def sbt_rows(path, scope, include_purls):
    """Read one project's resolved UpdateReport JSON, without invoking sbt."""
    configurations = java_report(path).get("configurations")
    if (not JAVA_SCOPE.fullmatch(scope) or not isinstance(configurations, list)
            or not 1 <= len(configurations) <= 100):
        raise ValueError("Invalid sbt configuration report")
    seen, rows, count = set(), [], 0
    for config in configurations:
        if not isinstance(config, dict):
            raise ValueError("Invalid sbt configuration")
        name, modules = config.get("configuration"), config.get("modules")
        if isinstance(name, dict):
            name = name.get("name")
        if (not isinstance(name, str) or not JAVA_SCOPE.fullmatch(name)
                or name in seen or not isinstance(modules, list)):
            raise ValueError("Invalid or duplicate sbt configuration")
        seen.add(name)
        count += len(modules)
        if count > MAX_COMPONENTS:
            raise ValueError("sbt module limit")
        if name != scope:
            continue
        for entry in modules:
            if not isinstance(entry, dict) or type(entry.get("evicted")) is not bool:
                raise ValueError("Explicit sbt eviction status required")
            if entry["evicted"]:
                continue
            module = entry.get("module")
            if not isinstance(module, dict):
                raise ValueError("Invalid sbt module")
            revision = module.get("revision")
            if isinstance(revision, str) and revision.lower().startswith("latest."):
                rows.append(None)
                continue
            rows.append(java_component(module.get("organization"), module.get("name"),
                                       revision, include_purls and not module.get("explicitArtifacts")
                                       and not module.get("isChanging")))
    if scope not in seen:
        raise ValueError("Unknown sbt configuration")
    return rows

def gradle_rows(path, scope, include_purls):
    if not JAVA_SCOPE.fullmatch(scope):
        raise ValueError("Exact Gradle report scope required")
    root = java_report(path)
    scopes, components = root.get("scopes"), root.get("components")
    if type(root.get("schema")) is not int or root["schema"] != 1:
        raise ValueError("Expected ITSECQ resolved inventory schema 1")
    if (not isinstance(scopes, list) or not 1 <= len(scopes) <= 100
            or not all(isinstance(s, str) and JAVA_SCOPE.fullmatch(s) for s in scopes)
            or len(set(scopes)) != len(scopes) or scope not in scopes
            or not isinstance(components, list) or len(components) > MAX_COMPONENTS):
        raise ValueError("Gradle report scope or count")
    rows = []
    for item in components:
        if not isinstance(item, dict) or item.get("scope") not in scopes:
            raise ValueError("Invalid Gradle component scope")
        if item["scope"] != scope:
            continue
        name = item.get("name")
        if not isinstance(name, str) or name.count(":") != 1:
            rows.append(None)
            continue
        group, artifact = name.split(":")
        rows.append(java_component(group, artifact, item.get("version"), include_purls))
    return rows

# Read an existing pip list --format=json report without invoking pip.
def pip_report_rows(path, include_purls):
    source = Path(path).absolute()
    if ".." in source.parts or not all(local_kind(p, stat.S_ISDIR) for p in source.parents) or not local_kind(source, stat.S_ISREG):
        raise ValueError("Ordinary local pip report required")
    with source.open("rb") as stream:
        raw = stream.read(MAX_BYTES + 1)
    if not raw or len(raw) > MAX_BYTES:
        raise ValueError("pip report size")
    items = json.loads(raw.decode("utf-8"), object_pairs_hook=strict_object,
                       parse_constant=reject_constant)
    if not isinstance(items, list) or len(items) > MAX_COMPONENTS:
        raise ValueError("pip report shape or count")
    rows = []
    for item in items:
        if not isinstance(item, dict):
            raise ValueError("Invalid pip report record")
        name, version = clean(item.get("name"), 100), clean(item.get("version"), 80)
        if not name or not version:
            rows.append(None)
            continue
        purl = ""
        if (include_purls and "editable_project_location" not in item
                and re.fullmatch(r"[A-Za-z0-9](?:[A-Za-z0-9._-]*[A-Za-z0-9])?", name)
                and re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._!+-]{0,79}", version)):
            purl = "pkg:pypi/" + re.sub(r"[-_.]+", "-", name).lower() + "@" + quote(version, safe="")
        rows.append(component(name, version, "library", purl))
    return rows

# Read an authorized conda list --json snapshot, not an environment or solver.
def conda_report_rows(path):
    source = Path(path).absolute()
    if ".." in source.parts or not all(local_kind(p, stat.S_ISDIR) for p in source.parents) or not local_kind(source, stat.S_ISREG):
        raise ValueError("Ordinary local conda report required")
    with source.open("rb") as stream:
        raw = stream.read(MAX_BYTES + 1)
    if not raw or len(raw) > MAX_BYTES:
        raise ValueError("Conda report size")
    items = json.loads(raw.decode("utf-8"), object_pairs_hook=strict_object,
                       parse_constant=reject_constant)
    if not isinstance(items, list) or len(items) > MAX_COMPONENTS:
        raise ValueError("Conda report shape or count")
    rows = []
    for item in items:
        if not isinstance(item, dict):
            raise ValueError("Invalid conda report record")
        name, version = clean(item.get("name"), 92), clean(item.get("version"), 80)
        if not name or not version or not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._-]*", name):
            rows.append(None)
            continue
        # Conda builds and channels do not establish PyPI identity.
        rows.append(component("Conda: " + name, version, "library"))
    return rows

# Read an existing dotnet package list JSON report (version 1).
def nuget_report_rows(path, framework, include_purls):
    if not JAVA_SCOPE.fullmatch(framework):
        raise ValueError("Exact target framework required")
    root = java_report(path)
    projects = root.get("projects")
    if type(root.get("version")) is not int or root["version"] != 1 or not isinstance(projects, list) or len(projects) != 1:
        raise ValueError("Single-project version-1 NuGet report required")
    project = projects[0]
    if not isinstance(project, dict):
        raise ValueError("Invalid NuGet project")
    frameworks = project.get("frameworks")
    if not isinstance(frameworks, list) or not 1 <= len(frameworks) <= 100:
        raise ValueError("NuGet framework list")
    selected = None
    seen = set()
    for entry in frameworks:
        if not isinstance(entry, dict):
            raise ValueError("Invalid NuGet framework")
        label = entry.get("framework")
        if not isinstance(label, str) or not label or label in seen:
            raise ValueError("Invalid or duplicate framework")
        seen.add(label)
        if label == framework:
            selected = entry
    if selected is None:
        raise ValueError("Requested framework absent")
    rows = []
    for key in ("topLevelPackages", "transitivePackages"):
        packages = selected.get(key, [])
        if not isinstance(packages, list) or len(rows) + len(packages) > MAX_COMPONENTS:
            raise ValueError("NuGet package list or count")
        for item in packages:
            if not isinstance(item, dict):
                raise ValueError("Invalid NuGet package")
            name, version = item.get("id"), item.get("resolvedVersion")
            if (not isinstance(name, str) or len(name) > 100 or not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._-]*", name)
                    or not isinstance(version, str) or len(version) > 80
                    or not re.fullmatch(r"[0-9]+(?:\.[0-9]+){1,3}(?:-[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?(?:\+[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?", version)):
                rows.append(None)
                continue
            purl = "pkg:nuget/" + quote(name, safe="") + "@" + quote(version, safe="") if include_purls else ""
            rows.append(component(name, version, "library", purl))
    return rows

# Read a Composer lock snapshot, not installed or deployed packages.
def composer_rows(path, scope, include_purls):
    if scope not in ("production", "development"):
        raise ValueError("Exact Composer scope required")
    root = java_report(path)
    production, development = root.get("packages"), root.get("packages-dev")
    if not isinstance(production, list) or not isinstance(development, list) or len(production) + len(development) > MAX_COMPONENTS:
        raise ValueError("Composer lock package lists or count")
    rows = []
    for item in production if scope == "production" else development:
        if not isinstance(item, dict):
            raise ValueError("Invalid Composer package")
        name, version = item.get("name"), item.get("version")
        if (not isinstance(name, str) or len(name) > 100
                or not re.fullmatch(r"[a-z0-9][a-z0-9_.-]*/[a-z0-9][a-z0-9_.-]*", name)
                or not isinstance(version, str) or len(version) > 80
                or not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._+-]*", version)):
            rows.append(None)
            continue
        purl = ""
        if include_purls and re.fullmatch(r"v?[0-9]+(?:\.[0-9]+){1,3}", version):
            purl = "pkg:composer/" + name + "@" + quote(version, safe="")
        rows.append(component(name, version, "library", purl))
    return rows

# Read an existing go list -m -json all stream without executing Go.
def go_report_rows(path, include_purls):
    source = Path(path).absolute()
    if ".." in source.parts or not all(local_kind(p, stat.S_ISDIR) for p in source.parents) or not local_kind(source, stat.S_ISREG):
        raise ValueError("Ordinary local Go report required")
    with source.open("rb") as stream:
        raw = stream.read(MAX_BYTES + 1)
    if not raw or len(raw) > MAX_BYTES:
        raise ValueError("Go report size")
    data = raw.decode("utf-8")
    decoder = json.JSONDecoder(object_pairs_hook=strict_object, parse_constant=reject_constant)
    pos, count, rows = 0, 0, []
    while pos < len(data):
        while pos < len(data) and data[pos] in " \t\r\n":
            pos += 1
        if pos == len(data):
            break
        item, pos = decoder.raw_decode(data, pos)
        count += 1
        if count > MAX_COMPONENTS or not isinstance(item, dict):
            raise ValueError("Go report shape or count")
        if item.get("Error") is not None:
            raise ValueError("Go module resolution error")
        if item.get("Main") is True:
            continue
        if item.get("Replace") is not None:
            # Never mistake a replaced module for its original public version.
            rows.append(None)
            continue
        name, version = item.get("Path"), item.get("Version")
        if (not isinstance(name, str) or len(name) > 100
                or not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._~-]*(?:/[A-Za-z0-9][A-Za-z0-9._~-]*)+", name)
                or any(part in (".", "..") for part in name.split("/"))
                or not isinstance(version, str) or len(version) > 80
                or not re.fullmatch(r"v(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)(?:-[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?(?:\+incompatible)?", version)):
            rows.append(None)
            continue
        purl = "pkg:golang/" + quote(name, safe="/") + "@" + quote(version, safe="") if include_purls else ""
        rows.append(component(name, version, "library", purl))
    return rows

# Read cargo metadata --format-version 1 output, without running Cargo.
def cargo_report_rows(path, include_purls):
    root = java_report(path)
    packages, members = root.get("packages"), root.get("workspace_members")
    if type(root.get("version")) is not int or root["version"] != 1:
        raise ValueError("Cargo metadata version 1 required")
    if not isinstance(packages, list) or len(packages) > MAX_COMPONENTS or not isinstance(members, list) or len(members) > MAX_COMPONENTS or not all(isinstance(m, str) for m in members):
        raise ValueError("Cargo metadata package or workspace list")
    resolve = root.get("resolve")
    if not isinstance(resolve, dict) or not isinstance(resolve.get("nodes"), list) or len(resolve["nodes"]) > MAX_COMPONENTS:
        raise ValueError("Resolved Cargo metadata required")
    ids = set()
    for node in resolve["nodes"]:
        if not isinstance(node, dict) or not isinstance(node.get("id"), str) or node["id"] in ids:
            raise ValueError("Invalid Cargo resolution node")
        ids.add(node["id"])
    workspace = set(members)
    if not workspace or not workspace.issubset(ids):
        raise ValueError("Invalid Cargo workspace")
    seen, rows = set(), []
    for item in packages:
        if not isinstance(item, dict) or not isinstance(item.get("id"), str) or item["id"] in seen:
            raise ValueError("Invalid Cargo package record")
        ident = item["id"]
        seen.add(ident)
        if ident not in ids or ident in workspace:
            continue
        name, version, origin = item.get("name"), item.get("version"), item.get("source")
        if origin is None or not isinstance(origin, str):
            rows.append(None)
            continue
        if (not isinstance(name, str) or len(name) > 100 or not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9_-]*", name)
                or not isinstance(version, str) or len(version) > 80
                or not re.fullmatch(r"(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)(?:-[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?(?:\+[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?", version)):
            rows.append(None)
            continue
        public = origin in ("registry+https://github.com/rust-lang/crates.io-index", "sparse+https://index.crates.io/")
        # Do not map private registries or Git forks to crates.io.
        purl = "pkg:cargo/" + quote(name, safe="") + "@" + quote(version, safe="") if include_purls and public else ""
        rows.append(component(name if public else "Cargo other source: " + name, version, "library", purl))
    if not ids.issubset(seen):
        raise ValueError("Incomplete Cargo resolution")
    return rows

# Import existing Conan 2 graph JSON and vcpkg installed-status snapshots.
def conan_rows(path, context):
    if context not in ("host", "build"):
        raise ValueError("Exact Conan context required")
    root = java_report(path)
    graph = root.get("graph")
    nodes = graph.get("nodes") if isinstance(graph, dict) else None
    if not isinstance(nodes, dict) or len(nodes) > MAX_COMPONENTS:
        raise ValueError("Conan graph nodes required")
    rows = []
    for node in nodes.values():
        if not isinstance(node, dict):
            raise ValueError("Invalid Conan graph node")
        if node.get("context") != context or node.get("recipe") in ("Consumer", "Virtual"):
            continue
        ref = node.get("ref")
        if not isinstance(ref, str):
            rows.append(None)
            continue
        # Keep only ordinary name/version coordinates, excluding user/channel
        # and recipe revisions from identity. No automatic public mapping.
        match = re.fullmatch(r"([a-zA-Z0-9][a-zA-Z0-9_.-]{0,89})/([a-zA-Z0-9][a-zA-Z0-9_.+-]{0,79})(?:#[a-fA-F0-9]+)?", ref)
        if not match:
            rows.append(None)
            continue
        rows.append(component("Conan: " + match[1], match[2], "library"))
    return rows

def vcpkg_rows(path, triplet):
    if not re.fullmatch(r"[a-z0-9][a-z0-9-]{0,79}", triplet):
        raise ValueError("Exact vcpkg triplet required")
    source = Path(path).absolute()
    if ".." in source.parts or not all(local_kind(p, stat.S_ISDIR) for p in source.parents) or not local_kind(source, stat.S_ISREG):
        raise ValueError("Ordinary local vcpkg status required")
    with source.open("rb") as stream:
        raw = stream.read(MAX_BYTES + 1)
    if not raw or len(raw) > MAX_BYTES:
        raise ValueError("vcpkg status size")
    rows, fields, count = [], {}, 0
    def flush():
        nonlocal fields, count
        if not fields:
            return
        count += 1
        if count > MAX_COMPONENTS:
            raise ValueError("vcpkg record limit")
        if fields.get("Architecture") == triplet and fields.get("Status") == "install ok installed" and not fields.get("Feature"):
            name, version = fields.get("Package", ""), fields.get("Version", "")
            port = fields.get("Port-Version", "0")
            if (re.fullmatch(r"[a-z0-9][a-z0-9-]{0,89}", name)
                    and re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._+-]{0,79}", version)
                    and re.fullmatch(r"[0-9]{1,9}", port)):
                if port != "0":
                    version += "#" + port
                rows.append(component("vcpkg: " + name, version, "library") if len(version) <= 80 else None)
            else:
                rows.append(None)
        fields = {}
    for line in raw.decode("utf-8").splitlines():
        if not line.strip():
            flush()
        elif line.startswith((" ", "\t")):
            if not fields:
                raise ValueError("Invalid vcpkg continuation")
        else:
            key, sep, value = line.partition(":")
            if not sep or not re.fullmatch(r"[A-Za-z][A-Za-z0-9-]*", key) or key in fields:
                raise ValueError("Invalid or duplicate vcpkg field")
            fields[key] = value.strip()
    flush()
    return rows

# Read an existing renv lock snapshot, without executing R.
def renv_rows(path, include_purls):
    root = java_report(path)
    packages = root.get("Packages")
    if not isinstance(packages, dict) or len(packages) > MAX_COMPONENTS:
        raise ValueError("renv package map required")
    rows = []
    for name, item in packages.items():
        if not isinstance(item, dict):
            raise ValueError("Invalid renv package record")
        version = item.get("Version")
        if (item.get("Package") != name or len(name) > 85
                or not re.fullmatch(r"[A-Za-z][A-Za-z0-9.]*[A-Za-z0-9]|[A-Za-z]", name)
                or not isinstance(version, str) or len(version) > 80
                or not re.fullmatch(r"[0-9]+(?:[.-][0-9]+)+", version)):
            rows.append(None)
            continue
        origin = item.get("Source")
        cran = origin == "Repository" and item.get("Repository") == "CRAN" and not any(k.startswith("Remote") for k in item)
        # Repository labels alone cannot prove public origin. Do not infer
        # a CRAN PURL from a GitHub, Bioconductor or custom repository record.
        purl = "pkg:cran/" + name + "@" + quote(version, safe="") if cran and include_purls else ""
        rows.append(component(name if cran else "R other source: " + name, version, "library", purl))
    return rows

# Read an existing Bundler lock snapshot without executing Ruby.
def bundler_rows(path, include_purls):
    source = Path(path).absolute()
    if ".." in source.parts or not all(local_kind(p, stat.S_ISDIR) for p in source.parents) or not local_kind(source, stat.S_ISREG):
        raise ValueError("Ordinary local Bundler lock required")
    with source.open("rb") as stream:
        raw = stream.read(MAX_BYTES + 1)
    if not raw or len(raw) > MAX_BYTES:
        raise ValueError("Bundler lock size")
    rows, section, remotes, specs, count = [], "", [], False, 0
    for line in raw.decode("utf-8").splitlines():
        if not line.strip():
            continue
        if not line.startswith((" ", "\t")):
            section, remotes, specs = line, [], False
            continue
        if section not in ("GEM", "GIT", "PATH", "PLUGIN SOURCE"):
            continue
        if line.startswith("  remote: ") and not specs:
            remotes.append(line[10:])
            continue
        if line == "  specs:":
            specs = True
            continue
        if not specs:
            continue
        if not line.startswith("    ") or line.startswith("     "):
            continue
        count += 1
        if count > MAX_COMPONENTS:
            raise ValueError("Bundler package limit")
        match = re.fullmatch(r"    ([A-Za-z0-9][A-Za-z0-9_.-]{0,80}) \(([0-9][A-Za-z0-9._-]{0,79})\)", line)
        if not match:
            rows.append(None)
            continue
        name, version = match.groups()
        public = section == "GEM" and remotes == ["https://rubygems.org/"]
        # Platform-suffixed versions and nonpublic sources are not mapped.
        mapped = public and include_purls and re.fullmatch(r"[0-9]+(?:\.[0-9]+)+", version)
        purl = "pkg:gem/" + quote(name, safe="") + "@" + quote(version, safe="") if mapped else ""
        rows.append(component(name if public else "Ruby other source: " + name, version, "library", purl))
    return rows

# One explicitly chosen file, never a project scan or a package-manager call.
REPORT_NAMES = {
    "Package.resolved": "swift", "pub-deps.json": "pub", "Manifest.toml": "julia",
    "cpanfile.snapshot": "cpan", "mix.lock": "hex", "plan.json": "cabal",
    "stack-deps.txt": "stack", "rebar.lock": "rebar",
    "luarocks.tsv": "luarocks", "renv.lock": "renv", "Gemfile.lock": "bundler",
    "cargo-metadata.json": "cargo", "go-modules.json": "go", "pip-list.json": "pip",
}

def package_row(name, version):
    if (not isinstance(name, str) or not re.fullmatch(r"[A-Za-z0-9_][A-Za-z0-9_.-]{0,99}", name)
            or not isinstance(version, str) or not re.fullmatch(r"v?[0-9][A-Za-z0-9._+~-]{0,78}", version)
            or version.endswith("+")):
        return None
    return component(name, version, "library")

def json_packages(root, key):
    entries = root.get(key) if isinstance(root, dict) else None
    if not isinstance(entries, list) or len(entries) > MAX_COMPONENTS:
        raise ValueError("Invalid package list")
    for item in entries:
        if not isinstance(item, dict):
            raise ValueError("Invalid package entry")
        yield item

def resolved_rows(path, kind):
    root = java_report(path)
    rows = []
    if kind == "swift":
        schema = root.get("version")
        if type(schema) is not int or schema not in (1, 2, 3):
            raise ValueError("Unsupported Swift lock version")
        for pin in json_packages(root.get("object") if schema == 1 else root, "pins"):
            state = pin.get("state")
            if not isinstance(state, dict):
                raise ValueError("Missing Swift state")
            name = pin.get("package" if schema == 1 else "identity")
            rows.append(None if state.get("branch") else package_row(name, state.get("version")))
    elif kind == "pub":
        if not isinstance(root.get("root"), str) or not root["root"]:
            raise ValueError("Missing Pub root")
        for item in json_packages(root, "packages"):
            if item.get("kind") == "root" or item.get("name") == root["root"]:
                continue
            rows.append(package_row(item.get("name"), item.get("version")))
    elif kind == "cabal":
        for unit in json_packages(root, "install-plan"):
            if unit.get("type") not in ("configured", "pre-existing"):
                raise ValueError("Unknown Cabal unit")
            if unit.get("style") != "local":
                rows.append(package_row(unit.get("pkg-name"), unit.get("pkg-version")))
    else:
        raise ValueError("Unknown report")
    return rows

def manifest_rows(data):
    try:
        import tomllib
    except ImportError as exc:
        raise ValueError("Julia manifests require Python 3.11+") from exc
    root = tomllib.loads(data)
    deps = root.get("deps")
    if root.get("manifest_format") != "2.0" or not isinstance(deps, dict):
        raise ValueError("Julia Manifest v2 required")
    rows = []
    for name, entries in deps.items():
        for entry in json_packages(deps, name):
            if len(rows) >= MAX_COMPONENTS:
                raise ValueError("Julia module limit")
            rows.append(package_row(name, entry.get("version")))
    return rows

def text_packages(data, kind):
    if kind == "julia":
        return manifest_rows(data)
    rows = []
    if kind == "hex" and not (data.strip().startswith("%{") and data.strip().endswith("}")):
        raise ValueError("Expected Mix lock map")
    if kind == "cpan" and not data.startswith("# carton snapshot format: version 1.0"):
        raise ValueError("Expected Carton snapshot")
    if kind == "rebar":
        # Extract literal package tuples only. Never load an Erlang term.
        if not re.match(r'^\s*\{"1\.[0-9]+",\s*\[', data):
            raise ValueError("Expected versioned rebar lock")
        for match in re.finditer(r'\{\s*<<"[a-zA-Z0-9_-]+">>,\s*\{pkg,\s*<<"([a-zA-Z0-9_-]+)">>,\s*<<"([^"]+)">>\}', data):
            if len(rows) >= MAX_COMPONENTS:
                raise ValueError("Package limit")
            rows.append(package_row(*match.groups()))
        return rows
    in_dists = False
    for line in data.splitlines():
        if not line.strip():
            continue
        if kind == "cpan":
            if not line[0].isspace():
                in_dists = line == "DISTRIBUTIONS"
                continue
            if not in_dists or not re.match(r"^  \S", line):
                continue
            match = re.fullmatch(r"  (.{1,100})-(v?[0-9][A-Za-z0-9._+~]{0,78})", line)
        elif kind == "hex":
            if line.strip() in ("%{", "}"):
                continue
            # Only literal one-line Hex tuples. Never evaluate Elixir terms.
            match = re.fullmatch(r'\s*"[^"]+":\s*\{:hex,\s*:([a-z][a-z0-9_]*),\s*"([^"]+)",.*\},?\s*', line)
        elif kind == "stack":
            match = re.fullmatch(r"([A-Za-z0-9-]+)[ \t]+([0-9]+(?:\.[0-9]+)*)", line)
        elif kind == "luarocks":
            match = re.fullmatch(r"([^\t]+)\t([^\t]+)\tinstalled\t.+", line)
        else:
            raise ValueError("Unsupported report")
        if len(rows) >= MAX_COMPONENTS:
            raise ValueError("Package limit")
        rows.append(package_row(*match.groups()) if match else None)
    return rows

def local_report(path, kind):
    if kind == "auto":
        kind = REPORT_NAMES.get(Path(path).name)
    if kind not in REPORT_NAMES.values():
        raise ValueError("Unknown local report")
    readers = {"renv": renv_rows, "bundler": bundler_rows, "pip": pip_report_rows,
               "cargo": cargo_report_rows, "go": go_report_rows}
    if kind in readers:
        rows = readers[kind](path, False)
    elif kind in ("swift", "pub", "cabal"):
        rows = resolved_rows(path, kind)
    else:
        rows = text_packages(report_text(path), kind)
    return rows, ["Local report (" + kind + ")"]

def select(rows, pattern):
    # Exact tuple deduplication within this source only; never assert physical identity.
    unique = {}
    skipped = 0
    for row in rows:
        if row is None:
            skipped += 1
            continue
        if pattern and pattern.casefold() not in row["name"].casefold():
            continue
        key = (row["type"], row["name"], row.get("version", ""), row.get("purl", ""))
        unique[key] = row
    return [unique[key] for key in sorted(unique)], skipped

def write_inventory(path, rows):
    if not rows:
        raise ValueError("No matching software records")
    if len(rows) > MAX_COMPONENTS:
        raise ValueError("Over 2000 records; narrow the inventory with --match")
    payload = (json.dumps({"bomFormat": "CycloneDX", "specVersion": "1.6",
                           "version": 1, "components": rows},
                          ensure_ascii=True, indent=2) + "\n").encode("utf-8")
    if len(payload) > MAX_BYTES:
        raise ValueError("Inventory exceeds the ITSECQ import size limit")
    # Exclusive creation; POSIX owner-only permissions; Windows inherits directory ACL.
    fd = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(fd, "wb") as stream:
        stream.write(payload)

def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--authorized", action="store_true", help="Confirm authorization for this local inventory")
    parser.add_argument("--output", required=True, help="New local JSON file (will not overwrite)")
    parser.add_argument("--match", default="", help="Optional case-insensitive literal software-name filter")
    parser.add_argument("--python-packages", action="store_true", help="Also list packages visible to this Python interpreter")
    parser.add_argument("--python-purls", action="store_true", help="Include candidate PyPI coordinates; may be private; review before disclosure")
    parser.add_argument("--npm-project", help="Inventory only direct installed node_modules metadata in this authorized project directory")
    parser.add_argument("--npm-purls", action="store_true", help="Include candidate npm coordinates; review before disclosure")
    parser.add_argument("--docker-local", action="store_true", help="List images and containers from an explicitly authorized local Linux Docker daemon")
    parser.add_argument("--kubernetes-pods", help="Read an authorized local v1 PodList or List JSON snapshot")
    parser.add_argument("--kubernetes-namespace", help="Exact authorized namespace for every pod in the snapshot")
    parser.add_argument("--maven-tree", help="Read an existing Maven dependency:tree JSON report")
    parser.add_argument("--gradle-inventory", help="Read an existing ITSECQ schema-1 resolved Gradle report")
    parser.add_argument("--sbt-report", help="Read one authorized Scala/sbt UpdateReport JSON file")
    parser.add_argument("--java-scope", help="Exact reported dependency scope or configuration label")
    parser.add_argument("--java-purls", action="store_true", help="Include candidate Maven coordinates; review before disclosure")
    parser.add_argument("--pip-report", help="Read an existing authorized pip list JSON report")
    parser.add_argument("--pip-report-purls", action="store_true", help="Include candidate PyPI coordinates; review before disclosure")
    parser.add_argument("--conda-report", help="Read an existing authorized conda list JSON report")
    parser.add_argument("--nuget-report", help="Read an existing authorized single-project dotnet package list JSON report")
    parser.add_argument("--nuget-framework", help="Exact reported target framework")
    parser.add_argument("--nuget-purls", action="store_true", help="Include candidate NuGet coordinates; review before disclosure")
    parser.add_argument("--composer-lock", help="Read an existing authorized Composer lock JSON file")
    parser.add_argument("--composer-scope", choices=("production", "development"), help="Select packages or packages-dev only")
    parser.add_argument("--composer-purls", action="store_true", help="Include candidate Composer coordinates; review before disclosure")
    parser.add_argument("--go-report", help="Read an existing authorized go list -m -json all report")
    parser.add_argument("--go-purls", action="store_true", help="Include candidate Go coordinates; review before disclosure")
    parser.add_argument("--cargo-report", help="Read an existing authorized resolved Cargo metadata JSON report")
    parser.add_argument("--cargo-purls", action="store_true", help="Include candidate crates.io coordinates; review before disclosure")
    parser.add_argument("--conan-report", help="Read an existing authorized Conan 2 graph JSON report")
    parser.add_argument("--conan-context", choices=("host", "build"), help="Exact Conan context")
    parser.add_argument("--vcpkg-status", help="Read an existing authorized vcpkg installed status file")
    parser.add_argument("--vcpkg-triplet", help="Exact installed triplet")
    parser.add_argument("--renv-lock", help="Read an existing authorized renv.lock JSON file")
    parser.add_argument("--renv-purls", action="store_true", help="Include candidate CRAN coordinates; review before disclosure")
    parser.add_argument("--bundler-lock", help="Read an existing authorized Gemfile.lock")
    parser.add_argument("--bundler-purls", action="store_true", help="Include candidate RubyGems coordinates; review before disclosure")
    parser.add_argument("--local-report", help="One authorized offline report, auto-selected by filename")
    parser.add_argument("--format", choices=["auto"] + sorted(REPORT_NAMES.values()), help="Override local report format")
    args = parser.parse_args(argv)
    if any(isinstance(v, str) and not v.strip() for k, v in vars(args).items() if k != "match"):
        parser.error("Empty input or output argument")
    if args.format and not args.local_report:
        parser.error("--format requires --local-report")
    if args.local_report and any(v for k, v in vars(args).items()
                                 if k not in ("local_report", "format", "match", "output", "authorized")):
        parser.error("Use --local-report separately")
    if not args.authorized:
        parser.error("Explicit local inventory authorization is required")
    if args.python_purls and not args.python_packages:
        parser.error("--python-purls requires --python-packages")
    if args.npm_purls and not args.npm_project:
        parser.error("--npm-purls requires --npm-project")
    if args.npm_project and (args.python_packages or args.python_purls):
        parser.error("Use separate exports for npm projects and machine/Python inventory")
    if args.docker_local and (args.npm_project or args.npm_purls or args.python_packages or args.python_purls):
        parser.error("Use a separate export for Docker inventory")
    if bool(args.kubernetes_pods) != bool(args.kubernetes_namespace):
        parser.error("--kubernetes-pods and --kubernetes-namespace must be used together")
    if args.kubernetes_pods and (args.docker_local or args.npm_project or args.npm_purls or args.python_packages or args.python_purls):
        parser.error("Use a separate export for Kubernetes inventory")
    reports = [r for r in (args.maven_tree, args.gradle_inventory, args.sbt_report) if r is not None]
    java_source = bool(reports)
    if len(reports) > 1 or (reports and not reports[0].strip()):
        parser.error("Choose only one Java report")
    if java_source != bool(args.java_scope) or (args.java_purls and not java_source):
        parser.error("Java report requires --java-scope; --java-purls requires a Java report")
    if java_source and (args.kubernetes_pods or args.kubernetes_namespace or args.docker_local or args.npm_project or args.npm_purls or args.python_packages or args.python_purls):
        parser.error("Use a separate export for Java dependencies")
    if args.pip_report_purls and not args.pip_report:
        parser.error("--pip-report-purls requires --pip-report")
    if args.pip_report and (java_source or args.kubernetes_pods or args.docker_local or args.npm_project or args.python_packages or args.python_purls):
        parser.error("Use a separate export for pip reports")
    if args.conda_report and (args.pip_report or args.pip_report_purls or java_source or args.kubernetes_pods or args.docker_local or args.npm_project or args.python_packages or args.python_purls):
        parser.error("Use a separate export for conda reports")
    if bool(args.nuget_report) != bool(args.nuget_framework) or (args.nuget_purls and not args.nuget_report):
        parser.error("NuGet report requires --nuget-framework; --nuget-purls requires a report")
    if args.nuget_report and (args.conda_report or args.pip_report or args.pip_report_purls or java_source or args.kubernetes_pods or args.docker_local or args.npm_project or args.python_packages or args.python_purls):
        parser.error("Use a separate export for NuGet reports")
    if bool(args.composer_lock) != bool(args.composer_scope) or (args.composer_purls and not args.composer_lock):
        parser.error("Composer lock requires --composer-scope; --composer-purls requires a lock")
    if args.composer_lock and (args.nuget_report or args.conda_report or args.pip_report or java_source or args.kubernetes_pods or args.docker_local or args.npm_project or args.python_packages or args.python_purls):
        parser.error("Use a separate export for Composer locks")
    if args.go_purls and not args.go_report:
        parser.error("--go-purls requires --go-report")
    if args.go_report and (args.composer_lock or args.nuget_report or args.conda_report or args.pip_report or java_source or args.kubernetes_pods or args.docker_local or args.npm_project or args.python_packages or args.python_purls):
        parser.error("Use a separate export for Go reports")
    if args.cargo_purls and not args.cargo_report:
        parser.error("--cargo-purls requires --cargo-report")
    if args.cargo_report and (args.go_report or args.composer_lock or args.nuget_report or args.conda_report or args.pip_report or java_source or args.kubernetes_pods or args.docker_local or args.npm_project or args.python_packages or args.python_purls):
        parser.error("Use a separate export for Cargo reports")
    if bool(args.conan_report) != bool(args.conan_context) or bool(args.vcpkg_status) != bool(args.vcpkg_triplet):
        parser.error("Conan and vcpkg require their respective context or triplet")
    if (args.conan_report or args.vcpkg_status) and (args.conan_report and args.vcpkg_status or args.cargo_report or args.go_report or args.composer_lock or args.nuget_report or args.conda_report or args.pip_report or java_source or args.kubernetes_pods or args.docker_local or args.npm_project or args.python_packages or args.python_purls):
        parser.error("Use a separate export for each C/C++ source")
    if args.renv_purls and not args.renv_lock:
        parser.error("--renv-purls requires --renv-lock")
    if args.renv_lock and (args.conan_report or args.vcpkg_status or args.cargo_report or args.go_report or args.composer_lock or args.nuget_report or args.conda_report or args.pip_report or java_source or args.kubernetes_pods or args.docker_local or args.npm_project or args.python_packages or args.python_purls):
        parser.error("Use a separate export for renv locks")
    if args.bundler_purls and not args.bundler_lock:
        parser.error("--bundler-purls requires --bundler-lock")
    if args.bundler_lock and (args.renv_lock or args.conan_report or args.vcpkg_status or args.cargo_report or args.go_report or args.composer_lock or args.nuget_report or args.conda_report or args.pip_report or java_source or args.kubernetes_pods or args.docker_local or args.npm_project or args.python_packages or args.python_purls):
        parser.error("Use a separate export for Bundler locks")
    try:
        if args.local_report:
            rows, sources = local_report(args.local_report, args.format or "auto")
        elif args.bundler_lock:
            rows, sources = bundler_rows(args.bundler_lock, args.bundler_purls), ["Local Bundler lock"]
        elif args.renv_lock:
            rows, sources = renv_rows(args.renv_lock, args.renv_purls), ["Local renv lock"]
        elif args.conan_report:
            rows, sources = conan_rows(args.conan_report, args.conan_context), ["Local Conan graph"]
        elif args.vcpkg_status:
            rows, sources = vcpkg_rows(args.vcpkg_status, args.vcpkg_triplet), ["Local vcpkg installed status"]
        elif args.cargo_report:
            rows, sources = cargo_report_rows(args.cargo_report, args.cargo_purls), ["Local Cargo metadata report"]
        elif args.go_report:
            rows, sources = go_report_rows(args.go_report, args.go_purls), ["Local Go module report"]
        elif args.composer_lock:
            rows, sources = composer_rows(args.composer_lock, args.composer_scope, args.composer_purls), ["Local Composer lock (" + args.composer_scope + ")"]
        elif args.nuget_report:
            rows, sources = nuget_report_rows(args.nuget_report, args.nuget_framework, args.nuget_purls), ["Local NuGet package report"]
        elif args.conda_report:
            rows, sources = conda_report_rows(args.conda_report), ["Local conda list report"]
        elif args.pip_report:
            rows, sources = pip_report_rows(args.pip_report, args.pip_report_purls), ["Local pip list report"]
        elif args.maven_tree:
            rows, sources = maven_rows(args.maven_tree, args.java_scope, args.java_purls), ["Maven dependency tree"]
        elif args.sbt_report:
            rows, sources = sbt_rows(args.sbt_report, args.java_scope, args.java_purls), ["Scala/sbt resolved modules"]
        elif args.gradle_inventory:
            rows, sources = gradle_rows(args.gradle_inventory, args.java_scope, args.java_purls), ["Gradle resolved module report"]
        elif args.kubernetes_pods:
            rows, sources = kubernetes_rows(args.kubernetes_pods, args.kubernetes_namespace), ["Local Kubernetes pod snapshot"]
        elif args.docker_local:
            rows, sources = docker_rows(), ["Local Docker Engine (image and container metadata)"]
        elif args.npm_project:
            rows, sources = npm_rows(args.npm_project, args.npm_purls), ["Selected npm project (direct installed metadata)"]
        elif sys.platform == "win32":
            rows, sources = windows_rows()
        elif sys.platform == "darwin":
            rows, sources = mac_rows()
        elif sys.platform.startswith("linux"):
            rows, sources = linux_rows()
        else:
            raise ValueError("Unsupported operating system")
        if args.python_packages:
            rows.extend(python_rows(args.python_purls))
            sources.append("Current Python environment")
        rows, skipped = select(rows, args.match)
        write_inventory(args.output, rows)
        print("Sources: " + ", ".join(sources))
        print(f"Exported: {len(rows)}; invalid/missing/unsupported records skipped: {skipped}")
        if len(rows) > 100:
            print("ITSECQ currently accepts only 100 total assets per worksheet; select a subset.")
        if args.local_report:
            print("Local report observations only. Review scope and private names before sharing.")
        if args.python_purls:
            print("Review candidate PyPI coordinates: private packages must not be sent to public services.")
        if args.npm_project:
            print("Direct package metadata only; no nested, linked or workspace package coverage guarantee.")
        if args.npm_purls:
            print("Review candidate npm coordinates: private packages must not be sent to public services.")
        if args.docker_local:
            print("Local image IDs are not software versions; review tags and scope before mapping.")
        if args.kubernetes_pods:
            print("Declared and status-reported images are separate observations; no live cluster verification.")
        if java_source:
            print("Resolved report observations only; no installed or deployed binary verification.")
        if args.bundler_lock:
            print("Locked Ruby package observations only; no installed package verification.")
        if args.bundler_purls:
            print("Review candidate RubyGems coordinates before disclosure.")
        if args.renv_lock:
            print("Locked R package observations only; no installed package verification.")
        if args.renv_purls:
            print("Review candidate CRAN coordinates and repository identity before disclosure.")
        if args.conan_report or args.vcpkg_status:
            print("Package metadata observations only; no binary verification or automatic public PURL mapping.")
        if args.cargo_report:
            print("Resolved graph observations only; local packages excluded; no deployed binary verification.")
        if args.cargo_purls:
            print("Review candidate crates.io coordinates before disclosure.")
        if args.go_report:
            print("Module graph observations only; replaced modules skipped; no deployed binary verification.")
        if args.go_purls:
            print("Review candidate Go coordinates: private modules must not be sent to public services.")
        if args.composer_lock:
            print("Locked dependency observations only; no installed or deployed package verification.")
        if args.composer_purls:
            print("Review candidate Composer coordinates: private packages must not be sent to public services.")
        if args.nuget_report:
            print("Resolved report observations only; transitive coverage depends on the report; no deployed binary verification.")
        if args.nuget_purls:
            print("Review candidate NuGet coordinates: private packages must not be sent to public services.")
        if args.conda_report:
            print("Conda name/version observations only; build and channel identity not exported; no automatic PURL mapping.")
        if args.pip_report:
            print("Report observations only; no installed binary verification or environment discovery.")
        if args.pip_report_purls:
            print("Review candidate PyPI coordinates: private packages must not be sent to public services.")
        if args.java_purls:
            print("Review candidate Maven coordinates: private packages must not be sent to public services.")
        return 0
    except (OSError, ValueError, subprocess.SubprocessError, UnicodeError, plistlib.InvalidFileException, RecursionError, http.client.HTTPException):
        # Do not expose paths, registry entries or raw command output in errors.
        print("Collection failed: source unavailable, invalid data, output already exists, or inventory limit exceeded. Check local permissions, use a new output file, and narrow with --match if necessary.", file=sys.stderr)
        return 1

if __name__ == "__main__":
    sys.exit(main())
