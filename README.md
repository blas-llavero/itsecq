# ITSECQ — IT Security Quality

[Development status and next steps](PROGRESS.md)

![ITSECQ logo](app/src/main/res/drawable-nodpi/itsecq_logo.webp)

Open-source Android cybersecurity assessment tool for organizations across sectors and their authorized web domains. ITSECQ helps document data-security controls and observations; it does not certify security or automatically repair incidents.

**APK download (test builds)** — [GitHub Actions](https://github.com/blas-llavero/itsecq/actions) provides one ITSECQ.apk including the demo. Extract the single APK from the artifact. `itsecq-test` uses an ephemeral certificate. `itsecq-signed` uses the configured owner certificate. See [update and signing instructions](docs/signing.md).
**Local build output:** `app/build/outputs/apk/debug/app-debug.apk`.

## Download and install on Android

1. Download a verified APK from Releases when available, or build it using the instructions at the end of this file.
2. Copy the APK to your Android device, or download it directly. Open it in Android Files. Temporarily allow installation from that source if prompted; keep Play Protect enabled.
3. Review the installation prompt, install, revoke the temporary permission, and open ITSECQ from the app launcher. Android 8.0 or later is required. Debug builds are for testing, not production.

**Release preparation:** [Signing and distribution guide](docs/RELEASE_DISTRIBUTION.md) · [Technical privacy notice](docs/PRIVACY_NOTICE.md) · [Release acceptance record template](docs/RELEASE_RECORD.md). These are preparation documents, not a released beta.

## How to use

1. Enter the company and authorized hostname (e.g. `example.com`, not a URL).
2. Confirm you have permission to check that exact domain. Changing the domain resets authorization and discards stale results.
3. Tap **Check HTTPS and headers**. ITSECQ sends a single HTTPS HEAD request with system certificate validation, no redirect following and timeouts. It reports HTTP status and observations for six security headers. Missing headers or a failed request are not proof of vulnerability.
4. Choose a size and sector, then combine additional activities as needed. For example, a small retailer can select online sales, payment terminals and remote work. Clear the activities and select the default size and sector to reset the filter. Choose among 22 profiles, including general use. The first of three shortcuts shows a sector question, repeated on the target control. The pending button opens the first visible unassessed control. In Results, the incomplete list combines notes awaiting assessment, assessments without evidence notes and non-applicable decisions without reasons. Untouched controls stay in the unassessed filter. The notes without assessment filter isolates drafts without displaying note text. These checks do not verify evidence or compliance. Separate counted shortcuts open assessed controls missing notes and non-applicable controls missing reasons. Each shortcut disappears when its count reaches zero. Whitespace, control characters and formatting marks alone do not count as a note. Open the control index from the profile or reports to search visible titles or exact control numbers. Paste numbers from a follow-up group or enter a list such as 1, 4-6, 12. Ranges include both ends. Mark results adds the displayed number of new marks to the filtered controls immediately. Undo last marking reverses one batch at a time even after changing the search. Redo marking restores the original batch even if the current filter hides it. Each button previews the affected control numbers. Enable the marked-only checkbox to unmark the displayed results. Only the listed marks change. Answers and evidence notes stay intact. Undo can restore a control that disappears from a tailored profile. Adding or removing marks clears redo. Closing the index keeps the marks and ends undo and redo history. Save the worksheet to retain marks. Filter counts reflect the current search and marked-only setting. The marked checkbox counts all marks within the search across statuses. The results summary compares matches with the selected category before searching. Each visible control appears once in the chosen order. A reversed range or empty list item gives no results. Filters include unassessed controls, assessments missing notes, partial or failed controls, and unsupported non-applicability decisions. A counted shortcut also groups partial and failed controls, including those with notes. Previous result and Next result move within the current profile, query, filter and marked subset. They skip resolved items that no longer match and stop at the ends. Use Back to results on the last opened control to repeat the search against current answers. Clear filters resets the dialog without changing review marks. Search text stays in memory and is discarded on worksheet replacement or activity recreation. Enter title words in any order. All words must match. Mark controls for follow-up and open the marked list from the profile or index. Use the marked checkbox with any status filter. The status counts adjust to the marked subset while the match counter also reflects the search. Marks keep those controls visible across profile changes. Save the audit to keep them in its encrypted worksheet. They do not appear in reports or change assessment states. Counts can overlap. Search stays on the device and excludes note contents. A zero count does not establish compliance or evidence coverage. The general default shows everything. Switch to the full view at any time. Answered rows remain visible and reports always cover all controls. The profile is saved with each audit. Document the authorized enterprise scope and the 12 IT asset categories, then review the 30 manual security controls across enterprise IT and data engineering. Unknown assets remain unknown; absent requires confirmation. Select Not assessed, Pass, Partial, Fail or Not applicable and add non-secret evidence notes. Counts are not a compliance score. Coverage counts controls with a declared applicable status and a non-empty evidence note, not independently verified controls. See [enterprise audit roadmap](docs/ENTERPRISE_AUDIT.md).
5. Use **Preview report text** in Results to read the full text locally, including notes, before sharing. Search the preview for a literal word or phrase, including note text. Search ignores case, keeps accents distinct and highlights one non-overlapping match at a time. Clear the query to return to the top. Queries and highlights stay out of exports and saved audits. Text and PDF reports group control numbers by failed or partial assessments, missing documentation, notes awaiting assessment and unassessed controls. Categories can overlap. A blank follow-up list does not certify compliance. Review marks stay private. Tap **Share report**, review the disclosure warning, and choose a trusted recipient or local destination. Never enter client records, credentials or secrets.
6. Open **Settings**, select a language and tap **Apply**. Tap **User manual** for localized instructions. The local video selector is implemented, but no media is bundled pending owner approval.

## Individual assets and remediation

Confirm the company and authorized scope, then use **Manage assets** to add up to 100 asset records (identifier, category, product, version, responsible role and business criticality). Imported findings can be manually linked to a record; exact identifier matches are preselected for review, not automatically confirmed. Record a corrective action, owner, target date, progress and retest note. Closing requires the auditor's confirmed finding and a retest note, not independent technical verification. Records and remediation are included in the text report for the matching authorized scope. Records can be saved using the encrypted audit snapshot; no automated network discovery or internal test is implemented.

## Known vulnerabilities (OSV)

Select an authorized individual asset, specify an exact supported package ecosystem/name and use its recorded version. Confirm sending only those coordinates to the public OSV service. No asset name, company, domain or audit notes are sent. The query returns candidate advisories and CVE aliases, not confirmed vulnerabilities. Results include UTC lookup time, source IDs, summaries and links; withdrawn records are skipped, pagination is bounded and partial results are labeled. Results remain in memory until a new lookup, asset change, worksheet restore or process death; export the report to preserve them. Package mapping is included in encrypted snapshots. NVD lookup uses a separate explicit CPE mapping; no OS-level scanner is implemented. See [OSV guide](docs/OSV_LOOKUP.md).

## Passive network inventory

On an explicitly authorized active Wi-Fi or Ethernet network, **Network inventory** reads the Android link configuration (local addresses and prefixes, default gateway candidates and configured DNS). No network probes, port scans, DNS requests or external services. Select local device or gateway configuration candidates to add new records; each includes timestamp, interface and addresses. This is not a host census or evidence of remote reachability. Product, version and criticality remain unknown until reviewed. Observations are included in encrypted snapshots and report export. See [network inventory guide](docs/NETWORK_INVENTORY.md).

## Announced network services

On Android 13+, browse one selected standard DNS-SD service type on the explicitly authorized current Wi-Fi/Ethernet network. The short browse sends local discovery queries, not port scans. Import selected service announcements as unverified inventory observations, with no automatic product/version mapping. See [service discovery](docs/SERVICE_DISCOVERY.md).

## Identity review and risk dashboard

Review identities lets the auditor attest a manually inventoried asset's identity with an evidence note, or link a network observation to an attested asset with separate evidence. Links do not merge records. The risk dashboard separates manual control statuses, identity review, OSV/NVD advisory candidates and auditor-confirmed open findings by priority. It is not a calculated security score. See [identity and dashboard guide](docs/RISK_DASHBOARD.md).

## Report-inspired interface

The main worksheet uses numbered navy section headers, white panels, light blue information blocks, clear typographic hierarchy and compact three-column actions. Destructive actions use muted red styling and retain their existing confirmations. Buttons wrap text and use fewer columns for narrow or large-font displays. Shared forms and the risk dialog use the same palette. No additional image or font resources, runtime dependencies or data format changes.

## Graphic risk dashboard and PDF reports

The risk dashboard includes horizontal bars for auditor-confirmed active findings by priority, with textual counts. Export PDF generates a local A4 report with the approved logo, page numbers, priority bars where scoped evidence exists, controls, inventory, findings, advisories and remediation notes. Choose a destination explicitly using Android's document picker. PDF exports are not encrypted; use an authorized destination. See [PDF report guide](docs/PDF_REPORT.md).

## NVD / CPE vulnerability lookup

Use **NVD vulnerabilities** in the inventory to enter an exact CPE 2.3 identifier for an authorized asset. The installed version must equal the CPE version. Only a limited simple CPE subset is supported; verify against the official dictionary. After consent, the public NVD API returns up to 100 candidate CVEs, source CVSS scores where available and dates. No key, paid service or target scan is required. Results are volatile, separately sourced from OSV and included in manual report export. The CPE mapping is stored in the encrypted snapshot. See [NVD guide](docs/NVD_LOOKUP.md).

## Technical evidence and findings

Confirm company and scope authorization, then choose **Import JSON / SARIF**. Import a sanitized UTF-8 ITSECQ JSON v1 or SARIF 2.1.0 report (up to 256 KiB and 100 findings). Review the preview and explicitly replace the current imported report. Review findings, assign auditor priority and mark review status separately; imported severity is not confirmation. SARIF diagnostic levels are not security severities. Findings are sorted by auditor priority and included in the text report only for the matching authorized scope. Import is offline; data is not sent to ChatGPT. See [format and limitations](docs/EVIDENCE_IMPORT.md).

## AI providers and free software policy

ITSECQ source code remains Apache-2.0. The core audit and optional self-hosted Ollama work independently of proprietary services. At the owner's request, optional **Sign in with ChatGPT** is available as an explicit exception: the remote inference service is proprietary, and eligible use consumes the user's plan or credits. No separate API key is required. Settings > ChatGPT settings > Continue with ChatGPT. The account-specific model list is refreshed after sign-in; Automatic selects the highest recognized numeric GPT family (server order for ties). The integration is experimental, uses official browser OAuth and protected local tokens, and supports one account registration per installation. AI drafts send only generic control titles and language after consent, never audit data. No automatic changes to evidence or statuses. See [official flow](https://developers.openai.com/siwc/token-sharing-open-source) and [local AI setup](docs/LOCAL_AI.md). The optional ChatGPT provider is not FOSS; no hosted fallback from Ollama.

## Compact layout

Main navigation, saved audit actions, imported evidence actions and final AI/report actions use three equal-width columns on normal phone/tablet displays. Large accessibility font settings and very narrow screens use fewer columns. Individual technical checks keep full-width controls.

## Languages

English (default), Catalan, Spanish, French, German, Portuguese, Italian, Simplified Chinese, Hindi and Arabic. Open **Settings** to choose directly one of the ten languages or **System default (automatic)**. The choice is saved locally and applies to the interface and Help video. Automatic mode selects a supported device language, or English if none is supported. If the selected video is unavailable, localized text help is shown instead; a different-language video is not played silently. Translation and accessibility testing on devices remain pending.

## Status, privacy and scope

Initial v0.1.65-alpha; no telemetry, separate paid API keys, exploitation or automatic remediation. No production audit certification or incident recovery guarantee. Up to 20 local encrypted audit snapshots can be explicitly created, saved, loaded and deleted. New audit resets the worksheet after confirmation. The legacy saved audit is retained and included in the list. Unsaved changes are lost on process death. See [encrypted storage](docs/AUDIT_VAULT.md). Language changes retain manual notes and statuses; repeat any previous HTTPS observation to obtain localized output. Export before leaving if needed. Screenshots are restricted with Android FLAG_SECURE. Sharing transfers data to the selected app; it is not an encrypted evidence vault. No credentials or real customer records should be entered. Build and device tests are pending. See [test plan](docs/TEST_PLAN.md) and [security guidance](SECURITY.md).

## Media approval

Except the two specifically authorized brand assets, no video, image, audio or voice model may be uploaded to GitHub (including branches, releases and artifacts) or bundled until the owner explicitly approves the exact files and their licenses. Produce the English master first; prepare nine localized clips, each no longer than 30 seconds, with natural narration, captions and accessible audio descriptions. Use original openly licensed assets and verified voice-model licenses. See [media plan](docs/MEDIA_PLAN.md).

## License

Code: Apache-2.0; see [LICENSE](LICENSE). Approved logo and icon: CC BY 4.0 to the extent rights exist; see [asset notice](docs/BRAND_LICENSE.md). No videos or audio are included.

## Build from source

Install JDK 17, Gradle 8.13, Android SDK Platform 35 and Build Tools 35.0.0. Android Gradle Plugin 8.13.2 is resolved by Gradle. No Gradle wrapper is bundled.

Clone the repository and enter its root:

```shell
git clone https://github.com/blas-llavero/itsecq.git
cd itsecq
gradle :app:lintDebug :app:assembleDebug
```

Set ANDROID_HOME to your SDK location before running Gradle (or configure Android Studio). The APK output is `app/build/outputs/apk/debug/app-debug.apk`. To install on an authorized connected test device with USB debugging enabled:

```shell
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Before release, run the device test plan, verify dependency licenses, establish private release signing and publish checksums. Never commit signing keys.

## Guided manual and automatic review

In Results and reports, **Guided audit** selects manual or automatic generic guidance using Ollama or optional ChatGPT. Automatic mode generates one response per control in sequence, up to 30 successful control responses, with pause/resume/stop and per-control review. Only runs while the guidance dialog is visible and the activity is foregrounded. No automatic technical verification, evidence updates or scoring. See [guided review](docs/GUIDED_AUDIT.md).

Completed guided responses are now retained in the encrypted audit when explicitly saved and included in authorized text/PDF reports under a separate unverified AI guidance section. Restored responses are review-only, with no automatic request or credentials persisted. See [guided review](docs/GUIDED_AUDIT.md).

## Evidence correlation

Local deterministic review-context mappings relate all 30 controls to relevant infrastructure categories, scoped asset records, available OSV/NVD candidates and linked imported findings. Review per-control details and separate report counts. No external requests or automatic status changes. See [correlation guide](docs/EVIDENCE_CORRELATION.md).

## Objective HTTPS criteria

The existing authorized HTTPS HEAD check now evaluates a limited set of header values on a successful 2xx response. Results are separate from control statuses. See [technical checks](docs/TECHNICAL_CHECKS.md).

## Remediation priority queue

Review confirmed non-closed imported findings in a transparent local queue using auditor severity, asset criticality, due date and remediation stage. Unknown classifications need review; no calculated risk score or automatic SLA. See [remediation priority](docs/REMEDIATION_PRIORITY.md).

## Contextual field help

Tap the question mark beside an editable field, selector or authorization checkbox to read its explanation and a fictional example in the application language. The 30 security control evidence fields and 12 asset categories have individual examples. Help is offline and selectable; Copy example copies only the fictional example to the Android clipboard. Nothing is inserted automatically. See [field help](docs/FIELD_HELP.md).

Editable fields also have an offline example selector (▾). Choose one of nine suggested values or templates, confirm replacing the current text, then edit freely. No automatic verification or authorization.

## Automatic vulnerability and update review

Select authorized public package/CPE coordinates from the inventory. ITSECQ queries current OSV, NVD and (for PyPI packages) published PyPI project version metadata sequentially. Review source-specific candidate results and fixed-version hints; no automated patching or confirmed findings. See [automatic audit](docs/AUTOMATIC_AUDIT.md).

Automatic review now downloads the CISA-maintained KEV catalog once per run and matches candidate CVE IDs locally, showing known ransomware use and catalog metadata. NVD vendor-advisory references are shown for manual verification, not automatically fetched. See [KEV review](docs/KEV_REVIEW.md).

Public CISA KEV and FIRST EPSS feeds refresh automatically on foreground entry. The app displays publication/retrieval metadata and lookup failures. Authorized analysis adds local EPSS matching; OSV/NVD/PyPI remain live authorized asset queries. See [public feed refresh](docs/FEED_REFRESH.md).

Authorized automatic analysis now queries PyPI, npm latest-tag metadata and Maven Central release metadata for supported public coordinates. No package is downloaded or installed. See [registry review](docs/REGISTRY_REVIEW.md).

Startup refresh also collects public Microsoft MSRC update summaries, Ubuntu USN and Debian DSA recent advisories. View source-specific titles, dates and coverage limits. See [vendor feeds](docs/VENDOR_FEEDS.md).

Import CycloneDX JSON SBOMs to populate software inventory and supported public package/CPE coordinates in bulk. Review imported records before authorized automatic analysis. See [SBOM import](docs/SBOM_IMPORT.md).


## Assisted automatic evidence collection (v0.1.36-alpha)
New passive network observations are preselected when capacity permits; authorized review and import are still required. Mapped vulnerability candidates are preselected for review, with explicit public-coordinate disclosure confirmation before queries. Deselect private or out-of-scope coordinates. Pause/resume holds between source checks; stop or leaving the foreground ends the run after the current call. Returned batch advisories feed the existing per-control evidence correlation without overwriting manual notes or statuses. Counts remain candidate observations, not verified findings. Results remain volatile; device tests pending.


## Local software inventory collectors (v0.1.37-alpha)
An optional read-only Python collector exports supported machine-wide Windows, Linux dpkg/RPM and macOS application inventory to local CycloneDX JSON for existing authorized Android import. Optional current Python environment inventory and explicitly enabled candidate PyPI mappings. No network or automatic transfer; review private names, capacity and source coverage before importing. See [collector guide](docs/LOCAL_COLLECTORS.md).


## Original interface restored (v0.1.39-alpha)
Restores the original light interface and behavior of v0.1.37-alpha at the owner's request, removing the cyberpunk theme introduced in v0.1.38-alpha. The version code is increased to support normal Android upgrades with the same signing key. All audit and local collector features from v0.1.37-alpha are retained.


## Paired local collector transfer (v0.1.40-alpha)
Receive a prepared local inventory directly in Android over HTTPS on an explicit private IPv4 address, with certificate SHA-256 pin, matching IP SAN and one-use pairing token. No cloud, discovery, automatic credential retention or silent import. See [pairing instructions](docs/COLLECTOR_PAIRING.md). The light interface is retained. End-to-end device tests pending.


## Named saves, selected folder and automatic mode (v0.1.41-alpha)
Settings > Audit/configuration folder selects a persistent Android document-tree destination for additional encrypted copies. The internal vault and preferences remain authoritative; external copies are device-key-bound and not a portable backup or restore source. New/replace saves use explicit names and exact company/scope/domain matching. The automatic/manual selector is at the top; automatic workflow can import passive local network configuration with consent, check the explicitly authorized hostname and then offer mapped vulnerability analysis with separate public-coordinate consent. Unknown inventory help hides fictional examples. See [workflow notes](docs/AUDIT_WORKFLOW.md).


## Folder permission lint fix (v0.1.42-alpha)
Pass the explicit read/write grant constants to the persistent document-tree permission API after verifying both grants were returned by Android. Fixes WrongConstant in lintDebug; the scope of requested access and encryption remain unchanged.


## Login return and streamlined new saves (v0.1.43-alpha)
After successful validated ChatGPT authentication, the app requests foreground return to the existing worksheet. Android may block background activity launches; the localized loopback response includes an explicit Return to ITSECQ link, available briefly after a state-validated callback. It carries no authorization code or tokens and does not authenticate a session. Browser tabs cannot be reliably closed by the app. Save as new audit starts saving directly after the name dialog; replace/load/delete retain confirmation, and the final storage-location result remains. Android/browser tests pending.


## Inventory comparison (v0.1.44-alpha)
Results and reports > Compare inventory compares the current worksheet with a selected readable saved audit of the exact same company, scope and domain. Stable local record UUIDs are used; added, missing, changed and unchanged records are listed with six field differences. Missing records do not prove removal from infrastructure; new UUIDs are not automatically merged. Local read-only comparison, no network, no automatic changes. See [inventory comparison](docs/INVENTORY_DELTA.md).


## Local encrypted audit recovery (v0.1.45-alpha)
Restore encrypted audit copies from the Android document picker while the original installation's Keystore key remains available. The file is authenticated and decoded before preview; confirmation saves a new internal slot without changing the open worksheet or overwriting another audit. No configuration restore, portability across installations, or recovery after key deletion. See [recovery and release gates](docs/RELEASE_READINESS.md).


## Portable password-encrypted audit backups (v0.1.46-alpha)
Export the current scoped worksheet to a password-protected .itsecq file and import it as a new local audit on a different installation. AES-256-GCM with authenticated versioned header, random 128-bit salt and 96-bit nonce; PBKDF2-HMAC-SHA256 with 600,000 iterations. Password minimum 16 characters, not persisted; use a long unique random password or passphrase, kept separately. No account credentials or configuration included. Existing device-key-bound copies are unchanged. See [portable backup](docs/PORTABLE_BACKUP.md). Device tests and independent security review pending.


## Whole-vault portable backups (v0.1.47-alpha)
Export all readable saved audits (up to 20, 8 MiB total plaintext) and selected preferences in a password-encrypted .itsecqb file. Export fails rather than omit unreadable slots or exceed the cap. Restore validates every audit, checks capacity and adds new slots without replacing the open worksheet. Optional restoration of language, mode and model selections; no credentials, endpoint, permissions or authorization state. Unsaved worksheet excluded. See [whole-vault backup](docs/FULL_BACKUP.md). Device tests pending.


## Historical automatic audit results (v0.1.48-alpha)
The latest completed or stopped scoped automatic batch is captured as a bounded structured historical observation. Save the audit to retain it in encrypted snapshots and backups. Results and reports > Historical automatic results displays OSV/NVD candidates, source state, query dates, NVD CVSS text, EPSS and KEV observations. Historical results never populate live risk or control status. Partial/stopped/size-limited records are labeled; not proof of vulnerability or remediation. See [historical observations](docs/AUDIT_HISTORY.md).


## Historical advisory comparison (v0.1.49-alpha)
Compare a current historical automatic run with an earlier saved run of the same company, scope and domain. Match stable local asset UUID, product and source coordinates (version changes shown). Separate newly observed, persistent, no longer returned and inconclusive source records; absence is never proof of remediation. Persistent records show available CVSS/EPSS/KEV changes. Read-only, local, no automatic status changes. See [comparison](docs/ADVISORY_DELTA.md).


## Security evolution report (v0.1.50-alpha)
Results and reports > Security evolution report compares an earlier saved history with the latest historical run. Displays a bar chart and detailed source changes; separates baseline/current worksheet remediation counts and auditor-declared retest notes. Dedicated local PDF export with authorization and explicit confidentiality warning; no inferred risk score or proof of remediation. See [evolution report](docs/EVOLUTION_REPORT.md).


## Automatic source quality gates (v0.1.51-alpha)
Reject malformed OSV envelopes and pagination tokens; validate NVD integer/page metadata and mark duplicate source IDs as partial. Historical observations generated before these checks remain viewable but cannot support definitive new/absent classifications. See [source validation](docs/SOURCE_QUALITY.md).


## Offline source parser regression tests (v0.1.52-alpha)
Production OSV/NVD parsing and query loops are tested with injected local fixture responses, including malformed JSON, pagination, duplicates, withdrawn/rejected records, invalid counts, HTTP failures and interrupted calls. Bounded UTF-8 response decoding is shared by both clients. Host tests use JUnit and public-domain JSON-java (test scope only); the Android APK retains the platform JSON parser. See [source validation](docs/SOURCE_QUALITY.md).


## Initial application security review (v0.1.53-alpha)
Selected OWASP MASVS areas reviewed at source level. Bounded JSON processing extended to stored audits and optional AI services, sensitive worksheet inputs excluded from Android autofill, AI response streams bounded, revocation endpoint port restricted. See [security review](docs/SECURITY_REVIEW.md). Not an independent penetration test or compliance certification.


## Automated repository security checks (v0.1.54-alpha)
Local repository policy and public Maven advisory checks run before APK compilation. Runtime matches and incomplete scans block the build; build/test matches require review. Security report artifacts are separate. See [security automation](docs/SECURITY_AUTOMATION.md).


## Dependency triage and static checks (v0.1.55-alpha)
Updated AGP/Gradle and JSON-java test dependency, strengthened numeric input bounds, expanded targeted static checks and added merged release manifest validation. See [dependency triage](docs/DEPENDENCY_TRIAGE.md). New CI results and device checks pending.


## Native Android smoke tests (v0.1.56-alpha)
Added CI API 35 emulator gate before APK upload, using the platform instrumentation API. Synthetic Keystore, portable backup, PDF, Android JSON, locale and initial UI checks. See [emulator validation](docs/ANDROID_EMULATOR.md). First execution pending; real devices and full UI flows still required.


## Android compatibility matrix (v0.1.57-alpha)
The main build retains API 35 smoke gating. A separate compatibility workflow exercises APIs 26, 29 and 30 on isolated emulators, automatically when test infrastructure changes or on manual dispatch. The same native tests now include additive multi-audit restoration, rollback on ordinary failure and capacity rejection. No new runtime dependencies. See [emulator validation](docs/ANDROID_EMULATOR.md).


## Emulator startup diagnostics (v0.1.58-alpha)
The first API 35 run timed out before ADB connection, after both APKs built. The CI runner now checks acceleration, uses an explicit device profile and software rendering, detects early emulator exit, bounds connection/boot waits and retains host diagnostics. The APK gate remains mandatory. See [emulator validation](docs/ANDROID_EMULATOR.md).


## Emulator host dependency fix (v0.1.59-alpha)
The API 35 v0.1.58 CI report identified missing libpulse.so.0 at emulator version/acceleration preflight (exit 127). Install Ubuntu libpulse0 on the disposable runner before launching the emulator and record QEMU linker diagnostics. All test gates retained. See [emulator validation](docs/ANDROID_EMULATOR.md). Verification pending.


## Explicit emulator AVD home (v0.1.60-alpha)
The v0.1.59-alpha API 35 host report confirms PulseAudio installation and usable KVM, but the job stops in AVD creation/listing. Both SDK tools now share a fresh explicit Android user/AVD home, with distinct creation, metadata and listing diagnostic stages. Mandatory test gates unchanged. See [emulator validation](docs/ANDROID_EMULATOR.md).


## Android Oreo fixture preparation (v0.1.61-alpha)
The v0.1.60-alpha native smoke checks passed on API 29, 30 and 35. API 26 booted but fixture setup exited 137 before APK installation. Use an Oreo-compatible unlock and airplane-mode setup, lower API 26 guest RAM, wait for the package manager and record finer-grained diagnostics. No test gate or app behavior changed. New validation pending.


## Oreo shell permission compatibility (v0.1.62-alpha)
The v0.1.61-alpha native smoke checks passed on API 29, 30 and 35. API 26 failed before installation because Android denied the protected airplane-mode broadcast. The runner now omits that unsupported operation on API 26 only, retains Wi-Fi/mobile data disable commands and records their settings. No privileged workaround, runtime change or instrumentation bypass. See [emulator validation](docs/ANDROID_EMULATOR.md).


## Oreo smoke fixture network profile (v0.1.63-alpha)
The v0.1.62-alpha native checks passed on API 29, 30 and 35. API 26 exited 137 at the Wi-Fi disable command before app installation. The API 26 fixture no longer runs airplane-mode or radio-disable commands; it is a network-permitted synthetic smoke test, not an offline test. Other API setup and all app checks are unchanged. See [emulator validation](docs/ANDROID_EMULATOR.md).


## Beta evidence check (v0.1.64-alpha)
Manual read-only CI workflow checks the latest same-commit main and compatibility runs, all four smoke steps, and the main security reports. Build/test advisory matches block beta evidence (alpha gate unchanged). No release is published. See [beta evidence](docs/BETA_EVIDENCE.md).


## Build-tool dependency security updates (v0.1.65-alpha)
The v0.1.63-alpha OSV report identified 12 matching Maven components, all build-root. Targeted root buildscript dependency updates align Netty and Bouncy Castle modules and update Guava, Commons Compress, jose4j and JDOM2. No APK runtime dependency is added. Resolution, OSV recheck, compilation and four-API compatibility remain required. See [dependency triage](docs/DEPENDENCY_TRIAGE.md).


## Automated beta evidence checks (v0.1.66-alpha)
The v0.1.65-alpha candidate passed all four emulator checks and the OSV inventory check after reruns. Security artifacts now identify their run attempt; the beta evidence workflow checks the latest job results and exact attempt report, and runs automatically after successful main/compatibility workflows. No automatic release. See [beta evidence](docs/BETA_EVIDENCE.md).


## Interactive audit regression tests (v0.1.67-alpha)
The v0.1.66-alpha candidate passed all four emulator checks and the automatic beta evidence gate. New native smoke coverage exercises actual mode selection, unauthorized start rejection, reset cancellation/confirmation and named audit save/load with renewed consent. Synthetic fixture only; no external audit is started. See [emulator validation](docs/ANDROID_EMULATOR.md).


## Exact lookup reuse (v0.1.68-alpha)
Automatic analysis reuses successful exact OSV, NVD and public registry observations only within the current authorized batch, preserving each selected asset and original timestamps and partial status. This avoids redundant public requests for identical software coordinates. Failures are not cached; no persistent or cross-audit cache, consent bypass or new network destination. See [automatic audit](docs/AUTOMATIC_AUDIT.md).


## Installed npm project inventory (v0.1.69-alpha)
The local collector can export direct installed npm package names and versions from an explicitly selected project's node_modules, without running npm or scripts. Optional candidate npm PURLs require review before online disclosure. Existing CycloneDX import and authorization flow are unchanged. See [local collectors](docs/LOCAL_COLLECTORS.md).


## Local Docker inventory (v0.1.70-alpha)
The optional local collector now reads image and container list metadata from an explicitly authorized Linux Docker Engine over its fixed Unix socket. It does not start containers, inspect internal files or infer vulnerability coordinates. Existing Docker socket privileges are required; never grant elevated access just for the collector. See [local collectors](docs/LOCAL_COLLECTORS.md).


## Offline Kubernetes inventory (v0.1.71-alpha)
Convert an explicitly authorized local PodList JSON snapshot for one namespace to CycloneDX image observations. Declared images and status-reported images remain separate; no cluster connection, kubeconfig, Secrets collection or automatic vulnerability mapping. See [local collectors](docs/LOCAL_COLLECTORS.md).


## Java resolved dependency reports (v0.1.72-alpha)
Convert an authorized local Maven dependency-tree JSON or ITSECQ schema-1 Gradle resolved module report to CycloneDX for an explicitly selected scope. Optional candidate Maven PURLs require review. No build execution, downloads or installed-binary verification. See [local collectors](docs/LOCAL_COLLECTORS.md).

## Offline Python environment reports (v0.1.73-alpha)
Import authorized pip list JSON snapshots from selected environments without invoking pip or sending data externally. See [local collectors](docs/LOCAL_COLLECTORS.md).

## Offline Conda inventory (v0.1.74-alpha)
Convert an authorized local Conda JSON inventory to name/version observations without invoking Conda or disclosing channel URLs. See [local collectors](docs/LOCAL_COLLECTORS.md).

## Offline NuGet inventory (v0.1.75-alpha)
Convert an authorized local single-project .NET package JSON report for a selected target framework to CycloneDX. See [local collectors](docs/LOCAL_COLLECTORS.md).

## Offline PHP Composer inventory (v0.1.76-alpha)
Convert an authorized local Composer lock snapshot to CycloneDX with separate production and development scopes. See [local collectors](docs/LOCAL_COLLECTORS.md).

## Offline Go module inventory (v0.1.77-alpha)
Convert an authorized local Go module JSON stream to CycloneDX without executing Go or resolving dependencies. See [local collectors](docs/LOCAL_COLLECTORS.md).

## Offline Rust Cargo inventory (v0.1.78-alpha)
Convert an authorized local resolved Cargo metadata report to CycloneDX, distinguishing crates.io from other sources. See [local collectors](docs/LOCAL_COLLECTORS.md).

## Offline C/C++ inventories (v0.1.79-alpha)
Convert authorized Conan 2 graph JSON and vcpkg installed status snapshots to CycloneDX. See [local collectors](docs/LOCAL_COLLECTORS.md).

## Offline R renv inventory (v0.1.80-alpha)
Convert an authorized local renv lock snapshot to CycloneDX, with optional candidate CRAN coordinates. See [local collectors](docs/LOCAL_COLLECTORS.md).

## Offline Ruby Bundler inventory (v0.1.81-alpha)
Convert an authorized local Gemfile.lock snapshot to CycloneDX with optional candidate RubyGems coordinates. See [local collectors](docs/LOCAL_COLLECTORS.md).

## Offline Scala/sbt inventory (v0.1.82-alpha)
Import resolved Scala modules from a local sbt report for a single configuration. See [supported JSON and usage](docs/LOCAL_COLLECTORS.md#scalasbt). Bundler now retains platform versions such as x86_64-linux.

## Automatic local report selection (v0.1.83-alpha)

The optional Python collector recognizes 14 report filenames including SwiftPM, Dart Pub, Julia Pkg, Perl Carton, Hex, Rebar, Cabal, Stack and LuaRocks. See [formats and limits](docs/LOCAL_COLLECTORS.md#automatic-local-report-selection).

## Interrupted backup restoration (v0.1.85-alpha)

The encrypted vault now stages full-backup imports before committing the audit batch. See [recovery behavior and limits](docs/FULL_BACKUP.md#interrupted-restoration).
