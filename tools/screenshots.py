"""Write docs/screenshots/README.md for the PNGs the device journey captured.

The journey (ReleaseJourneyTest) saves each screen as <screen>_dark.png and
<screen>_light.png. This names every screen, its theme and the commit the APK
was built from, and fails when a capture is missing or unknown, so the folder
and the journey cannot drift apart.

    python3 tools/screenshots.py docs/screenshots --commit SHA [--run URL]
"""

import argparse
import re
import sys
from pathlib import Path

THEMES = ("dark", "light")

# In journey order. Keys are the shoot("...") ids in ReleaseJourneyTest.kt.
SCREENS = {
    "today-signed-out": "Today, signed out: greeting, sign-in plan row, bottom bar and mic FAB",
    "learn-signed-out": "Learn, signed out: sign-in card",
    "tutor-signed-out": "Tutor, signed out, opened from the mic FAB: sign-in card",
    "practice-signed-out": "Practice, signed out: sign-in card",
    "review-signed-out": "Review (Library), signed out with an empty deck",
    "account-sign-in": "Account, signed out: server URL, email and password",
    "account-register": "Account registration with the 18+ confirmation checked",
    "today": "Today, signed in, right after sign-in",
    "learn": "Learn, signed in: lesson request and roadmap",
    "worksheets": "Practice: Assessment hub on Worksheets",
    "grading": "Practice: Assessment hub on Answer grading",
    "tutor-start": "Tutor: empty conversation with starter prompts",
    "tutor-reply": "Tutor: question and streamed reply from the live stack",
    "library": "Review (Library) with one due card",
    "today-due": "Today with a flashcard due and Start review",
    "review-prompt": "Flashcard review: prompt",
    "review-answer": "Flashcard review: revealed answer with Again and Good",
    "review-done": "Flashcard review: All caught up",
    "saved-sessions": "Saved sessions list",
    "saved-transcript": "Saved session reopened as bubbles and answer cards",
    "account": "Account, signed in",
    "account-delete": "Account deletion confirmation (cancelled by the journey)",
    "saved-sessions-empty": "Saved sessions after sign-out: empty",
}

FILE = re.compile(r"^(?P<screen>[a-z0-9-]+)_(?P<theme>dark|light)\.png$")


def expected():
    return {f"{screen}_{theme}.png" for screen in SCREENS for theme in THEMES}


def check(folder):
    """Return problems with the PNG set in folder; empty when it matches SCREENS."""
    found = {p.name for p in Path(folder).glob("*.png")}
    problems = [f"missing {name}" for name in sorted(expected() - found)]
    problems += [f"unexpected {name}" for name in sorted(found - expected())]
    return problems


def readme(commit, run=None):
    if not re.fullmatch(r"[0-9a-f]{40}", commit):
        raise ValueError(f"commit must be a full SHA, got {commit!r}")
    source = f"[CI run]({run})" if run else "a local run"
    lines = [
        "# App screenshots",
        "",
        f"Captured by `ReleaseJourneyTest` in {source} from commit `{commit}`:",
        "a debug APK on an API 35 Pixel 6 emulator against the live platform stack",
        "(`tools/live-platform.sh`, simulated upstream model). The journey flips the",
        "app between the dark and light schemes in place on each screen. Light is",
        "not a user setting yet; dark is the app default. Regenerate with",
        "`gh workflow run live.yml` (see docs/runbook.md).",
        "",
        "| Screen | Shows | Theme | Commit | File |",
        "| --- | --- | --- | --- | --- |",
    ]
    short = commit[:7]
    for screen, shows in SCREENS.items():
        for theme in THEMES:
            name = f"{screen}_{theme}.png"
            lines.append(f"| {screen} | {shows} | {theme} | `{short}` | [{name}]({name}) |")
    return "\n".join(lines) + "\n"


def main(argv=None):
    args = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    args.add_argument("folder")
    args.add_argument("--commit", required=True)
    args.add_argument("--run")
    opts = args.parse_args(argv)
    problems = check(opts.folder)
    if problems:
        print("\n".join(problems), file=sys.stderr)
        return 1
    (Path(opts.folder) / "README.md").write_text(readme(opts.commit, opts.run), encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
