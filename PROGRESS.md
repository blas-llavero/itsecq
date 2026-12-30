## v0.1.178-alpha · versionCode 179

Only marked-only results offer batch removal. Recompute visibility after every change, including undo for controls outside a tailored profile. Added mixed-history and Android removal tests. Baseline b19ce69 passed 52833240839, 52833240829 and 52834338488. Check TalkBack on hardware.

## v0.1.177-alpha · versionCode 178

Preview control numbers for marking, undo and redo. Changing the search preserves history. A new batch clears redo. Added JVM branching and Android cross-search checks. Baseline 1d33748 passed 52829146906, 52829146988 and 52830393700. Check TalkBack on hardware.

## v0.1.176-alpha · versionCode 177

Batch marking adds only unmarked results. Undo history is local to the open index. Added JVM history tests and Android search/undo coverage. Baseline c656f63 passed 52826150080, 52826150088 and 52827283082. Check accessibility on hardware.

## v0.1.175-alpha · versionCode 176

Search and marked-only changes refresh the filter counts using the same visible rows as the list. The result summary retains its pre-search denominator. Added JVM and Android regression checks. Baseline c06ab7d passed 52738070230, 52738070264 and 52739101855. Check TalkBack on hardware.

## v0.1.174-alpha · versionCode 175

Review selected controls by number list or range. Added JVM search cases and Android profile and marked-filter checks. Baseline f4246e3 passed builds 51261722666, 51261722874 and evidence 51262827674. Check keyboard and TalkBack on hardware.

## v0.1.173-alpha · versionCode 174

Save a review bookmark with each encrypted worksheet and retain it across activity recreation. Restore the selected visible control, status filter, marked-only flag and sort preference without retaining free-text searches or jumping on load. Added JVM round-trip and malformed metadata cases and an Android save/reset/load fixture. Local Python tests, XML, profile matrix, cursor cases, static policy, shell syntax and whitespace passed. Check physical rotation and TalkBack.

Baseline 7759d64 passed 51259570670, 51259570713 and final 51260681091. Trial SHA-256 2965bc723fbe49d9a23913ccd06cbd0dc9a31bcd39df21b445242967c655d983. No release approval.

## v0.1.172-alpha · versionCode 173

A session-only resume shortcut links to the selected review result, falling back to the next or previous match after edits. The selected card shows its live position, exclusion or empty state. Resetting filters or loading another worksheet clears the shortcut. Added Android interaction and JVM navigation fixtures. Local Python tests, XML, profile matrix, 20480 cursor cases, static policy, shell syntax and whitespace passed. Check translated labels and TalkBack on hardware.

Baseline dc12d09 passed 51256465667, 51256465556 and final 51257420421. Trial SHA-256 f714e9054c3be2b0b3f48d6d4d58ee38cff3a4071043aa449e483ed2fe12fbeb. No release approval.

## v0.1.171-alpha · versionCode 172

The follow-up shortcut lists failed controls before partial controls by default. All review lists offer the same optional ordering. Navigation keeps a stable order during edits, checks current filter membership and reorders on return. Added Android navigation and JVM ordering fixtures. Local Python tests, XML, profile matrix, 156250 ordering cases, static policy, shell syntax and whitespace passed. Check long translated labels and TalkBack on hardware.

Baseline 0d26076 passed 51252525133, 51252525391 and final 51253667273. Trial SHA-256 7e0fe172c47638a0490bd51c503a0c9346ce7322ed4e0570d6e58f12e2c33377. No release approval.

## v0.1.170-alpha · versionCode 171

The report section and review index now offer a single list of visible controls needing follow-up. Pending, partial, failed, undocumented, unjustified and manually marked controls each count once. Hidden controls remain in the full report. Added Android checks for search, note privacy, status changes, marks and unique counts. Local Python tests, XML, profile matrix, 30 follow-up cases, static policy, shell syntax and whitespace passed. Check long translated labels and TalkBack on hardware.

Baseline bfb48e4 passed 51248851612, 51248851649 and final 51249901243. Trial SHA-256 2fa071db879e320d8adf75a42136e29142847c524c1139901c2280a7f8e34d46. No release approval.

## v0.1.169-alpha · versionCode 170

Sector shortcuts and candidate comparisons show actual worksheet statuses, marks, draft notes and missing documentation flags without copying note contents. Android checks exercise changes, privacy, cancellation and reset. Local Python tests, XML, profile matrix, static policy, shell syntax and whitespace passed. Check long translated labels and TalkBack on hardware.

Baseline 384d8e4 passed 51181386152, 51181386301 and final 51183545129. Trial SHA-256 a106b970d5f8e100949e5ff61d92a1f6098409208f58f711fe2006328636dd3b. No release approval.

## v0.1.168-alpha · versionCode 169

Compare a candidate directly in the demo picker. Cancelling returns to the candidate. Confirming transfers only sector and size. The picker and loaded demo share three fictional priority statuses. Android checks exercise selection, cancellation, worksheet preservation and equal coverage and priorities in both views. Local Python tests, XML, profile matrix, static policy, shell syntax and whitespace passed. Physical keyboard, rotation and TalkBack checks remain open.

Baseline 119097f passed 51178819902, 51178819777 and final 51180116185. Trial SHA-256 5e1db1d2ab726e26984a8d351895d63e7c6771c5d081a9b946c56f4c7aa91703. No release approval.

## v0.1.167-alpha · versionCode 168

Demo profile confirmation counts incoming and outgoing rows separately and shares the local, selectable search view with report previews. Android fixtures check totals, match navigation, highlighting, no results, clearing and cancellation. Local Python tests, XML, static policy, shell syntax and whitespace passed. Check keyboard sizing and TalkBack on physical devices.

Baseline df797b6 passed 51176546719, 51176546659 and final 51178007536. Trial SHA-256 7747a333a478ec5a18aceab2dffcd945a32c45b6451948b9eb592883ef7a8d0. No release approval.

## v0.1.166-alpha · versionCode 167

Profile transfer now previews the exact rows that appear or disappear. The worksheet shares its filtering logic with this comparison, including optional activities, full view, marks, answers and notes. Added Android checks for hidden and newly visible items, unchanged full view and review marks. Local Python tests, XML checks, static policy, shell syntax and whitespace passed. Check long comparisons and screen readers on hardware.

Baseline fa59e56 passed 51042928268, 51042928445 and 51044157206. Trial SHA-256 2f7345996de38d6f220d32a472cea408a188e121d96bdae1a40e489840e59dce. No release approval.

## v0.1.165-alpha · versionCode 166

Explicit demo profile transfer compares sector and size on return. Only validated selector IDs are applied after confirmation. Existing scope, responses, activities and consent stay in place. No save or audit starts. Added Android cancellation, identity and consent checks. Local Python tests, static checks, shell syntax and whitespace passed. Verify the complete round trip on hardware.

Baseline 6ce07a4 passed 51038729794, 51038729795 and 51039966123. Trial SHA-256 0ec92fd9a95870c090162957a0d5e8c5d5db1d96262ebed4b0acf1fcc47dfe19. No release approval.

## v0.1.164-alpha · versionCode 165

The picker refreshes the synthetic application, scale and coverage for both selectors. The read-only demo uses the searchable report viewer. Added 88 profile matrix cases and a search isolation check. Local Python tests, static checks, shell syntax and whitespace passed. Android CI pending. Check picker announcements, keyboard and PDF on hardware.

Baseline e9e1b25 passed build 51034027202, compatibility 51034027204 and final evidence 51035365209. No release approval.

## v0.1.163-alpha · versionCode 164

Load demo now opens an independent sector and size picker initialized from the worksheet. All 22 sector entries have a fictional identity and application, a localized scope question and profile priorities. Small, medium and large examples use different site, device and owner counts. Controls outside the suggested size and sector profile remain unassessed. The original general all-sizes case remains available. The three shared findings are synthetic.

Check the education/medium instrumentation marker and existing general demo on all four APIs. Physical picker layout, PDF rendering and return to unsaved work require device confirmation. Previous 5fa98d6 passed build 50899971832, compatibility 50899971929 and final evidence 50901330502.

## v0.1.162-alpha · versionCode 163

Added literal on-device search to the report preview with a match counter, previous and next buttons, active highlighting and scrolling. Searches include notes, ignore case for common scripts and distinguish accents. No persisted query or exported highlighting. Ten languages.

Local XML checks, static policy, shell syntax, 57 Python tests, Java search checks and a 500,000-character repeated-text test passed. Added Android checks for navigation, offsets, misses and clearing. Check narrow screens with the keyboard open, TalkBack and PDF presentation on phones next.
Previous 6bb43de build 50898174635, compatibility 50898174832 and final evidence 50899478639 passed. Trial SHA-256 6703eb83607074763cdbe879a19459fc7e8e4a2226cce74710e9096c3a9e01a1. No release approval.

## v0.1.161-alpha · versionCode 162

Results now offers a local selectable report text preview up to the PDF character limit. A compact follow-up section groups one-based control references in both report formats. Rows may overlap. The section contains no note bodies or review marks. The full report still contains notes. Ten languages.

Local XML checks, static policy, shell syntax, 57 Python tests and Java filter and grouping checks passed. Added Android preview and demo checks. Next verify actual PDF layout and TalkBack on physical phones.
Previous 95b6ec7 build 50895845625, compatibility 50895845778 and final evidence 50897138628 passed. Trial SHA-256 bd0c982fbb35859a1889bc86aec462fcf51300c15ee7cfe2d655642927905cd6. No release approval.

## v0.1.160-alpha · versionCode 161

Added a counted list of started but incomplete controls and a separate filter for notes awaiting assessment. Untouched controls remain unassessed. The index never displays note text. No automatic judgments or report format changes. Ten languages.

Local XML checks, static policy, shell syntax, 57 Python tests and Java filter matrix passed. Added Android checks for draft privacy, whitespace, resolution, missing notes and missing reasons. Check large text and screen readers on physical phones next.
Previous 591470e build 50894063715, compatibility 50894063601 and final evidence 50895276959 passed. Trial SHA-256 96864870cc189dd103ae685b2777cfb90faea0f2af8a716cc78469f685b01d1d. No release approval.

## v0.1.159-alpha · versionCode 160

Added a counted shortcut for partial and failed controls. Navigate directly between neighboring matches, respecting profile visibility, search, marks, assessments and notes. No wraparound or changes to assessment data. Ten languages.

Local XML, static checks, shell syntax and 57 Python tests passed. Android fixtures exercise the shortcut, both directions, boundaries, status changes and exact search. Check keyboard focus, large fonts and TalkBack on phones next.
Previous 0bf2fbf build 50859445315, compatibility 50859445578 and final evidence 50860655229 passed. Trial SHA-256 7f55316b7fcc83683da75e4983ef2c10ec8ea49eb282d698e85de750605387a6. No release approval.

## v0.1.158-alpha · versionCode 159

Added counted Results shortcuts for assessed controls without evidence notes and non-applicable controls without reasons. The summary is selectable. The index, summary and correlation view ignore notes made solely of spaces, controls and formatting characters. Note presence does not verify its content. No extra report fields or saved data. Reuses all ten translations.

Local static policy, 57 Python tests, shell syntax and Java review checks passed. Added Android checks for shortcut visibility, filter selection and resolution. Next verify physical accessibility, large fonts and real document-provider behavior.
Previous 813bf13 build 50856811161, compatibility 50856811151 and final evidence 50858045701 passed. Trial SHA-256 61d9f045aa6e5d85cdc23da86f179b9775c3d93dcf01b5b9b144812780ea5efb. No release approval.

## v0.1.157-alpha · versionCode 158

Return from the most recently selected control to refreshed results with the query, status and marked subset restored. Clear filters forgets the search without removing marks. Unmarking a result hidden by the profile returns to the updated list. No persisted search data. Ten languages.

Local XML, static checks and 57 Python tests passed. Android fixtures check return, clearing and hidden results. Next check TalkBack and narrow screen behavior on phones.
Previous 6cfeb96 build 50854871962, compatibility 50854872075 and final automated evidence 50856281004 passed. Trial SHA-256 0d95bb104c7b129b46bd1538ed92a0c4d441eed49b5d85f08c03da2d9511d4e4. No release approval.

## v0.1.156-alpha · versionCode 157

Combine the marked subset with any status filter and search for title words in any order. Counts follow the subset. The shortcut preselects the checkbox. No note search, storage or report changes. Reuses all ten existing translations.

Local Python suite and static checks passed. Added unit and Android tests for reordered words and switching subsets with a status and query. Verify on phones with TalkBack and large fonts.
Previous 45e7d1f build 50843825400, compatibility 50843825321 and final automated evidence 50845178396 passed. Trial SHA-256 7f62119d96a59e7be26632c961340fc1091d168105bcef2275d65626a5b43204. No release approval.

## v0.1.155-alpha · versionCode 156

Added per-audit review marks with a counted shortcut and a sixth index filter in ten languages. Marked controls remain visible across profile changes. Older rows default to unmarked. Save the worksheet to retain marks. No effect on evidence, consent, assessment or report text.

Local profile matrix, review index, XML checks, static policy and 57 Python tests passed. Android fixtures exercise marking, removal, profile changes, encrypted reload, old rows, reset and recreation. Next check ergonomics and screen reader behavior on physical phones.
Previous b0b32af build 50838772467, compatibility 50838772408 and final automated evidence 50840199081 passed. Trial SHA-256 12de2df8a13ac9166bbc07cbfaef39ad373b645aee2ce2a48ede64d79e369565. No release approval.

## v0.1.154-alpha · versionCode 155

Added a searchable control index at the profile and report sections in all ten locales. It reads visible controls only and never modifies assessments. A note is checked for presence only. Profile matrix, local filter and search checks, XML parsing, static policy and 57 Python tests passed. Android instrumentation covers filtered navigation. Next check keyboard resizing and large fonts on physical phones.

Previous 226f6cf build 50736962377, compatibility 50736962353 and final automated evidence 50737782852 passed. Trial SHA-256 bf0e9d6476357471a3eacc45df6658b0203f2f31d26d8f74f1e7861722b984db. No release approval.

## v0.1.153-alpha · versionCode 154

Added six profiles and localized prompts for all 22 sectors. The pending shortcut counts only visible unassessed controls. Notes, assessment states and reporting remain independent of filtering. Verify usability on small phones and with large fonts. Local profile matrix passed 22,528 combinations, ten XML catalogs parsed, Python tests and static policy passed.

The 0.1.152 main and compatibility runs passed (50731578250 and 50731578286). Trial SHA-256 57972b4f84eae61815afb283e1dfd69e5a9b22b86b2de1a7d4e0eedf31c5dd1f. The beta check expected a separate debug download. Verify the single delivery digest against an independent build report for the same commit, run and attempt, while keeping compiled debug verification. No release approval.

## v0.1.152-alpha · versionCode 153

Combine eight optional activities across sectors. Each audit keeps its choices during save, load and recreation. This changes worksheet visibility only. The report lists the choices and retains all controls. The default without any choices remains unfiltered.

Local checks passed for 16,384 profile combinations, all ten resource files, static policy and 16 Python checks. Next verify multi-select cancellation, encrypted restore and report presentation on Android. The 0.1.151 build and compatibility passed at 26a1b16. Beta evidence failed. Its debug download requirement conflicts with the single trial or signed package workflow. Keep the gate closed pending reconciliation.

## v0.1.151-alpha · versionCode 152

Added per-audit size and sector choices, filtered inventory and controls, three sector shortcuts and a full view. The complete assessment denominator remains unchanged. Profiles guide review only and confer no authorization or compliance status. Legacy worksheets open in full. Physical-device usability checks remain pending.

## v0.1.150-alpha · versionCode 151

Portable bundle recovery excludes identical saved records and repeated entries within the same file. Review skipped records separately and compare local save times. Changed revisions remain eligible. Recheck under the vault lock before writing. Unreadable records occupy capacity and trigger a warning. Existing copies are retained.

## 2026-12-18 · v0.1.149-alpha · versionCode 150

Restore selected audits from a validated portable bundle by position. Keep the existing default when all entries fit. Otherwise start with none selected and enforce available capacity. Preferences are optional and can be restored independently. Existing records remain in place. Android smoke tests cover duplicate labels, capacity, toggle actions and reopening a guide with Firefox selected.

Temporary test APKs use a separate package per version since 0.1.148. Transfer data using a portable backup and retain the original installation until verified. Permanent signing and physical-device verification remain pending.

## 2026-12-17 · v0.1.144-alpha · versionCode 145

Organized all 12 inventory and 30 control guides into Wikipedia background, official proprietary documentation and other technical resources in all ten interface languages. Added 38 Wikipedia links and 35 Microsoft, Apple and Cisco Meraki references. Smoke tests require three sections for each topic, complete URL coverage and representative demo links. References open on demand without form data.

## 2026-12-17 · v0.1.143-alpha · versionCode 144

Put configuration guides first across the 42 worksheet and demo topics. Added 26 links to public upstream documentation. Readers can opt into Firefox for on-device page translation and select the target language there. Only fixed public links are opened. The reader preference is separate from audit data. Fall back to the default browser and finally a selectable URL. No translation API or new permission.

## 2026-12-17 · v0.1.142-alpha · versionCode 143

Added field guides to 12 inventory categories and 30 controls in regular and demo worksheets. Fifteen shared offline modules in ten languages include evidence examples and context-specific reference lists. External manuals open explicitly through fixed HTTPS links. No audit data is appended. Added instrumentation checks for mapping coverage, network guide opening and unchanged demo output. External pages require connectivity and may change.

## 2026-12-16 · v0.1.141-alpha · versionCode 142

Added a non-exported read-only demo activity using a separate worksheet with a fictional business, 12 linked assets, 30 controls and three synthetic findings. Includes risk chart, prioritized actions, full report, explicit sharing and DEMO-labelled PDF export. No automatic feeds, AI requests or vault writes from this screen. Added localized sample data for ten languages and Android instrumentation assertions for report content and isolation.

## 2026-12-15 · v0.1.140-alpha · versionCode 141

Optional encrypted recovery for guided AI responses. A single device-local copy is replaced after each completed response when enabled. The copy has a dedicated Android Keystore alias, authenticated header and atomic file outside audit slots and exports. Wait for write verification before automatic continuation. Review from Guided audit > Recovery after entering the same authorized company, scope and domain. Delete via Recovery. Resetting guidance or deleting an audit does not remove this separate copy. A process kill before write completion can lose the latest response. No automatic replay. Android fixtures exercise storage reopening, export isolation, oversized write rejection and deletion. Physical interruption remains unverified.

## 2026-12-15 · v0.1.139-alpha · versionCode 140

Validate JSON types before restoring AI guidance. Reject coerced indices, invalid timestamps, mismatched scope and malformed rows. Added Android instrumentation coverage for partial and complete in-memory JSON round trips, read-only restoration and malformed input. No change to encrypted storage or automatic recovery. See GitHub Actions for build and compatibility results.

## 2026-12-15 · v0.1.138-alpha · versionCode 139

Stage a guidance row before committing the completed-row counter. Reject duplicate or stale indices and roll back only the staged row on capacity rejection or serialization failure. Added host regression fixtures for prior-row preservation, failure, retry and stale results. Existing explicit encrypted audit save and review-only restoration remain unchanged; this does not add crash recovery or automatic persistence. v0.1.137 CI ongoing, new CI pending.

## 2026-12-15 · v0.1.137-alpha · versionCode 138

Centralized cloud connectivity decisions and added host regression fixtures for offline dispatch, pause on disconnect, explicit resume after reconnect, and exemptions for local, restored, stopped and completed runs. Disable advance while cloud guidance is offline and refresh the connectivity state upon returning to the foreground. No automatic replay. v0.1.133–0.1.136 build and compatibility workflows passed; latest CI and physical connectivity transitions remain pending. The host fixtures exercise policy, not Android callbacks or in-flight result persistence.

## 2026-12-15 · v0.1.136-alpha · versionCode 137

Refresh cloud guidance connectivity state from the existing main-thread network callbacks. Pause unfinished guidance on loss of validated internet, retain completed rows and any valid in-flight result, and update the indicator on reconnection without automatic replay. Local Ollama and restored reports unaffected. Physical transitions and new CI pending; v0.1.132 build and compatibility passed.

## 2026-12-15 · v0.1.135-alpha · versionCode 136

Pause sequential ChatGPT guidance before dispatch when Android reports no validated internet; display existing localized offline message when rendering the guidance dialog. Preserve completed rows and resume explicitly, without automatic replay of potentially billable requests. Do not apply internet validation to private Ollama servers. Physical connectivity transition tests remain pending. v0.1.131 build and compatibility passed; newer CI pending.

## 2026-12-15 · v0.1.134-alpha · versionCode 135

Added monotonic 180-second guidance stream deadline checked before and after each byte read, independent of idle socket timeout. Added synthetic deadline fixture. A blocked underlying read can still last until its socket timeout; this is not a hard end-to-end request deadline. v0.1.131 main build passed; newer CI pending.

## 2026-12-15 · v0.1.133-alpha · versionCode 134

Deterministic automatic GPT selection by numeric version and recognized variant, preferring pro/general/mini/nano within one version; unknown suffixes excluded from automatic selection only. Added synthetic ordering and exclusion fixtures. This heuristic does not establish capability or availability. v0.1.130 build and compatibility passed; newer CI pending.

## 2026-12-15 · v0.1.132-alpha · versionCode 133

Bound ChatGPT catalog size and validate visible model identifiers and display names with strict types, length and character limits; reject duplicate identifiers instead of silently selecting the first. Added isolated synthetic catalog regression fixtures. Catalog validation is not proof of model capability or integrity of remote weights. Previous and new CI pending; actual provider compatibility unverified.

## 2026-12-15 · v0.1.131-alpha · versionCode 132

Added exact wire-byte boundary and interruption regression fixtures using a reduced injectable byte limit, retaining the production 8 MiB limit. Buffered production input to avoid per-byte underlying network reads. v0.1.129 build and compatibility passed; v0.1.130 and new CI pending. No real network cancellation tested.

## 2026-12-15 · v0.1.130-alpha · versionCode 131

ChatGPT stream reader now counts actual wire bytes including whitespace, rejects malformed UTF-8 and unterminated lines, and checks interruption during line reads. Added synthetic regression fixtures. v0.1.128 build and compatibility passed; v0.1.129 and new CI pending. Actual network timeouts and provider behavior remain unverified.

## 2026-12-15 · v0.1.129-alpha · versionCode 130

Extracted ChatGPT stream reader and reject malformed text deltas, refusal events, missing terminal completion, non-completed final status and blank output. Added isolated synthetic Android stream fixtures. Actual provider compatibility and CI pending; no external request made.

## 2026-12-15 · v0.1.128-alpha · versionCode 129

Strict Ollama response validation: require boolean completion, exact model, string response, and reject non-stop completion reasons when supplied. Added isolated Android synthetic tests for truncation, type confusion, wrong model, empty and oversized responses. Older servers omitting done_reason remain accepted. v0.1.127 build and compatibility passed; new CI pending. No real TLS or provider test.

# ITSECQ progress

[Earlier checkpoints](docs/PROGRESS.md) · [Roadmap](ROADMAP.md) · [Next steps](NEXT_STEPS.md)

## 2026-12-14 · v0.1.127-alpha · versionCode 128

Extracted sequential AI guidance privacy guard and added host regression fixtures rejecting restored labels, synthetic confidential data, reordered or incomplete labels, missing context and language mismatch. No network request or real customer data. New CI pending; actual provider traffic review remains open.

## 2026-12-14 · v0.1.126-alpha · versionCode 127

Reviewed all generic AI prompt paths. Added defense-in-depth guard against restored or changed control titles and language in sequential guidance, and rechecked local endpoint attestation and language immediately before dispatch after consent. No real provider requests made; targeted regression tests pending. Prior v0.1.125 build and compatibility passed. New CI pending.

## 2026-12-14 · v0.1.125-alpha · versionCode 126

Added injected local sign-out storage failure fixture verifying independent cleanup attempts, preserved failure and no cleanup on successful write. Snapshot volatile session in status readers to avoid null races. Fixture starts signed out and uses synthetic callbacks, not actual Keystore faults or remote revocation. Prior v0.1.123 build and compatibility passed. New CI pending.

## 2026-12-14 · v0.1.124-alpha · versionCode 125

Harden local ChatGPT sign-out when reduced registration persistence fails: invalidate in-memory session before saving, attempt independent encrypted preference removal and Keystore alias deletion on failure, and propagate the failure to the existing warning. No guaranteed deletion during storage/Keystore failure; actual provider revocation and fault injection remain open. Prior v0.1.121 build and compatibility passed. New CI pending.

## 2026-12-14 · v0.1.123-alpha · versionCode 124

Added deterministic expiry regression for transient browser return permission using an injected elapsed time in the package-private helper. Expired permission is cleared, cannot be reused and permits a fresh grant. No actual provider login or credential use. New CI pending.

## 2026-12-14 · v0.1.122-alpha · versionCode 123

Added isolated Android smoke regression for transient UI return permission: denied without grant, single use, explicit revocation, and fresh grant after revocation. Package-private test access only; no external provider or credentials. Actual OAuth cancellation flows and expiry remain unverified. New CI pending.

## 2026-12-14 · v0.1.121-alpha · versionCode 122

Clear transient browser return permission when optional ChatGPT sign-in is restarted, cancelled or signed out, including cancellation immediately after arming the callback. Document retained registration metadata and remote revocation limitations. Return link never grants authentication. Actual provider flows and new CI remain unverified; no legal compliance claim.

## 2026-12-14 · v0.1.120-alpha · versionCode 121

Bind downloadable debug APK artifact names to the workflow run attempt, matching the existing attempt-specific security reports. Beta evidence selects only the matching attempt; added validation and tests. v0.1.119 main build passed (49398068561), API 26 and 29 passed; API 30 was running. New CI pending. Debug artifact names now include the attempt suffix.

## 2026-12-14 · v0.1.119-alpha · versionCode 120

Beta evidence now selects the debug artifact from the same run and commit and downloads it to compare actual APK bytes with the verified security report SHA-256. Enforces a 64 MiB limit and rejects missing, malformed or changed data; added offline test fixtures. Previous CI pending; new CI pending. No owner signature or independent source attestation claimed.

## 2026-12-14 · v0.1.118-alpha · versionCode 119

Require same-commit debug APK verification report in automated beta evidence, checking package, debug mode, checksum match, version fields and digest syntax. Added negative fixtures for missing, mismatched and malformed evidence. This does not independently verify artifact bytes or owner signature. Prior v0.1.117 CI pending at preparation; new CI pending.

## 2026-12-14 · v0.1.117-alpha · versionCode 118

Added pre-upload verification of actual debug APK using Android SDK signature, alignment, package/version/SDK and build-type checks plus generated checksum comparison. JSON evidence included in security reports. This validates debug artifacts only, not owner identity or independent checksum provenance. Previous v0.1.116 build and compatibility passed (49395015220 and 49395015327). New CI pending.

## 2026-12-14 · v0.1.116-alpha · versionCode 117

Integrated standalone APK checksum regression tests into the existing repository security checks step, before Android build. Previous v0.1.115 alpha and compatibility workflows both passed (49393253141 and 49393253118). New CI pending; no claim of release signature verification.

## 2026-12-14 · v0.1.115-alpha · versionCode 116

Fix cancellation race in offline retry exception handling: stop may coincide with reconnect before the worker evaluates connectivity. Check cancellation before classifying a transport failure and again on the online failure path. The v0.1.114 alpha workflow failed in stopDuringRetryWaitPreventsReplay (49392197961). New CI pending. APK checksum CI integration remains open.

## 2026-12-14 · v0.1.114-alpha · versionCode 115

Added standalone offline Python regression tests for expected APK checksum matching, malformed checksums, modified bytes and no success output on CLI mismatch. Refactored checksum validation into a testable helper. Run `python3 -B tools/test_verify_apk_checksum.py`. Reviewed source manifest (INTERNET and ACCESS_NETWORK_STATE only; backups and cleartext disabled) and existing CI dependency and merged manifest steps. No fresh advisory or signed-release verification claimed. New tests not yet executed in this session; CI integration remains open.

## 2026-12-14 · v0.1.113-alpha · versionCode 114

Added optional independently recorded APK SHA-256 enforcement to the offline release verifier, rejecting malformed or mismatched digests before success output. Updated distribution procedure; no signing or publication performed. Previous workflows pending. New CI pending; owner signature, physical devices, privacy, independent review and approval gates remain open.

## 2026-12-14 · v0.1.112-alpha · versionCode 113

Expanded Android portable backup tests for wrong password, corrupted authentication tag and truncated envelope, plus preservation of restored and existing encrypted records after failed decryption. Synthetic fixtures only; no runtime change beyond version metadata. Previous workflows pending; new CI pending. Actual provider and physical storage tests remain open.

## 2026-12-14 · v0.1.111-alpha · versionCode 112

Added synthetic schema-1 legacy history fixture without quality marker and with backward clock adjustment to Android encrypted save/load/resave smoke. Checks preservation of partial advisory, inventory, original clock and unverified legacy quality; no remote requests. This is not a binary upgrade test from an actual old APK. Previous workflows pending at preparation; new CI pending.

## 2026-12-14 · v0.1.110-alpha · versionCode 111

Preserve otherwise valid historical worksheets when wall-clock order is inconsistent, while retaining strict timestamp syntax and state requirements. Show localized clock warning in historical output and mark affected source observations unsuitable for full comparison. Added host regression and ten language strings. Prior workflows pending; new CI pending. No stable approval.

## 2026-12-14 · v0.1.109-alpha · versionCode 110

Validate historical advisory counts separately per OSV and NVD, including truncated history, require completed KEV/EPSS sources for stored scores, reject duplicate scored CVE IDs. Added host regression tests. Previous v0.1.108 workflows pending at preparation. Legacy compatibility and device clock changes remain open. No stable approval.

## 2026-12-14 · v0.1.108-alpha · versionCode 109

Added chronological validation of historical runs and source observation timestamps for OSV, NVD, registry, KEV and EPSS. Cached observations before run start remain accepted; missing or post-end timestamps for successful/partial sources and timestamps on failed/pending sources are rejected. Added host regression coverage. Previous workflows pending at preparation. Clock changes and legacy history compatibility require verification; no stable approval.

## 2026-12-14 · v0.1.107-alpha · versionCode 108

Added persisted OSV/NVD count consistency validation: pending and failed sources must have zero stored observations, while complete and partial sources retain bounded counts. Existing report rendering distinguishes unavailable counts. Added host regression tests. Previous v0.1.106 workflows pending at preparation. PDF visual verification and physical acceptance remain open. No stable approval.

## 2026-12-14 · v0.1.106-alpha · versionCode 107

Historical OSV/NVD counts now display a dash for failed or unattempted sources, retaining zero for returned observations with explicit source status. Live automatic report summary lists completed, partial, failed and pending source checks using existing localized labels. Previous same-scope live results can be opened offline; new remote runs remain guarded. Added host regression for unavailable counts. Previous v0.1.105 build and compatibility both passed (49277587439 and 49277587446). New CI pending; report rendering and physical network transitions still require verification. No stable approval.

## 2026-12-14 · v0.1.105-alpha · versionCode 106

Added host regression tests for consecutive offline failures, cancellation while waiting to retry and preservation of successful partial observations in the per-run memo. No runtime change beyond version metadata. Previous v0.1.104 alpha workflow passed (49276609881); compatibility still running at preparation. New CI pending. Report-level consistency and real network transitions remain to be verified.

## 2026-12-14 · v0.1.104-alpha · versionCode 105

Added one retry for IOException when validated connectivity is absent at failure, waiting for reconnect and respecting pause/stop. Integrated KEV, OSV, NVD, registry and EPSS fetches; NVD retains delay for each attempt. Successful and partial observations are not replayed. Online failures and second failures propagate. Added synthetic host test. Prior CI pending at preparation; new CI pending. No stable approval.

## 2026-12-14 · v0.1.103-alpha · versionCode 104

Added a foreground network gate before automatic audit requests. Waits while offline or manually paused, wakes on network change or bounded polling, and exits on stop/interruption. Completed requests are not replayed. In-flight failures remain recorded as failures; no automatic retry of those requests in this revision. Added host tests for reconnect, manual pause and stop. Previous v0.1.102 alpha build succeeded; compatibility still running at preparation. New CI pending.

## 2026-12-14 · v0.1.102-alpha · versionCode 103

Added validated-network checks before opening or starting a remote automatic audit, and localized offline notice in active progress on network changes. Scope authorization remains checked first. Added conditional no-default-network smoke check after local SBOM import. This does not resume interrupted requests or guarantee transport availability; existing per-source failure handling remains. Previous v0.1.101 workflows pending at preparation. New CI pending.

## 2026-12-14 · v0.1.101-alpha · versionCode 102

Added synthetic SBOM size, component count, malformed UTF-8, nesting, interrupted and partial-read failure checks. Check interruption before reading. Added invalid-file UI regression; existing encrypted save assertions verify the original two records remain unchanged. Previous v0.1.100 alpha build passed (49273598251); compatibility still running at preparation. New CI pending; no stable approval.

## 2026-12-14 · v0.1.100-alpha · versionCode 101

Hardened local SBOM JSON parsing with strict grammar, decoded duplicate-key rejection, bounded nesting and numeric tokens, and zero-progress stream rejection. Added Android positive and negative synthetic fixtures. Previous v0.1.99 workflows still pending at preparation. New CI pending; no stable approval.

## 2026-12-14 · v0.1.99-alpha · versionCode 100

Added Android synthetic SBOM regressions for reimport of identical bytes, cancellation at final confirmation, and overflow selection defaults. Existing encrypted save assertions verify that only the original two records persist. No runtime change beyond version metadata. New tests pending CI. Previous v0.1.98 build and compatibility succeeded (49269558867 and 49269558876); debug ZIP artifact 16741989335 available. APK checksum and final evidence not independently verified here. No stable approval.

## 2026-12-14 · v0.1.98-alpha · versionCode 99

Added synthetic in-process Android picker-result integration test using a cache file, actual preview and confirmation dialogs, and encrypted worksheet save assertions for mapping and provenance. Existing weak dialog tracking now covers SBOM preview, overview, confirmation and completion. No external provider grants or actual system picker interaction tested; no network audit started. Previous workflows pending. New CI pending; no release approval.

## 2026-12-14 · v0.1.97-alpha · versionCode 98

Added synthetic CLI acceptance tests for Conan, vcpkg, Conda, Kubernetes and Docker. Check exact deduplication, source labels, private metadata removal and scope selection; Docker uses an injected fixture and verifies only the two existing read-only endpoints. No runtime change beyond version metadata. New tests pending CI. Previous v0.1.96 workflows were still pending at preparation. No release approval.

## 2026-12-14 · v0.1.96-alpha · versionCode 97

Added synthetic end-to-end CLI acceptance fixtures for Swift, Pub, Cabal, Carton, Hex, rebar, Stack, LuaRocks and Julia (Python 3.11+). Verify automatic filename selection and explicit format selection, exact deduplication, source labels, omission of unused private metadata and no PURL mapping. No runtime change beyond version metadata. New tests pending CI. Previous v0.1.95 alpha build passed (49267999799), compatibility was still running (49268000025); debug ZIP artifact 16742100518 available, archive digest cd2b001cf0f9ccb88b789384528e947010ae141d3eced2de8c0cd3c25d2e2ab1, not the APK digest. Final evidence and APK checksum not independently verified. No release approval.

## 2026-12-14 · v0.1.95-alpha · versionCode 96

Added synthetic CLI acceptance cases for Composer, Go, renv and Bundler, covering source labels, private metadata exclusion, scope and replacement exclusion, opt-in and default opt-out of candidate PURLs. No Android runtime change beyond version metadata. New tests pending CI. Previous v0.1.94 build and compatibility workflows both succeeded (49265921350 and 49265921357); debug ZIP artifact 16741430055 available, archive digest dcac643ddd4b986d6136d024cae7459d1e6359addf4af71bc99f9dd592039bf8 (not APK digest). Final same-commit evidence and APK checksum not independently verified here. No release approval.

## 2026-12-14 · v0.1.94-alpha · versionCode 95

Added synthetic CLI acceptance coverage for scoped Maven, sbt and NuGet reports, including default PURL opt-out, explicit opt-in, classified/changing module suppression, excluded configuration records and private metadata removal. No runtime change beyond version metadata. New tests pending CI. Previous v0.1.93 build and compatibility workflows both succeeded (49177125035 and 49177125053); final same-commit evidence and APK checksum not independently verified in this checkpoint. No release approval.

## 2026-12-14 · v0.1.93-alpha · versionCode 94

Expanded representative collector acceptance coverage to pip, Cargo and Gradle synthetic reports. The fixtures check exact source labels, removal of unused private paths and repository metadata, public coordinate opt-in, private/editable coordinate suppression where the source identifies it, and exact Gradle deduplication. Added an Android instrumentation check for CycloneDX byte hash and original component-index provenance; an unmapped private record remains unmapped. These fixtures do not establish public visibility for arbitrary Java coordinates or replace real-file review. Verify the new exact-SHA workflows before counting either automated gate.

### Verified 0.1.92 results

Commit 0544936bbd5c2a60c17d96fe63b8ae1616100b2d passed [build](https://github.com/blas-llavero/itsecq/actions/runs/49170592729), [compatibility](https://github.com/blas-llavero/itsecq/actions/runs/49170592747) and final [evidence](https://github.com/blas-llavero/itsecq/actions/runs/49171198879). API 35 logged `ITSECQ_REINSTALL_PASS`, `provider=verified-truncated-revoked-retry-pass` and `ITSECQ_SMOKE_PASS`. The debug APK metadata report recorded SHA-256 `8adedccc9acad34d9a8ee2bc4a96fa4bbe4d1f20adfff0cb9af78a7f93ddf417`. Gates 1 and 2 are fully evidenced for this alpha build. No release approval.

## 2026-12-13 · v0.1.92-alpha · versionCode 93

Added one generated, redacted npm collector acceptance fixture. It checks the exact source label, omission of a candidate public coordinate for a record explicitly marked private, removal of an exact duplicate, exclusion of unused repository metadata and the warning when an export exceeds the 100-asset Android worksheet limit. The fixture does not establish compatibility with a real private registry or replace Android/device import checks. Verify the new exact-SHA workflows before counting either automated gate.

### Verified 0.1.91 results

Commit 6414f11de121b67191cfcca96d6f47b328bd6ed4 passed [build](https://github.com/blas-llavero/itsecq/actions/runs/49165276330), [compatibility](https://github.com/blas-llavero/itsecq/actions/runs/49165276296) and final [evidence](https://github.com/blas-llavero/itsecq/actions/runs/49165941944). API 35 logged `provider=verified-truncated-revoked-retry-pass`, `ITSECQ_REINSTALL_PASS` and `ITSECQ_SMOKE_PASS`. The debug APK metadata report recorded SHA-256 `c418a17172d17b895b5dd8fd034fc279edd4fba4c47f8007ac38ba06424942b9`. Gates 1 and 2 are fully evidenced for this alpha build. The earlier evidence run failed while its companion workflow was incomplete; the final same-SHA run passed without suppressing that result. No release approval.

## 2026-12-13 · v0.1.91-alpha · versionCode 92

Added an isolated API 35 document-provider fixture covering exact encrypted readback, truncation, revoked access and retry. The fixture has no manifest registration, external grant or production data. Verify the `provider=verified-truncated-revoked-retry-pass` marker and all existing gates in GitHub Actions.

### Verified 0.1.90 results

Commit 7cd7d02e81b52ec93c1a46b28728bed0dd75c531 passed [build](https://github.com/blas-llavero/itsecq/actions/runs/49164394606), [compatibility](https://github.com/blas-llavero/itsecq/actions/runs/49164394669) and [evidence](https://github.com/blas-llavero/itsecq/actions/runs/49165049485). The downloaded debug APK matched SHA-256 `63049992e6f708d6eb0097a56cfb0476156615b5e9ccf30ef12a1f953a5c22d1`. API 35 logged reinstall and offline markers. Gates 1 and 2 are fully evidenced for this alpha build. No release approval.

## 2026-12-13 · v0.1.90-alpha · versionCode 91

Added a deterministic foreground reconnect policy for public feeds. Local Python tests, static policy, shell syntax and whitespace passed. The selected environment did not provide Gradle, so Android compilation and the four-API matrix must be verified by GitHub Actions for the new commit.

### Verified 0.1.89 results

Commit 7e31aad805d933f2b31e04b743cd684918217c26 passed [build](https://github.com/blas-llavero/itsecq/actions/runs/49145837101), [compatibility](https://github.com/blas-llavero/itsecq/actions/runs/49145837109) and [evidence](https://github.com/blas-llavero/itsecq/actions/runs/49146435589). API 35 verified APK metadata, reinstall recovery and SHA-256 `79d1a9b17254c7753253dbf2b4856c8d159d755be604c74f3a67b09cba173472`. APIs 29, 30 and 35 reported `no-default-network-pass`; API 26 reported `network-present`. Every API reported `ui-recreate`, `field-accessibility` and `ITSECQ_SMOKE_PASS`. Gates 1 and 2 are fully evidenced for this alpha build. No release approval.

## 2026-12-13 · v0.1.89-alpha · versionCode 90

Added lifecycle and contextual action checks, a package verifier and four negative/positive test groups. Verify the debug metadata, recreation markers and final same-commit evidence. Local tests passed. No owner signing operation performed.

### Verified 0.1.88 results

Commit 0b303003a4b9e27a59af904a0214baa3e27404f9 passed [build](https://github.com/blas-llavero/itsecq/actions/runs/49145025768), [compatibility](https://github.com/blas-llavero/itsecq/actions/runs/49145025767) and [evidence](https://github.com/blas-llavero/itsecq/actions/runs/49145683776). Debug SHA-256 d40f86acaa94b4eea0f18532a7d7f8d35f5c79ca26243f4a12d179faea699d6a. API 29 and 30 reported no-default-network-pass. API 26 and 35 reported network-present. Provider stream tests and API 35 reinstall passed. Two of ten gates fully evidenced for this build.

## 2026-12-13 · v0.1.88-alpha · versionCode 89

Offline feed handling, localized status, foreground retry and encrypted document verification added. Local Python tests, resource consistency and static checks passed. Check Android logs for the offline marker and inspect the new provider tests.

### Verified 0.1.87 results

Commit 2f60f36077fc93a6123f0179577bff30c35a091c passed [build](https://github.com/blas-llavero/itsecq/actions/runs/49144212963), [compatibility](https://github.com/blas-llavero/itsecq/actions/runs/49144217257) and [final evidence](https://github.com/blas-llavero/itsecq/actions/runs/49144876192). API 35 logged ITSECQ_REINSTALL_PASS. Debug SHA-256 91eacf08d72fd9eef7c12f39ac2b4bf20a927001290951c5fec609eaa65278c7. Gates 1 and 2 verified for 0.1.87. Gate 6 remains partial pending real providers and devices.

## 2026-12-13 · v0.1.87-alpha · versionCode 88

Added root continuity files and an API 35 synthetic uninstall and reinstall check. Validate the new candidate in Actions before counting either automated release gate. The fixture checks the encrypted storage path. It does not exercise a real document provider or a production upgrade.

## Verified baseline · v0.1.86-alpha · versionCode 87

Commit 380df63b2ced97a8dbabc3473e460ccbdd35fec1 passed [build](https://github.com/blas-llavero/itsecq/actions/runs/49141478474), [compatibility](https://github.com/blas-llavero/itsecq/actions/runs/49141478486) and [final beta evidence](https://github.com/blas-llavero/itsecq/actions/runs/49143207166). Debug APK SHA-256 was 96638a56da9b85df48e1058f4310a825619977d7bb30c4cfef7f2448c68e1807. Two of ten release gates verified for this baseline. No release approval.
