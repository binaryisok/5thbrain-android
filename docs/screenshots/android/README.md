# Android screenshot goldens

`ScreenshotTest` (Robolectric, JVM) renders every `Screen` in
`app/src/test/java/dev/fifthbrain/ScreenshotScenes.kt` in the dark and light
schemes and fails when a render drifts from its PNG here. Renders are
400 × 800 px at mdpi with native graphics, en-US, UTC and the fixed scene
clock `SHOT_NOW` (Monday, 5 January 2026, 09:30 UTC). That clock is why the
Today goldens read Monday, 5 January; the app itself reads the device clock
(`TodayTest.appRootWithoutAnInjectedClockShowsTheDeviceDate`).

Re-record after an intended visual change, commit the PNGs, then regenerate
this index:

```sh
./gradlew :app:testDebugUnitTest -PrecordScreenshots --tests 'dev.fifthbrain.ScreenshotTest'
python3 tools/goldens.py docs/screenshots/android
```

Commit is the commit that recorded the PNG's current bytes.
Emulator captures from the device journey are one level up, in
[docs/screenshots](../README.md).

| Screen | Shows | Theme | Commit | File |
| --- | --- | --- | --- | --- |
| TodaySignedOut | Today, signed out, through the app root: greeting, empty deck, sign-in plan row | dark | `315222b` | [TodaySignedOut_dark.png](TodaySignedOut_dark.png) |
| TodaySignedOut | Today, signed out, through the app root: greeting, empty deck, sign-in plan row | light | `315222b` | [TodaySignedOut_light.png](TodaySignedOut_light.png) |
| Today | Today, signed in: Continue learning, two due cards with Start review, the plan | dark | `315222b` | [Today_dark.png](Today_dark.png) |
| Today | Today, signed in: Continue learning, two due cards with Start review, the plan | light | `315222b` | [Today_light.png](Today_light.png) |
| LibraryEmpty | Review (Library), signed out with an empty deck | dark | `0217035` | [LibraryEmpty_dark.png](LibraryEmpty_dark.png) |
| LibraryEmpty | Review (Library), signed out with an empty deck | light | `0217035` | [LibraryEmpty_light.png](LibraryEmpty_light.png) |
| LearnSignedOut | Learn, signed out: sign-in card | dark | `0217035` | [LearnSignedOut_dark.png](LearnSignedOut_dark.png) |
| LearnSignedOut | Learn, signed out: sign-in card | light | `0217035` | [LearnSignedOut_light.png](LearnSignedOut_light.png) |
| WorksheetsSignedOut | Practice, signed out: sign-in card | dark | `0217035` | [WorksheetsSignedOut_dark.png](WorksheetsSignedOut_dark.png) |
| WorksheetsSignedOut | Practice, signed out: sign-in card | light | `0217035` | [WorksheetsSignedOut_light.png](WorksheetsSignedOut_light.png) |
| TutorSignedOut | Tutor, signed out: sign-in card | dark | `0217035` | [TutorSignedOut_dark.png](TutorSignedOut_dark.png) |
| TutorSignedOut | Tutor, signed out: sign-in card | light | `0217035` | [TutorSignedOut_light.png](TutorSignedOut_light.png) |
| AccountSignedOut | Account, signed out: server URL, email and password | dark | `0217035` | [AccountSignedOut_dark.png](AccountSignedOut_dark.png) |
| AccountSignedOut | Account, signed out: server URL, email and password | light | `0217035` | [AccountSignedOut_light.png](AccountSignedOut_light.png) |
| AccountRegister | Account registration form | dark | `0217035` | [AccountRegister_dark.png](AccountRegister_dark.png) |
| AccountRegister | Account registration form | light | `0217035` | [AccountRegister_light.png](AccountRegister_light.png) |
| Library | Review (Library), signed in, with due cards and Start review | dark | `0217035` | [Library_dark.png](Library_dark.png) |
| Library | Review (Library), signed in, with due cards and Start review | light | `0217035` | [Library_light.png](Library_light.png) |
| ReviewPrompt | Flashcard review: prompt with Reveal answer | dark | `0217035` | [ReviewPrompt_dark.png](ReviewPrompt_dark.png) |
| ReviewPrompt | Flashcard review: prompt with Reveal answer | light | `0217035` | [ReviewPrompt_light.png](ReviewPrompt_light.png) |
| ReviewAnswer | Flashcard review: revealed answer with Again and Good | dark | `0217035` | [ReviewAnswer_dark.png](ReviewAnswer_dark.png) |
| ReviewAnswer | Flashcard review: revealed answer with Again and Good | light | `0217035` | [ReviewAnswer_light.png](ReviewAnswer_light.png) |
| ReviewDone | Flashcard review: All caught up | dark | `0217035` | [ReviewDone_dark.png](ReviewDone_dark.png) |
| ReviewDone | Flashcard review: All caught up | light | `0217035` | [ReviewDone_light.png](ReviewDone_light.png) |
| SavedSessionsEmpty | Saved sessions: empty | dark | `0217035` | [SavedSessionsEmpty_dark.png](SavedSessionsEmpty_dark.png) |
| SavedSessionsEmpty | Saved sessions: empty | light | `0217035` | [SavedSessionsEmpty_light.png](SavedSessionsEmpty_light.png) |
| SavedSessions | Saved sessions list | dark | `0217035` | [SavedSessions_dark.png](SavedSessions_dark.png) |
| SavedSessions | Saved sessions list | light | `0217035` | [SavedSessions_light.png](SavedSessions_light.png) |
| SavedTranscript | Saved session reopened as a transcript | dark | `0217035` | [SavedTranscript_dark.png](SavedTranscript_dark.png) |
| SavedTranscript | Saved session reopened as a transcript | light | `0217035` | [SavedTranscript_light.png](SavedTranscript_light.png) |
| Learn | Learn, signed in: lesson request and roadmap | dark | `0217035` | [Learn_dark.png](Learn_dark.png) |
| Learn | Learn, signed in: lesson request and roadmap | light | `0217035` | [Learn_light.png](Learn_light.png) |
| Worksheets | Practice: Assessment hub on Worksheets with three requests | dark | `0217035` | [Worksheets_dark.png](Worksheets_dark.png) |
| Worksheets | Practice: Assessment hub on Worksheets with three requests | light | `0217035` | [Worksheets_light.png](Worksheets_light.png) |
| WorksheetsEmpty | Practice: Assessment hub on Worksheets with no requests | dark | `0217035` | [WorksheetsEmpty_dark.png](WorksheetsEmpty_dark.png) |
| WorksheetsEmpty | Practice: Assessment hub on Worksheets with no requests | light | `0217035` | [WorksheetsEmpty_light.png](WorksheetsEmpty_light.png) |
| Grading | Practice: Assessment hub on Answer grading with submissions | dark | `0217035` | [Grading_dark.png](Grading_dark.png) |
| Grading | Practice: Assessment hub on Answer grading with submissions | light | `0217035` | [Grading_light.png](Grading_light.png) |
| TutorStart | Tutor: empty conversation with starter prompts | dark | `0217035` | [TutorStart_dark.png](TutorStart_dark.png) |
| TutorStart | Tutor: empty conversation with starter prompts | light | `0217035` | [TutorStart_light.png](TutorStart_light.png) |
| TutorAnswer | Tutor: question and streamed answer card | dark | `0217035` | [TutorAnswer_dark.png](TutorAnswer_dark.png) |
| TutorAnswer | Tutor: question and streamed answer card | light | `0217035` | [TutorAnswer_light.png](TutorAnswer_light.png) |
| TutorSteps | Tutor: answer as numbered steps and a math block with Make flashcard | dark | `0217035` | [TutorSteps_dark.png](TutorSteps_dark.png) |
| TutorSteps | Tutor: answer as numbered steps and a math block with Make flashcard | light | `0217035` | [TutorSteps_light.png](TutorSteps_light.png) |
| TutorFailed | Tutor: failed turn with Try again | dark | `0217035` | [TutorFailed_dark.png](TutorFailed_dark.png) |
| TutorFailed | Tutor: failed turn with Try again | light | `0217035` | [TutorFailed_light.png](TutorFailed_light.png) |
| Account | Account, signed in | dark | `0217035` | [Account_dark.png](Account_dark.png) |
| Account | Account, signed in | light | `0217035` | [Account_light.png](Account_light.png) |
| AccountDelete | Account deletion confirmation (deadline masked grey) | dark | `0217035` | [AccountDelete_dark.png](AccountDelete_dark.png) |
| AccountDelete | Account deletion confirmation (deadline masked grey) | light | `0217035` | [AccountDelete_light.png](AccountDelete_light.png) |
