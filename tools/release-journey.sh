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

variant=${2:-release}
adb install "app/build/outputs/apk/$variant/app-$variant.apk"
adb install -t "app/build/outputs/apk/androidTest/$variant/app-$variant-androidTest.apk"
result="$(mktemp)"
adb shell am instrument -w -e journey "$mode" -e class dev.fifthbrain.ReleaseJourneyTest \
    dev.fifthbrain.test/androidx.test.runner.AndroidJUnitRunner | tee "$result"
grep -Fq 'OK (1 test)' "$result"
rm -f "$result"

# Debug builds against the stack capture every screen in both schemes; pull them and name them.
if [[ "$mode" == stack && "$variant" == debug ]]; then
    out=docs/screenshots
    # Replace only the journey's own files; docs/screenshots/android holds the JVM goldens.
    mkdir -p "$out"
    rm -f "$out"/*.png "$out/README.md"
    for name in $(adb exec-out run-as dev.fifthbrain ls files/screens); do
        adb exec-out run-as dev.fifthbrain cat "files/screens/$name" > "$out/$name"
        test -s "$out/$name"
    done
    run=
    if [[ -n "${GITHUB_RUN_ID:-}" ]]; then
        run="$GITHUB_SERVER_URL/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID"
    fi
    python3 tools/screenshots.py "$out" --commit "$(git rev-parse HEAD)" ${run:+--run "$run"}
fi
