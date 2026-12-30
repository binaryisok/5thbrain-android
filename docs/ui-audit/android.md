# Android UI flow audit

Audit date: 2026-12-29. App revision: `c673747` (main). Reference revision:
website_frontend
[`b474123`](https://github.com/binaryisok/website_frontend/tree/b474123e83926d560658ec875825780829d1df1d/design-system),
`design-system/screens/` (Stitch output, 13 screens), `screens.md`,
`design-system.md` and `handoff.md`.

## Method and limits

- Compared the two emulator captures in [docs/evidence](../evidence/) with the
  Stitch PNGs, then read every Compose screen in `app/src/main` against the
  screen inventory (`screens.md`), the component rules (`design-system.md`)
  and the Compose mapping (`handoff.md`).
- The evidence PNGs come from live journey run 52558004117 at `0aca61e`.
  `Tutor.kt` has not changed since then, so `tutor-reply.png` matches the
  current code. `signed-in-home.png` predates the card restyle of the
  Worksheets screen (`b0f21a7`, `88973df`), so findings about that screen
  come from the code and are marked "code only".
- No emulator or device was available on this box (no KVM), so no new
  captures were taken. Light mode, font scale and TalkBack were checked in
  code only.
- Reference screens show features the app has not built yet (Today, roadmap,
  PYQ search, test-taking, annotated review, voice tutor). Those are listed
  once under [Missing reference screens](#missing-reference-screens) and are
  not repeated as defects. `docs/plan.md` already tracks them.

Code paths are relative to `app/src/main/java/dev/fifthbrain/` unless they
start with `app/` or `docs/`. Line numbers refer to `c673747`.

### Fix order

Defects are fixed in severity order. Within a severity, defects that stop or
mislead a student inside an account flow go first, ahead of layout and
navigation departures: A-28 hides the Register button below the fold and
A-30 styles the irreversible deletion like a routine action. After the
review session (A-22), A-23 and A-27 came next because they mislead the
student about what is due and whether grading failed, followed by A-04.
The Tutor followed: A-08 first, because raw error codes and a dead failed
turn mislead the student, then A-07 and A-09. The parts of A-07 and A-08
that need frames the active tutor socket does not have were split out as
A-37 and A-36. The S2 defects still open after that (A-01, A-02, A-03,
A-10, A-34) each need a new screen, route or renderer rather than a fix to
an existing one, so A-16 came next as the last S2 fix to existing screens,
followed by the S3 account-flow defects A-31 and A-33. Then came the S3
fixes to existing screens that `docs/plan.md` still listed as unthemed:
A-05 first, because the Assessment switch hides which view is open and
loses it on a tab change, then A-06 in the same header and A-14. Next
came A-26, because a tab switch throws the student out of a review, then
the Tutor fixes A-12 and A-15, which change existing controls only. A-13
needs a level source from the recorder and a timer, so it waits. A-25
came next, because a reopened saved chat showed internal turn markers,
then A-18 and A-17, the last S3 fixes to existing list screens. A-01
followed as the first of the S2 defects that need new structure, because
every screen sits in the shell. A-02 came next, because sign-in left the
student on an empty form, then A-10. A-03 and A-34 were skipped: their
screens read the v2 lessons, questions, assessments and flashcard routes,
which need a v2 (Supabase) access token that the app's v1 sign-in does not
issue, so they are recorded as blocked in `docs/plan.md`. A-11, the first
open S3 defect, followed on the Tutor screen A-10 had just changed. The
answer actions A-10 could not build were split out as A-38. A
fixed defect
keeps its entry, gains a **Status** line naming the test that covers it, and
shows Fixed in the summary. Line numbers in a fixed entry still refer to
`c673747`.

### Severity

- **S1**: a user cannot finish a flow, or the screen fails an accessibility
  requirement that blocks use.
- **S2**: the flow works but the screen departs from the reference in a way
  that changes how it is used (missing state, wrong hierarchy, wrong action
  style, misplaced control).
- **S3**: token, spacing or style drift that does not change behaviour.

## Summary

| ID | Sev | Screen | Defect | Status |
|---|---|---|---|---|
| A-01 | S2 | Shell (J0-01) | Top tab row with different destinations instead of the bottom bar and mic FAB | Fixed |
| A-02 | S2 | Shell (J0-02) | Sign-in lands on Worksheets; there is no Today screen | Fixed |
| A-03 | S2 | Learn, Assessment | Lesson, question, test and deck screens exist in code but no route reaches them (blocked: needs v2 sign-in) | Open |
| A-04 | S2 | Launch (J1-01) | Window theme is Material Light, so cold start can flash white before dark content | Fixed |
| A-05 | S3 | Assessment | Worksheets and Answer grading switch has no selected state and resets on tab change | Fixed |
| A-06 | S3 | Assessment | The same name is repeated three times in the header stack | Fixed |
| A-07 | S2 | Tutor (J2-02) | Composer shows a focus underline and floating label; no camera button or placeholder | Fixed |
| A-08 | S2 | Tutor (J2-02) | No Stop while streaming, no retry on a failed turn, raw error codes | Fixed |
| A-09 | S2 | Tutor (J2-01) | Empty conversation is blank: no starter prompts or suggestion chips | Fixed |
| A-10 | S2 | Tutor (J2-02) | Answers are plain text: no math, no numbered steps, no action row | Fixed |
| A-11 | S3 | Tutor (J2-02) | In-content heading instead of an app bar with context chip and menu | Fixed |
| A-12 | S3 | Tutor | Save session and Play reply use pill buttons | Fixed |
| A-13 | S3 | Tutor | Recording shows no level, timer or limit | Open |
| A-14 | S3 | Tutor | Signed-out Tutor is a bare button with raw padding | Fixed |
| A-15 | S3 | Tutor | Dark mode is detected by comparing the background colour | Fixed |
| A-16 | S2 | All cards | StudyCard uses surface-2, a 14 dp radius and no border; spec card is surface, 10 dp, 1 px border | Fixed |
| A-17 | S3 | All lists | 20 dp gutter and 16 dp card gap instead of 16 dp and 12 dp | Fixed |
| A-18 | S3 | Library, sessions, review | Loading uses spinners, not skeletons | Fixed |
| A-19 | S3 | Theme | ColorScheme roles differ from handoff.md (surfaceTint, tertiary, inversePrimary, onSecondaryContainer) | Open |
| A-20 | S3 | Theme | Theme is fixed to dark; no system or in-app choice | Open |
| A-21 | S3 | Library | Title uses the web page title size | Fixed |
| A-22 | S2 | Review session (J7-02) | No card, grade buttons inline instead of in thumb reach, two grades, no progress | Fixed |
| A-23 | S2 | Review home (J7-01) | No due count before starting; "All caught up" has no next due time | Fixed |
| A-24 | S3 | Review session | Save failure text is not in the error colour | Fixed |
| A-25 | S3 | Library, saved sessions | Saved sessions is a bare text link; transcripts show raw "You ·" markers | Fixed |
| A-26 | S3 | Review session | Leaving the Library tab mid-review discards the review | Fixed |
| A-27 | S2 | Answer grading | Screen is unthemed and errors are not marked as errors | Fixed |
| A-28 | S2 | Account, registration | Register button and age checkbox render below the privacy card | Fixed |
| A-29 | S1 | Account, registration | Age checkbox label is not part of the toggle | Fixed |
| A-30 | S2 | Account (J8-02) | Confirm deletion is a primary button; deletion warning is plain text | Fixed |
| A-31 | S3 | Account, sign-in | Email field has no email keyboard or autofill; password has no reveal | Fixed |
| A-32 | S3 | Account | "Signed in as" label uses the teal secondary colour | Fixed |
| A-33 | S3 | Account, blocked | Blocked-account notice and its Export button keep the old layout | Fixed |
| A-34 | S2 | Learn (J3-01, J3-04) | Learn is a topic form; no roadmap or lesson reader (blocked: needs v2 sign-in) | Open |
| A-35 | S3 | Evidence | Worksheets capture is stale and five screens have no capture | Open |
| A-36 | S2 | Tutor (J2-02) | No Stop while a reply streams (blocked: tutor socket v1 has no interrupt frame) | Open |
| A-37 | S2 | Tutor (J2-02) | Composer has no camera or attach button (blocked: tutor socket v1 has no image frame) | Open |
| A-38 | S2 | Tutor (J2-02) | Answer action row has no Show graph, Similar PYQ or feedback (blocked: no tutor frames or v1 routes) | Open |

## Shell and navigation

### A-01 · Top tab row instead of the bottom bar and mic FAB

- **Severity:** S2
- **Reference:** J0-01; `01-home-today.png`, `02-tutor-chat.png`, `11-assessment-tests-hub.png`, `13-flashcards-review-home.png`
- **Evidence:** `docs/evidence/signed-in-home.png`, `docs/evidence/tutor-reply.png`
- **Code:** `Study.kt:22-28`, with the tab row at lines 269-331 of `c673747`. After the Assessment hub change it was lines 258-320. The bottom bar and FAB now live in `StudyShell.kt`.
- **Expected:** On compact width, a bottom bar with Today, Learn, Tutor,
  Practice and Review, each with a rounded icon and label, a filled pill on
  the selected item, and a global mic FAB. Account sits under settings.
- **Actual:** A raised text-only tab row at the top with Library, Learn,
  Assessment, Tutor and Account. The selected underline spans the weighted
  tab width, not the label. There is no mic FAB, and the top bar takes 64 dp
  that the reference gives to content.
- **Status:** Fixed. `StudyShell` (`StudyShell.kt`) replaces the top tab row with a bottom bar on `surface-2`: Learn, Tutor, Practice (the Assessment hub), Review (the Library and flashcard review) and Account, each with a rounded line icon and a small label in an equal 56 dp slot, and a `primary-container` pill behind the selected icon and label. A 56 dp round mic FAB in `primary` floats 16 dp above the bar at the end edge; it opens Tutor and, signed in, starts recording a voice question once. It is left out on Tutor, whose composer has its own mic, and on signed-in Learn and an open review, whose pinned bottom actions it would cover. Today does not exist yet (A-02), so Account keeps the fifth slot until it can move under settings, and badges wait for due and evaluation counts. `app/src/test/java/dev/fifthbrain/StudyShellTest.kt` checks the order, slot sizes and one-line labels at 320 dp, the pill and label colours in both schemes, the FAB size, position and colour, the voice start and where the FAB hides; the goldens were re-recorded.

### A-02 · Sign-in lands on Worksheets; there is no Today screen

- **Severity:** S2
- **Reference:** J0-02; `01-home-today.png`
- **Evidence:** `docs/evidence/signed-in-home.png`
- **Code:** `Study.kt:67`
- **Expected:** Every journey starts from Today (greeting, streak,
  days-to-exam chip, continue learning, flashcards due, today's plan,
  mastery rings).
- **Actual:** A successful sign-in sets `page = Page.Assessment`, so the
  student lands on an empty worksheet form with no context about what to do
  next.
- **Status:** Fixed. `Today` (`Today.kt`) is the first bar item and the screen the app opens on and returns to after sign-in. It shows a time-of-day greeting with the date, the flashcard due card (the Library's "N cards due · ~M min" with Start review, which opens the session in the Review tab, or "All caught up" with the next due time), the latest worksheet request under "Continue learning" when signed in, and "Today's plan": due cards first, then the unfinished worksheet or a new practice set, then a tutor question, or Sign in when signed out. Each row opens its tab. Account left the bar for a 48 dp button in Today's header, so the bar holds Today, Learn, Tutor, Practice and Review as in the reference; on Account no bar item is selected. Streak, days to the exam and mastery rings are left out because neither the device nor the active v1 contract has a source for them. The layout follows the reference order: an app bar (mark, Today title, Account), the greeting, Continue learning, Flashcards due with Start review beside the count, and Today's plan as one card of divided rows with chevrons; checkboxes and the Roadmap link are left out because no plan completion is stored and the roadmap is blocked (A-34). `app/src/test/java/dev/fifthbrain/TodayTest.kt` checks the app bar, the card order, Start review's placement, the plan rows, the landing tab, greeting and date on a fixed clock, the due card and Start review, the caught-up and empty states, the plan order, the Account button and that each plan row opens its tab; `StudyShellTest` checks the new bar order. Landing on Today after a real sign-in is checked only by the release journey on CI, because the Robolectric root cannot sign in without a server.

### A-03 · Lesson, question, test and deck screens are unreachable

- **Severity:** S2
- **Reference:** J3-04 `10-learn-lesson-reader.png`, J5-01 `11-assessment-tests-hub.png`, J7-01 `13-flashcards-review-home.png`
- **Evidence:** code only
- **Code:** `Remote.kt:76`, `Study.kt:59-116`, `app/src/test/java/dev/fifthbrain/JourneyTest.kt:51`
- **Expected:** Learn opens lessons, Practice opens the tests hub and
  question detail, and Review lists decks and due cards.
- **Actual:** `RemoteStudy` implements Lessons, Lesson, Questions,
  Question, Assessments, Assessment, Decks, Cards and Due, but only
  `JourneyTest` renders it. `Study` never calls it, so none of these screens
  can be opened in the app. If this is gated on the v2 backend on purpose,
  record the gate in `docs/plan.md`; otherwise add the routes.
  Blocked: the routes are v2 operations (`network/contract.json`) that take
  a Supabase access token. The app signs in through the v1 contract
  (`network/openapi.json`), whose tokens the v2 routes do not accept, so a
  route would only show authentication errors. Recorded as blocked in
  `docs/plan.md` until the app moves to v2 sign-in.

### A-04 · Cold start can flash a light window

- **Severity:** S2
- **Reference:** J1-01 ("stays dark-themed unless the system is in light mode")
- **Evidence:** code only; not captured
- **Code:** `app/src/main/AndroidManifest.xml:6`, `MainActivity.kt:20-22`
- **Expected:** System splash with the logo on the dark `bg`, then dark
  content.
- **Actual:** The application theme is
  `@android:style/Theme.Material.Light.NoActionBar`, so the window
  background before the first Compose frame is light. The SplashScreen API
  is not used. Edge-to-edge bars are dark, which makes the light window more
  visible. Confirm on a device with a slow cold start.
- **Status:** Fixed. The manifest uses `Theme.FifthBrain`, a dark Material window theme whose window and colour backgrounds are the dark `bg` token, with transparent system bars. On API 31+ the system splash also uses `bg` as its background. The SplashScreen library and a custom splash logo are not added; the system splash shows the app icon. `app/src/test/java/dev/fifthbrain/WindowThemeTest.kt` resolves the manifest theme and the launched activity's window background against `DarkColors.bg`. A slow cold start on a device is still unchecked.

### A-05 · Worksheets and Answer grading switch has no selected state

- **Severity:** S3
- **Reference:** `11-assessment-tests-hub.png` (secondary tabs with an underline on the selection)
- **Evidence:** `docs/evidence/signed-in-home.png` (both labels in primary blue)
- **Code:** `Study.kt:105-110`
- **Expected:** A secondary tab row or segmented control that marks the
  current view.
- **Actual:** Two `TextButton`s with identical styling, so the student
  cannot tell which view is open. `grading` is a plain `remember` inside
  the Assessment branch, so switching to another tab and back always returns
  to Worksheets.
- **Status:** Fixed. `AssessmentHub` (`AssessmentHub.kt`) puts Worksheets and Answer grading in a secondary tab row on the page background: 48 dp tabs, the selected one in `primary` with a 2 dp `primary` underline across it, the other in `text-2`, over a 1 dp `border` divider. The open view is `rememberSaveable` state in `Study`, so it survives leaving the Assessment tab and resets to Worksheets on sign-in or sign-out. `app/src/test/java/dev/fifthbrain/AssessmentHubTest.kt` checks the selected states, the underline pixels under the selected tab only, and that Answer grading is still open after visiting Library.

### A-06 · Repeated name in the Assessment header

- **Severity:** S3
- **Reference:** `11-assessment-tests-hub.png` (one title, then tabs)
- **Evidence:** `docs/evidence/signed-in-home.png`
- **Code:** `Study.kt:107-110`, `Study.kt:171`
- **Expected:** One screen title followed by the sub-navigation.
- **Actual:** The tab says Assessment, the switch says Worksheets, and the
  page heading says Worksheets again. The three rows push the form down by
  about 150 dp.
- **Status:** Fixed. The hub shows one "Assessment" heading in `titleLarge`, like the Library and Learn titles, then the secondary tabs. Worksheets and Answer grading no longer draw their own `headlineMedium` headings, so each name appears once and the form starts under the tabs. `app/src/test/java/dev/fifthbrain/AssessmentHubTest.kt` checks the single heading, that "Worksheets" and "Answer grading" each appear once, and that the form follows the tabs.

## Tutor

### A-07 · Composer field styling

- **Severity:** S2
- **Reference:** J2-02 composer; `02-tutor-chat.png`; design-system.md "Composer"
- **Evidence:** `docs/evidence/tutor-reply.png` (blue underline clipped by the rounded corners, floating "Ask a question" label)
- **Code:** `Tutor.kt:356-378`
- **Expected:** An elevation-2 composer with radius `xl`, a camera/attach
  button, a borderless field with the placeholder "Ask anything, or snap a
  question", and the 48 dp mic button.
- **Actual:** A filled `TextField` sits inside the `xl` Surface. Only
  `unfocusedIndicatorColor` is cleared, so the focused indicator line draws
  across the bottom and is cut off by the corners. The field uses a label
  rather than a placeholder, so the label jumps above the cursor on focus.
  There is no attach or camera button.
- **Status:** Fixed. The composer field (`ComposerField` in `TutorParts.kt`) is borderless: container and indicator colours are transparent in every state, so no line draws when focused, and it shows the placeholder "Ask anything" in `text-3` instead of a floating label. The placeholder leaves out "or snap a question" until photo questions exist. The camera or attach button needs an image frame that the active tutor socket does not have, so it moved to A-37. `app/src/test/java/dev/fifthbrain/TutorStatesTest.kt` checks the placeholder, the absence of the old label, and that no primary-colour pixel draws along the bottom of the focused field.

### A-08 · Streaming and error states

- **Severity:** S2
- **Reference:** J2-02 states: streaming, stopped, error with retry, rate limited, offline queue
- **Evidence:** code only
- **Code:** `Tutor.kt:229-247`, `Tutor.kt:344-345`, `Tutor.kt:381`
- **Expected:** A Stop control while a reply streams, a retry on a failed
  turn, readable messages for rate limiting and offline.
- **Actual:** While streaming, the screen shows an indeterminate progress
  bar and disables input, with no way to stop. A failed turn shows "Tutor
  turn failed." with no retry for that turn. A `TutorError` shows the raw
  `code · request_id` string to the student. Rate limiting and offline have
  no distinct message.
- **Status:** Fixed. A failed turn reads "The tutor stopped before finishing this answer." with a 48 dp outlined Try again button. Try again removes the failed turn and its partial answer and sends the same question under a new `client_message_id`. Socket errors map to plain text (`TutorError.problem()` in `TutorParts.kt`): `QUOTA` reads as a limit with no retry, `BUSY`, `CONFLICT` and `INTERNAL_ERROR` offer Try again, and `BAD_REQUEST` puts the question back in the composer. The request id shows as a muted "Reference …" line instead of the raw `code · request_id`. A connection that fails with an unknown host, refused connection or no route reads as offline, and says a question in flight is sent again on reconnect. Stop needs an interrupt frame that the active tutor socket does not have, so it moved to A-36. `app/src/test/java/dev/fifthbrain/TutorStatesTest.kt` checks the retry path, the rate-limit, busy and bad-request texts and the offline message.

### A-09 · Empty conversation is blank

- **Severity:** S2
- **Reference:** J2-01 empty state ("starter prompts per subject"); suggestion chips in `02-tutor-chat.png`
- **Evidence:** code only
- **Code:** `Tutor.kt:259-264`
- **Expected:** Starter prompts on a new conversation and follow-up
  suggestion chips above the composer.
- **Actual:** A new conversation shows only the "Tutor" heading above an
  empty area. Nothing suggests what to ask.
- **Status:** Fixed. An empty conversation shows "Start with a question" and one starter prompt per subject (Physics, Chemistry, Maths), each a 48 dp outlined row with an 8 dp subject-colour dot and the subject name. After a complete answer, "Explain step by step" and "Try a harder one" suggestion chips (radius `full`, 32 dp) sit above the composer. Tapping a starter or chip sends it as a text turn, and both are disabled while a turn is running or the socket is disconnected. The follow-ups are fixed text because the tutor socket sends no suggestions. `app/src/test/java/dev/fifthbrain/TutorStatesTest.kt` checks the starters, that a tap sends the prompt, that starters leave after the first turn and that a chip sends a follow-up.

### A-10 · Answers are plain text

- **Severity:** S2
- **Reference:** J2-02; `02-tutor-chat.png`; design-system.md "Numbered steps", "TutorMessage"
- **Evidence:** `docs/evidence/tutor-reply.png` ("Step 1: 2 + 2 = 4." as one plain line)
- **Code:** `Tutor.kt:279-292`
- **Expected:** KaTeX-rendered steps with step numbers in `text-3`, math
  blocks on `math.block-bg`, and an action row (Show graph, Similar PYQ, Make
  flashcard, thumbs up/down) under each answer.
- **Actual:** The answer card renders the raw text in the `reading` style.
  There is no math rendering, no step list and no action row. `docs/plan.md`
  lists math rendering as remaining work; this entry records the visible
  gap against the reference.
- **Status:** Fixed. `answerBlocks` (`AnswerFormat.kt`) splits an answer into paragraphs, numbered steps ("Step 2:", "**Step 2:**" or "2." at the start of a line) and display math (`$$…$$` or `\[…\]`). Steps draw their number in `text-3` in a column left of the text, and display math sits in a bordered `math.block-bg` block in `math.ink`. Inline and display TeX is turned into Unicode text (`\frac{1}{2}mv^2` reads 1/2mv², Greek letters, operators, roots, sub- and superscripts), so no raw TeX or dollar signs reach the screen; there is no TeX layout engine, so fractions read inline and KaTeX output is not matched. An unclosed `$$` stays text while the reply streams. Under each finished text answer, a 48 dp Make flashcard chip saves the question and answer to the device deck once. Show graph, Similar PYQ and thumbs up/down need frames or routes the active backend does not have and moved to A-38. `app/src/test/java/dev/fifthbrain/AnswerFormatTest.kt` covers the parsing and TeX conversion; `app/src/test/java/dev/fifthbrain/TutorAnswerTest.kt` checks the step numbers and colour, the math block pixels, that no TeX reaches the screen, the saved flashcard and that actions wait for the answer to finish.

### A-11 · Heading instead of an app bar

- **Severity:** S3
- **Reference:** `02-tutor-chat.png` (app bar with "Tutor", a context chip and a menu)
- **Evidence:** `docs/evidence/tutor-reply.png`
- **Code:** `Tutor.kt:259`
- **Expected:** An app bar row holding the title, the topic context chip
  and an overflow menu.
- **Actual:** A 26 sp `headline` sits inside the scroll column under the
  tab row. With the keyboard open it takes space from the thread and carries
  no context.
- **Status:** Fixed. `TutorBar` (`TutorBar.kt`) replaces the heading with a 56 dp app bar: "Tutor" as a `titleLarge` heading, a pill context chip on `surface-2` with a 1 dp border, and a 48 dp overflow button at the end whose menu offers New chat. The chip names the starter's subject when the chat began from a starter, otherwise the first question's first line, and "New chat" before the first turn; TalkBack reads it as "Chat topic: …" so the question text is not found twice. New chat starts a fresh connection and thread from the app root and is disabled while the thread is empty or a turn runs. The tutor socket has no topic metadata, so the chip cannot name a syllabus chapter. `app/src/test/java/dev/fifthbrain/TutorAnswerTest.kt` checks the heading, bar height, chip labels, menu button size and position, and the New chat callback and its disabled state.

### A-12 · Pill buttons for Save session and Play reply

- **Severity:** S3
- **Reference:** design-system.md "Button: radius md"; "Chip: radius full"
- **Evidence:** `docs/evidence/tutor-reply.png` (Save session pill)
- **Code:** `Tutor.kt:301-302`, `Tutor.kt:323-341`
- **Expected:** Outlined buttons with the 10 dp `md` radius, or chips in
  the answer action row.
- **Actual:** Save session sets `Shape.full`, and Play reply uses the
  Material default pill shape. Pills are reserved for chips.
- **Status:** Fixed. Save session and Play reply are outlined buttons in the `md` (10 dp) shape with a 48 dp minimum height, so the pill shape is left to the follow-up chips. They stay below the answer rather than moving into an answer action row, which waits for A-10. `app/src/test/java/dev/fifthbrain/TutorAppearanceTest.kt` checks both heights and samples the top border 12 dp in from the left edge, where an `md` corner is already straight and a pill would still be curving. The TutorAnswer goldens were re-recorded.

### A-13 · Recording state has no feedback

- **Severity:** S3
- **Reference:** J1-10 (level meter), J2-04 (session timer)
- **Evidence:** code only
- **Code:** `Tutor.kt:382-393`, `Tutor.kt:400-403`
- **Expected:** A visible level or listening indicator in `voice.listening`
  and the elapsed time against the 60 s limit.
- **Actual:** The mic button turns into a teal "Finish and send" button.
  The 60 s limit appears only in the content description, and at the limit
  the recording ends and is sent without warning.

### A-14 · Signed-out Tutor

- **Severity:** S3
- **Reference:** the signed-out card pattern already used by Learn and Worksheets
- **Evidence:** code only
- **Code:** `Study.kt:69-73`
- **Expected:** The same StudyCard with one line of explanation and a
  full-width 48 dp Sign in button.
- **Actual:** A default `Button("Sign in to chat")` with a raw `20.dp`
  padding and no explanation.
- **Status:** Fixed. The signed-out Tutor uses `SignInPrompt` (`AssessmentHub.kt`), the card Learn and Worksheets already showed: a level 1 StudyCard in the 20 dp gutter with "Sign in to ask the tutor and save your chats." and a full-width 48 dp Sign in button in the `md` shape that opens Account. Learn and Worksheets now call the same composable. `app/src/test/java/dev/fifthbrain/AssessmentHubTest.kt` checks the text, the button bounds and height, the card fill and border pixels, and that the button opens Account.

### A-15 · Dark mode detected by colour comparison

- **Severity:** S3
- **Reference:** handoff.md (`StudyTheme` CompositionLocal for extended tokens)
- **Evidence:** code only
- **Code:** `Tutor.kt:251-253`
- **Expected:** Elevation choices read from a theme value.
- **Actual:** `dark` is `colors.background == DarkColors.bg`. Any change
  to the dark background token, or a high-contrast scheme, silently
  switches the Tutor to light-mode shadows with no borders.
- **Status:** Fixed. `StudyTheme` provides `LocalStudyDark` (`theme/StudyTheme.kt`), and the Tutor reads it for the card borders, shadows, starter dot colours and placeholder colour instead of comparing `background` with `DarkColors.bg`. Other extended tokens are not moved into a CompositionLocal here. `app/src/test/java/dev/fifthbrain/TutorAppearanceTest.kt` renders the Tutor in a dark theme whose scheme has another background and checks the answer card still draws its `border` column, then a light theme on the dark background colour and checks it draws none.

## Cards, spacing and theme

### A-16 · StudyCard does not match the Card component

- **Severity:** S2
- **Reference:** design-system.md "Card: elevation 1, radius md, padding 16"; elevation table (dark level 1 = `surface` + border); every reference PNG shows outlined cards
- **Evidence:** code only for the restyled screens
- **Code:** `StudyCard.kt:13-14`, `StudyCard.kt:31-32`
- **Expected:** `surface` (#161A20) with a 1 px `border` (#2E3540) and a
  10 dp radius.
- **Actual:** `surfaceContainer` (surface-2, the elevation-2 colour used by
  the composer and the tab bar), `shapes.large` (14 dp, the sheet and dialog
  radius) and no border. Cards and raised bars share one level, and on the
  dark background the card edges are low contrast. `docs/plan.md` describes
  the current values, so the plan and the design system disagree. Decide
  which wins and update `ScreenTokensTest` with it.
- **Status:** Fixed. The design system wins. Both `StudyCard` overloads draw `surface` with a 1 dp `border` (`outlineVariant`) and the `md` (10 dp) shape, the same as the level 1 cards in Library, Learn and Account, so Worksheets, Answer grading, saved sessions, the review completion card and the signed-out prompts now match the reference. A caller can still pass another border colour. The 20 dp gutter on those screens stays (A-17). `app/src/test/java/dev/fifthbrain/StudyCardTest.kt` samples the fill, border, gutter and md corner of the static, tappable and empty cards in both schemes; `ScreenTokensTest` and `GradingThemeTest` now expect the surface fill and border column, and the screenshot goldens were re-recorded.

### A-17 · Gutter and card spacing

- **Severity:** S3
- **Reference:** design-system.md "Screen gutter 16 (compact)", "Between cards in a list 12"
- **Evidence:** code only
- **Code:** `Study.kt:168-169`, `Learn.kt:21-22`, `Library.kt:51-52`, `AccountPanel.kt:114`, `SavedSessions.kt:35`, `Study.kt:82`
- **Expected:** 16 dp page gutter on compact width, 12 dp between cards,
  32 dp between sections.
- **Actual:** 20 dp gutter (`Spacing.s5`) and 16 dp between all items, with
  no larger gap between sections.
- **Status:** Fixed. `PageGutter` (16 dp), `CardGap` (12 dp) and `SectionGap` (32 dp) in `StudyCard.kt` set the spacing of Worksheets, Answer grading, signed-out Account, saved sessions, the Assessment title and the signed-in prompts, and Library and Learn now use the same constants. `SectionHeader` pads its top by 20 dp so that, with the 12 dp list gap, sections start 32 dp after the previous card; the "Requests" and "Submissions" headings use it. Signed-in Account keeps its 24 dp between rows of the page, because there the title and profile card share that gap. Medium and expanded widths still get the 16 dp gutter until the adaptive navigation work (A-01). `app/src/test/java/dev/fifthbrain/ListLayoutTest.kt` checks the 16 dp gutter and border column, the 32 dp gap before "Requests" and "Saved cards" and the 12 dp gap between request cards; `ScreenTokensTest`, `GradingThemeTest`, `AccountInputTest` and `AssessmentHubTest` now expect the 16 dp gutter, and the goldens were re-recorded.

### A-18 · Spinners instead of skeletons

- **Severity:** S3
- **Reference:** screens.md "Global states: loading (skeletons, not spinners)"
- **Evidence:** code only
- **Code:** `Library.kt:151`, `SavedSessions.kt:42`, `Review.kt:36`
- **Expected:** Skeleton rows in the shape of the cards being loaded.
- **Actual:** A bare `CircularProgressIndicator` at the top left of the
  list.
- **Status:** Fixed. `SkeletonCard` (`StudyCard.kt`) is a level 1 card holding a short label bar and text bars in surface-3. Library shows two while its cards load, saved sessions three, and a review session opened before its cards load shows one in the flashcard's `lg` shape at 60% of the viewport. Skeletons do not shimmer, so reduced motion needs no variant; TalkBack reads each as one indeterminate progress node ("Loading cards", "Loading saved sessions"). No `CircularProgressIndicator` is left in the app. `app/src/test/java/dev/fifthbrain/ListLayoutTest.kt` holds each screen in its loading state and checks that the only indeterminate progress nodes are the labelled skeletons, their gutter, border, surface and bar pixels, and the review skeleton height.

### A-19 · ColorScheme roles differ from handoff.md

- **Severity:** S3
- **Reference:** handoff.md "ColorScheme mapping"
- **Evidence:** code only
- **Code:** `theme/Color.kt:69-90`, `theme/Color.kt:163-184`, `Study.kt:261-267`
- **Expected:** `surfaceTint = Color.Transparent`, `tertiary` = Maths
  violet (marked-for-review), `inversePrimary` = the other theme's primary,
  `onSecondaryContainer` = secondary.
- **Actual:** `surfaceTint = primary`, so any component with tonal
  elevation (the `ElevatedCard`s in Grading and Remote, menus, dialogs) gets
  a blue cast that does not match the surface tokens. `tertiary = success`,
  and `statusColor` relies on that for "succeeded", so fixing the mapping
  needs a success colour from the extended tokens. `inversePrimary` is
  `onPrimary` and `onSecondaryContainer` is `text`.

### A-20 · Theme fixed to dark

- **Severity:** S3
- **Reference:** handoff.md (`darkTheme = isSystemInDarkTheme()`, in-app System/Dark/Light); J8-04
- **Evidence:** code only
- **Code:** `theme/StudyTheme.kt:9`, `MainActivity.kt:23`
- **Expected:** Follow the system by default, with an in-app override.
- **Actual:** `StudyTheme(dark = true)` is the only call. Students in light
  mode get dark screens with no way to change it. Already listed in
  `docs/plan.md`; recorded here for the audit trail.

### A-21 · Library title size

- **Severity:** S3
- **Reference:** design-system.md type scale (`headline` 26 for mobile screen titles; `headline-lg` 32 for web page titles); `09-library-collections.png`
- **Evidence:** code only
- **Code:** `Library.kt:56`
- **Expected:** "Library" in `headline` (headlineMedium), as on every
  other screen.
- **Actual:** "JEE study" in `headlineLarge` (32 sp) with "My flashcards"
  underneath. The title does not name the tab.
- **Status:** Fixed. Library and Learn are titled after their tabs, as heading nodes in `titleLarge`, the same style as the restyled Account title and close to the reference's 20 px `headline-sm`. A muted line under each title says what the screen holds. The Library and Learn restyle also moves both screens to level 1 cards in a 16 dp gutter with 12 dp between cards (A-16 and A-17 stay open for the other screens). `app/src/test/java/dev/fifthbrain/LibraryLearnThemeTest.kt` checks the heading, its size and colour, and that "JEE study" and "Study topics" are gone.

## Flashcards and Library

### A-22 · Review session layout

- **Severity:** S2
- **Reference:** J7-02; `08-flashcard-review.png`; design-system.md "Flashcard", "Minimum touch target (SRS buttons use 56)", SRS colours
- **Evidence:** code only; the journey reviews a card but captures no screenshot
- **Code:** `Review.kt:30-40`, `Review.kt:63-80`
- **Expected:** A full-screen flashcard (radius `lg`, at least 60% of the
  viewport) with a close button, progress (`12 / 38`) and a deck chip.
  Prompt and answer are labelled inside the card. Four 56 dp grade buttons
  (Again, Hard, Good, Easy) in SRS colours with their intervals sit at the
  bottom in thumb reach.
- **Actual:** The prompt is a headline and the answer a title, both
  directly on the background with no card. Reveal and the grade buttons
  follow the text, so their position moves with the length of the answer.
  There are two default 40 dp buttons (Again outlined, Good filled) with no
  intervals. There is no progress or deck information. The top tab row stays
  visible, and exit is a "Back to library" text button. The scheduler has
  two grades by design (M2), but the reference layout and intervals still
  apply to those two.
- **Status:** Fixed. The session shows a close button, a teal progress bar with a tabular `reviewed / total` count and a "My flashcards" deck chip. The prompt and answer are labelled inside a `surface` card with a 1 dp border, radius `lg` and at least 60% of the viewport height, and tapping the card reveals the answer. Reveal, then Again (outlined, `srs.again`) and Good (filled, `srs.good`) with their intervals, are 56 dp buttons at the bottom of the screen. The scheduler keeps its two grades, and the top tab row stays visible (tracked by A-26). `app/src/test/java/dev/fifthbrain/ReviewThemeTest.kt` checks the type styles, card colours, border and height, button heights and positions, SRS colours, interval labels and the progress count through completion.

### A-23 · Review entry has no due count

- **Severity:** S2
- **Reference:** J7-01; `13-flashcards-review-home.png`
- **Evidence:** code only
- **Code:** `Library.kt:64-73`, `Review.kt:37`
- **Expected:** A card with "N cards due · ~M min" and Start review. When
  nothing is due, "All caught up" with the next due time.
- **Actual:** "Review cards" appears whenever any card exists, due or not.
  If none are due, the review screen shows only the words "All caught up",
  with no next due time.
- **Status:** Fixed. Library shows a review card whenever the deck has cards. With cards due it reads "N cards due · ~M min" (about 10 s per card, rounded up) above a full-width 48 dp Start review button. With none due it reads "All caught up" and "Next card due in 3d." with no button. The caught-up card inside a session also names the next due time. The count refreshes every second from the injected clock. `app/src/test/java/dev/fifthbrain/ReviewThemeTest.kt` checks both entry states, the estimate rounding and the next due text after a session.

### A-24 · Review save error colour

- **Severity:** S3
- **Reference:** design-system.md (`error` for errors), as used by the restyled screens
- **Evidence:** code only
- **Code:** `Review.kt:78`
- **Expected:** Error colour and `bodyMedium`, like Library's save error.
- **Status:** Fixed. The save failure uses `error` and `bodyMedium` above the grade buttons, which re-enable. `app/src/test/java/dev/fifthbrain/ReviewThemeTest.kt` forces a failing save and checks the colour, size and enabled Good button.
- **Actual:** Default text colour and style.

### A-25 · Saved sessions entry and transcript

- **Severity:** S3
- **Reference:** J2-01 thread list; `02-tutor-chat.png` (bubbles and answer cards)
- **Evidence:** code only
- **Code:** `Library.kt:125`, `SavedSessions.kt:44-50`, `Tutor.kt:149`
- **Expected:** A clearly labelled entry (a card or list row), and a
  reopened session that reads like the live thread.
- **Actual:** The entry is a bare "Saved sessions" `TextButton` between the
  new-card form and the card list. An opened session renders the raw
  transcript in `bodyLarge`, including the internal "You · question"
  separators, instead of bubbles and answer cards in the `reading` style.
- **Status:** Fixed. The entry is already a full-width row with a chevron (Library restyle). Saving a chat now stores its turns as JSON (`{"version":1,"turns":[{"question","answer"}]}`) in the existing `transcript` column, so the Room schema does not change and a pasted "You · " line stays inside its own question. A reopened session draws each turn with the Tutor's own `QuestionBubble` and `AnswerCard` (`TutorParts.kt`), and the list previews the first question. Rows saved before this change are split on their "You · " lines, and text with no marker reads as one answer. `app/src/test/java/dev/fifthbrain/SessionLibraryTest.kt` checks the round trip with a pasted marker, legacy parsing, the previews, the bubble and answer card pixels and reading style with no marker left on screen, and that the Tutor saves its thread turn by turn.

### A-26 · Leaving the Library tab discards an open review

- **Severity:** S3
- **Reference:** J7-02 (full-screen session)
- **Evidence:** code only
- **Code:** `Library.kt:36`, `Study.kt:55-61`
- **Expected:** A review session either hides the shell or survives a tab
  switch.
- **Actual:** `reviewing` is `rememberSaveable` inside `Library`, which
  leaves composition when another tab is selected. Without a
  `SaveableStateHolder`, the state is dropped and the student returns to the
  library list. Graded cards are kept; only the session view is lost.
- **Status:** Fixed. The session survives a tab switch. `Study` keeps the Library's saveable state in a `SaveableStateHolder` while another tab is shown, so the open review, its reviewed count, the new-card draft and the saved-sessions view come back on return, and the revealed state of the current card is now saveable too. Signing in or out drops that state, as it resets the Assessment view. The shell stays visible during review. `app/src/test/java/dev/fifthbrain/ReviewTabTest.kt` grades one card, reveals the next, visits Tutor and Account and checks the progress, the revealed answer and the absent library list on return, and that a draft question survives a tab switch. The sign-in and sign-out reset is not covered by a test.

## Answer grading

### A-27 · Answer grading is unthemed

- **Severity:** S2
- **Reference:** J6-01, J6-05 states; design-system.md Card and Button rules
- **Evidence:** code only
- **Code:** `Grading.kt:67-130`
- **Expected:** The StudyCard layout used by Worksheets: full-width field
  and 48 dp primary button on a card, status in success/error/secondary
  colours, failures in the error colour, retry as a clear action.
- **Actual:** Raw `20.dp`/`12.dp`/`16.dp` spacing, an input that is not
  full width, a default button, Material `ElevatedCard` rows (tinted by
  A-19), and `message` and `failure` in the default text colour, so a failed
  submission looks like a normal note. The counter reads "N / 8000 bytes",
  which is not a unit students know. Already listed in `docs/plan.md` as not
  themed.
- **Status:** Fixed. Grading follows the Worksheets layout: a "Submit an answer" StudyCard with a full-width field and a 48 dp primary button, a progress bar while sending and failures in `error` `bodyMedium`. The counter reads "N / 8,000 characters" and counts code points, as the OpenAPI `maxLength` does; over the limit it turns `error`, the field is marked as an error and Submit is disabled. Submissions are StudyCards (no `ElevatedCard`) with the status in `statusColor`, feedback in the `reading` style, poll failures in `error` and full-width 48 dp outlined Retry buttons. An empty list shows a muted card. `app/src/test/java/dev/fifthbrain/GradingThemeTest.kt` checks the card layout, counter states, failure colours, status colours and retry buttons.

## Account

### A-28 · Registration controls below the privacy card

- **Severity:** S2
- **Reference:** J1-03 (the primary action follows the fields)
- **Evidence:** code only; the release journey taps Register by semantics, so it does not see the position
- **Code:** `AccountPanel.kt:285`, with the registration controls at lines 340-383 of `c673747`. After the Account restyle they are `AccountPanel.kt:311-353`.
- **Expected:** After "Create account", the age confirmation and Register
  button sit directly under the email and password fields.
- **Status:** Fixed. The age confirmation, Register and Back to sign in now take the place of the sign-in actions, directly under the fields and above the privacy card. `app/src/test/java/dev/fifthbrain/AccountFormsTest.kt` checks their order against the Password field and the privacy card.
- **Actual:** Create account hides Sign in, but the age checkbox, Register
  and Back to sign in are emitted after the Privacy and retention card. On a
  phone they land below two paragraphs of retention text and usually below
  the fold, so the form appears to have lost its button.

### A-29 · Age checkbox label is not part of the toggle

- **Severity:** S1
- **Reference:** design-system.md "Minimum touch target 48 × 48 dp"; accessibility checklist
- **Evidence:** code only
- **Code:** `AccountPanel.kt:354-357`
- **Expected:** The whole row "I confirm I am 18 or older." is one
  toggleable control with a checkbox role, so tapping the text toggles it
  and TalkBack reads the label with the state.
- **Status:** Fixed. The row is one `toggleable` node with the checkbox role and a 48 dp minimum height, and the `Checkbox` has no click handler of its own. `app/src/test/java/dev/fifthbrain/AccountFormsTest.kt` checks the single labelled checkbox node and that tapping the label toggles it and gates Register.
- **Actual:** A `Row` holds a `Checkbox` and a separate `Text` aligned with
  a top padding. Tapping the text does nothing, and TalkBack focuses the
  checkbox and the text as separate nodes, so the checkbox is announced
  without its label. Registration cannot proceed without this checkbox, so
  a screen-reader user cannot tell what they are confirming.

### A-30 · Deletion confirmation styling

- **Severity:** S2
- **Reference:** J8-02; `12-account.png` (Delete account on an error-outlined card with error text and button)
- **Evidence:** code only
- **Code:** `AccountPanel.kt:221-231`, `AccountPanel.kt:232-275`
- **Expected:** The deletion warning on a card outlined in `error`, and the
  confirm action in the error colour.
- **Status:** Fixed. The warning, password field, Confirm deletion and Cancel sit on one card outlined in `error`, under a "Delete account" title in `error`. Confirm deletion is filled with `error` and `onError` text, and Cancel is a full-width outlined button. `app/src/test/java/dev/fifthbrain/AccountFormsTest.kt` samples the button fill and the card border.
- **Actual:** The warning is two plain `Text`s with no card. "Confirm
  deletion" is a filled primary (blue) button, the same style as Sign in and
  Export data, so the irreversible action looks like a normal one. Cancel is
  a default text button. Already listed in `docs/plan.md` as not themed.

### A-31 · Sign-in field input types

- **Severity:** S3
- **Reference:** J1-03 (autofill)
- **Evidence:** code only
- **Code:** `AccountPanel.kt:150-161`, `AccountPanel.kt:240-249`
- **Expected:** Email keyboard and email autofill on the email field;
  password autofill, a show/hide toggle and an IME Done action that submits.
- **Actual:** Both fields use the default text keyboard with no content
  type, and the password has no reveal toggle or IME action.
- **Status:** Fixed. `EmailField` and `PasswordField` (`AccountFields.kt`) replace the plain fields. Email opens the email keyboard without autocorrect and with Next. The password opens the password keyboard with Done, has a 48 dp Show password / Hide password toggle that resets when the field is cleared, and Done runs the form's primary action (Sign in, Register or Confirm deletion) only when that action is enabled. Both fields register email and password nodes with the platform autofill service through the Compose 1.7 autofill tree, since Compose 1.7 has no semantic autofill. `app/src/test/java/dev/fifthbrain/AccountInputTest.kt` checks the editor input types and IME actions, the autofill nodes and fills, the reveal toggle, and that Done signs in or registers only when ready. Autofill with a real password manager on a device is not checked.

### A-32 · "Signed in as" label colour

- **Severity:** S3
- **Reference:** design-system.md (secondary is for secondary emphasis and listening; labels use `text-2`); `12-account.png`
- **Evidence:** code only
- **Code:** `AccountPanel.kt:164-168`
- **Expected:** `onSurfaceVariant`, like the "Server URL" label on the same
  card.
- **Actual:** `secondary` (teal), so the two labels on one card differ.
- **Status:** Fixed. The signed-in Account follows `12-account.png`: the "Signed in as" label is gone, the email sits on a profile card, and every row label ("Sign-in method", "Server URL") and section label (Sign-in, Data, Session) uses `onSurfaceVariant` in `labelMedium`. `app/src/test/java/dev/fifthbrain/AccountThemeTest.kt` checks the label colours and that the label no longer exists.

### A-33 · Blocked-account notice keeps the old layout

- **Severity:** S3
- **Reference:** `12-account.png` card layout
- **Evidence:** code only
- **Code:** `AccountPanel.kt:118-130`, `AccountPanel.kt:332-339`
- **Expected:** The notice on a card in the warning or error colour with a
  full-width Export data button.
- **Actual:** Plain text in the default style and a default-shape
  outlined button. Already listed in `docs/plan.md`.
- **Status:** Fixed. `DeletionNotice` (`AccountFields.kt`) puts "Account scheduled for deletion" in `error` title medium, the grace period, the restore deadline and the export note on one card outlined in `error` at the top of the signed-out Account, with a full-width 48 dp outlined Export data button in the `md` shape. The button stays disabled until the email and password fields under the card are filled, and the old export text and button below the form are gone. `app/src/test/java/dev/fifthbrain/AccountInputTest.kt` checks the title colour, the single full-width button above the fields, the error border pixels and the enabled state.

## Learn

### A-34 · Learn has no roadmap or lesson reader

- **Severity:** S2
- **Reference:** J3-01 `04-lesson-roadmap.png`, J3-04 `10-learn-lesson-reader.png`
- **Evidence:** code only
- **Code:** `Learn.kt:11-83`
- **Expected:** A subject segmented control and chapter roadmap, opening a
  lesson reader.
- **Actual:** "Study topics" with a topic field whose button drafts a tutor
  prompt, and a list of previous worksheet topics. The heading does not
  match the tab name. Signed out, Learn is blocked entirely, although lesson
  content is meant to be readable offline (J3-04). See also A-03.
  Blocked with A-03: chapters and lessons come from the v2 lessons routes,
  which need v2 sign-in.

## Evidence

### A-35 · Stale and missing captures

- **Severity:** S3
- **Reference:** `docs/plan.md` "Remaining" (no emulator capture of restyled screens)
- **Evidence:** `docs/evidence/signed-in-home.png`
- **Code:** `app/src/androidTest/java/dev/fifthbrain/ReleaseJourneyTest.kt:43-50`, `tools/release-journey.sh:26-32`
- **Expected:** Evidence that matches the code under review.
- **Actual:** `signed-in-home.png` shows fields at about two thirds of the
  width and a pill Request worksheet button, which the card restyle has
  replaced. The live journey writes `assessment`, `account` and
  `tutor-reply` PNGs to the workflow artifact, but only the first and last
  were committed (the first renamed to `signed-in-home.png`), so the
  repository has no Account capture. Library, Learn, the review session,
  saved sessions and Answer grading are never captured. A re-run of the live
  journey should refresh the committed PNGs and add the others before the
  next visual audit.

## Tutor socket limits

### A-36 · No Stop while a reply streams

- **Severity:** S2
- **Reference:** J2-02 states (streaming, stopped)
- **Evidence:** code only
- **Code:** `TutorSocket.kt`, `Tutor.kt`
- **Expected:** A Stop control while a reply streams that ends the turn on
  the server and keeps the text received so far.
- **Actual:** Split from A-08. The app talks to the tutor over the v1
  socket (`network/tutor/client.json`), whose client frames are only
  `auth`, `text` and `voice`. Without an interrupt frame, a Stop would only
  hide the stream while the server keeps generating, and the socket's
  resend of a pending turn on reconnect would bring it back. The v2
  protocol has `interrupt`, so this is blocked until the app moves to the
  v2 socket (`LiveTutor.kt`). Recorded as blocked in `docs/plan.md`.

### A-37 · Composer has no camera or attach button

- **Severity:** S2
- **Reference:** design-system.md "Composer"; `02-tutor-chat.png`; J2-03
- **Evidence:** `docs/evidence/tutor-reply.png`
- **Code:** `TutorParts.kt`, `TutorSocket.kt`
- **Expected:** A camera/attach button at the start of the composer that
  opens the ask-from-photo flow, and the placeholder "Ask anything, or snap
  a question".
- **Actual:** Split from A-07. The v1 socket cannot carry an image, and
  the v2 `image_with_text` frame needs completed `tutor_image` uploads, so a
  button would lead nowhere. The composer shows "Ask anything" until photo
  questions exist. Recorded as blocked in `docs/plan.md`.

### A-38 · Answer action row has no graph, similar-question or feedback actions

- **Severity:** S2
- **Reference:** J2-02; `02-tutor-chat.png`; design-system.md "TutorMessage"
- **Evidence:** code only
- **Code:** `TutorParts.kt`, `TutorSocket.kt`
- **Expected:** Show graph, Similar PYQ, Make flashcard and thumbs up/down
  under each answer.
- **Actual:** Split from A-10. Make flashcard is built. The v1 socket
  (`network/tutor/client.json`) has no feedback frame and sends no graph
  data, and the v1 OpenAPI has no question search, so the other actions
  would lead nowhere. Recorded as blocked in `docs/plan.md`.

## Missing reference screens

These Stitch screens have no Android counterpart. They are tracked in
`docs/plan.md` and are not filed as separate defects:
J2-04 voice tutor (`03`), J3-01 roadmap (`04`),
J4-01 PYQ search (`05`), J5-04 test-taking (`06`), J6-07 annotated review
(`07`), J4-07 library collections (`09`), J3-04 lesson reader (`10`) and
J5-01 tests hub (`11`). The Android Library tab holds personal flashcards,
while the reference Library (`09`) holds question collections and
bookmarks, so the two share a name but not a purpose.

## Checked and matching

- Student bubble: right-aligned, `primary-container`, radius `lg`, 80% max
  width (`Tutor.kt:265-274`), as design-system.md "TutorMessage" specifies.
- Tutor answer card: full width, `surface` with a 1 px border and the
  `md` radius, `reading` style (`Tutor.kt:280-291`).
- Composer: `xl` radius, surface-2, 48 dp mic button that becomes Send when
  text is present (`Tutor.kt:356-417`).
- Worksheet form: full-width fields with the `md` shape, a 48 dp primary
  button disabled until the input is valid, an inline error in the error
  colour (`Study.kt:172-222`).
- Colour, type and shape token values match tokens.json v1.0.0
  (`theme/Color.kt`, `theme/Type.kt`, `theme/Shape.kt`).
