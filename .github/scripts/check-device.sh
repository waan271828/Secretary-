#!/usr/bin/env bash
set -euo pipefail
# Run the complete instrumented suite from the APKs built by the previous step.
# This avoids fetching a second Gradle test platform after emulator startup.
reports=app/build/reports/androidTests
mkdir -p "$reports"
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -e captureScreens true \
  com.secretary.planner.test/androidx.test.runner.AndroidJUnitRunner \
  | tr -d '\r' | tee "$reports/instrumentation.txt"
adb pull /data/local/tmp/secretary-screens app/build/reports/screens
# 'am instrument' can return zero even if the test process crashes.
grep -Eq '^OK \([1-9][0-9]* tests?\)' "$reports/instrumentation.txt"
for screen in today calendar focus more library editor today-dark; do
  test -s "app/build/reports/screens/$screen.png"
done
