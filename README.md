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

The pinned [OpenAPI](https://github.com/binaryisok/website_backend/blob/0721806c4e93c6a3942e65232567dca6c52fb9b1/openapi.json)
in network/openapi.json has SHA-256
`2600e99f492b94cbf6b28d9cbaf212904e4bf5623a6417bb8e7a90dd761879b0`.
Replace it with a reviewed backend revision and run
`python3 tools/generate.py` to regenerate app/generated/Backend.kt.
The generator supports the JSON objects, bearer operations
and header/UUID path parameters in this revision. CI checks regeneration.

The [tutor schemas](https://github.com/binaryisok/website_backend/tree/0721806c4e93c6a3942e65232567dca6c52fb9b1/contracts/tutor)
are mirrored in network/tutor. Open Tutor to start a conversation or draft
a question from Learn or a library card. Review the draft before sending.
Reconnect on the same screen to resume using the largest processed event ID
and retry an unfinished turn with its original client message ID.
Leaving Tutor ends the local conversation. OkHttp sends control pings every
20 seconds. No JSON heartbeat exists in the published client schema.

Voice requires microphone permission. Finish and send stops recording early.
Recording sends automatically after 60 seconds. Input is 16 kHz mono signed
PCM16, base64 encoded. Play reply uses 24 kHz PCM. Audio stays in memory.

Answer grading saves the script, request key, job status and feedback in
the account cache. Retry unconfirmed submissions explicitly. Submitted
jobs poll every ten seconds while displayed until failure or feedback.
The authenticated backend must have a configured LLM worker.
The pinned API has no lesson catalogue, worksheet contents or remote deck
routes. Learn uses topic history and tutor requests. Flashcards stay local.
