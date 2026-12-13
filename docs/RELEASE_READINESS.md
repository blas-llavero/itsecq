# Release readiness and recovery

## v0.1.45-alpha: recover a saved audit
In the main tools section, choose Restore encrypted audit copy. Select a trusted .enc audit file from the Android picker. The existing original slot key must still be in the Android Keystore. The envelope is size-bounded, slot ID is parsed from the authenticated header (not the filename), and AES-GCM authentication must succeed. The recovered worksheet is decoded and its scope checked before showing a preview. Explicit Save as new audit creates a new internal slot with a fresh key; the currently open worksheet is not changed. Load the restored copy from the existing audit list. The original saved timestamp and audit name are retained. The restored slot does not automatically create an external copy. Maximum 20 slots still applies. No network request by the feature itself; Android document providers may access remote storage independently.

Recovery cannot decrypt a configuration archive, corrupted or forged ciphertext, a copy from another installation, or a copy whose original key was deleted. Uninstalling or deleting an original audit key may make its external copies unrecoverable. Do not treat these as portable disaster-recovery backups. No password-based portable backup or configuration recovery yet. New tests exercise the envelope parser and byte bounds, not Android Keystore or storage providers.

## Proposed gates
- Alpha: preserve existing features and authorization boundaries; add recovery, improve evidence persistence and automatic workflows. No client production data.
- Beta: freeze core scope; add portable recovery or clearly document supported recovery limits; execute device and collector test plans, verify failure handling, privacy, localization and accessibility. Review optional proprietary AI separately; core must operate independently.
- RC: resolve blocking defects, review dependencies and security, verify release signing and installation/upgrade, inspect reports and repeat regression tests.
- Stable: publish signed APK, SHA-256, source, limitations and release notes on GitHub Releases after recorded acceptance. Never publish keys. No certification claim.

## Acceptance checks for recovery
Test on authorized Android devices: successful save/copy/restore/load, legacy header if a legacy copy exists, same-name restored slot, full vault, cancellation, provider failure, wrong key and key deletion, tampered header/ciphertext, configuration file, oversized file, background/rotation and unchanged active worksheet. Verify no credential export or unauthorized network activity. All real-device checks remain pending until recorded; passing CI alone is not acceptance.


## v0.1.46-alpha update
Portable per-audit password backups are now implemented in source. See [portable backup](PORTABLE_BACKUP.md). Configuration recovery, full-vault export, real-device cross-installation validation and independent security review remain pending. The older same-installation recovery limits above refer to device-bound .enc files only.


## v0.1.47-alpha update
Whole-vault backup and optional restoration of selected preferences are implemented in source; see [full backup](FULL_BACKUP.md). Endpoint and authorization state deliberately excluded. Real-device tests, interruption/rollback validation, configuration coverage review and independent security assessment remain pending.


## v0.1.48-alpha update
Latest automatic batch can now be saved as bounded historical evidence, separate from live results. See [history](AUDIT_HISTORY.md). Multi-audit trend comparison, real-device tests and independent review remain pending.


## v0.1.49-alpha update
Read-only comparison of historical automatic advisory records is implemented; see [advisory comparison](ADVISORY_DELTA.md). Trend report integration, device validation and independent security review remain pending.


## v0.1.50-alpha update
The evolution comparison now has a chart, separate auditor-declared remediation summary and dedicated PDF export. See [evolution report](EVOLUTION_REPORT.md). Device tests, independent review and PDF rendering checks remain pending.


## v0.1.51-alpha update
Started automatic source quality validation: strict OSV/NVD envelope and pagination checks, duplicate handling, conservative legacy history comparison. See [source quality](SOURCE_QUALITY.md). Full parser fixtures, live controlled tests, Android tests and independent review remain open.


## v0.1.52-alpha update
Added offline production parser regression fixtures and bounded response decoding. See [source quality](SOURCE_QUALITY.md). Controlled transport and Android-device validation, lifecycle tests, and independent security review remain open.


## v0.1.53-alpha update
Started targeted source-level security review and addressed five review observations (code changes and policy). See [security review](SECURITY_REVIEW.md). Independent assessment, complete control coverage, dependency scan and real device verification remain pending.


## v0.1.54-alpha update
Automated repository policy and dependency advisory checks added to CI. Inspect first execution and triage matches before beta. Full SAST, comprehensive secret history scanning and independent review remain pending. See [security automation](SECURITY_AUTOMATION.md).


## v0.1.55-alpha update
First CI security report inspected: 128 Maven pairs, 15 build/test matches, no runtime matches in inventoried scopes. Toolchain and test dependency updated; targeted static checks and merged release manifest gate added. Re-run and triage remaining findings before beta; device validation remains pending. See [dependency triage](DEPENDENCY_TRIAGE.md).


## v0.1.56-alpha update
Native API 35 smoke test gate added to CI, with synthetic fixtures and a separate test APK. First execution and additional platform/real-device tests pending. Build-tool advisories remain a beta gate. See [emulator validation](ANDROID_EMULATOR.md).


## v0.1.57-alpha update
Compatibility matrix for API 26/29/30 and multi-slot restore failure tests added. API 35 remains the main APK gate. First API 35 run had compiled both APKs but emulator execution was still in progress at source update. Require same-commit evidence across all four APIs before beta, plus build-tool advisory triage and physical-device tests. See [emulator validation](ANDROID_EMULATOR.md).


## v0.1.58-alpha update
The first API 35 run failed before ADB connection (exit 124); no actual app smoke result. Added explicit startup diagnostics and bounded polling, retained emulator host log, kept mandatory API 35 gate and separate compatibility workflow. No beta until test evidence and remaining dependency review are complete. See ANDROID_EMULATOR.md.


## v0.1.59-alpha update
The v0.1.58 API 35 failure was diagnosed as missing libpulse.so.0 on the CI host (artifact 16388865790). Added host libpulse0 installation and linker diagnostics before emulator preflight; verification pending. No beta or stable gate relaxed.


## v0.1.60-alpha update
The v0.1.59 API 35 report confirms the host audio-library repair and usable KVM; AVD creation/listing still fails. Explicit isolated AVD home and finer diagnostics added. App instrumentation remains unvalidated. Keep mandatory API 35 gate and same-candidate compatibility requirement.


## v0.1.61-alpha update
Native emulator checks passed APIs 29, 30 and 35 on v0.1.60-alpha. API 26 failed during fixture setup before installation. Targeted legacy setup changes and diagnostics added; require all four same-commit results, remaining dependency triage and physical-device verification before stable. No gate bypass.


## v0.1.62-alpha update
v0.1.61-alpha passed native smoke checks on APIs 29, 30 and 35. API 26 blocked by protected airplane-mode broadcast before installation. Removed unsupported operation only on API 26, retaining radio-disable commands and all app tests. No verified network isolation. Require successful same-commit compatibility checks before beta; toolchain advisory review and real-device validation still pending.


## v0.1.63-alpha update
v0.1.62-alpha passed smoke checks on APIs 29, 30 and 35. API 26 failed at fixture-wifi before installation. API 26 now uses a network-permitted synthetic smoke profile instead of attempting unsupported or failing radio setup; this is not offline validation. All app checks remain mandatory. Require same-commit four-API smoke evidence and separate offline/network checks before stable. Build-tool advisories, complete UI flows and physical-device validation remain pending.


## v0.1.64-alpha update
API 26 smoke passed on v0.1.63-alpha (job 149922119424), and API 29 passed. Other two results were still running at preparation. Added a manual same-commit beta evidence gate with strict security status and advisory match checks. No change to app runtime behaviour or alpha gate. Manual physical device, offline, full UI, signing and security assessment remain required. See [beta evidence](BETA_EVIDENCE.md).


## v0.1.65-alpha update
The v0.1.63-alpha smoke tests passed on API 26/29/30/35; API 26 was network-permitted, not offline. Its actual OSV artifact showed 12 build-root matches across 131 Maven pairs. Targeted buildscript updates requested for six dependency families; see DEPENDENCY_TRIAGE.md. Verify resolution, new OSV findings and all tests on the candidate commit before beta. No change to runtime dependencies, no waived gates. Manual acceptance remains pending.


## v0.1.66-alpha update
v0.1.65-alpha main and compatibility runs both succeeded after reruns. Latest main log reports static, dependencies and manifest pass and API 35 instrumentation pass. API 26/29/30 jobs succeeded. Added automatic read-only beta evidence check and attempt-specific security artifacts, latest job selection, recheck, and policy fixtures. New candidate validation pending; no beta published. Manual acceptance still required.


## v0.1.67-alpha update
v0.1.66-alpha passed four-API and automated beta evidence checks (48954313166). Added native interactive regression tests of mode selection, unauthorized start rejection, reset, and local save/load including reauthorization. New candidate test results pending. Actual network audit, offline, lifecycle, SAF, physical-device and independent review remain open; no beta published.


## Distribution preparation (2026-12-12; no version bump)
The v0.1.66-alpha automated beta evidence passed (run 48954313166); v0.1.67-alpha interactive regression CI was still in progress at preparation. Added RELEASE_DISTRIBUTION.md, PRIVACY_NOTICE.md and RELEASE_RECORD.md to prepare non-device-dependent work. No APK runtime code, version metadata, signing credentials or release publication changed. The maintainer's explicit approval, signed artifact verification, physical-device and other outstanding acceptance checks remain required. Documentation-only main pushes still trigger the existing CI policies.


## v0.1.68-alpha update
Implemented exact per-batch source memoization and NVD interruption handling, with deterministic host regression fixture and existing CI gates. No manual device test requested; actual CI validation remains pending. Earlier interactive tests and all release acceptance requirements remain in place. Documentation-only distribution preparation at 81a3b4c3be51a6cd5a6f4b16bdd665759035d42b preserved.


## v0.1.69-alpha update
Added local read-only npm project metadata collection and deterministic collector fixtures; no APK runtime change beyond version metadata. No manual device test requested. v0.1.68-alpha compatibility smoke failed at ui-mode-auto with IOException (same stage as v0.1.67-alpha); root cause remains unconfirmed and the gate is not bypassed. New collector validation and earlier interactive validation remain pending.


## v0.1.70-alpha update
v0.1.69-alpha passed the collector fixtures, exact lookup reuse and lint/build steps in run 48956735036. Interactive smoke still fails at ui-mode-auto (IOException); no new validated APK. Added optional local Linux Docker inventory with two fixed read-only Engine list calls and fixture checks. No live daemon access was attempted, no new Android runtime permissions, and no existing gate removed. New automated results pending.


## v0.1.71-alpha update
v0.1.70-alpha run 48957850016 passed local collector fixtures, lookup reuse and lint/build. Interactive emulator smoke remains blocked at ui-mode-auto (IOException). Added offline namespace-scoped Kubernetes PodList conversion with synthetic fixtures; no live cluster or credentials used, no new Android runtime permissions. Actual new CI results pending. No beta or stable gate relaxed.


## v0.1.72-alpha update
v0.1.71-alpha main run 48958588201 completed collector fixtures and lint/build successfully; emulator result was not yet confirmed at preparation. Added offline Java report conversion for Maven dependency trees and schema-1 Gradle module inventories, with scope selection and optional candidate mappings. No Android runtime change beyond version metadata. Existing interactive smoke issue remains pending; no release gate removed. New automated validation pending; no manual device test requested.

## v0.1.73-alpha update
Added offline pip list JSON import and synthetic fixtures. Previous dialog-window smoke correction is still under automated validation. No release gate relaxed; new CI and end-to-end testing pending.

## v0.1.74-alpha update
v0.1.73-alpha run 49025146583 completed collector fixtures (17 tests) and Android builds but failed interactive smoke at ui-mode-auto (IOException). Added offline Conda report import and synthetic fixtures; no release gate relaxed. New CI pending.

## v0.1.75-alpha update
v0.1.74-alpha CI was still pending at preparation. Added offline NuGet report import, explicit framework selection and synthetic tests. Interactive smoke remains unresolved; no release gates relaxed. New CI pending.

## v0.1.76-alpha update
v0.1.75-alpha CI was in progress at preparation. Added offline Composer lock import with separate scopes and synthetic tests. Interactive smoke remains unresolved; no release gates relaxed. New CI pending.

## v0.1.77-alpha update
v0.1.76-alpha CI was in progress at preparation. Added offline Go module report import and synthetic tests. Interactive smoke remains unresolved; no release gates relaxed. New CI pending.

## v0.1.78-alpha update
v0.1.77-alpha compatibility workflow failed; alpha build was still in progress at preparation. Added offline Cargo metadata import and synthetic tests. No release gates relaxed. New CI pending.

## v0.1.79-alpha update
v0.1.78-alpha CI was pending at preparation. Added offline Conan and vcpkg import with explicit context/triplet and synthetic tests. Interactive smoke remains unresolved; no release gates relaxed. New CI pending.

## v0.1.80-alpha update
v0.1.79-alpha CI was pending at preparation. Added offline renv import and synthetic tests. Interactive smoke remains unresolved; no release gates relaxed. New CI pending.

## v0.1.81-alpha update
v0.1.80-alpha CI was pending at preparation. Added offline Bundler import and synthetic tests. Interactive smoke remains unresolved; no release gates relaxed. New CI pending.

## v0.1.82-alpha
See [development status](PROGRESS.md) for the sbt importer, Bundler regression, Android dialog tests and remaining release checks.
