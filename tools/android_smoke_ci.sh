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
enter_stage(){
    stage="$1"
    note "stage=$stage elapsed=${SECONDS}s"
}
# Timeouts must fail the step and retain its last stage for diagnosis.
fixture_adb(){
    timeout -k 5s 45s "$adb" "$@"
}
cleanup(){
    status=$?
    trap - EXIT
    set +e
    printf 'stage=%s exit=%s\n' "$stage" "$status" | tee -a "$report"
    if [[ -n "$pid" ]]; then
        timeout -k 5s 10s "$adb" devices -l >> "$report" 2>&1
        free -m >> "$report" 2>&1
        if [[ -r /sys/fs/cgroup/memory.events ]]; then cat /sys/fs/cgroup/memory.events >> "$report"; fi
        if [[ "$status" != "0" ]]; then
            # Disposable synthetic test environment: retain only the last 100 lines
            # of emulator host diagnostics; do not dump guest application data.
            tail -n 100 "$bootlog" || true
        fi
        timeout -k 5s 10s "$adb" -s emulator-5554 emu kill >/dev/null 2>&1
        kill "$pid" >/dev/null 2>&1
        for _ in {1..10}; do
            kill -0 "$pid" 2>/dev/null || break
            sleep 1
        done
        kill -KILL "$pid" >/dev/null 2>&1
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
if [[ "$api" == "35" ]]; then
    enter_stage debug-apk-verification
    python3 -B tests/apk_test.py
    python3 -B tools/verify_apk.py app/build/outputs/apk/debug/app-debug.apk \
        --build-tools "$sdk/build-tools/35.0.0" --debug-fixture | tee -a "$report"
fi
enter_stage sdk-install
timeout -k 10s 600s "$manager" --sdk_root="$sdk" "platform-tools" "emulator" "$image"
enter_stage host-libraries
# The API 35 v0.1.58 runner failed before boot: qemu could not load libpulse.so.0.
# -no-audio disables guest audio but does not remove the host linker dependency.
# Ubuntu 24.04 hosted runners include unrelated vendor feeds. Use only the
# runner's Ubuntu sources for this dependency, preserving apt signature checks.
if ! dpkg-query -W -f='${Status}\n' libpulse0 2>/dev/null | grep -Fxq 'install ok installed'; then
    ubuntu_sources=/etc/apt/sources.list.d/ubuntu.sources
    [[ -s "$ubuntu_sources" ]] || { note "Ubuntu package sources unavailable"; exit 1; }
    apt_options=(-o "Dir::Etc::sourcelist=$ubuntu_sources" -o Dir::Etc::sourceparts=-
                 -o APT::Get::List-Cleanup=0 -o Acquire::Retries=2)
    sudo timeout -k 10s 300s apt-get "${apt_options[@]}" update -qq
    sudo timeout -k 10s 300s apt-get "${apt_options[@]}" install -y --no-install-recommends libpulse0
fi
qemu="$sdk/emulator/qemu/linux-x86_64/qemu-system-x86_64"
[[ -x "$qemu" ]] || { note "QEMU binary unavailable"; exit 1; }
ldd "$qemu" >> "$report" 2>&1
# Emulator packages can provide their own libraries via launcher search paths.
# Report missing entries, but let the real launcher decide if it can resolve them.
note "Host dependency diagnostics recorded"
enter_stage acceleration
timeout -k 5s 30s "$emu" -version >> "$report" 2>&1
timeout -k 5s 30s "$emu" -accel-check >> "$report" 2>&1
enter_stage avd-home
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
enter_stage avd-create
printf 'no\n' | timeout -k 5s 120s "$avd" create avd --force --name "$avd_name" --package "$image" --device pixel_2 \
    --path "$ANDROID_AVD_HOME/$avd_name.avd" 2>&1 | tee -a "$report"
enter_stage avd-manager-list
timeout -k 5s 60s "$avd" list avd 2>&1 | tee -a "$report"
enter_stage avd-file-check
[[ -f "$ANDROID_AVD_HOME/$avd_name.ini" && -f "$ANDROID_AVD_HOME/$avd_name.avd/config.ini" ]] || {
    note "AVD metadata missing from explicit home"; exit 1;
}
enter_stage emulator-avd-list
avds="$(timeout -k 5s 30s "$emu" -list-avds 2> >(tee -a "$report" >&2))"
note "Emulator AVD list:"
note "$avds"
if ! grep -Fxq "$avd_name" <<< "$avds"; then
    note "Emulator does not recognize the newly created AVD"; exit 1
fi
enter_stage adb-preflight
fixture_adb start-server
# Refuse to reuse any pre-existing device or emulator.
devices="$(fixture_adb devices)"
if printf '%s\n' "$devices" | grep -Eq '^[^[:space:]]+[[:space:]]+(device|offline|unauthorized|recovery|sideload|bootloader)'; then
    note "Unexpected pre-existing ADB device"; exit 1
fi
enter_stage emulator-launch
# Oreo's older system image needs fewer resources than recent Android.
memory=3072
if [[ "$api" == "26" ]]; then memory=2048; fi
note "Starting fresh emulator with software graphics and ${memory} MiB RAM"
free -m >> "$report"
"$emu" -avd "$avd_name" -port 5554 -no-window -no-audio -no-boot-anim -no-snapshot -wipe-data \
    -gpu swiftshader -memory "$memory" -cores 2 -accel on -camera-back none -camera-front none \
    -feature -Vulkan > "$bootlog" 2>&1 < /dev/null &
pid=$!
enter_stage adb-connect
deadline=$((SECONDS+600))
until [[ "$(timeout -k 5s 10s "$adb" -s emulator-5554 get-state 2>/dev/null || true)" == "device" ]]; do
    if ! kill -0 "$pid" 2>/dev/null; then note "Emulator exited before ADB connected"; exit 1; fi
    if (( SECONDS >= deadline )); then note "ADB connection timeout"; exit 1; fi
    sleep 5
done
note "ADB connected"
enter_stage system-boot
deadline=$((SECONDS+600))
until [[ "$(timeout -k 5s 10s "$adb" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" == "1" ]]; do
    if ! kill -0 "$pid" 2>/dev/null; then note "Emulator exited before boot"; exit 1; fi
    if (( SECONDS >= deadline )); then note "Android boot timeout"; exit 1; fi
    sleep 5
done
note "Android boot completed"
[[ "$(fixture_adb shell getprop ro.build.version.sdk | tr -d '\r')" == "$api" ]]
enter_stage package-manager-ready
# sys.boot_completed alone does not ensure every system service is ready.
deadline=$((SECONDS+120))
until timeout -k 5s 10s "$adb" shell pm path android | grep -q '^package:'; do
    if ! kill -0 "$pid" 2>/dev/null || (( SECONDS >= deadline )); then note "Package manager unavailable"; exit 1; fi
    sleep 5
done
enter_stage fixture-unlock
if [[ "$api" == "26" ]]; then
    fixture_adb shell input keyevent 82
else
    fixture_adb shell wm dismiss-keyguard
fi
enter_stage fixture-package-check
installed="$(fixture_adb shell pm list packages org.itsecq.android)"
if grep -q '^package:org.itsecq.android' <<< "$installed"; then
    note "Unexpected existing app"; exit 1
fi
enter_stage fixture-animations
fixture_adb shell settings put global window_animation_scale 0
fixture_adb shell settings put global transition_animation_scale 0
fixture_adb shell settings put global animator_duration_scale 0
enter_stage fixture-network
if [[ "$api" == "26" ]]; then
    # Oreo fixture compatibility: v0.1.61 failed on a protected broadcast
    # and v0.1.62 exited 137 on svc wifi. Neither failure reached app tests.
    # This profile is NOT an offline test. The app can refresh public feeds.
    # SmokeInstrumentation checks only synthetic local data; no target or AI action.
    note "API 26: network availability permitted for synthetic smoke checks"
    note "Offline/network-isolation validation not performed on API 26"
else
    enter_stage fixture-airplane
    if ! fixture_adb shell cmd connectivity airplane-mode enable; then
        fixture_adb shell settings put global airplane_mode_on 1
    fi
    enter_stage fixture-wifi
    fixture_adb shell svc wifi disable
    enter_stage fixture-mobile-data
    fixture_adb shell svc data disable
    enter_stage fixture-health
    [[ "$(fixture_adb shell settings get global airplane_mode_on | tr -d '\r')" == "1" ]]
fi
enter_stage fixture-health
[[ "$(fixture_adb shell getprop sys.boot_completed | tr -d '\r')" == "1" ]]
note "Fixture setup completed"
enter_stage apk-install
timeout -k 5s 120s "$adb" install app/build/outputs/apk/debug/app-debug.apk
timeout -k 5s 120s "$adb" install app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
if [[ "$api" == "35" ]]; then
    # Require the dedicated, freshly installed debug fixture. No payloads in logs.
    installation_phase(){
        local phase="$1" output
        shift
        enter_stage "installation-$phase"
        output="$(timeout -k 10s 120s "$adb" shell am instrument -w -r -e isolatedFixture true \
            -e installation "$phase" "$@" org.itsecq.android.test/org.itsecq.android.SmokeInstrumentation | tr -d '\r')"
        grep -Fxq "INSTRUMENTATION_RESULT: installation=$phase-pass" <<< "$output"
        grep -Fxq 'INSTRUMENTATION_CODE: -1' <<< "$output"
        if [[ "$phase" == export ]]; then
            portable="$(sed -n 's/^INSTRUMENTATION_RESULT: portable=//p' <<< "$output")"
            bound="$(sed -n 's/^INSTRUMENTATION_RESULT: bound=//p' <<< "$output")"
            for value in "$portable" "$bound"; do
                [[ "$value" =~ ^[A-Za-z0-9+/]+=*$ && ${#value} -lt 8192 ]]
            done
        fi
    }
    installation_phase export
    enter_stage fixture-reinstall
    fixture_adb uninstall org.itsecq.android.test
    fixture_adb uninstall org.itsecq.android
    timeout -k 5s 120s "$adb" install app/build/outputs/apk/debug/app-debug.apk
    timeout -k 5s 120s "$adb" install app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
    installation_phase import -e portable "$portable" -e bound "$bound"
    unset portable bound
    fixture_adb shell am force-stop org.itsecq.android
    installation_phase resume
    note "ITSECQ_REINSTALL_PASS"
fi
enter_stage instrumentation
timeout -k 10s 300s "$adb" shell am instrument -w -r -e isolatedFixture true \
    org.itsecq.android.test/org.itsecq.android.SmokeInstrumentation | tr -d '\r' | tee -a "$report"
grep -Fxq 'INSTRUMENTATION_RESULT: smoke=ITSECQ_SMOKE_PASS' "$report"
grep -Fxq 'INSTRUMENTATION_CODE: -1' "$report"
trial=app/build/outputs/apk/trial/app-trial.apk
if [[ "$api" == 35 && -f "$trial" ]]; then
    enter_stage side-by-side
    timeout -k 5s 120s "$adb" install "$trial"
    trial_id="$("$sdk/build-tools/35.0.0/aapt" dump badging "$trial" | sed -n "s/^package: name='\([^']*\)'.*/\1/p")"
    [[ "$trial_id" =~ ^org\.itsecq\.android\.trial\.v[0-9]+$ ]]
    fixture_adb shell pm path org.itsecq.android | grep '^package:'
    fixture_adb shell am start -W -n "$trial_id/org.itsecq.android.MainActivity" | tr -d '\r' | grep -Fx 'Status: ok'
    sleep 3
    fixture_adb shell pidof "$trial_id"
    note "ITSECQ_SIDE_BY_SIDE_PASS"
fi
enter_stage passed
note "Smoke validation passed"
