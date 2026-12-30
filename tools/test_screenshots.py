"""Checks for tools/screenshots.py and the committed docs/screenshots folder."""

import re
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import screenshots  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
JOURNEY = ROOT / "app/src/androidTest/java/dev/fifthbrain/ReleaseJourneyTest.kt"
FOLDER = ROOT / "docs/screenshots"
SHA = "0123456789abcdef0123456789abcdef01234567"


class ScreenshotTests(unittest.TestCase):
    def test_screen_list_matches_the_journey_in_order(self):
        shots = re.findall(r'shoot\("([a-z0-9-]+)"\)', JOURNEY.read_text(encoding="utf-8"))
        self.assertEqual(list(screenshots.SCREENS), shots)

    def test_complete_folder_gets_a_readme_naming_screen_theme_and_commit(self):
        with tempfile.TemporaryDirectory() as tmp:
            for name in screenshots.expected():
                (Path(tmp) / name).write_bytes(b"png")
            self.assertEqual(0, screenshots.main([tmp, "--commit", SHA, "--run", "https://x/1"]))
            text = (Path(tmp) / "README.md").read_text(encoding="utf-8")
        self.assertIn(f"from commit `{SHA}`", text)
        self.assertIn("[CI run](https://x/1)", text)
        for name in screenshots.expected():
            screen, theme = name[:-4].rsplit("_", 1)
            self.assertIn(f"| {screen} | {screenshots.SCREENS[screen]} | {theme} | `0123456` | [{name}]({name}) |", text)

    def test_missing_or_unknown_captures_fail_without_a_readme(self):
        with tempfile.TemporaryDirectory() as tmp:
            names = sorted(screenshots.expected())
            for name in names[1:]:
                (Path(tmp) / name).write_bytes(b"png")
            (Path(tmp) / "stray_dark.png").write_bytes(b"png")
            self.assertEqual(
                [f"missing {names[0]}", "unexpected stray_dark.png"], screenshots.check(tmp)
            )
            self.assertEqual(1, screenshots.main([tmp, "--commit", SHA]))
            self.assertFalse((Path(tmp) / "README.md").exists())

    def test_commit_must_be_a_full_sha(self):
        with self.assertRaises(ValueError):
            screenshots.readme("abc1234")

    @unittest.skipUnless(FOLDER.exists(), "no committed screenshots yet")
    def test_committed_folder_is_complete_and_its_readme_is_current(self):
        self.assertEqual([], screenshots.check(FOLDER))
        text = (FOLDER / "README.md").read_text(encoding="utf-8")
        commit = re.search(r"from commit `([0-9a-f]{40})`", text).group(1)
        run = re.search(r"\[CI run\]\(([^)]+)\)", text)
        self.assertEqual(screenshots.readme(commit, run and run.group(1)), text)
        for name in screenshots.expected():
            self.assertEqual(b"\x89PNG", (FOLDER / name).read_bytes()[:4], name)


if __name__ == "__main__":
    unittest.main()
