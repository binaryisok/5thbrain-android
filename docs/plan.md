# Android delivery plan

Build a native Kotlin and Compose JEE study client. Each milestone below is a
vertical slice. Ship M0 through M2 independently of backend availability.
Use the pinned network/openapi.json and tutor schemas for the active backend.
Never infer wire formats from Expo or access server storage. Core study flows must run without Play Services.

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
- network/ contains generator config, pinned input checksums and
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
Live M3 qualification requires a running backend. Track incompatible schema changes at
generation time. Emulator timing is too noisy for release budget decisions.

Blocked: Tutor Stop (audit A-36) and the composer camera button (A-37).
The app uses the v1 tutor socket, whose client frames are only auth, text
and voice. Stop needs the v2 `interrupt` frame and the camera needs v2
`image_with_text` with tutor image uploads. Both wait for the move to the
v2 socket (`LiveTutor`).

Blocked: routes to the lesson, question, assessment and deck screens (audit
A-03) and the Learn roadmap and lesson reader (A-34). `RemoteStudy` reads the
v2 routes in `network/contract.json`, which take a Supabase access token.
The app signs in through the v1 contract, whose tokens those routes do not
accept, so both wait for v2 sign-in. The answer action row's Show graph,
Similar PYQ and thumbs up/down (A-38) are blocked too: the v1 socket has no
feedback frame or graph data and the v1 OpenAPI has no question search.

## Release qualification · 2026-12-29

### Verification status

Verified, on CI emulators (API 35, Pixel 6 profile) or the JVM:

- Signed release build, apksigner check and the release journey against a
  loopback HTTP and WebSocket fixture: 18+ registration gate, registration,
  sign-in, a tutor text reply, saving and reopening the chat, card review and
  sign-out with an empty library afterwards. The journey now waits for an
  enabled, editable Server URL field that holds the configured origin before
  typing, instead of asserting on the first frame.
- The same journey on a debug build against the pinned eight-service live
  stack with a simulated upstream model (runs listed below).
- Auth-first tutor socket, reconnect, cursor resume and duplicate
  suppression (JVM WebSocket tests). SQLCipher Room migration and wipe on
  sign-out (device tests). Ten-launch cold-start benchmark: 539.2 ms median
  on the emulator against a 1500 ms budget.
- Green Android CI on main at `f4f590a` ([run 52571724730](https://github.com/binaryisok/5thbrain-android/actions/runs/52571724730)):
  unit and Robolectric tests, lint, device tests, cold-start benchmark and
  the signed release journey all passed. The Robolectric Journey and saved
  sessions tests now run Room queries inline, which removes their
  background-scheduling timeouts.
- Open: run 52569345961 at `f197b05` timed out once waiting for an enabled
  Password field after registration. The cause is not known. The journey now
  prints the semantics tree when a field wait times out, so a repeat will
  show the screen state. Later runs at `fa1a50d` and `f4f590a` passed this step.
  It recurred once in run 52679844956 at `0217035`: the printed tree shows
  "Registration submitted. Sign in to continue." with the progress bar
  still shown and every field disabled, so the shared busy flag stayed set
  after the register request returned. The cause is still not known.

Partial:

- Visual design. Tutor, the bottom bar, Worksheets, Account, Library, Learn
  and saved sessions use the design tokens and have Robolectric checks in
  the dark scheme only, except signed-in Account, which follows the Stitch
  reference and also has a light-scheme check (AccountThemeTest). Library and
  Learn follow the Stitch references with a Robolectric check
  (LibraryLearnThemeTest). Flashcard review follows the Stitch reference with a
  Robolectric check. Answer grading uses the card layout with a Robolectric
  check. Several account notices keep earlier layouts. Emulator
  screenshots of every screen in both schemes are in
  [docs/screenshots](screenshots/README.md) (see
  [Device screenshots](#device-screenshots)). Light mode has no token
  checks on device, and large fonts and TalkBack have no checks. See
  [Visual design](#visual-design) for the full list.
- Live stack runs covered text chat only, with a simulated model. The
  published 1.0.0 APK was not retested against the live stack.

Unverified, because no physical device was available:

- Installation on a physical phone, offline review in airplane mode,
  voice recording and playback, upgrade from an earlier install, and the
  1500 ms cold-start budget on a thermally stable Pixel 6 API 35.

### Build and distribution

Each main push runs Android CI. Download the **fifthbrain-release** artifact
and extract **fifthbrain-release.apk**. The release job builds
`:app:assembleRelease` and verifies the APK with apksigner. The original
PKCS12 key uses alias `fifthbrain` and certificate SHA-256
`e3a663c630f97b113dad450799c4c41bc2054830d4b57f294e0d53682a429cc3`.
The local store and environment file stay in
`/data/workspace/fifthbrain-signing/`. Actions secrets
`ANDROID_RELEASE_P12` (base64) and `ANDROID_RELEASE_PASSWORD` supply the
release job. It removes the temporary store before uploading the APK.

The default `http://10.0.2.2:8080` uses the emulator host alias and the
local development port from network/contract.json. The live Compose stack instead exposes
port 18080 on its host. Use disposable test credentials only.
Set `-PAPI_BASE_URL`, the environment variable of the same name, or the
Actions repository variable for another origin. HTTPS builds disable
cleartext. See [release checks](runbook.md) for commands.

### Coverage and remaining work

- API 35 CI installed and launched the signed release. The [release journey](https://github.com/binaryisok/5thbrain-android/actions/runs/52549491084/job/162587788916)
  passed using a loopback HTTP and WebSocket fixture for adult attestation, registration,
  login, a text reply, saving and reopening the exchange, card review and logout.
- Room 6 adds opt-in tutor text storage. Device tests exercise SQLCipher
  migration, sign-out, new card grading and session saves on the same database,
  persistence after reopen and another wipe. Authentication stays in memory.
- The published 1.0.0 APK was not retested against the live stack. Live
  qualification used a debug build with an explicit origin.
- Physical device installation, offline review in airplane mode, voice,
  upgrade and thermal-stable Pixel 6 API 35 timing remain unverified.
  CI retains the ten-launch cold-start benchmark. The physical median
  budget is 1500 ms. [CI run 52549042021](https://github.com/binaryisok/5thbrain-android/actions/runs/52549042021)
  measured a 539.2 ms median and 590.5 ms p90 on the emulator.

### Live platform qualification · 2026-12-29

All eight services passed health checks on this box. The platform's own
end-to-end test rejected registration without attestation (422), registered
an adult with the Android client surface, signed in, verified the account,
streamed three tutor deltas followed by done, and rendered a PDF. At backend
revision `04748d7`, Compose omitted the PDF container's required
`PDF_HMAC_SECRET`. We passed the generated value at startup without
changing service sources.

This box lacks KVM and an installed emulator. The [Android journey](https://github.com/binaryisok/5thbrain-android/actions/runs/52552967165)
ran on an API 35 Pixel 6 emulator in GitHub Actions with its own eight-service
stack at the [same pinned revisions](../tools/live-platform.sh). The debug
APK at `0060eee` used `http://10.0.2.2:18080`. The app communicated with the
real backend and orchestration service. The stack simulated the upstream
model provider, so this verifies transport and rendering only for that reply.

1. Registration stayed disabled until the 18+ checkbox was selected.
   Registration and sign-in opened the [Worksheets landing screen](evidence/signed-in-home.png).
2. The generated Ktor bindings exchanged a text question and a completed
   [tutor reply](evidence/tutor-reply.png) over `/v1/tutor`.
3. The test saved the chat locally, created a Force card, revealed “ma”,
   graded it Good, reached “All caught up” and reopened the saved session.
   The emulator stayed connected throughout.
4. After sign-out, the test verified an empty library and empty saved sessions.

A separate JVM WebSocket test covers drain, auth-first reconnect, cursor
resume, pending turn retry and duplicate suppression. The live run did
not induce a disconnect. Physical device checks remain open as listed above.

### Themed live evidence · 2026-12-29

[Live Android journey 52558004117](https://github.com/binaryisok/5thbrain-android/actions/runs/52558004117)
passed on the API 35 Pixel 6 emulator at `0aca61e`. Its two original PNGs
replace the earlier captures linked above. [Signed-in home](evidence/signed-in-home.png)
shows the Worksheets form with the dark theme and Assessment selected.
[Tutor reply](evidence/tutor-reply.png) shows the right-aligned question,
bordered answer card, save action and mic composer above the open keyboard.
The debug build used the pinned live stack with a simulated upstream model.
The journey also verified saving, card review, reopening and sign-out.

## Device screenshots

`ReleaseJourneyTest` walks every screen on the API 35 Pixel 6 emulator.
Signed out it opens each bottom bar destination (Today, Learn, Practice,
Review), taps the mic FAB, which opens the Tutor sign-in card, and opens
Account sign-in and registration. Signed in it covers Today right after
sign-in and with a card due, Learn, Practice on Worksheets and Answer
grading, the Tutor starters and a live reply, the Library, review prompt,
answer and completion (started from Today's Start review), saved sessions
and a reopened chat, Account and the deletion confirmation, which it
cancels, then the empty saved sessions after sign-out. It checks that the
five bar items show, the FAB shows on Today signed out and signed in, and
it is absent on the Tutor.
On a debug build against the live stack it captures each screen, flips
`Appearance.dark` to light in place and captures again. The light scheme
is still not a user setting: `Appearance` is the activity's scheme holder,
dark by default, and only the journey changes it. `AppearanceTest`
(Robolectric) checks that the flip repaints the page background and the
system bar icons and keeps typed text on the open screen.
`tools/release-journey.sh` pulls the 46 PNGs into `docs/screenshots/` and
`tools/screenshots.py` writes the README naming each screen, theme and
the commit built. `tools/test_screenshots.py` checks that its screen list
matches the journey's captures in order and that the committed folder and
README are complete and current. The Live Android journey workflow now
also runs on pushes that change app, tools, network or build files,
because dispatching it needs admin rights the overnight token lacks;
docs-only pushes do not trigger it.

The committed set comes from [live journey run
52689986470](https://github.com/binaryisok/5thbrain-android/actions/runs/52689986470)
at `bdcd942` on main, with the simulated upstream model. The same code ran
green on a branch first ([run 52689217181](https://github.com/binaryisok/5thbrain-android/actions/runs/52689217181)).
Local runs on this box covered the JVM side only: 210 unit, Compose and
Robolectric tests, lint and the debug, androidTest and benchmark builds
passed with an offline Gradle cache, because Maven Central rate-limited
the box. The change is client-side and test tooling only and sends no new
request, so it cannot affect the website_backend platform smoke test,
which was not run here.

## Offline groundwork (M4)

Room schema 7 adds `cached_lessons` (v2 `LessonSummary`) and `cached_cards`
(v2 `Card`), keyed by owner and server id, in `OfflineCache.kt`. Each row
has a `version` column: `updated_at` for cards and `created_at` for lessons,
since the contract has no lesson `updated_at`, both in epoch milliseconds.
A write replaces a stored row only at the same or a higher version, so a
late page cannot roll back a newer copy. Pages are mapped in full before
any write, and a page missing a required field stores nothing. Lessons keep
the server order through a caller-supplied page offset. Cards can be read
per deck or as due at a given instant. Sign-out clears both tables with the
rest of the database. Migration 6 to 7 only creates the tables.
`OfflineCacheTest` covers order, owner scoping, reopen, the version guard,
malformed pages, the due boundary, sign-out and the upgrade from the
exported v6 schema. It also checks that every cached field is required by
the pinned contract. The screens still read the JSON `snapshots` cache.
Filling these tables from list responses, pruning deleted rows and offline
reads in the UI are open. The change is client-only, so it does not affect
the website_backend platform smoke test, which was not run here.

## Offline tutor queue

Text questions sent while the tutor socket is down wait in a `TutorOutbox`
(`TutorOutbox.kt`) and show in the thread as outlined bubbles marked
"Waiting to send". While disconnected, Send queues the draft and Reconnect
shows when the composer is empty. Once connected, the queue hands one
question at a time, oldest first, to the existing socket, and the next one
only after the previous turn ends. It shares the socket's pending-turn
resend and duplicate suppression. When the connection failed because the
device is offline (unknown host, refused connection, no route), the screen
reconnects by itself on a 2, 4, 8 and 16 s backoff capped at 30 s, but only
while a question is waiting. Other connection failures wait for Reconnect.
After a failed turn or an error frame, the rest of the queue waits until the
student sends or taps Try again, so a usage limit does not take every queued
question with it. The queue holds 10 questions. It lives in memory only,
because tutor text reaches the database only when a session is saved, so
queued questions are lost when the process dies or the user signs out.
Voice turns are not queued. `TutorOutboxTest` covers order, blank and limit
rejection, id deduplication, put-back and the backoff. `TutorOfflineTest`
(Robolectric) covers queueing offline, the automatic reconnect on the held
clock, in-order delivery one turn at a time with answers under their own
questions, the hold after a QUOTA error, manual Reconnect after a
non-offline failure, the limit and online sends skipping the queue. The
change is client-only and uses the existing v1 and v2 frames, so it cannot
affect the website_backend platform smoke test, which was not run here.

## Visual design

### Applied

- The app root uses Compose MaterialTheme with semantic dark and light
  schemes, type styles, shapes and a shared spacing scale generated from
  [design tokens v1.0.0](https://github.com/binaryisok/website_frontend/blob/b2bfdb21da2a7094445a4d8f5a9987f0eeb59a3c/design-system/tokens.json).
  Dark is the app default. Light is available to Compose callers only.
  Inter and JetBrains Mono ship in the APK. Spacing and numeric styles
  require explicit use. Token updates require refreshing the Kotlin files.
- The app shell follows the Stitch shell reference (J0-01, A-01). A bottom
  bar on `surface-2` holds Today, Learn, Tutor, Practice (the Assessment
  hub) and Review (the Library and flashcard review), each with a
  rounded line icon and a small label in equal 56 dp slots. The selection
  draws a `primary-container` pill (md shape) behind its icon and label in
  `on-primary-container`; other items use secondary text. Account opens
  from a button in Today's header (A-02). A 56 dp
  round mic FAB in `primary` floats 16 dp above the bar at the end edge.
  It opens Tutor and, signed in, asks for the microphone and starts
  recording a voice question once; signed out it opens the Tutor sign-in
  card. The FAB is left out on Tutor, whose composer has its own mic, and
  on screens with a pinned bottom action (signed-in Learn, an open review)
  through `HideVoiceFab`, and while an account request runs. Like the old
  top tabs, the bar stays above the open keyboard, so it takes 72 dp from
  the Tutor thread while typing; hiding it needs a device journey run. The shell is the same on
  every width; rail and sidebar are open. `StudyShellTest` checks the
  order, slot sizes and one-line labels at 320 dp, the pill and label
  colours in both schemes, the FAB size, position and colour, the voice
  start (once, with the permission request) and where the FAB hides.
  `TutorThemeTest` checks the selected Tutor pill. The change is
  client-only and changes no request, so it cannot affect the
  website_backend platform smoke test, which was not run here.
- Signed-in Tutor uses student bubbles, full-width answer cards with
  17 sp Inter and 29 sp line height, and a raised composer that switches
  between microphone and Send. Save, recording and playback use the existing
  flows. Robolectric checks the reading style on a streamed answer.
  The composer field is borderless with an "Ask anything" placeholder. An
  empty conversation offers one starter prompt per subject, and a complete
  answer offers two follow-up chips; both send a text turn. A failed turn
  offers Try again, which replaces the turn and resends the question. Socket
  error codes and offline connections read as plain text with a muted
  request reference. TutorStatesTest checks these states.
- Worksheets and the signed-out Account place content on StudyCard
  surfaces (level 1: surface, 1 dp border, md 10 dp shape, 16 dp padding)
  inside a 20 dp page
  gutter on the background colour. Fields and primary buttons use the medium
  10 dp shape, and full-width buttons are at least 48 dp tall. Headings,
  titles, labels and body text come from the type scale. Errors use the error
  colour. Worksheet status uses success for succeeded, error for failed and
  secondary text otherwise. Empty lists show one muted line on a card.
- The worksheet form disables Request worksheet until the topic is non-blank
  and the count is a whole number from 1 to 50. While a request runs, the
  form shows a progress bar and disables its fields. A failure shows the
  error message and re-enables the form.
- Signed in, Account follows the Stitch reference (`12-account.png`,
  J8-02) on level 1 cards (surface, 1 dp border, md shape) inside a 16 dp
  gutter with 24 dp between sections. An "Account" title (title large) sits
  above a profile card with a 48 dp initial avatar, the email and "Signed in
  until you close the app". Labelled Sign-in, Data and Session sections
  follow: sign-in method and server URL rows split by a divider, an "Export
  my data" row with a download icon, and a "Sign out" row that warns about
  local data removal. Rows are full-width 48 dp targets and disable while a
  request runs. Deletion starts from a card outlined in the error colour
  with an error-outlined Delete account button. The API has no name, phone,
  Google link or profile editing, so those reference rows and the Edit
  action are not shown. The privacy card uses the same level 1 card. Signed out, the
  server URL, email and password fields are full width with the medium shape.
  Sign in stays disabled until the server is HTTPS (or the build default) and
  both credentials are present. Email uses the email keyboard with Next, the
  password uses the password keyboard with a Show password toggle and Done,
  which submits when the form is ready, and both are offered to autofill.
  A scheduled deletion shows a card outlined in the error colour at the top
  with the restore deadline and a full-width Export data button. Sign in, Restore, Register and Confirm
  deletion are full-width 48 dp buttons. A progress bar shows while a request
  runs. Failures use the error colour and other notices use secondary text.
  The privacy and retention notes sit on a card in muted body text.
  While registering, the 18+ confirmation is one toggleable checkbox row
  (label included, 48 dp tall), followed by Register and Back to sign in,
  all above the privacy card. Deletion confirmation puts the warning,
  password, an error-filled Confirm deletion and an outlined Cancel on one
  card outlined in the error colour.
- Library follows the Stitch collections and review home references
  (`09-library-collections.png`, J4-07; `13-flashcards-review-home.png`,
  J7-01) on level 1 cards (surface, 1 dp border, md shape) inside a 16 dp
  gutter with 12 dp between cards. A "Library" title (title large, heading)
  and a muted line sit above the review entry card and the New card form. A
  full-width "Saved sessions" row with a chevron opens saved chats. Worksheet
  topics are two-column collection cards of equal height with the topic,
  question count and status colour, under a "Worksheet topics" heading with
  a topic count. Tapping one fills in the question. "Saved cards" is a
  heading with a card count, and each card is a bookmark-style row with a
  muted "Due now" or "Due in 3d" label, the prompt in body large, the answer
  in muted body and, signed in, a 48 dp Ask tutor button. The reference's
  search, New collection action, section tabs, subject chips and bookmark
  icons have no counterpart in the app (personal flashcards only), so they
  are not shown.
- Learn follows the Stitch roadmap and lesson reader references
  (`04-lesson-roadmap.png`, J3-01; `10-learn-lesson-reader.png`, J3-04). A
  "Learn" title (title large, heading) replaces "Study topics". The "Ask for
  a lesson" form sits on a level 1 card. Previous topics form a roadmap path:
  each topic has a 32 dp node whose ring and centre dot take the status
  colour, a connector line to the next node, and a card with the topic, the
  status and an outlined "N questions" chip. Tapping a topic fills in the
  form. "Practice with a worksheet" sits in a bottom action bar under a
  border-coloured divider, like the reader's Previous and Next bar. There
  are no chapters, lessons, mastery states or subject switch yet, so the
  path lists worksheet topics (A-34 stays open). The restyle is client-only
  and changes no request, so it cannot affect the website_backend platform
  smoke test, which was not run here.
- Saved sessions, opened from Library, list each chat as a tappable card with
  a muted date label and the first question as a two-line preview. The
  empty state is a muted card, and an opened session shows the question
  bubbles and answer cards of the live Tutor thread.
- Signed out, Learn and Worksheets show the sign-in prompt on a card with a
  full-width Sign in button.
- Flashcard review follows the Stitch reference (`08-flashcard-review.png`).
  A top row holds a close button, a teal progress bar and a tabular
  "reviewed / total" count, with a "My flashcards" deck chip below. The card
  uses surface with a 1 dp border and the lg shape, fills at least 60% of the
  viewport and labels Prompt (reading style) and Answer (secondary label,
  title large). Tapping the card or Reveal answer shows the answer. Reveal,
  then Again (outlined, SRS again colour) and Good (filled, SRS good colour)
  with their next intervals, are 56 dp buttons at the bottom. A save failure
  uses the error colour. "All caught up" sits on a card with the next due
  time and a full-width Back to library button. The bottom bar stays visible during review (A-26),
  and the scheduler keeps its two grades. ReviewThemeTest checks this.
- Library opens review from a card that shows "N cards due · ~M min" and a
  full-width Start review button, or "All caught up" with the next due time
  when nothing is due. ReviewThemeTest checks both states.
- Answer grading uses the Worksheets card layout: full-width field, 48 dp
  primary button, a progress bar while sending, a "N / 8,000 characters"
  counter that counts code points like the OpenAPI maxLength, and failures in
  the error colour. Submissions are StudyCards with status colours, feedback
  in the reading style and full-width outlined retry buttons.
  GradingThemeTest checks this.
- The manifest theme `Theme.FifthBrain` paints the window, and on API 31+
  the system splash, in the dark bg token, so cold start does not flash a
  light window before Compose draws. WindowThemeTest checks the resolved
  theme and the activity window background.
- Robolectric tests: ScreenTokensTest renders these screens with native
  graphics at mdpi and checks text sizes and line heights, text colours,
  button heights, the 36 dp content inset, and card and gutter pixel
  colours, plus the worksheet loading and failure states.
  LibraryLearnThemeTest covers the Library and Learn titles and headings,
  section order, level 1 card border and surface pixels in the 16 dp gutter,
  the saved sessions row target, the two-column topic grid with equal
  heights and status colours, topic selection, saved card due labels and
  Ask tutor targets, the roadmap node colours and connector, and the pinned
  practice bar with its divider. StudyScreensTest
  covers worksheet validation, the inline count error, the empty request
  list, status colours on history rows, the signed-in identity type scale,
  sign-out while busy, and signed-out server validation with an error-coloured
  failure. SessionLibraryTest covers the saved sessions empty state, rows and
  transcript styles. AccountThemeTest covers the signed-in Account section
  order, headings, type and text colours, card fill, border, gutter and
  divider pixels, the error-outlined danger card and button, 48 dp row
  targets, the busy state and the light-scheme card colours.
- Screenshot suite: `ScreenshotTest` renders 25 screen states in the dark
  and light schemes (50 goldens, 400 × 800 px at mdpi, Robolectric native
  graphics, en-US, UTC, fixed clock) and compares them with PNGs in
  `docs/screenshots/android` (moved from `app/src/test/screenshots`; its
  README, written by `tools/goldens.py`, names each screen, theme and
  recording commit). The fixed clock is Monday, 5 January 2026, so the
  Today goldens show that date; the app root defaults to the device clock
  and `TodayTest` checks that `Study(db)` without an injected clock shows
  the device's date, while an injected clock fixes date and greeting. The
  states are: signed-out Library, Learn,
  Worksheets, Tutor, Account and registration through the real app root;
  and, in the app shell, signed-in Library, review prompt, answer and
  completion, saved sessions empty, list and transcript, Learn, Worksheets
  with and without requests, Answer grading, Tutor starters, answer and
  failed turn, Account and deletion confirmation. A pixel counts as changed
  when any channel moves by more than 2. A screen fails when more than
  0.02% of its pixels change (64 px), or when its size changes or its golden
  is missing. `GoldenTest` checks these thresholds, that the goldens match
  the screen list exactly, and that a real screen in the wrong scheme fails.
  Changing the dark `primary` token by 4 in the blue channel failed all 22
  dark shots. Limits: signed-in screens render without the app root,
  because the root cannot sign in without a network. So the Worksheets and
  Answer grading switch row is not captured. The deletion warning paragraph
  is masked because the app computes its deadline from `Instant.now()`.
  Signed-out Account shots are skipped when the build sets a non-default
  `API_BASE_URL`. `RemoteStudy` is not reachable from the app and is not
  captured. The goldens were recorded on Linux x86_64. The change is
  test-only, so it cannot affect the website_backend platform smoke test,
  which was not run here.

### Remaining

- The Worksheets and Answer grading switch is a secondary tab row under one
  Assessment title (A-05, A-06), and the signed-out Tutor uses the same
  sign-in card as Learn and Worksheets (A-14). Lesson detail
  and question detail screens do not exist in the app. Subject chips are not
  used anywhere.
- Light mode token assertions exist only for signed-in Account. Every
  screen is covered in both schemes by the screenshot suite below, which
  detects drift but does not check renders against the design tokens.
- Every card is a level 1 card (surface, 1 dp border, md shape) now that
  StudyCard matches the design-system Card (A-16). Every list screen uses
  the 16 dp gutter, 12 dp card gap and 32 dp section gap (A-17); medium and
  expanded widths still use 16 dp. Loading states are skeleton cards
  (A-18), and a reopened saved session reads as bubbles and answer cards
  (A-25). Light mode is not checked on Library or Learn.
- The device journey now captures every screen in both schemes (see
  [Device screenshots](#device-screenshots)). The docs/evidence PNGs show
  the earlier design pass and are kept as history.
- Today (J0-02, A-02) is the launch and post-sign-in screen: greeting and
  date, the flashcard due card with Start review, the latest worksheet
  request and a plan built from local state. Streak, days to the exam and
  mastery rings have no source yet and are not shown. The layout follows
  `01-home-today.png`: an app bar with the mark, the Today title and the
  Account button, a headline greeting, then Continue learning, a Flashcards
  due card with Start review at the end of the count's row, and Today's
  plan as one card of divided 48 dp rows. Plan rows open their screen with
  a chevron; the reference checkboxes are left out because no plan
  completion is stored, and the Roadmap link waits for the roadmap (A-34).
  `TodayTest` covers the content, card order, button placement and plan
  rows; the Today goldens were re-recorded. The change is client-only, so
  it cannot affect the website_backend platform smoke test, which was not
  run here.
- The Tutor has an app bar (A-11) with a context chip and a New chat menu.
  Answers split into numbered steps and bordered math blocks, with TeX
  turned into Unicode text rather than typeset (A-10), and a finished answer
  offers Make flashcard. `AnswerFormatTest` and `TutorAnswerTest` cover them.
- The roadmap and mastery rings, PYQ search filters,
  timed question palette, annotated answer review and large SRS review card
  remain reference designs. The navigation rail and sidebar for medium and
  expanded widths, and badges for due cards and pending evaluations, are
  also outstanding.
- Tutor still needs typeset math (fractions and matrices read inline),
  tablet reading width, attachments, server-generated suggestions, and the
  graph, similar-question and feedback actions.
  The separate voice screen with caption card, board, orb and call controls
  remains open. The live run covered text only.
- Remaining cross-screen work includes a light theme selector, light-mode
  visual checks, consistent rounded icons, motion and reduced-motion states,
  keyboard focus, large-font and TalkBack verification.
- The [Android UI flow audit](ui-audit/android.md) files 38 defects
  against the Stitch reference screens, with severity, evidence and code
  references. `tools/test_ui_audit.py` checks its structure and references.
  A-29 (age checkbox label outside the toggle), A-28 (registration
  controls below the privacy card) and A-30 (deletion confirmation styled
  as a normal action) are fixed and covered by `AccountFormsTest`. A-22
  (review session layout) and A-24 (review save error colour) are fixed and
  covered by `ReviewThemeTest`. A-23 (review entry without a due count) is
  fixed and covered by `ReviewThemeTest`, A-27 (unthemed answer grading) by
  `GradingThemeTest` and A-04 (light window on cold start) by
  `WindowThemeTest`. A-21 (Library title) is fixed by the Library and Learn
  restyle and covered by `LibraryLearnThemeTest`. A-32 ("Signed in as" label colour) is fixed by the
  Account restyle and covered by `AccountThemeTest`. A-08 (Tutor failed
  turns and raw error codes), A-07 (composer underline and label) and A-09
  (blank empty conversation) are fixed and covered by `TutorStatesTest`.
  A-16 (StudyCard off the Card spec) is fixed and covered by
  `StudyCardTest`. A-31 (sign-in keyboards, autofill, password reveal and
  IME Done) and A-33 (scheduled-deletion notice layout) are fixed and
  covered by `AccountInputTest`. A-05 (Assessment switch without a selected
  state), A-06 (repeated Assessment header) and A-14 (bare signed-out Tutor
  button) are fixed and covered by `AssessmentHubTest`. A-26 (a tab switch
  discards an open review) is fixed and covered by `ReviewTabTest`, and
  A-12 (pill Save session and Play reply) and A-15 (dark mode detected by
  colour) by `TutorAppearanceTest`. A-25 (saved chats reopened as a raw
  transcript) is fixed and covered by `SessionLibraryTest`: saves store the
  turns as JSON in the existing `transcript` column, with no schema change,
  and older rows are split on their "You · " lines. A-18 (spinners) and
  A-17 (20 dp gutter, no section gap) are fixed and covered by
  `ListLayoutTest`. A-01 (top tab row instead of the bottom bar and mic
  FAB) is fixed and covered by `StudyShellTest`. A-02 (no Today screen,
  sign-in landing on Worksheets) is fixed and covered by `TodayTest`, and
  A-10 (plain-text answers) and A-11 (Tutor heading instead of an app bar)
  by `AnswerFormatTest` and `TutorAnswerTest`. These sixteen are client-only and change no
  request, so they cannot affect the website_backend platform smoke test,
  which was not run here. Stop and the camera button were split out as A-36 and A-37, and the
  remaining answer actions as A-38. These three, A-03 and A-34 are blocked
  (see Gates and risks). The other 4 stay open, and the test checks that
  each fixed entry names its test.
