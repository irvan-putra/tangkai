#!/bin/sh
# The instrumented half of the coverage gate, run as one script rather than as a
# multi-line block in the workflow: the emulator action executes each line of its
# `script:` input as its own `sh -c`, so a loop or a variable does not survive from
# one line to the next. Run from the repository root.
#
# Why the counting exists: a device that dies partway leaves a partial report, and
# the gate behind it reads a fragment as a figure. On run 52501924723 the
# instrumented figure was read as "two tests ran" when the connected task had
# started 22, and the log carried the cause: "EmulatorConsole: Failed to start
# Emulator console for 5554", two pairs of "Failed to find ColorBuffer" and
# "Failed to bind to texture: invalid color buffer", and "Starting 22 tests on
# emulator-5554 - 14" printed twice, the emulator restarting mid-run.
#
# started is the largest "Starting N tests on <device>" the connected task printed,
# because the emulator restarting prints it again and a sum would double it.
# completed is the sum of the tests= attributes of the JUnit XML the run wrote.
set -u
LOG=connected.log
gradle_status=0
./gradlew -PdeviceCoverage :app:connectedDebugAndroidTest --no-daemon > "$LOG" 2>&1 || gradle_status=$?
cat "$LOG"

started=$(grep -oE 'Starting [0-9]+ tests on' "$LOG" 2>/dev/null | grep -oE '[0-9]+' | sort -n | tail -1)
completed=0
found=0
for f in app/build/outputs/androidTest-results/connected/debug/*.xml \
         app/build/outputs/androidTest-results/connected/*.xml; do
  [ -e "$f" ] || continue
  found=$((found + 1))
  n=$(sed -n 's/.*<testsuite[^>]*tests="\([0-9]*\)".*/\1/p' "$f" | head -1)
  completed=$((completed + ${n:-0}))
done

if [ -n "${started:-}" ] && [ "$found" -eq 0 ]; then
  echo "::error::the run cannot be counted: the connected task started $started tests and no JUnit XML was found under app/build/outputs/androidTest-results/connected, so the device may have died and the coverage figure would measure a fragment"
  exit 1
fi
if [ -n "${started:-}" ] && [ "$completed" -lt "$started" ]; then
  echo "::error::the device died during the run: $completed of $started tests completed, so the coverage figure would measure a fragment rather than the suite"
  exit 1
fi
if [ "$gradle_status" -ne 0 ]; then
  echo "::error::the connected tests failed with status $gradle_status; every test that started also finished, so this is the suite failing rather than the device"
  exit "$gradle_status"
fi
echo "every started test finished: $completed of $started"

./gradlew -PdeviceCoverage :app:coverageDeviceGate --no-daemon
