# ITSECQ development status

Update this file with each development checkpoint. Start by comparing main, app/build.gradle and GitHub Actions for the exact commit. Read [release readiness](RELEASE_READINESS.md), [beta evidence](BETA_EVIDENCE.md) and [test plan](TEST_PLAN.md) before promotion.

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
