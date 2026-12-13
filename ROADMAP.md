# ITSECQ roadmap

The release checklist in [RELEASE_RECORD](docs/RELEASE_RECORD.md) is authoritative. Count a gate only when fully evidenced for the candidate. A percentage of gates measures evidence coverage, not implementation effort. Recheck both automation gates on every source change.

| Gate | Completion evidence | Remaining work |
|---|---|---|
| 1. Build and compatibility | Same-SHA build, static and manifest policy, dependency checks, lint, tests and API 26/29/30/35 | Verify each new SHA |
| 2. Automated beta review | Final successful evidence run with matching CANDIDATE_SHA | Verify after both workflows complete |
| 3. Signed package | Release certificate fingerprint, APK inspection and SHA-256 | Check owner-signed candidate with tools/verify_apk.py and inspect the release manifest |
| 4. Device rollout | Real clean install, upgrade, signature mismatch and recovery record | Physical phone and tablet coverage |
| 5. Interaction | [Test plan](docs/TEST_PLAN.md) and [audit workflow](docs/AUDIT_WORKFLOW.md) | Offline and reconnect, scoped authorization, cancellation, lifecycle, guided and automatic flows, export, PDF, ten locales, RTL, TalkBack and large text |
| 6. Recovery | [Vault](docs/AUDIT_VAULT.md), [portable](docs/PORTABLE_BACKUP.md) and [full backup](docs/FULL_BACKUP.md) evidence | API 35 reinstall and staged restart passed in 0.1.87. Check mid-write termination, real provider denial, truncation, key loss and preference isolation |
| 7. Privacy and optional AI | Reviewed [notice](docs/PRIVACY_NOTICE.md) and verified owner contact | Consent boundaries, offline core, cancel and return from sign-in, sign-out, no paid fallback |
| 8. Security | Independent review, dependency triage and blocking issue disposition | Repeat [review](docs/SECURITY_REVIEW.md), verify fixes and outstanding high-risk defects |
| 9. Distribution rights | License, source, brand and approved media inventory | Owner review of brand, distribution scope and third-party notices |
| 10. Publication | Signed acceptance record and controlled release | Owner authorization and signing, migration notes, limitations, checksum and rollback instructions |

## Functional backlog

- **P0.** Keep main green. Prove portable recovery after removal of app data, process interruption and safe retry. Protect existing saved audits and keep authorization out of restored state.
- **P1.** Make offline startup immediate and explicit. Check public feed errors, stale timestamps, foreground retry, automatic pause/resume/stop and scope changes with synthetic inputs. Exercise provider failures and export cancellation. Test language persistence and activity recreation.
- **P1.** Check [collector formats](docs/LOCAL_COLLECTORS.md) with redacted representative examples, source provenance, deduplication and worksheet limits. Preserve single-file scope and review before any sharing. Verify the [field help](docs/FIELD_HELP.md), results, history, comparisons and reports across locales.
- **P2.** Verify optional local AI and account flows separately, privacy documentation, device matrix and accessibility. Review release artifacts and documented acceptance with independent reviewers. Follow [distribution procedure](docs/RELEASE_DISTRIBUTION.md).
- **Deferred until approval.** Additional media and public distribution. Never treat these as permission to upload assets or publish.

Use [known issues](KNOWN_ISSUES.md) for limitations and [next steps](NEXT_STEPS.md) for execution order. Each detailed test plan remains in scope until supported by evidence or explicitly retired by the owner.
