# Android delivery plan

Build a native Kotlin and Compose JEE study client. Each milestone below is a
vertical slice. Ship M0 through M2 independently of backend availability.
At planning time binaryisok/website_backend main contains no contract files.
Recheck before integration. Never infer wire formats from Expo or access
server storage. Core study flows must run without Play Services.

## File map

- Root Gradle wrapper, settings and build scripts pin the Android toolchain.
  .github/workflows/ci.yml enforces checks on pushes and pull requests.
- Dockerfile and tools/ serve and probe a debug APK for development.
  .env.example lists public configuration only. No HTTP listener on devices.
- app/src/main holds the manifest and Kotlin sources under java/dev/fifthbrain.
  MainActivity hosts Compose. Library owns local card creation and browsing.
  StudyDatabase owns entities, DAO and Room lifecycle. Review owns scheduling
  and practice UI. app/schemas tracks exported schemas.
- app/src/test mirrors features with JVM domain tests and Robolectric tests
  against actual Room SQLite and Compose where supported.
- Future network/ contains generator config, pinned input checksums and
  generated Ktor sources. tutor/, learn/ and assessments/ consume repositories.
  benchmark/ holds profile generation and startup scenarios. app/src/androidTest
  holds device journeys. docs/ records contract revisions and measurement runs.

## Milestones and expected commit order

1. M0 — chore: bootstrap Android app and verified APK distribution.
   Launch a study home screen. Pin SDK and wrapper, enforce Kotlin formatting,
   compile/typecheck, Android lint, unit tests and APK assembly. Build a
   container around the CI artifact with GET /health reporting readiness.
   Test launch content, healthy and missing artifact, download bytes and 404.
   Smoke test the built image in CI.
2. M1 — feat: persist a personal flashcard library with Room.
   Add prompt and answer entry, trimmed input validation, reactive list and
   empty state. Persist locally across process restart. Export schema v1.
   Test whitespace rejection, trimming, save, ordering, observable updates,
   reopen durability and UI entry. Keep private content out of backups.
3. M2 — feat: schedule offline flashcard reviews.
   Select due cards deterministically, reveal before grading, support Again
   and Good, persist progress and show completion. Inject time into scheduling.
   Migrate existing cards as immediately due without dropping content.
   Test due boundary, lapse, repeated success, interval cap, migration,
   persisted grade and the reveal-to-completion journey.
4. M3 — feat: generate backend client and connect authenticated tutoring.
   Pin website_backend OpenAPI and socket protocol, generate Ktor bindings,
   integrate session lifecycle, text streaming and opt-in voice. Gate socket
   sends on authentication. Follow published error and job models.
   Test regeneration drift, HTTP fixtures, auth first on connect/reconnect,
   expired sessions, cancellation, audio permission denial and stream teardown.
5. M4 — feat: connect learning and assessment journeys.
   Add roadmap, lessons, goals, mastery, search, PYQs, worksheets and answer
   upload with grading status. Sync personal decks and cache offline packs
   only with defined ownership and conflict semantics. Test pagination,
   retries, job recovery, offline reads, migration, logout isolation and
   contract compatibility with a containerized backend over versioned HTTP.
6. M5 — perf: profile startup and qualify release.
   Generate and package baseline profile. Macrobenchmark ten cold launches
   of release-like builds on a fixed Pixel 6 API 35 reference device with
   median time to initial display <= 1.5 s. Record p90 and profile comparison.
   Test upgrade, TalkBack, large text, airplane mode, low storage, min/current
   API journeys, profile installation and startup budget before release.

## Gates and risks

Commit the plan first. For each implementation commit run the full local
suite, push main and check CI. Add new automated tests to the push workflow.
Keep signing material and runtime credentials outside source and fixtures.
Development APK distribution is internal only. SQLite migration failures
must fail visibly without destructive fallback. Use UTC instants for elapsed
review intervals and refresh due state after backgrounding. Device clock
changes can shift reviews. Local decks remain device-only until M4.
Backend delays block M3 network work. Track incompatible schema changes at
generation time. Emulator timing is too noisy for release budget decisions.

## Release qualification

- Signed APK build and CI upload wired on main. Default origin uses the
  emulator host alias and the local port in network/contract.json (8080).
  No compose service is listening on this box. Live verification is pending.
- API 35 emulator install and launch are checked in CI. The local SDK has
  no emulator or system image and the box has no KVM.
- Room schema 6 adds explicitly saved tutor text alongside device-local cards.
  Sign-out clears both. The same open database can accept new data afterward.
- First signed release job passed install and process launch on API 35.
  Release instrumentation exercises registration, sign-in and chat with a
  loopback fixture. The stack mode requires a running service. SQLCipher
  instrumentation checks repeated logout, offline grading, new saves and reopen.
  The ten-launch cold-start benchmark remains enabled.
