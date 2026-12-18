#!/usr/bin/env bash
set -euo pipefail
# Run the complete instrumented suite from the APKs built by the previous step.
# This avoids fetching a second Gradle test platform after emulator startup.
reports=app/build/reports/androidTests
screens=app/build/reports/screens
mkdir -p "$reports" "$screens"
# Release the build JVM before the software renderer starts cycling palettes.
if command -v gradle >/dev/null; then gradle --stop; fi
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
# Preserve finished captures even if the emulator disconnects mid-suite.
remote=/data/local/tmp/secretary-screens
adb shell mkdir -p "$remote"
collect() {
  local name
  while read -r name; do
    [[ "$name" == *.png && ! -s "$screens/$name" ]] || continue
    adb pull "$remote/$name" "$screens/$name.part" >/dev/null 2>&1 &&
      mv "$screens/$name.part" "$screens/$name" && echo "Captured $name"
  done < <(adb shell ls "$remote" | tr -d '\r')
}
(while sleep 6; do collect || true; done) &
collector=$!
trap 'kill "$collector" 2>/dev/null || true' EXIT
adb shell am instrument -w -e captureScreens true \
  com.secretary.planner.test/androidx.test.runner.AndroidJUnitRunner \
  | tr -d '\r' | tee "$reports/instrumentation.txt"
kill "$collector" 2>/dev/null || true
wait "$collector" || true
trap - EXIT
adb pull "$remote/." "$screens"
# 'am instrument' can return zero even if the test process crashes.
grep -Eq '^OK \([1-9][0-9]* tests?\)' "$reports/instrumentation.txt"
for screen in today calendar focus more library editor today-dark appearance appearance-sunrise appearance-dark; do
  test -s "app/build/reports/screens/$screen.png"
done
