# ITSECQ development status
Current status is maintained in [root PROGRESS.md](../PROGRESS.md). This file preserves earlier checkpoints.

Start by comparing main, app/build.gradle and GitHub Actions for the exact commit. Read [release readiness](RELEASE_READINESS.md), [beta evidence](BETA_EVIDENCE.md) and [test plan](TEST_PLAN.md) before promotion.

## 2026-12-13 · v0.1.86-alpha · versionCode 87

- On ded95cf, [API 29](https://github.com/blas-llavero/itsecq/actions/runs/49141093308/job/151165947552) passed both new recovery scenarios. [API 26](https://github.com/blas-llavero/itsecq/actions/runs/49141093308/job/151165947995) failed before launching the emulator when an unrelated Microsoft package feed returned HTTP 403 at host-libraries.
- The disposable Ubuntu 24.04 runner now skips installation when libpulse0 is already installed. Otherwise it restricts that package operation to the runner's Ubuntu sources. Signature checks and all Android tests remain enabled. No change to app behavior since v0.1.85-alpha.
- Verify the new build and compatibility jobs plus the final same-commit beta evidence. See [full backup](FULL_BACKUP.md#interrupted-restoration) for supported recovery and unresolved validation. Next prioritize actual cross-installation recovery and offline behavior. Physical device verification, independent review and owner-controlled signing remain open.

## 2026-12-13 · v0.1.85-alpha · versionCode 86

- Confirmed fef74ec passed [build 89](https://github.com/blas-llavero/itsecq/actions/runs/49136695653), [compatibility 30](https://github.com/blas-llavero/itsecq/actions/runs/49136695636) and [automated evidence](https://github.com/blas-llavero/itsecq/actions/runs/49137258248). The debug APK checksum matched f45d147a760ebc6e1778e6b1857ae48aa1a9e76383d2378364b74297fb63f890.
- Added [interrupted restore recovery](FULL_BACKUP.md#interrupted-restoration) to the encrypted vault. New Android checks cover pending cleanup, committed replay, duplicate prevention, destination collisions and password recovery after removal of original synthetic keys.
- Local checks passed for 42 Python tests, help in ten languages, static policy and whitespace. Confirm interrupted-restore and portable-recovery in the latest Android logs. Check beta evidence against the exact SHA.
- Next steps include cross-installation validation, storage-provider failures, real process termination, offline operation and accessibility. Owner-controlled signing and independent review remain open. Never use real audits for destructive tests.

## 2026-12-13 · v0.1.84-alpha · versionCode 85

- Confirmed v0.1.82-alpha passed all four APIs and [automated beta evidence](https://github.com/blas-llavero/itsecq/actions/runs/49133793483) for e7159dc. Its debug APK SHA-256 was 1baae2dfa965192fd03a511a204635f7c9745990d8198692de5411b95d41f119.
- v0.1.83-alpha (73d91e0) passed APIs 26 and 30. API 29 in [compatibility 29](https://github.com/blas-llavero/itsecq/actions/runs/49133528951) and API 35 in [build 88](https://github.com/blas-llavero/itsecq/actions/runs/49133528988) remained in smoke checks for over 20 minutes at review. Root cause unconfirmed. Additional synthetic CLI checks covered Go, Cargo and renv auto-selection.
- Added elapsed times and command deadlines to the disposable emulator job, including bounded shutdown. A failed device listing now stops setup. No test or success marker removed. Bash syntax and local static checks passed. Application behavior unchanged since 0.1.83.
- Check the latest candidate SHA in the beta job log, as workflow_run can display a newer branch tip. Record the next verified result here. Physical-device, independent review and release-signing requirements remain open. See [release record](RELEASE_RECORD.md).

## 2026-12-13 · v0.1.83-alpha · versionCode 84

- Previous commit e7159dc. [Build 87](https://github.com/blas-llavero/itsecq/actions/runs/49133191722) passed the collector tests and lint/build. [Compatibility 28](https://github.com/blas-llavero/itsecq/actions/runs/49133191705) passed API 26 and 29 including the formerly failing interactive checks. Verify remaining jobs and the current candidate separately.
- Grouped the remaining seven ecosystem groups in one collector update. [Automatic local selection](LOCAL_COLLECTORS.md#automatic-local-report-selection) recognizes 14 exact filenames. Only one selected file is read. No folder discovery or implicit source merging. Android continues to import the exported CycloneDX file.
- Local validation passed for 42 Python tests, ten-language field help, static policy and whitespace. Synthetic fixtures only. Verify with redacted representative files before claiming broad format compatibility.
- Next checkpoint starts with the latest main, compatibility and beta evidence runs. Review any blockers, then validate report provenance, offline failure handling, accessibility and lifecycle behavior. Use [release record](RELEASE_RECORD.md) to track outstanding device, independent review and maintainer acceptance. Never publish an unsigned or debug build as stable.

## 2026-12-13 · v0.1.82-alpha · versionCode 83

- Baseline 945c617, v0.1.81-alpha. [Build 86](https://github.com/blas-llavero/itsecq/actions/runs/49028785955) failed on a Bundler platform suffix. [Compatibility 27](https://github.com/blas-llavero/itsecq/actions/runs/49028785973) reached ui-mode-auto on APIs 26 and 30 and reported IOException. API 29 was cancelled.
- Fixed underscore handling and asserted exact Ruby version retention. Added authorized [Scala/sbt JSON import](LOCAL_COLLECTORS.md#scalasbt) and scope, privacy, eviction and limit fixtures.
- Replaced global accessibility text lookup in the synthetic Android test with real dialog list, message and button checks on the UI thread. The activity keeps only a weak dialog reference. Accessibility service behavior needs separate validation.
- Local checks passed for 40 Python tests, help resources in ten locales, static policy and whitespace. Android builds and emulator checks run on GitHub. Verify the latest run before assuming success.
- Next, inspect the main and compatibility runs and same-commit evidence. Resolve failures first. Continue offline inventory coverage and automatic source selection without expanding authorization. Validate representative redacted report formats, translations, recovery, offline operation and upgrades. Physical device acceptance, independent review and controlled signing remain outstanding. No production release yet.

## Standing decisions

Work on main with sequential versions. Keep source and documentation in English. Maintain FOSS core operation without paid APIs, optional AI, ten languages, manual and automatic modes, encrypted separate audits, scoped consent and review before external disclosure. Never upload unapproved media, private reports or keys. Keep unknown fields distinct from evidence. Preserve the existing UI and contextual help. Provide build and artifact links when available. Never infer release acceptance from a green build.
