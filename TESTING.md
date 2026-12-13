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
