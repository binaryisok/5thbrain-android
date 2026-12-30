# Changelog

## Unreleased

- Today follows the Stitch home layout: an app bar with the 5thbrain mark,
  the Today title and the Account button, a large greeting, then Continue
  learning, a Flashcards due card with Start review beside the count, and
  Today's plan as one card of divided rows.
- The app now opens on Today, and sign-in returns there: a greeting, the
  flashcards due with Start review, the latest worksheet and a short plan
  whose rows open Review, Practice, Tutor or sign-in. Account moved from
  the bottom bar to a button in Today's header.
- Tutor answers show numbered steps and math blocks, with TeX turned into
  readable symbols, and a finished answer has a Make flashcard button.
- The Tutor has an app bar with a chip naming the chat and a menu with
  New chat.
- Navigation moved to a bottom bar with Learn, Tutor, Practice, Review
  and Account, icons and a highlighted selection. A round mic button above
  the bar opens the tutor and starts a voice question. It is hidden on the
  Tutor, during a review and on Learn, where it would cover their buttons.
- Tutor: questions typed while offline wait in the chat marked "Waiting to
  send" and go out in order once the app reconnects, which it retries by
  itself while something is waiting.
- Cards on Worksheets, Answer grading, saved sessions and the review
  summary now use the outlined card style of the other screens.
- Sign-in: the email field opens the email keyboard, the password has a
  show/hide button and the keyboard's Done key signs in (or registers, or
  confirms deletion). Password managers can fill both fields.
- An account scheduled for deletion shows its notice, restore deadline and
  a full-width Export data button on one red-outlined card at the top.
- Library and Learn match the reference designs. Library is titled
  "Library" and uses outlined cards: worksheet topics show as a two-column
  grid, saved chats open from a full row, and each saved card says when it
  is due. Learn is titled "Learn", shows previous topics as a path with
  status-coloured steps, and keeps "Practice with a worksheet" in a bar at
  the bottom of the screen.
- Tutor: a failed answer has a Try again button that sends the question
  again. Errors read as plain sentences (for example the usage limit or
  being offline) instead of raw codes. A new chat suggests a starter
  question for each subject, and finished answers offer follow-up chips.
  The message box no longer draws a line when focused and shows an
  "Ask anything" hint.
- Registration: the 18+ confirmation is one checkbox control, so tapping
  its label toggles it and TalkBack reads the label with the state. The
  confirmation and Register button now sit directly under the fields,
  above the privacy notes.
- Account deletion: the warning, password and actions share a card
  outlined in red, and Confirm deletion is a red button.
- Library shows how many cards are due and roughly how long the review
  takes before you start. When nothing is due it says when the next card
  is due.
- Answer grading matches the other screens. Failures show in red, the
  length counter counts characters instead of bytes, and retries are clear
  buttons.
- Cold start no longer shows a white window before the dark app appears.
- Account, when signed in, matches the reference design: a profile card,
  labelled Sign-in, Data and Session sections with full-width rows, and
  account deletion on a card outlined in red. The export action is now
  called Export my data.

## 1.0.0 (2026-12-29)

First Android release for API 26 and later. Install the signed APK from
GitHub Releases. The AAB is for bundle distribution tooling.

- Create and review local flashcards offline. Reveal answers and schedule
  the next review with Again or Good. Personal cards stay on this device.
- On the email/password backend, request worksheets, retry interrupted
  submissions, check grading jobs and feedback, and draft tutor prompts
  from topics. AI results require a working backend worker.
- On the draft v2 contract, use a deployment's Supabase token to browse
  lessons, questions, assessments, decks and due cards. Reopen cached
  pages and submit reviews online. Assessment browsing does not submit exams.
- Fixed a race where an immediate response could leave Send disabled.
- Both tutor protocols support text, microphone input, audio replies and
  reconnect within an open conversation. Sign in again after activity recreation.

Compatibility is based on the checked-in contracts, generated clients and
local tests. No live deployment certification is implied. See the
[setup guide](README.md) for server selection and protocol pins.
