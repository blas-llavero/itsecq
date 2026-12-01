# ITSECQ — IT Security Quality

Open-source Android cybersecurity assessment tool for data engineering companies and authorized web domains. ITSECQ helps document data-security controls and observations; it does not certify security or automatically repair incidents.

**APK download (test builds):** [GitHub Actions](https://github.com/blas-llavero/itsecq/actions) — open a successful Android alpha build and download the `itsecq-debug` artifact (ZIP containing the APK and SHA-256 checksum; expires after three days). [GitHub Releases](https://github.com/blas-llavero/itsecq/releases) — no stable release yet.  
**Local build output:** `app/build/outputs/apk/debug/app-debug.apk`.

## Download and install on Android

1. Download a verified APK from Releases when available, or build it using the instructions at the end of this file.
2. Copy the APK to your Android device, or download it directly. Open it in Android Files. Temporarily allow installation from that source if prompted; keep Play Protect enabled.
3. Review the installation prompt, install, revoke the temporary permission, and open ITSECQ from the app launcher. Android 8.0 or later is required. Debug builds are for testing, not production.

## How to use

1. Enter the company and authorized hostname (e.g. `example.com`, not a URL).
2. Confirm you have permission to check that exact domain. Changing the domain resets authorization and discards stale results.
3. Tap **Check HTTPS and headers**. ITSECQ sends a single HTTPS HEAD request with system certificate validation, no redirect following and timeouts. It reports HTTP status and observations for six security headers. Missing headers or a failed request are not proof of vulnerability.
4. Document the authorized enterprise scope and the 12 IT asset categories, then review the 30 manual security controls across enterprise IT and data engineering. Unknown assets remain unknown; absent requires confirmation. Select Not assessed, Pass, Partial, Fail or Not applicable and add non-secret evidence notes. Counts are not a compliance score. Coverage counts controls with a declared applicable status and a non-empty evidence note, not independently verified controls. See [enterprise audit roadmap](docs/ENTERPRISE_AUDIT.md).
5. Tap **Share report**, review the disclosure warning, and choose a trusted recipient or local destination. Never enter client records, credentials or secrets.
6. Open **Settings → Language**, select a language and tap **Apply**. Tap **Help** for localized text instructions. The local video selector is implemented, but no media is bundled pending owner approval.

## Individual assets and remediation

Confirm the company and authorized scope, then use **Manage assets** to add up to 100 asset records (identifier, category, product, version, responsible role and business criticality). Imported findings can be manually linked to a record; exact identifier matches are preselected for review, not automatically confirmed. Record a corrective action, owner, target date, progress and retest note. Closing requires the auditor's confirmed finding and a retest note, not independent technical verification. Records and remediation are included in the text report for the matching authorized scope. All records remain in memory; no discovery, advisory lookup or network test is added in this release.

## Technical evidence and findings

Confirm company and scope authorization, then choose **Import JSON / SARIF**. Import a sanitized UTF-8 ITSECQ JSON v1 or SARIF 2.1.0 report (up to 256 KiB and 100 findings). Review the preview and explicitly replace the current imported report. Review findings, assign auditor priority and mark review status separately; imported severity is not confirmation. SARIF diagnostic levels are not security severities. Findings are sorted by auditor priority and included in the text report only for the matching authorized scope. Import is offline; data is not sent to ChatGPT. See [format and limitations](docs/EVIDENCE_IMPORT.md).

## ChatGPT (experimental)
Open **Settings → ChatGPT settings → Continue with ChatGPT**. Authorize the app in the system browser and return to ITSECQ. Eligible requests use the account's ChatGPT plan or credits; no API key or separate paid API is required by this integration. The model dropdown is populated from the account catalog on entry when connected; **Refresh models** reloads it. Sign-in, sign-out and usage are direct buttons. Authorization uses a loopback listener that ignores unrelated requests, retains a pending issued client ID for a retry within the same client instance, and reports sanitized error categories. Real account/device tests remain pending. Automatic selection chooses the highest numeric general GPT family version in the visible catalog (server order for ties); manual selection is saved locally. Sign-out attempts revocation and retains the account registration. This alpha supports one registration per installation; Android browser callback and real-account interoperability remain untested. Tokens are stored encrypted with Android Keystore. **Draft all audit controls with ChatGPT** sends only generic titles and language after confirmation and displays a reviewable draft; it does not fill evidence or mark controls passed. No company/domain/customer data is sent. See [official OSS flow](https://developers.openai.com/siwc/token-sharing-open-source).

## Languages

English (default), Catalan, Spanish, French, German, Portuguese, Italian, Simplified Chinese, Hindi and Arabic. Open **Settings** to choose directly one of the ten languages or **System default (automatic)**. The choice is saved locally and applies to the interface and Help video. Automatic mode selects a supported device language, or English if none is supported. If the selected video is unavailable, localized text help is shown instead; a different-language video is not played silently. Translation and accessibility testing on devices remain pending.

## Status, privacy and scope

Initial v0.1.6-alpha; no telemetry, separate paid API keys, exploitation or automatic remediation. No production audit certification or incident recovery guarantee. No persistent audit database: worksheet data is held in memory across configuration changes and is lost if the process is killed. Language changes retain manual notes and statuses; repeat any previous HTTPS observation to obtain localized output. Export before leaving if needed. Screenshots are restricted with Android FLAG_SECURE. Sharing transfers data to the selected app; it is not an encrypted evidence vault. No credentials or real customer records should be entered. Build and device tests are pending. See [test plan](docs/TEST_PLAN.md) and [security guidance](SECURITY.md).

## Media approval

No video, image, audio or voice model may be uploaded to GitHub (including branches, releases and artifacts) or bundled until the owner explicitly approves the exact files and their licenses. Produce the English master first; prepare nine localized clips, each no longer than 30 seconds, with natural narration, captions and accessible audio descriptions. Use original openly licensed assets and verified voice-model licenses. See [media plan](docs/MEDIA_PLAN.md).

## License

Apache-2.0; see [LICENSE](LICENSE). No audiovisual assets are included.

## Build from source

Install JDK 17, Gradle 8.9, Android SDK Platform 35 and Build Tools 35.0.0. Android Gradle Plugin 8.7.3 is resolved by Gradle. No Gradle wrapper is bundled.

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
