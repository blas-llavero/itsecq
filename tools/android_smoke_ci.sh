#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
set -euo pipefail
api="$1"
case "$api" in
    26|29|30|35) ;;
    *) echo "Unsupported Android API"; exit 2 ;;
esac
sdk="$ANDROID_HOME"
adb="$sdk/platform-tools/adb"
emu="$sdk/emulator/emulator"
mkdir -p build/reports/emulator
report="build/reports/emulator/smoke-api$api.txt"
bootlog="build/reports/emulator/emulator-api$api.txt"
stage=preflight
pid=""
printf 'Android API %s isolated smoke run\n' "$api" > "$report"
# This runner is destructive to its disposable AVD only. Never run on a personal host.
[[ "$GITHUB_ACTIONS" == "true" && "$RUNNER_ENVIRONMENT" == "github-hosted" ]] || { echo "GitHub-hosted CI required"; exit 1; }
export ANDROID_SERIAL=emulator-5554
note(){ printf '%s\n' "$*" | tee -a "$report"; }
cleanup(){
    status=$?
    trap - EXIT
    set +e
    printf 'stage=%s exit=%s\n' "$stage" "$status" | tee -a "$report"
    if [[ -n "$pid" ]]; then
        timeout 10 "$adb" devices -l >> "$report" 2>&1
        free -m >> "$report" 2>&1
        if [[ -r /sys/fs/cgroup/memory.events ]]; then cat /sys/fs/cgroup/memory.events >> "$report"; fi
        if [[ "$status" != "0" ]]; then
            # Disposable synthetic test environment: retain only the last 100 lines
            # of emulator host diagnostics; do not dump guest application data.
            tail -n 100 "$bootlog" || true
        fi
        timeout 10 "$adb" -s emulator-5554 emu kill >/dev/null 2>&1
        kill "$pid" >/dev/null 2>&1
        wait "$pid" >/dev/null 2>&1
    fi
    exit "$status"
}
trap cleanup EXIT
[[ -c /dev/kvm ]] || { note "KVM device unavailable"; exit 1; }
sudo setfacl -m "u:$(id -un):rw" /dev/kvm
[[ -r /dev/kvm && -w /dev/kvm ]] || { note "KVM access denied"; exit 1; }
manager="$(find "$sdk/cmdline-tools" -type f -name sdkmanager -print -quit)"
[[ -n "$manager" ]]
avd="$(dirname "$manager")/avdmanager"
image="system-images;android-$api;google_apis;x86_64"
avd_name="itsecq-ci-api$api"
stage=sdk-install
"$manager" --sdk_root="$sdk" "platform-tools" "emulator" "$image"
stage=host-libraries
# The API 35 v0.1.58 runner failed before boot: qemu could not load libpulse.so.0.
# -no-audio disables guest audio but does not remove the host linker dependency.
sudo apt-get update -qq
sudo apt-get install -y --no-install-recommends libpulse0
qemu="$sdk/emulator/qemu/linux-x86_64/qemu-system-x86_64"
[[ -x "$qemu" ]] || { note "QEMU binary unavailable"; exit 1; }
ldd "$qemu" >> "$report" 2>&1
# Emulator packages can provide their own libraries via launcher search paths.
# Report missing entries, but let the real launcher decide if it can resolve them.
note "Host dependency diagnostics recorded"
stage=acceleration
"$emu" -version >> "$report" 2>&1
"$emu" -accel-check >> "$report" 2>&1
stage=avd-home
# Ubuntu 24.04 runners can resolve Android user data differently in the Java
# avdmanager and the native emulator. Use a single private, disposable home.
unset XDG_CONFIG_HOME ANDROID_SDK_HOME
export ANDROID_USER_HOME="$(mktemp -d "$RUNNER_TEMP/itsecq-android-api$api.XXXXXX")"
export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
chmod 700 "$ANDROID_USER_HOME" "$ANDROID_AVD_HOME"
note "ANDROID_USER_HOME=$ANDROID_USER_HOME"
note "ANDROID_AVD_HOME=$ANDROID_AVD_HOME"
stage=avd-create
printf 'no\n' | "$avd" create avd --force --name "$avd_name" --package "$image" --device pixel_2 \
    --path "$ANDROID_AVD_HOME/$avd_name.avd" 2>&1 | tee -a "$report"
stage=avd-manager-list
"$avd" list avd 2>&1 | tee -a "$report"
stage=avd-file-check
[[ -f "$ANDROID_AVD_HOME/$avd_name.ini" && -f "$ANDROID_AVD_HOME/$avd_name.avd/config.ini" ]] || {
    note "AVD metadata missing from explicit home"; exit 1;
}
stage=emulator-avd-list
avds="$("$emu" -list-avds 2> >(tee -a "$report" >&2))"
note "Emulator AVD list:"
note "$avds"
if ! grep -Fxq "$avd_name" <<< "$avds"; then
    note "Emulator does not recognize the newly created AVD"; exit 1
fi
stage=adb-preflight
"$adb" start-server
# Refuse to reuse any pre-existing device or emulator.
if "$adb" devices | grep -Eq '^[^[:space:]]+[[:space:]]+(device|offline|unauthorized|recovery|sideload|bootloader)'; then
    note "Unexpected pre-existing ADB device"; exit 1
fi
stage=emulator-launch
# Oreo's older system image needs fewer resources than recent Android.
memory=3072
if [[ "$api" == "26" ]]; then memory=2048; fi
note "Starting fresh emulator with software graphics and ${memory} MiB RAM"
free -m >> "$report"
"$emu" -avd "$avd_name" -port 5554 -no-window -no-audio -no-boot-anim -no-snapshot -wipe-data \
    -gpu swiftshader -memory "$memory" -cores 2 -accel on -camera-back none -camera-front none \
    -feature -Vulkan > "$bootlog" 2>&1 < /dev/null &
pid=$!
stage=adb-connect
deadline=$((SECONDS+600))
until [[ "$(timeout 10 "$adb" -s emulator-5554 get-state 2>/dev/null || true)" == "device" ]]; do
    if ! kill -0 "$pid" 2>/dev/null; then note "Emulator exited before ADB connected"; exit 1; fi
    if (( SECONDS >= deadline )); then note "ADB connection timeout"; exit 1; fi
    sleep 5
done
note "ADB connected"
stage=system-boot
deadline=$((SECONDS+600))
until [[ "$(timeout 10 "$adb" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" == "1" ]]; do
    if ! kill -0 "$pid" 2>/dev/null; then note "Emulator exited before boot"; exit 1; fi
    if (( SECONDS >= deadline )); then note "Android boot timeout"; exit 1; fi
    sleep 5
done
note "Android boot completed"
[[ "$("$adb" shell getprop ro.build.version.sdk | tr -d '\r')" == "$api" ]]
stage=package-manager-ready
# sys.boot_completed alone does not ensure every system service is ready.
deadline=$((SECONDS+120))
until timeout 10 "$adb" shell pm path android | grep -q '^package:'; do
    if ! kill -0 "$pid" 2>/dev/null || (( SECONDS >= deadline )); then note "Package manager unavailable"; exit 1; fi
    sleep 5
done
stage=fixture-unlock
if [[ "$api" == "26" ]]; then
    "$adb" shell input keyevent 82
else
    "$adb" shell wm dismiss-keyguard
fi
stage=fixture-package-check
installed="$("$adb" shell pm list packages org.itsecq.android)"
if grep -q '^package:org.itsecq.android' <<< "$installed"; then
    note "Unexpected existing app"; exit 1
fi
stage=fixture-animations
"$adb" shell settings put global window_animation_scale 0
"$adb" shell settings put global transition_animation_scale 0
"$adb" shell settings put global animator_duration_scale 0
stage=fixture-airplane
if [[ "$api" == "26" ]]; then
    # Oreo denies the protected AIRPLANE_MODE broadcast to the shell UID.
    # Do not fake the airplane setting or elevate privileges. Disable the
    # individual radios below, using the existing disposable fixture only.
    note "API 26: airplane-mode command unsupported; disable Wi-Fi and mobile data instead"
elif ! "$adb" shell cmd connectivity airplane-mode enable; then
    "$adb" shell settings put global airplane_mode_on 1
fi
stage=fixture-wifi
"$adb" shell svc wifi disable
stage=fixture-mobile-data
"$adb" shell svc data disable
stage=fixture-health
if [[ "$api" != "26" ]]; then
    [[ "$("$adb" shell settings get global airplane_mode_on | tr -d '\r')" == "1" ]]
else
    # Record actual settings for diagnosis, without claiming verified isolation.
    note "API 26 wifi_on=$("$adb" shell settings get global wifi_on | tr -d '\r')"
    note "API 26 mobile_data=$("$adb" shell settings get global mobile_data | tr -d '\r')"
fi
[[ "$("$adb" shell getprop sys.boot_completed | tr -d '\r')" == "1" ]]
note "Fixture setup completed"
stage=apk-install
"$adb" install app/build/outputs/apk/debug/app-debug.apk
"$adb" install app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
stage=instrumentation
timeout 300 "$adb" shell am instrument -w -r -e isolatedFixture true \
    org.itsecq.android.test/org.itsecq.android.SmokeInstrumentation | tr -d '\r' | tee -a "$report"
grep -Fxq 'INSTRUMENTATION_RESULT: smoke=ITSECQ_SMOKE_PASS' "$report"
grep -Fxq 'INSTRUMENTATION_CODE: -1' "$report"
stage=passed
note "Smoke validation passed"
