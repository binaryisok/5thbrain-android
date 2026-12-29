#!/usr/bin/env bash
# Run on a disposable CI host. Use the same revisions as the local qualification.
set -euo pipefail
root="${RUNNER_TEMP:?}/platform"
checkout() {
    git clone -q "https://github.com/binaryisok/$1" "$3"
    git -C "$3" checkout -q --detach "$2"
}
checkout website_backend 04748d72ac981ce565800418688ba5472def0d27 "$root"
cd "$root/deploy/platform"
export SRC_DIR="$PWD/src"
mkdir -p "$SRC_DIR"
git clone -q --local "$root" "$SRC_DIR/website_backend"
checkout website_frontend 9f992dc49956a95ee5a1038cf27f8e92cf2fe719 "$SRC_DIR/website_frontend"
checkout llm_orchestration a628acc073e4b3ad3d8790994e49684936d5171d "$SRC_DIR/llm_orchestration"
checkout pdf_katex 8a03d216afb0e60a9b037a77ee504f8ee40d6626 "$SRC_DIR/pdf_katex"
cd stack
./gen-env.sh
# The PDF container also needs the HMAC variable generated for the backend.
docker compose -f docker-compose.yml -f docker-compose.ephemeral.yml -f - up -d --build --wait --wait-timeout 300 <<'YAML'
services:
  pdf_katex:
    environment:
      PDF_HMAC_SECRET: ${PDF_HMAC_SECRET:?}
YAML
curl -fsS http://127.0.0.1:18080/v1/health | jq -e '.status == "ok"'
