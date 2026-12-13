# Known issues and verification gaps

| ID | Status | Impact and next check |
|---|---|---|
| REC-01 | Partial | Interrupted restore state fixtures passed on 0.1.86. Verify real app termination, reinstall, recovery after key loss and partial provider writes. Settings remain a separate commit. |
| OFF-01 | Open | Feed refresh can occupy the worker offline. Show localized feedback without reporting success. Verify reconnect and continued local work. API 26 allows network access in CI. |
| UI-01 | Partial | Automated dialog checks do not prove accessibility. Test TalkBack, large text, physical keyboards, rotation, Arabic layout and all translated screens. |
| DATA-01 | Partial | Local parsers cover documented subsets. Text parsers can omit unsupported records. Worksheet limit is 100 assets. Validate representative redacted fixtures and provenance. |
| SIGN-01 | Release blocker | Debug signing identities may differ. Back up before any migration. Device-bound copies cannot survive key deletion. Never uninstall a personal installation as a test. |
| REVIEW-01 | Release blocker | Independent security, privacy contact, licensing, brand and owner approval remain outstanding. Review the release checklist before distribution. |
| CI-01 | Mitigated | A beta check triggered before its companion build finishes may fail. Check the last result for the exact candidate and review its blockers. Never suppress failed checks. |

No claim of zero defects. Reopen any item when new evidence contradicts an earlier result.
