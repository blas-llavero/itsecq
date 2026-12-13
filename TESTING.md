# Test and evidence guide

Run from the repository root with Python 3.11+ for Julia fixtures. Use JDK 17, Gradle 8.13 and Android platform and build tools 35 for Android development.

```sh
set -e
for test in tests/*.py; do python3 -B "$test"; done
python3 -B tools/security_checks.py static --report build/reports/security/static.json
bash -n tools/android_smoke_ci.sh
git diff --check
gradle --no-daemon :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest
```

[Main CI](.github/workflows/android.yml) also runs isolated Java fixtures, dependency inventory and merged-manifest checks. [Compatibility CI](.github/workflows/android-compatibility.yml) runs API 26, 29 and 30. Main runs API 35. Never invoke the destructive smoke runner on a personal host. It requires a newly created GitHub-hosted AVD and synthetic data.

For API 35 verify the separate reinstall marker and the standard smoke pass. The synthetic fixture transfers only encrypted test material, uninstalls the disposable app, reinstalls the same debug build, rejects its old device-bound archive and recovers two portable records. It stages an interrupted commit, force-stops the fixture and checks recovery in another process. This does not test signing migration or the Android file picker.

Check [automated evidence](docs/BETA_EVIDENCE.md) after both runs. Inspect CANDIDATE_SHA in the successful job log. A workflow_run can be listed under a newer branch tip. Compare the downloaded debug APK hash with the accompanying checksum. Keep production signing separate. Never attach credentials, customer records or raw device logs.

For device acceptance use [test plan](docs/TEST_PLAN.md), [release record](docs/RELEASE_RECORD.md) and [distribution procedure](docs/RELEASE_DISTRIBUTION.md). Record device, API, build, expected behavior, observed result and remaining limitations for each check.

## Network and provider checks

On a device with no default network, the activity test presses refresh and checks the localized offline text and absence of an active refresh indicator. Look for offline=no-default-network-pass. A network-present result is not offline evidence. No traffic capture is performed. Test captive portals, DNS failure, return to foreground and reconnect on real devices separately.

VerifiedDocumentTest uses synthetic streams for short reads, extra bytes, differing content, null streams, zero progress, close failure, provider revocation and cancellation. The Android picker, remote provider behavior and system grant lifetime still require device verification.

On API 35, DocumentProviderFixture uses one private cache file and an unregistered in-process provider. It verifies exact readback, truncation rejection, revoked read access and a successful retry. Look for `provider=verified-truncated-revoked-retry-pass`. It does not simulate the system picker, persisted URI grants, remote synchronization or device storage failure.

FeedRefreshPolicyTest checks offline startup, manual retry suppression while offline, one reconnect retry, 60-second coalescing, a reconnect that completes in the background and exclusion while an audit is active. It is a deterministic state test and does not prove Android callback delivery or remote-source availability.

## Activity and package verification

The recreation scenario modifies a synthetic scope, checks both consent flags were cleared, switches from English/manual to Catalan/automatic and recreates the activity. It checks Unicode text, selected mode, secure window and consent flags without starting an audit. Real display rotation, keyboard and accessibility service tests remain separate.

The API 35 runner calls tests/apk_test.py and inspects the actual debug APK before emulator setup. Compare apkSha256 in the report to the downloaded artifact. This validates debug packaging only. See [owner verification](docs/RELEASE_DISTRIBUTION.md#6-read-only-package-verification).
