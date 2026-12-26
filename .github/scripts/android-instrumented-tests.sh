#!/usr/bin/env bash
# Instrumented-test driver for .github/workflows/instrumentation.yml.
#
# WHY THIS FILE EXISTS — measured, not guessed. Run 51607370418 and run 51610154352
# both aborted right after the priority run, even though the workflow guarded it with
# `set +e` / `PRIORITY_EXIT=$?` / `set -e`. The job log shows why:
#
#   [command]/usr/bin/sh -c echo "priority run exit=$PRIORITY_EXIT"
#   priority run exit=
#
# Every line of the emulator action's `script:` is executed as its own `/usr/bin/sh -c`
# process. Shell variables therefore do not survive from one line to the next, `set +e`
# on a line of its own changes nothing, and a failing line ends the script under the
# runner's own errexit. So the guard was never in effect: the full suite never ran, and
# `priority-exit.txt` / `full-exit.txt` were never written.
#
# One process, one script: here the guards and the rc records are actually in scope.
# A failure is still not swallowed — the last thing this script does is hand the rc back
# to the workflow, and the "Verify tests actually executed and passed" step fails the job
# on a missing/non-zero rc or on any <failure> in the XML.
set -uo pipefail

EVIDENCE=_evidence
mkdir -p "$EVIDENCE/sheets"

adb wait-for-device
adb shell 'while [ -z "$(getprop sys.boot_completed)" ]; do sleep 2; done'
adb shell input keyevent 82 || true

echo "=== emulator ==="
adb shell getprop ro.build.version.sdk
adb shell getprop ro.product.cpu.abi
adb shell wm size
adb shell wm density

echo "=== device state ==="
adb devices -l > "$EVIDENCE/devices.txt" 2>&1 || true
adb shell getprop > "$EVIDENCE/getprop.txt" 2>&1 || true
adb shell wm size > "$EVIDENCE/wm-size.txt" 2>&1 || true
adb shell wm density > "$EVIDENCE/wm-density.txt" 2>&1 || true
adb shell dumpsys window > "$EVIDENCE/window.txt" 2>&1 || true
adb logcat -d -v threadtime > "$EVIDENCE/logcat-before.txt" 2>&1 || true

# The runner's screen must not sleep mid-suite: a blank display stops the frame loop
# the Compose tests wait on.
adb shell svc power stayon true 2>/dev/null || true
adb shell settings put global window_animation_scale 0 2>/dev/null || true
adb shell settings put global transition_animation_scale 0 2>/dev/null || true
adb shell settings put global animator_duration_scale 0 2>/dev/null || true

echo "=== targeted repeat: QWF-01 ==="
# QWF-01 is the one acceptance test that failed on a wait-mechanism mismatch (run 51638198501).
# A single green run cannot tell a fixed wait from a lucky one, so the class is repeated in
# separate instrumentation processes: every iteration reinstalls the APK and starts a fresh
# runner, which is the isolated state the repeat is meant to prove.
# Start from a clean install state. A previous workflow step or restored emulator can leave a
# same-package APK signed by another key; Android then returns INSTALL_FAILED_UPDATE_INCOMPATIBLE
# before the first repeat starts. Uninstall both packages so each iteration tests only this build.
echo "Removing any pre-existing target and test APKs before QWF repeats"
adb uninstall "$APP_ID" >/dev/null 2>&1 || true
adb uninstall "${APP_ID}.test" >/dev/null 2>&1 || true
QWF_REPEAT_CLASS=${QWF_REPEAT_CLASS:-com.labteto.dshmobile.ui.components.QuestionWindowFocusTest}
QWF_REPEAT_COUNT=${QWF_REPEAT_COUNT:-5}
QWF_REPEAT_RC=0
rm -f "$EVIDENCE/repeat-exit.txt"
rm -rf "$EVIDENCE/repeat-results"
if [ "$QWF_REPEAT_COUNT" -gt 0 ]; then
    for i in $(seq 1 "$QWF_REPEAT_COUNT"); do
        RRC=0
        ./gradlew :app:connectedGithubDebugAndroidTest --no-daemon \
            "-Pandroid.testInstrumentationRunnerArguments.class=$QWF_REPEAT_CLASS" || RRC=$?
        echo "REPEAT_${i}_EXIT=$RRC" >> "$EVIDENCE/repeat-exit.txt"
        echo "repeat $i exit=$RRC"
        mkdir -p "$EVIDENCE/repeat-results/$i"
        cp -r app/build/outputs/androidTest-results/connected/. \
            "$EVIDENCE/repeat-results/$i/" 2>/dev/null || true
        if [ "$RRC" -ne 0 ]; then QWF_REPEAT_RC=$RRC; fi
    done
fi
echo "QWF_REPEAT_EXIT=$QWF_REPEAT_RC" >> "$EVIDENCE/repeat-exit.txt"
echo "targeted repeat exit=$QWF_REPEAT_RC"

echo "=== priority classes ==="
PRIORITY_RC=0
./gradlew :app:connectedGithubDebugAndroidTest --no-daemon \
    "-Pandroid.testInstrumentationRunnerArguments.class=$PRIORITY_CLASSES" || PRIORITY_RC=$?
echo "PRIORITY_EXIT=$PRIORITY_RC" >> "$EVIDENCE/priority-exit.txt"
echo "priority run exit=$PRIORITY_RC"

# Keep this run's XML: the full-suite run below overwrites the same output directory.
rm -rf "$EVIDENCE/priority-results"
cp -r app/build/outputs/androidTest-results/connected "$EVIDENCE/priority-results" 2>/dev/null || true
cp -r app/build/reports/androidTests/connected "$EVIDENCE/priority-html" 2>/dev/null || true
if [ -d app/build/outputs/managed_device_android_test_additional_output ]; then
    cp -r app/build/outputs/managed_device_android_test_additional_output/files/sheets \
        "$EVIDENCE/priority-sheets" 2>/dev/null || true
fi

# Screenshots written by SheetScreenshotTest into the app's own storage.
for f in $(adb shell run-as "$APP_ID" ls files/sheets 2>/dev/null | tr -d '\r'); do
    adb exec-out run-as "$APP_ID" cat "files/sheets/$f" > "$EVIDENCE/sheets/$f" 2>/dev/null || true
done

echo "=== full suite ==="
FULL_RC=0
# C08 writes screenshots to the app's private files/sheets directory. AGP normally
# uninstalls the app after connected tests, deleting that directory before the
# post-suite run-as collection below can read it. Retain APKs for this final
# run only; repeat/priority runs still reinstall and start with fresh state.
./gradlew :app:connectedGithubDebugAndroidTest --no-daemon \
    -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true || FULL_RC=$?
echo "FULL_EXIT=$FULL_RC" >> "$EVIDENCE/full-exit.txt"
echo "full suite exit=$FULL_RC"

rm -rf "$EVIDENCE/full-results"
cp -r app/build/outputs/androidTest-results/connected "$EVIDENCE/full-results" 2>/dev/null || true
cp -r app/build/reports/androidTests/connected "$EVIDENCE/full-html" 2>/dev/null || true
if [ -d app/build/outputs/managed_device_android_test_additional_output ]; then
    cp -r app/build/outputs/managed_device_android_test_additional_output/files/sheets \
        "$EVIDENCE/sheets" 2>/dev/null || true
fi

# F05-R.1.1 (BATCH C) — C08 visual-evidence collection, AFTER the full suite.
#
# Why here: BrandVisualEvidenceTest (C08) runs in the FULL suite (it is not in
# PRIORITY_CLASSES), so its files/sheets/ PNGs exist only after the full run. The
# pre-suite run-as loop above (lines 93-96) therefore cannot see them on a KVM
# emulator (the managed_device_android_test_additional_output path is a no-op on
# CI). This post-suite block is the collection point that actually reaches the
# C08 artifacts. It runs unconditionally (no `set -e` in this script), so the
# evidence is captured even when the full suite fails, and it never changes the
# suite exit code (the final rc is still QWF_REPEAT_RC / PRIORITY_RC / FULL_RC).
#
# Evidence collection only: a MISSING / EMPTY / INVALID PNG is *reported*, never
# made to fail the job, and never treated as proof of visual acceptance (V1 stays
# PENDING until the owner visually inspects the captured sheets).
echo "=== C08 post-suite screenshot collection (files/sheets) ==="
C08_EXPECTED_NAMES="03-os-launcher-display.png 04-drawer-dshu.png 05-mascot-idle.png"
C08_REPORT="$EVIDENCE/c08-capture-report.txt"
{
    echo "c08_capture"
    echo "app_id=$APP_ID"
    echo "collected_dir=$EVIDENCE/sheets"
    echo "full_suite_rc=$FULL_RC"
    # Pull whatever the app wrote into files/sheets (run-as on the emulator).
    for f in $(adb shell run-as "$APP_ID" ls files/sheets 2>/dev/null | tr -d '\r'); do
        adb exec-out run-as "$APP_ID" cat "files/sheets/$f" > "$EVIDENCE/sheets/$f" 2>/dev/null || true
        echo "collected=$f"
    done
    # Verify each expected C08 artifact: present / non-empty / valid PNG magic.
    for n in $C08_EXPECTED_NAMES; do
        p="$EVIDENCE/sheets/$n"
        if [ ! -e "$p" ]; then
            echo "RESULT=$n status=MISSING"
        elif [ ! -s "$p" ]; then
            echo "RESULT=$n status=EMPTY"
        else
            magic=$(head -c 8 "$p" | od -An -tx1 | tr -d ' \n')
            if [ "$magic" = "89504e470d0a1a0a" ]; then
                echo "RESULT=$n status=VALID size=$(stat -c %s "$p" 2>/dev/null || wc -c < "$p")"
            else
                echo "RESULT=$n status=INVALID magic=$magic"
            fi
        fi
    done
} > "$C08_REPORT" 2>&1
cat "$C08_REPORT"
# A MISSING/EMPTY/INVALID result above is reported, not a job failure and not a
# visual-acceptance pass: the suite exit code below is untouched.

echo "=== post-run device state ==="
adb logcat -d -v threadtime > "$EVIDENCE/logcat.txt" 2>&1 || true
adb logcat -d -v threadtime '*:E' > "$EVIDENCE/logcat-errors.txt" 2>&1 || true
adb shell dumpsys window > "$EVIDENCE/window-after.txt" 2>&1 || true

ls -l "$EVIDENCE"

# Hand the real rc back to the workflow: the verify step turns either one into a failed
# job (unless the XML is clean AND both rcs are 0), so nothing is hidden by this script.
if [ "$QWF_REPEAT_RC" -ne 0 ] || [ "$PRIORITY_RC" -ne 0 ] || [ "$FULL_RC" -ne 0 ]; then
    echo "INSTRUMENTATION_EXIT=$(( QWF_REPEAT_RC != 0 ? QWF_REPEAT_RC : ( PRIORITY_RC != 0 ? PRIORITY_RC : FULL_RC ) ))"
    exit "$(( QWF_REPEAT_RC != 0 ? QWF_REPEAT_RC : ( PRIORITY_RC != 0 ? PRIORITY_RC : FULL_RC ) ))"
fi
echo "INSTRUMENTATION_EXIT=0"
exit 0
