# ITSECQ — IT Security Quality

Open-source Android cybersecurity assessment tool for data engineering companies and authorized web domains. ITSECQ helps document data-security controls and observations; it does not certify security or automatically repair incidents.

**APK download:** [GitHub Releases](https://github.com/blas-llavero/itsecq/releases) (no release yet).  
**Local build output:** `app/build/outputs/apk/debug/app-debug.apk`.

## Download and install on Android

1. Download a verified APK from Releases when available, or build it using the instructions at the end of this file.
2. Open the APK in Android Files. Temporarily allow installation from that source if prompted; keep Play Protect enabled.
3. Install, revoke the temporary permission, and open ITSECQ. Android 8.0 or later is required.

## How to use

Enter the company and authorized hostname, confirm authorization, run the HTTPS observation, review manual security controls, and share the report only with authorized recipients. Never enter client records, credentials or secrets. Help is text-only until media approval.

## Languages

English (default), Catalan, Spanish, French, German, Portuguese, Italian, Simplified Chinese, Hindi and Arabic. Android selects the device language; unsupported languages fall back to English.

## Status and scope

Initial alpha; not a production audit or incident recovery tool. No telemetry, paid APIs, exploitation or automatic remediation. Build and device tests are pending.

## Media approval

No video, image, audio or voice model may be uploaded to GitHub (including branches, releases and artifacts) or bundled until the owner explicitly approves the exact files and their licenses. Produce the English master first; prepare nine localized clips, each no longer than 30 seconds, with natural narration, captions and accessible audio descriptions. Use original openly licensed assets and verified voice-model licenses.

## Build from source

Install JDK 17, Gradle 8.9, Android SDK Platform 35 and Build Tools 35.0.0. Set ANDROID_HOME and run `gradle :app:assembleDebug` from the repository root after the Android source is added. No APK has been published yet.
