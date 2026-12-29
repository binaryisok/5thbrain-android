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
development service private. The app itself uses no server credentials.

## Offline review

Create a question and answer in My flashcards, then select Review cards.
Cards are due immediately. Reveal the answer before selecting Again (ten
minutes, resets progress) or Good (one day, doubling to a maximum of 30 days).
Intervals use elapsed 24-hour days measured by the device clock. This is
a local scheduling policy. Uninstalling the app clears the deck.
