#!/usr/bin/env bash
set -eu
# Gradle removes the test app and its private files at teardown. Pull the
# synthetic screenshots even on failure so the last screen can be inspected.
trap 'adb pull /data/local/tmp/secretary-screens app/build/reports/screens' EXIT
gradle :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.captureScreens=true
