#!/usr/bin/env bash
set -euo pipefail

apk=app/build/outputs/apk/debug/app-debug.apk
test -s "$apk"
image=$(docker build --quiet .)
container=$(docker run --detach --read-only --publish 127.0.0.1::8080 "$image")
trap 'docker rm --force "$container" >/dev/null' EXIT
url="http://$(docker port "$container" 8080/tcp)"
curl --retry 5 --retry-all-errors -fs "$url/health" | grep -Fx '{"status":"ok"}'
curl -fsS "$url/app-debug.apk" | cmp "$apk" -
