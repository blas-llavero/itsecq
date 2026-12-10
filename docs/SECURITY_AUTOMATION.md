# Automated repository security checks — v0.1.54-alpha

Every main-branch Android workflow runs a local policy check before dependency resolution and building, then resolves selected Gradle graphs and queries OSV. No new APK runtime dependencies, paid APIs or secrets are required. Only public Maven names and resolved versions of this public repository are sent to https://api.osv.dev/v1/querybatch. No company audit data is read or sent.

## Policy and evidence
- Local scan of tracked files checks selected high-confidence credential formats and private-key markers, sensitive file extensions, unexpected binaries/large files, selected unsafe Java global settings, SHA-pinned actions, manifest backup/cleartext/debug overrides, exported components and permissions. Findings log rule/file/line only, never the matching text. This is a limited heuristic check, not an exhaustive secret scanner or SAST tool. Git history, other branches, generated merged manifests and all Java execution paths are not covered. Existing Android lint remains enabled.
- Gradle resolves debug/release runtime, debug unit test runtime and root/app buildscript classpaths into exact Maven coordinates, including resolved transitives. Unresolved dependency edges or a missing Android Gradle plugin fail the inventory. File dependencies, Gradle distribution, JDK, SDK, Python standard library, GitHub Actions internals and embedded/shaded code are not fully represented. This inventory is not a complete SBOM.
- OSV batch query verifies result counts, bounds and pagination. All returned advisory IDs are retained without severity inference. Runtime matches block the APK workflow. Build/test matches warn and require human review before beta/stable; this allows alpha testing while updating build tooling. Failed/incomplete scans block the workflow instead of claiming no matches. Known database coverage gaps and false positives/negatives remain.
- Security JSON artifacts are separate from the APK and retained for 30 days when available, including failed policy runs. The ordinary debug APK remains a three-day artifact. No auto release, no remediation or dependency upgrade without review.
- Local tests: `python3 tests/security_checks_test.py`; policy: `python3 tools/security_checks.py static --report build/reports/security/static.json`; inventory: `gradle securityInventory`; scan: `python3 tools/security_checks.py dependencies --inventory build/reports/security/dependencies.json --report build/reports/security/osv.json`.

References: https://google.github.io/osv.dev/post-v1-querybatch/ and https://docs.gradle.org/8.9/javadoc/org/gradle/api/artifacts/result/ResolutionResult.html. 

Before beta: inspect first real reports, triage all matches including toolchain, broaden secret scanning/SAST and dependency coverage, verify merged release manifest and sign/test a candidate on devices. Passing this check does not establish MASVS conformance.


## v0.1.55-alpha
Added targeted Python AST and Java checks and merged release manifest policy validation. See [dependency triage](DEPENDENCY_TRIAGE.md) for the first actual OSV report and toolchain updates. No findings suppressed.
