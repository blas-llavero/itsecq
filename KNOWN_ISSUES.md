# Known issues and verification gaps

| ID | Status | Impact and next check |
|---|---|---|
| REC-01 | Partial | Interrupted restore state fixtures passed on 0.1.86. API 35 reinstall and restart with a staged batch passed on 0.1.87. The 0.1.91 in-process provider fixture covers truncation and revoked access. Verify mid-write termination and real providers. Settings remain a separate commit. |
| OFF-01 | Partial | 0.1.89 checked the offline UI on APIs 29, 30 and 35. The 0.1.90 policy adds deterministic foreground reconnect tests. Verify captive portals, source failures and local work on devices. API 26 allows network access in CI. |
| UI-01 | Partial | Automated dialog and sizing checks do not prove accessibility. Test TalkBack, large text, physical keyboards, rotation, Arabic layout and all translated screens. |
| DATA-01 | Partial | Local parsers cover documented subsets. Text parsers can omit unsupported records. Redacted npm, pip, Cargo and Gradle fixtures check source labels, private metadata exclusion, coordinate handling, exact deduplication and the 100-asset warning. The 0.1.93 Android fixture checks hash/index provenance. Validate remaining formats, real private registries and end-to-end file selection separately. |
| SIGN-01 | Release blocker | Debug signing identities may differ. Back up before any migration. Device-bound copies cannot survive key deletion. Never uninstall a personal installation as a test. |
| REVIEW-01 | Release blocker | Independent security, privacy contact, licensing, brand and owner approval remain outstanding. Review the release checklist before distribution. |
| CI-01 | Mitigated | A beta check triggered before its companion build finishes may fail. Check the last result for the exact candidate and review its blockers. Never suppress failed checks. |

No claim of zero defects. Reopen any item when new evidence contradicts an earlier result.
