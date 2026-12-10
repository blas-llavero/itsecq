#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
set -euo pipefail
api="${1:-35}"
case "$api" in
    26|29|30|35) ;;
    *) echo "Unsupported Android API"; exit 2 ;;
esac
sdk="$ANDROID_HOME"
adb="$sdk/platform-tools/adb"
emu="$sdk/emulator/emulator"
mkdir -p build/reports/emulator
report="build/reports/emulator/smoke-api$api.txt"
echo "Android API $api isolated smoke run" > "$report"
# Disposable GitHub-hosted runner only. Never run this script against a physical device.
[[ "$GITHUB_ACTIONS" == "true" ]] || { echo "CI runner required"; exit 1; }
[[ -c /dev/kvm ]] || { echo "KVM unavailable" >> "$report"; exit 1; }
sudo setfacl -m "u:$(id -un):rw" /dev/kvm
manager="$(find "$sdk/cmdline-tools" -type f -name sdkmanager -print -quit)"
[[ -n "$manager" ]]
avd="$(dirname "$manager")/avdmanager"
image="system-images;android-$api;google_apis;x86_64"
avd_name="itsecq-ci-api$api"
"$manager" --sdk_root="$sdk" "platform-tools" "emulator" "$image"
printf 'no\n' | "$avd" create avd --force --name "$avd_name" --package "$image"
"$adb" start-server
export ANDROID_SERIAL=emulator-5554
"$emu" -avd "$avd_name" -port 5554 -no-window -no-audio -no-boot-anim -no-snapshot -wipe-data -gpu swiftshader_indirect -memory 2048 -cores 2 -accel on > "$RUNNER_TEMP/itsecq-emulator.log" 2>&1 &
pid=$!
cleanup(){
    "$adb" -s emulator-5554 emu kill >/dev/null 2>&1 || true
    kill "$pid" >/dev/null 2>&1 || true
}
trap cleanup EXIT
timeout 300 "$adb" wait-for-device
deadline=$((SECONDS+300))
until [[ "$("$adb" shell getprop sys.boot_completed | tr -d '\r')" == "1" ]]; do
    if ! kill -0 "$pid" 2>/dev/null; then echo "Emulator exited before boot" >> "$report"; exit 1; fi
    if (( SECONDS >= deadline )); then echo "Boot timeout" >> "$report"; exit 1; fi
    sleep 5
done
[[ "$("$adb" shell getprop ro.build.version.sdk | tr -d '\r')" == "$api" ]]
"$adb" shell wm dismiss-keyguard
# Confirm both packages are fresh; installation is never performed on a physical device.
if "$adb" shell pm path org.itsecq.android | grep -q "^package:"; then
    echo "Unexpected existing app" >> "$report"; exit 1
fi
"$adb" shell settings put global window_animation_scale 0
"$adb" shell settings put global transition_animation_scale 0
"$adb" shell settings put global animator_duration_scale 0
# No target or AI checks; normal app launch includes public feed refresh.
if ! "$adb" shell cmd connectivity airplane-mode enable; then
    # Older Android releases may not implement the connectivity shell command.
    "$adb" shell settings put global airplane_mode_on 1
fi
"$adb" shell svc wifi disable
"$adb" shell svc data disable
"$adb" install app/build/outputs/apk/debug/app-debug.apk
"$adb" install app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
timeout 300 "$adb" shell am instrument -w -r -e isolatedFixture true \
    org.itsecq.android.test/org.itsecq.android.SmokeInstrumentation | tr -d '\r' | tee -a "$report"
grep -Fxq 'INSTRUMENTATION_RESULT: smoke=ITSECQ_SMOKE_PASS' "$report"
grep -Fxq 'INSTRUMENTATION_CODE: -1' "$report"
