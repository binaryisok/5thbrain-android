"""Write docs/screenshots/android/README.md for the Robolectric screenshot goldens.

ScreenshotTest renders every Screen in ScreenshotScenes.kt in the dark and light
schemes and compares each render with <Screen>_<theme>.png in this folder. The
README names every screen, its theme and the commit that recorded the PNG's
current bytes, found from git history by blob, so it survives moves. It fails
when a golden is missing or unknown, so the folder and the suite cannot drift.

    python3 tools/goldens.py docs/screenshots/android

Run it after committing re-recorded goldens; until then their commit reads
"uncommitted".
"""

import argparse
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SCENES = ROOT / "app/src/test/java/dev/fifthbrain/ScreenshotScenes.kt"
THEMES = ("dark", "light")
UNCOMMITTED = "uncommitted"

# In Screen enum order. Keys are the Screen entries in ScreenshotScenes.kt.
SCREENS = {
    "TodaySignedOut": "Today, signed out, through the app root: greeting, empty deck, sign-in plan row",
    "Today": "Today, signed in: Continue learning, two due cards with Start review, the plan",
    "LibraryEmpty": "Review (Library), signed out with an empty deck",
    "LearnSignedOut": "Learn, signed out: sign-in card",
    "WorksheetsSignedOut": "Practice, signed out: sign-in card",
    "TutorSignedOut": "Tutor, signed out: sign-in card",
    "AccountSignedOut": "Account, signed out: server URL, email and password",
    "AccountRegister": "Account registration form",
    "Library": "Review (Library), signed in, with due cards and Start review",
    "ReviewPrompt": "Flashcard review: prompt with Reveal answer",
    "ReviewAnswer": "Flashcard review: revealed answer with Again and Good",
    "ReviewDone": "Flashcard review: All caught up",
    "SavedSessionsEmpty": "Saved sessions: empty",
    "SavedSessions": "Saved sessions list",
    "SavedTranscript": "Saved session reopened as a transcript",
    "Learn": "Learn, signed in: lesson request and roadmap",
    "Worksheets": "Practice: Assessment hub on Worksheets with three requests",
    "WorksheetsEmpty": "Practice: Assessment hub on Worksheets with no requests",
    "Grading": "Practice: Assessment hub on Answer grading with submissions",
    "TutorStart": "Tutor: empty conversation with starter prompts",
    "TutorAnswer": "Tutor: question and streamed answer card",
    "TutorSteps": "Tutor: answer as numbered steps and a math block with Make flashcard",
    "TutorFailed": "Tutor: failed turn with Try again",
    "Account": "Account, signed in",
    "AccountDelete": "Account deletion confirmation (deadline masked grey)",
}

FILE = re.compile(r"^(?P<screen>[A-Za-z0-9]+)_(?P<theme>dark|light)\.png$")


def scene_names(source=SCENES):
    """The Screen enum entries in ScreenshotScenes.kt, in order."""
    text = Path(source).read_text(encoding="utf-8")
    body = text[text.index("internal enum class Screen(") :]
    return re.findall(r"^    ([A-Z][A-Za-z0-9]*)\(", body, re.MULTILINE)


def expected():
    return {f"{screen}_{theme}.png" for screen in SCREENS for theme in THEMES}


def check(folder):
    """Return problems with the PNG set in folder; empty when it matches SCREENS."""
    found = {p.name for p in Path(folder).glob("*.png")}
    problems = [f"missing {name}" for name in sorted(expected() - found)]
    problems += [f"unexpected {name}" for name in sorted(found - expected())]
    return problems


def git(*args):
    return subprocess.run(
        ["git", *args], cwd=ROOT, check=True, capture_output=True, text=True
    ).stdout


def blob(path):
    return git("hash-object", str(path)).strip()


def recorded_in(blobs):
    """Map each blob id to the newest commit that added or changed a file to it.

    Pure renames (R100) do not count, so moving goldens keeps their recording commit.
    """
    wanted = set(blobs)
    found = {}
    commit = None
    for line in git("log", "-M", "--raw", "--no-abbrev", "--format=commit %H").splitlines():
        if line.startswith("commit "):
            commit = line.split()[1]
        elif line.startswith(":"):
            meta = line.split("\t", 1)[0].split()
            new, status = meta[3], meta[4]
            if status[0] in "AM" and new in wanted and new not in found:
                found[new] = commit
                if len(found) == len(wanted):
                    break
    return found


def commits(folder):
    """Map each golden file name in folder to its recording commit SHA or UNCOMMITTED."""
    ids = {name: blob(Path(folder) / name) for name in sorted(expected())}
    found = recorded_in(ids.values())
    return {name: found.get(ids[name], UNCOMMITTED) for name in ids}


def readme(shas):
    lines = [
        "# Android screenshot goldens",
        "",
        "`ScreenshotTest` (Robolectric, JVM) renders every `Screen` in",
        "`app/src/test/java/dev/fifthbrain/ScreenshotScenes.kt` in the dark and light",
        "schemes and fails when a render drifts from its PNG here. Renders are",
        "400 × 800 px at mdpi with native graphics, en-US, UTC and the fixed scene",
        "clock `SHOT_NOW` (Monday, 5 January 2026, 09:30 UTC). That clock is why the",
        "Today goldens read Monday, 5 January; the app itself reads the device clock",
        "(`TodayTest.appRootWithoutAnInjectedClockShowsTheDeviceDate`).",
        "",
        "Re-record after an intended visual change, commit the PNGs, then regenerate",
        "this index:",
        "",
        "```sh",
        "./gradlew :app:testDebugUnitTest -PrecordScreenshots --tests 'dev.fifthbrain.ScreenshotTest'",
        "python3 tools/goldens.py docs/screenshots/android",
        "```",
        "",
        "Commit is the commit that recorded the PNG's current bytes.",
        "Emulator captures from the device journey are one level up, in",
        "[docs/screenshots](../README.md).",
        "",
        "| Screen | Shows | Theme | Commit | File |",
        "| --- | --- | --- | --- | --- |",
    ]
    for screen, shows in SCREENS.items():
        for theme in THEMES:
            name = f"{screen}_{theme}.png"
            sha = shas[name]
            cell = sha if sha == UNCOMMITTED else f"`{sha[:7]}`"
            lines.append(f"| {screen} | {shows} | {theme} | {cell} | [{name}]({name}) |")
    return "\n".join(lines) + "\n"


def main(argv=None):
    args = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    args.add_argument("folder")
    opts = args.parse_args(argv)
    problems = check(opts.folder)
    if list(SCREENS) != scene_names():
        problems.append("SCREENS does not match the Screen enum in ScreenshotScenes.kt")
    if problems:
        print("\n".join(problems), file=sys.stderr)
        return 1
    shas = commits(opts.folder)
    pending = sorted(name for name, sha in shas.items() if sha == UNCOMMITTED)
    if pending:
        print("not committed yet: " + ", ".join(pending), file=sys.stderr)
    (Path(opts.folder) / "README.md").write_text(readme(shas), encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
