# Local software inventory collectors (v0.1.37-alpha)

The optional Apache-2.0 Python 3.9+ collector runs locally on an explicitly authorized computer. No server, listener, remote execution, agent installation, elevated privileges, package installation, telemetry or network requests. It reads software names and installed versions from existing local sources; it does not read credentials, configuration files outside the selected application metadata, usernames, IPs, serials or hostnames. Software names/versions can themselves be confidential.

From the checked-out ITSECQ repository, on Linux or macOS:

```sh
python3 collectors/inventory.py --authorized --output inventory.json
```

On Windows PowerShell, with Python installed:

```powershell
py -3 collectors/inventory.py --authorized --output inventory.json
```

Optional `--match NAME` filters software names by a literal case-insensitive substring. `--python-packages` adds packages visible to the current interpreter, not all virtual environments. Only if explicitly requested, `--python-purls` adds syntactically valid candidate PyPI coordinates. No public visibility is established; review and deselect private or out-of-scope coordinates before authorizing any online analysis in ITSECQ. OS package names are never guessed into CPE or PURL coordinates.

Coverage:
- Windows: machine-wide uninstall registry, 32/64-bit views; no per-user, portable or Store application inventory guarantee.
- Linux: installed dpkg and/or RPM database records; no Snap, Flatpak, source builds or container coverage guarantee.
- macOS: top-level application bundles in standard system and shared Applications/Utilities directories; no user applications or package receipts.
- All platforms: no guarantee of completeness, running status, patch status or identity verification. Exact duplicate tuples are collapsed; architecture/host-level distinctions are not retained.

Output is a local restricted CycloneDX 1.6 JSON file, supported by the existing Android SBOM import. Choose a trusted local directory; output is not encrypted (POSIX mode 0600, Windows directory ACL inherited); no overwrite. Errors can leave a partial newly created file; do not import a file after failure. No automatic transfer. Use a secure channel to Android, authorize the audit scope, choose Manage assets > Import software inventory, review and confirm the records. The importer accepts at most 2000 components and 4 MiB; the worksheet still holds at most 100 total assets. Filter large inventories or select a relevant subset. Record the source system separately within the authorized audit; this exporter deliberately excludes host identity.

The existing automatic vulnerability workflow can then query mapped public coordinates with consent. Unmapped software needs a verified mapping. The collector does not check vulnerabilities itself. The exported file is a point-in-time observation, not an attestation; re-exporting may create new inventory records rather than updating earlier ones. No automatic remote synchronization yet.

CI runs deterministic Python fixture tests. Real Windows/macOS/Linux inventories and Android import remain to be tested on authorized devices.
