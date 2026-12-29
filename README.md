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

## Email and password server

The signed APK is in the **fifthbrain-release** artifact of the Android
workflow on main. The default Account URL points to the emulator host at
`http://10.0.2.2:8080`. Use test accounts only on this unencrypted connection.
Set `-PAPI_BASE_URL=https://your-host.example` at build time or enter your
trusted HTTPS origin in Account. To register, choose Create account, read the
retention notice
and confirm you are at least 18. The server records the time and Android
surface. Sign in with your email and password. The origin must have no path.
Authentication tokens are memory-only and reset on activity recreation. Sign out to revoke the
session. Signing out and requesting account deletion clear all Room tables,
including device-wide flashcards and saved tutor text. After a reply, choose
**Save session** to keep a text copy in **Library → Saved sessions**.
Anyone using this device can read saved text offline until sign-out.
Saving again updates the same chat. Audio is excluded.

SQLCipher encrypts the database with a random passphrase wrapped by Android Keystore. On upgrade, the app exports
the old database to an encrypted file and verifies it before replacement.

Account shows the retention policy and deletion settings. Confirming deletion
revokes sessions. The server returns 204, so the app uses the blocked login
response to show the exact deadline in local time. If that lookup fails,
enter the account credentials again to check the deadline or restore. The
app remembers the origin, a digest of the email and the deletion status,
without saving credentials. Export remains available until permanent deletion.
The exported JSON is private data. Choose a secure save location.

Assessment saves the topic, count and random idempotency key in Room before
submission. Use Retry submission for unconfirmed requests, including after
signing back in. Replays reuse the stored payload and key. While Assessment
is open, it checks submitted nonterminal jobs every 30 seconds. Refresh status
bypasses the age check. The last successful status survives network failures.
History is partitioned by server and authenticated account ID until sign-out. Learn lists prior topics for repeat practice.

## Backend OpenAPI

The pinned [OpenAPI](https://github.com/binaryisok/website_backend/blob/59e09f6f32638570a9ae2a1106a4790a81b6b211/openapi.json)
in network/openapi.json has SHA-256
`0ff3ef3e90f0ca4f50eb977dbcce80eed56caf9cf3fa64b18f4debba840fcc5e`.
Replace it with a reviewed backend revision and run
`python3 tools/generate.py` to regenerate app/generated/Backend.kt.
The generator supports the JSON objects, bearer operations
and header/UUID path parameters in this revision. CI checks regeneration.

The [tutor schemas](https://github.com/binaryisok/website_backend/tree/fcc8578a9c79d4dbf736023c4914aa7a232ddf04/contracts/tutor)
are mirrored in network/tutor. Open Tutor to start a conversation or draft
a question from Learn or a library card. Review the draft before sending.
Reconnect on the same screen to resume using the largest processed event ID
and retry an unfinished turn with its original client message ID.
Leaving Tutor ends the local conversation. OkHttp sends control pings every
20 seconds.

Voice requires microphone permission. Finish and send stops recording early.
Recording sends automatically after 60 seconds. Input is 16 kHz mono signed
PCM16, base64 encoded. Play reply uses 24 kHz PCM. Audio stays in memory.

Answer grading saves the script, request key, job status and feedback in
the account cache. Retry unconfirmed submissions explicitly. Submitted
jobs poll every ten seconds while displayed until failure or feedback.
The authenticated backend must have a configured LLM worker.
The pinned API has no lesson catalogue, worksheet contents or remote deck
routes. Learn uses topic history and tutor requests. Flashcards stay local.

## Contracts lane v2

The draft catalogue and tutor bindings remain for contract testing only.
Account uses the email and password server. The draft [protocol](network/protocol.md)
is pinned with a JSON conversion of the matching YAML in network/contract.json.
To update the pin, convert the reviewed YAML with Python and PyYAML, then regenerate.

```sh
python3 -c 'import json,sys,yaml; json.dump(yaml.safe_load(sys.stdin),sys.stdout,default=str)' < openapi.contract.yaml > network/contract.json
python3 tools/v2.py
```

CI verifies both generators offline. The v2 generator emits all frame variants
and the Ktor operations used by the catalogue, reviews and tutor.
