#!/usr/bin/env bash
# Run on a clean emulator. The stack mode creates a disposable test account.
set -euo pipefail
mode=${1:?Choose fixture or stack}
case "$mode" in
  fixture)
    python3 tools/contract_server.py &
    server=$!
    trap 'kill "$server" 2>/dev/null || true' EXIT
    sleep 2
    kill -0 "$server"
    ;;
  stack) ;;
  *) exit 2 ;;
esac

adb install app/build/outputs/apk/release/app-release.apk
adb install -t app/build/outputs/apk/androidTest/release/app-release-androidTest.apk
result="$(mktemp)"
adb shell am instrument -w -e journey "$mode" -e class dev.fifthbrain.ReleaseJourneyTest \
    dev.fifthbrain.test/androidx.test.runner.AndroidJUnitRunner | tee "$result"
grep -Fq 'OK (1 test)' "$result"
rm -f "$result"
