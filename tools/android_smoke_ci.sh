#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
set -euo pipefail
sdk="$ANDROID_HOME"
adb="$sdk/platform-tools/adb"
emu="$sdk/emulator/emulator"
mkdir -p build/reports/emulator
report=build/reports/emulator/smoke-api35.txt
echo "Android API 35 isolated smoke run" > "$report"
# Disposable GitHub-hosted runner only. Never run this script against a physical device.
[[ "$GITHUB_ACTIONS" == "true" ]] || { echo "CI runner required"; exit 1; }
[[ -c /dev/kvm ]] || { echo "KVM unavailable" >> "$report"; exit 1; }
sudo setfacl -m "u:$(id -un):rw" /dev/kvm
manager="$(find "$sdk/cmdline-tools" -type f -name sdkmanager -print -quit)"
[[ -n "$manager" ]]
avd="$(dirname "$manager")/avdmanager"
image="system-images;android-35;google_apis;x86_64"
"$manager" --sdk_root="$sdk" "platform-tools" "emulator" "$image"
printf 'no\n' | "$avd" create avd --force --name itsecq-ci-api35 --package "$image"
"$adb" start-server
export ANDROID_SERIAL=emulator-5554
"$emu" -avd itsecq-ci-api35 -port 5554 -no-window -no-audio -no-boot-anim -no-snapshot -wipe-data -gpu swiftshader_indirect -memory 2048 -cores 2 -accel on > "$RUNNER_TEMP/itsecq-emulator.log" 2>&1 &
pid=$!
cleanup(){
    "$adb" -s emulator-5554 emu kill >/dev/null 2>&1 || true
    kill "$pid" >/dev/null 2>&1 || true
}
trap cleanup EXIT
timeout 300 "$adb" wait-for-device
deadline=$((SECONDS+300))
until [[ "$("$adb" shell getprop sys.boot_completed | tr -d '\r')" == "1" ]]; do
    if (( SECONDS >= deadline )); then echo "Boot timeout" >> "$report"; exit 1; fi
    sleep 5
done
[[ "$("$adb" shell getprop ro.build.version.sdk | tr -d '\r')" == "35" ]]
"$adb" shell wm dismiss-keyguard
"$adb" shell settings put global window_animation_scale 0
"$adb" shell settings put global transition_animation_scale 0
"$adb" shell settings put global animator_duration_scale 0
# No target or AI checks; normal app launch includes public feed refresh.
"$adb" shell cmd connectivity airplane-mode enable
"$adb" shell svc wifi disable
"$adb" shell svc data disable
"$adb" install app/build/outputs/apk/debug/app-debug.apk
"$adb" install app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
timeout 300 "$adb" shell am instrument -w -r -e isolatedFixture true \
    org.itsecq.android.test/org.itsecq.android.SmokeInstrumentation | tr -d '\r' | tee -a "$report"
grep -Fxq 'INSTRUMENTATION_RESULT: smoke=ITSECQ_SMOKE_PASS' "$report"
grep -Fxq 'INSTRUMENTATION_CODE: -1' "$report"
