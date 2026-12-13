# Pre-release verification
- Build with JDK 17, Gradle 8.13, Android SDK 35; run gradle :app:lintDebug :app:assembleDebug.
- Test API 26, 29, 30 and 35+; gestures, three-button navigation, keyboard, cutout, large text and TalkBack.
- Test all 10 locales, RTL Arabic and unsupported locale fallback. Obtain native-speaker review.
- Use only controlled test hosts. Verify authorization, domain changes, redirects, TLS failures, timeouts, empty headers and invalid hostnames.
- Verify manual control statuses and counts, cancellation of share, no accidental screenshot capture, and worksheet retention on rotation and language changes, process death clears worksheet. No real client data.
- After approval, test local video playback, localization, captions and audio descriptions.

- Test Settings → Language for all ten languages and automatic mode, saved preference after relaunch, cancel without change, Arabic RTL, Chinese simplified resources, manual notes/status preservation, localized HTTPS recheck notice and absence of an automatic network request. Verify missing videos show localized text rather than another language.

- Test experimental ChatGPT sign-in on real API 26–35+ devices; browser loopback, cancel, expiry, PKCE/state/nonce rejection, JWKS failures, scope denied, refresh rotation, encrypted storage, sign-out and revoked grants. Confirm account-specific models and automatic version selection, manual preference, error handling and no paid API fallback. Draft sends only generic controls and locale; verify incomplete streams and no change to evidence/statuses. No credentials in logs or Git.

- Verify 12 inventory categories and 30 controls in all locales; unknown default, authorization reset when scope changes, inventory and control notes retained across rotation/language changes, evidence coverage updates, report contains scope/inventory, no infrastructure network activity from inventory editing. AI sends generic control titles only.

- Run the technical evidence import tests in EVIDENCE_IMPORT.md; check all ten locales, screen rotation, priority and review ordering, and absence of evidence data from AI requests. Test import result after scope changes.

- v0.1.5: add/edit/delete asset, unique case-insensitive ID within scope, 100-record limit, scope mismatch hides records, exact-match preselection only saves on Apply, prevent deletion of a linked asset, unlink and delete, invalid calendar date, close requires confirmed finding and retest note, locale change retains records and links, report contains scoped assets and remediation, cancellation leaves data unchanged, replacing imported batch loses old remediation, process death clears worksheet, no new data sent to AI or network.

- v0.1.6: Settings immediately displays selected language (default automatic); verify Apply/Cancel and direct ChatGPT settings. Check model dropdown auto default, refresh, sign-out and usage buttons, reopening when connected. Test browser callback with unrelated GET/wrong state then valid state, access denied, timeout, cancellation before listener starts, code exchange retry, account mismatch, missing permission and invalid token. Verify diagnostic codes omit credentials, URLs and response bodies. Login remains experimental and requires real Android testing.

- v0.1.7: verify approved logo and launcher icon; ten localized short fields and manual; no AI controls or hosted AI network calls; previous local AI preferences and key removed on upgrade; authorization checks and share warnings unchanged; media whitelist rejects other files.

- v0.1.8: test trusted HTTPS server, reject HTTP and redirects, untrusted certificate, missing attestation, empty or disallowed model catalog, digest change, explicit consent, bounded response, timeout, model selection, all ten locales and no status/evidence modifications. Confirm only generic control and locale transmitted; cloud disabled on server. Real-device tests pending.

- v0.1.9: fixed Ollama attestation preference type (putBoolean). Run encrypted snapshot tests in AUDIT_VAULT.md, including recovery after force-stop, no plaintext, corrupt ciphertext, missing key, permission reset, scope links, locale changes and no AI/network transmission. Verify previous AI setup still works. No device tests completed yet.

- v0.1.10: check three-column action groups at normal font scale on phone/tablet, wrap labels in ten locales, RTL, reduced columns at accessibility scale; ensure no lost action, no clipped text and 48dp touch targets. Verify optional ChatGPT consent, official browser callback, unrelated socket rejection, model refresh/selection, sign-out, no company data in prompts and no Ollama fallback; all audit/vault operations work without login. Check no repeated legacy token cleanup on launch. Real account/device tests pending.

- v0.1.11: run OSV_LOOKUP.md tests (exact coordinates, privacy consent, empty/partial/error results, withdrawn records, scope and version invalidation, encrypted package mapping, previous snapshot migration, report and all locales). No real device/API test completed yet.

- v0.1.12: NVD_LOOKUP.md test plan: literal CPE validation, exact version, consent, missing CVSS, rejected records, partial response and error, rate limit, report and older encrypted snapshots; all ten locales. No live endpoint or device test yet.

- v0.1.13: execute NETWORK_INVENTORY.md test plan; verify ACCESS_NETWORK_STATE only, no active network traffic from feature, source metadata persisted, authorization/selection/network changes, duplicate and limit handling, older snapshot restore and ten locales. Device tests pending.

- v0.1.14: test DNS-SD browse on authorized test Wi-Fi/Ethernet with known announcements, none, duplicate/lost names, cap, cancellation, pause, network change, older Android, permission denial, snapshot migration, report and ten locales. Confirm no endpoint resolution or connections. Device testing pending.

- v0.1.15: execute identity and risk dashboard tests in RISK_DASHBOARD.md; test snapshot and report, all ten locales, no new network traffic. Device tests pending.

- v0.1.16: fix duplicate variable in decode; execute PDF_REPORT.md chart/export tests; inspect actual generated pages, RTL and CJK/Indic glyphs. Device and PDF render checks pending.

- v0.1.17: verify report-inspired interface in UI_STYLE.md, including action row height, text wrapping, system bars, all languages, accessibility and existing audit workflows. Actual visual/device testing pending.

- v0.1.18: verify API 26 navy navigation bar and API 27+ light navigation bar, status/navigation icon contrast, insets and keyboard. Run full lint and debug APK build without suppressing NewApi.

- v0.1.19: execute multiple-audit and legacy compatibility tests in AUDIT_VAULT.md. Verify per-slot key and AAD isolation, no plaintext index, explicit replacement/deletion, fresh authorization and clean workspace on New audit. Device testing pending.

- v0.1.20: confirm controls 1–30 are followed by 31 · Results and reports in every locale; verify existing actions and earlier section headings are unchanged.

- v0.1.21: run GUIDED_AUDIT.md tests including foreground-only progression, errors, pause/resume/stop, provider model choice, no worksheet modifications or private data transmission, all ten locales. Device tests pending.

- v0.1.22: test partial/completed archived guidance, saved scope binding, wrong-company rejection, restored review-only state, no automatic requests, old snapshots, 300,000-byte archive limit and 1 MiB vault limit, rotation, scope change during request, reset, report separation and actual PDF rendering in ten locales. Device/provider tests pending.

- v0.1.23: execute EVIDENCE_CORRELATION.md tests, including no network traffic, all mappings, scope isolation, distinct candidate/confirmed counts and no status changes. Device testing pending.

- v0.1.24: execute TECHNICAL_CHECKS.md cases on authorized test endpoints, verify no new requests, no automatic control updates and stale observations cleared. Device testing pending.

- v0.1.25: pure Java priority tests in CI; verify scoped list, unknown classifications, linked network observations, date flags, missing owners/actions, exclusion of candidates and closed findings, editor and PDF. Real-device tests pending.

- v0.1.26: verify all question marks, examples and ten locales as in FIELD_HELP.md; ensure field values, authorization and focus/keyboard state are not inadvertently changed, and test RTL/large fonts. Device testing pending.

- v0.1.27: verify native text selection and copy in field help, dedicated example clipboard action, paste into main and nested editable fields, no automatic modification, Android 8–35 feedback and all locales. Device testing pending.

- v0.1.28: verify three choices in each editable field, 10 locales, specific control/category templates, confirmation and cancellation, length limits, existing validation and authorization resets, editing and paste, no status or checkbox auto-selection. Device tests pending.

- v0.1.29: verify all nine options for every editable field, preserving the original three, localization, distinct choices, scrolling, replacement confirmation, limits and manual editing. Device testing pending.

- v0.1.30: verify AUTOMATIC_AUDIT.md scenarios; ensure Copy example appears only in editable field help. Device and live endpoint tests pending.

- v0.1.31: verify KEV_REVIEW.md cases, catalog failure independently of OSV/NVD, exact deduplicated CVE matches, metadata, ransomware and federal due-date distinction, no reference fetches and scope isolation. Device tests pending.

- v0.1.32: execute FEED_REFRESH.md cases, including real feed schema, Android memory, malformed gzip, startup foreground transitions, separate failures and no unsolicited inventory disclosure. Device/live tests pending.

- v0.1.33: run RegistryCoordinatesTest and REGISTRY_REVIEW.md device/live scenarios, including XML entity rejection, no arbitrary endpoints, source labels and unknown results.

- v0.1.34: verify VENDOR_FEEDS.md, real endpoint formats, malformed XML/JSON, source failure, dates, partial lists, source status and report snapshot; no inventory disclosure. Device/live tests pending.

- v0.1.35: run SbomCoordinatesTest and SBOM_IMPORT.md cases, valid/malformed/deep JSON, unknown coordinates, capacity, duplicates, provenance roundtrip, cancellation and authorization. Device tests pending.


- v0.1.56-alpha: run native smoke tests on a fresh isolated API 35 emulator; see ANDROID_EMULATOR.md. Record first successful run. This does not replace real-device, full interaction or API 26/29/30 tests.


- v0.1.57-alpha: execute compatibility workflow on API 26/29/30 and main smoke workflow on API 35 for the same candidate commit. Verify additive restore, multi-slot ordinary failure rollback and capacity refusal. Distinguish emulator setup failures from app failures; record evidence. Real-device and interrupted-process restore tests still pending.


## Interactive CI checks (v0.1.67-alpha)
New synthetic MainActivity flow exercises mode selector, missing scope guard, cancel/confirm worksheet reset, actual named local save and load dialogs, and restored fields with consent flags cleared. Since v0.1.82-alpha the tests interact with the real in-process dialogs and controls. No live audit, external document provider, process interruption, physical-device or offline test. Verify all four APIs and investigate any fixture failure separately from app defects.
