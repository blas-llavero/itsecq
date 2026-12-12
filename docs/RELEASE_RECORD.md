# Release acceptance record — template (not an approved release)

Copy this file for each candidate. Do not infer completion from an earlier version. Record evidence or leave PENDING. Do not include secrets or customer data.

| Field | Candidate value |
|---|---|
| Version / versionCode | PENDING |
| Exact source commit / tag | PENDING |
| Build toolchain / SDKs | PENDING |
| Release APK SHA-256 | PENDING |
| Public signing certificate SHA-256 | PENDING |
| Main CI run / attempt | PENDING |
| Compatibility CI run / attempt | PENDING |
| Beta evidence run / artifact | PENDING |
| Reviewer and approval date | PENDING |

## Acceptance gates

- [ ] Same-commit build, static policy, merged manifest, inventory/OSV and all four emulator smoke checks passed.
- [ ] Automated beta evidence result is satisfactory for the candidate.
- [ ] Actual signed release APK inspected, signature and checksum verified.
- [ ] Physical-device installation and upgrade paths verified, including signature conflict and portable recovery guidance.
- [ ] Complete UI and audit authorization flows, pause/resume/stop, offline/failure, interruption and lifecycle verified.
- [ ] Backup and restore across installations, provider failures and deletion/key loss behavior reviewed.
- [ ] Optional AI and data disclosures reviewed, including privacy notice and contact channel.
- [ ] Independent security assessment and blocking defect review completed; remaining risks documented.
- [ ] Licensing, brand approval, source availability and distribution requirements reviewed.
- [ ] Maintainer explicitly approves publication and signs release with owner-controlled key.

## Release notes

Candidate: PENDING

Features and changes: PENDING

Known limitations and unresolved risks: PENDING

Installation and migration instructions: see RELEASE_DISTRIBUTION.md; record candidate-specific details.

Evidence links: PENDING

Decision: NOT APPROVED. Never treat this template or an automated evidence pass as release approval.
