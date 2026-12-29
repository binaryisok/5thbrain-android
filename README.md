# 5thbrain-android

Native Android client replacing 5thbrain-mobile: tutor with voice, learn, library, assessments, flashcards, goals. Source: TotalEducationn/5thbrain-mobile (read-only, Expo app kept as reference).

Stack: Kotlin / Jetpack Compose

See AGENTS.md for the rules agents follow here, and docs/plan.md for the milestone plan.

## Development

Use JDK 21 and Android SDK 35 with build tools 35.0.0. Set ANDROID_HOME or
sdk.dir in local.properties. Run `./gradlew spotlessApply` to format Kotlin
and `tools/check.sh` for the full app checks and debug APK. Run
`./gradlew installDebug` with an attached API 26+ device.

After assembly, `tools/smoke.sh` checks the Docker distribution image.
For local testing, run `docker build -t fifthbrain-apk .` then
`docker run --rm -p 127.0.0.1:8080:8080 fifthbrain-apk`. Use GET /health
for readiness and /app-debug.apk for the debug build. Keep this debug-signed
development service private. No credentials are bundled in the APK.

## Offline review

Create a question and answer in My flashcards, then select Review cards.
Cards are due immediately. Reveal the answer before selecting Again (ten
minutes, resets progress) or Good (one day, doubling to a maximum of 30 days).
Intervals use elapsed 24-hour days measured by the device clock. This is
a local scheduling policy. Uninstalling the app clears the deck.

## Study server

Open Account and enter the trusted HTTPS origin of your website_backend
deployment and existing credentials. The origin must have no path. Sessions
are memory-only and reset on activity recreation. Sign out to revoke the
session. Library cards remain device-wide, including any you manually create
from a worksheet topic.

Assessment saves the topic, count and random idempotency key in Room before
submission. Use Retry submission for unconfirmed requests, including after
signing back in. Replays reuse the stored payload and key. While Assessment
is open, it checks submitted nonterminal jobs every 30 seconds. Refresh status
bypasses the age check. The last successful status survives network failures.
History is partitioned by server and authenticated account ID and retained
across sign-outs. Learn lists prior topics for repeat practice.

## Contracts

The pinned [OpenAPI](https://github.com/binaryisok/website_backend/blob/a9da1aba080e432e8949b57d437400679dc58535/openapi.json)
in network/openapi.json has SHA-256
`0392de1a62638bb9fb85fc610392dc7b2089ec5b32e5a314889fc51d49fd16bd`.
Replace it with a reviewed backend revision and run
`python3 tools/generate.py` to regenerate app/generated/Backend.kt.
The generator supports the flat required JSON objects, bearer operations
and header/UUID path parameters in this revision. CI checks regeneration.

This revision covers auth, health and worksheet job submission/status.
It provides no worksheet content, grading, lessons or remote deck routes.
Tutor recordings are local previews. The streaming UI and socket ordering
tests use injected transports pending the v2 endpoint and frame definitions.
