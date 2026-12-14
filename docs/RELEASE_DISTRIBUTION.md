# Release distribution and signing procedure

Status: preparation only, 2026-12-12. This document does not authorize or announce a release. ITSECQ remains alpha. No signing key has been generated or transferred by this change.

## 1. Release candidate identity

Use one approved source commit for the release, automated evidence and manual acceptance record. Record the full commit SHA, versionName, monotonically increasing versionCode, build tool versions, Android minimum/target SDK, workflow run IDs and attempt numbers. Current application ID: org.itsecq.android; minimum API 26; target and compile API 35. Baseline toolchain: Java 17, Gradle 8.13, AGP 8.13.2. Verify these against the candidate rather than relying on this baseline.

Before signing, require the automated beta evidence check to pass for that exact commit, review the security reports and resolve blocking defects. Complete the physical device, offline, lifecycle, provider, authorization and independent security review requirements in RELEASE_READINESS.md and TEST_PLAN.md. Record the actual evidence; an unchecked or unavailable result remains pending. Use RELEASE_RECORD.md as a template. Changing source or version metadata creates a new candidate requiring renewed evidence.

## 2. Signing identity and custody

For direct distribution through GitHub Releases, plan a dedicated release signing identity held by the maintainer, separate from ephemeral CI debug keys. Keep the private key and password outside the repository, chat, shared folders and build logs. Use an encrypted offline backup under separate access controls, and record the public signing certificate SHA-256 fingerprint. The owner must decide who holds the key and whether a future store's signing model is compatible. Do not generate a disposable key for public releases. Do not upload a key to CI or enable automated signing without explicit owner approval.

Android normally requires the signing identity of an update to match the existing installation. Current test APKs use debug signing and may not update in place. Do not uninstall an existing installation merely to resolve a signature conflict: first save the current worksheet and export password-encrypted portable backups, retain the password separately and confirm that the recovery plan works. Device-bound .enc copies are not a substitute for portable backups: uninstalling or losing the original Keystore key can render them unreadable. See PORTABLE_BACKUP.md and FULL_BACKUP.md.

## 3. Build and verify locally (future maintainer procedure)

These commands are a documented Linux/macOS shell example, not commands executed in this change. Adapt the SDK path for the workstation. Use the approved clean checkout, the pinned toolchain and a trusted SDK installation. Run the required candidate checks before distribution.

```bash
gradle --no-daemon :app:assembleRelease
BT="$ANDROID_HOME/build-tools/35.0.0"
mkdir -p dist
"$BT/zipalign" -f -v 4 app/build/outputs/apk/release/app-release-unsigned.apk dist/itsecq-release-aligned.apk
"$BT/apksigner" sign --ks /secure/path/itsecq-release.p12 --ks-type PKCS12 --ks-key-alias itsecq-release --out dist/itsecq-release.apk dist/itsecq-release-aligned.apk
"$BT/apksigner" verify --verbose --print-certs --min-sdk-version 26 dist/itsecq-release.apk
"$BT/zipalign" -c -v 4 dist/itsecq-release.apk
"$BT/aapt" dump badging dist/itsecq-release.apk
```

The example assumes an existing owner-controlled keystore and unsigned release output. Confirm both paths before use. Let apksigner prompt securely; never pass passwords on the command line. Verify the public certificate fingerprint against the separately recorded trusted fingerprint, package name, version and supported SDKs. The signed artifact must be the one used for final installation and upgrade acceptance; debug smoke tests do not establish release APK acceptance. If any check fails, stop. Do not change the APK after signing.

Rename only the verified final APK to a versioned name (for example itsecq-v0.9.0-beta.apk when that version is actually approved). Generate a checksum for that exact final file. From its directory, use sha256sum on Linux or shasum -a 256 on macOS, with the versioned filename. A checksum checks bytes; it does not independently establish publisher identity.

## 4. Distribution contents

After approval, publish a versioned tag pointing to the exact candidate commit and a GitHub Release marked prerelease for beta/RC. Attach the verified signed APK, its SHA-256 checksum and release notes; link to the corresponding source, licenses, privacy/data-handling notice, security policy and public certificate fingerprint. Keep the source code available under its existing license. Do not attach raw client data, signing keys, debug APKs, or unapproved brand/media assets. Do not claim reproducible builds, security certification or F-Droid/Play Store availability unless separately verified. A release must have a clear supported installation/upgrade path and known limitations.

## 5. Incident and update policy

If a release is found defective, mark the release notes clearly, communicate privately through SECURITY.md as appropriate, and prepare a corrected higher versionCode signed with the approved identity. Do not silently replace an already published APK under the same version. Review new advisories and maintain source and artifact provenance. Key compromise or loss needs a separate owner-led response; do not promise recovery of direct-distribution signing keys. No release signing or publishing is automated by this document.

Official references: https://developer.android.com/build/building-cmdline ; https://developer.android.com/tools/apksigner ; https://developer.android.com/studio/publish/app-signing .

## 6. Read-only package verification

From the exact candidate checkout with trusted Android SDK Build Tools 35.0.0, use the public certificate SHA-256 independently recorded by the owner. Never copy a digest from an unverified download to establish trust.

```bash
python3 -B tools/verify_apk.py dist/itsecq-release.apk \
  --build-tools "$ANDROID_HOME/build-tools/35.0.0" \
  --certificate-sha256 "$TRUSTED_PUBLIC_CERTIFICATE_SHA256"
```

Optionally supply `--expected-apk-sha256` with the independently recorded 64-character digest of the final APK (not the enclosing ZIP). A mismatch or malformed digest fails verification before any success output. The verifier calls apksigner, zipalign and aapt, checks the application identity, version, minimum and target SDK, build type, single signer and unchanged bytes. Save the resulting checksum and public certificate digest in the acceptance record. No private key or password is needed. A matching certificate cannot establish source provenance, legal clearance, quality or owner approval. Multi-signer packages require separate review. The CI-only debug-fixture mode records a digest without authenticating a release publisher. Never substitute it for the owner check.
