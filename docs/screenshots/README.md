# App screenshots

Captured by `ReleaseJourneyTest` in [CI run](https://github.com/binaryisok/5thbrain-android/actions/runs/52689986470) from commit `bdcd942e1340edcadb902ead0daeb77a60acf668`:
a debug APK on an API 35 Pixel 6 emulator against the live platform stack
(`tools/live-platform.sh`, simulated upstream model). The journey flips the
app between the dark and light schemes in place on each screen. Light is
not a user setting yet; dark is the app default. Regenerate with
`gh workflow run live.yml` (see docs/runbook.md).

| Screen | Shows | Theme | Commit | File |
| --- | --- | --- | --- | --- |
| today-signed-out | Today, signed out: greeting, sign-in plan row, bottom bar and mic FAB | dark | `bdcd942` | [today-signed-out_dark.png](today-signed-out_dark.png) |
| today-signed-out | Today, signed out: greeting, sign-in plan row, bottom bar and mic FAB | light | `bdcd942` | [today-signed-out_light.png](today-signed-out_light.png) |
| learn-signed-out | Learn, signed out: sign-in card | dark | `bdcd942` | [learn-signed-out_dark.png](learn-signed-out_dark.png) |
| learn-signed-out | Learn, signed out: sign-in card | light | `bdcd942` | [learn-signed-out_light.png](learn-signed-out_light.png) |
| tutor-signed-out | Tutor, signed out, opened from the mic FAB: sign-in card | dark | `bdcd942` | [tutor-signed-out_dark.png](tutor-signed-out_dark.png) |
| tutor-signed-out | Tutor, signed out, opened from the mic FAB: sign-in card | light | `bdcd942` | [tutor-signed-out_light.png](tutor-signed-out_light.png) |
| practice-signed-out | Practice, signed out: sign-in card | dark | `bdcd942` | [practice-signed-out_dark.png](practice-signed-out_dark.png) |
| practice-signed-out | Practice, signed out: sign-in card | light | `bdcd942` | [practice-signed-out_light.png](practice-signed-out_light.png) |
| review-signed-out | Review (Library), signed out with an empty deck | dark | `bdcd942` | [review-signed-out_dark.png](review-signed-out_dark.png) |
| review-signed-out | Review (Library), signed out with an empty deck | light | `bdcd942` | [review-signed-out_light.png](review-signed-out_light.png) |
| account-sign-in | Account, signed out: server URL, email and password | dark | `bdcd942` | [account-sign-in_dark.png](account-sign-in_dark.png) |
| account-sign-in | Account, signed out: server URL, email and password | light | `bdcd942` | [account-sign-in_light.png](account-sign-in_light.png) |
| account-register | Account registration with the 18+ confirmation checked | dark | `bdcd942` | [account-register_dark.png](account-register_dark.png) |
| account-register | Account registration with the 18+ confirmation checked | light | `bdcd942` | [account-register_light.png](account-register_light.png) |
| today | Today, signed in, right after sign-in | dark | `bdcd942` | [today_dark.png](today_dark.png) |
| today | Today, signed in, right after sign-in | light | `bdcd942` | [today_light.png](today_light.png) |
| learn | Learn, signed in: lesson request and roadmap | dark | `bdcd942` | [learn_dark.png](learn_dark.png) |
| learn | Learn, signed in: lesson request and roadmap | light | `bdcd942` | [learn_light.png](learn_light.png) |
| worksheets | Practice: Assessment hub on Worksheets | dark | `bdcd942` | [worksheets_dark.png](worksheets_dark.png) |
| worksheets | Practice: Assessment hub on Worksheets | light | `bdcd942` | [worksheets_light.png](worksheets_light.png) |
| grading | Practice: Assessment hub on Answer grading | dark | `bdcd942` | [grading_dark.png](grading_dark.png) |
| grading | Practice: Assessment hub on Answer grading | light | `bdcd942` | [grading_light.png](grading_light.png) |
| tutor-start | Tutor: empty conversation with starter prompts | dark | `bdcd942` | [tutor-start_dark.png](tutor-start_dark.png) |
| tutor-start | Tutor: empty conversation with starter prompts | light | `bdcd942` | [tutor-start_light.png](tutor-start_light.png) |
| tutor-reply | Tutor: question and streamed reply from the live stack | dark | `bdcd942` | [tutor-reply_dark.png](tutor-reply_dark.png) |
| tutor-reply | Tutor: question and streamed reply from the live stack | light | `bdcd942` | [tutor-reply_light.png](tutor-reply_light.png) |
| library | Review (Library) with one due card | dark | `bdcd942` | [library_dark.png](library_dark.png) |
| library | Review (Library) with one due card | light | `bdcd942` | [library_light.png](library_light.png) |
| today-due | Today with a flashcard due and Start review | dark | `bdcd942` | [today-due_dark.png](today-due_dark.png) |
| today-due | Today with a flashcard due and Start review | light | `bdcd942` | [today-due_light.png](today-due_light.png) |
| review-prompt | Flashcard review: prompt | dark | `bdcd942` | [review-prompt_dark.png](review-prompt_dark.png) |
| review-prompt | Flashcard review: prompt | light | `bdcd942` | [review-prompt_light.png](review-prompt_light.png) |
| review-answer | Flashcard review: revealed answer with Again and Good | dark | `bdcd942` | [review-answer_dark.png](review-answer_dark.png) |
| review-answer | Flashcard review: revealed answer with Again and Good | light | `bdcd942` | [review-answer_light.png](review-answer_light.png) |
| review-done | Flashcard review: All caught up | dark | `bdcd942` | [review-done_dark.png](review-done_dark.png) |
| review-done | Flashcard review: All caught up | light | `bdcd942` | [review-done_light.png](review-done_light.png) |
| saved-sessions | Saved sessions list | dark | `bdcd942` | [saved-sessions_dark.png](saved-sessions_dark.png) |
| saved-sessions | Saved sessions list | light | `bdcd942` | [saved-sessions_light.png](saved-sessions_light.png) |
| saved-transcript | Saved session reopened as bubbles and answer cards | dark | `bdcd942` | [saved-transcript_dark.png](saved-transcript_dark.png) |
| saved-transcript | Saved session reopened as bubbles and answer cards | light | `bdcd942` | [saved-transcript_light.png](saved-transcript_light.png) |
| account | Account, signed in | dark | `bdcd942` | [account_dark.png](account_dark.png) |
| account | Account, signed in | light | `bdcd942` | [account_light.png](account_light.png) |
| account-delete | Account deletion confirmation (cancelled by the journey) | dark | `bdcd942` | [account-delete_dark.png](account-delete_dark.png) |
| account-delete | Account deletion confirmation (cancelled by the journey) | light | `bdcd942` | [account-delete_light.png](account-delete_light.png) |
| saved-sessions-empty | Saved sessions after sign-out: empty | dark | `bdcd942` | [saved-sessions-empty_dark.png](saved-sessions-empty_dark.png) |
| saved-sessions-empty | Saved sessions after sign-out: empty | light | `bdcd942` | [saved-sessions-empty_light.png](saved-sessions-empty_light.png) |
