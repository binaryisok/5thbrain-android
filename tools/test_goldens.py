"""Checks for tools/goldens.py and the committed docs/screenshots/android folder."""

import re
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import goldens  # noqa: E402

FOLDER = goldens.ROOT / "docs/screenshots/android"
SHA = "0123456789abcdef0123456789abcdef01234567"


def full_history():
    out = subprocess.run(
        ["git", "rev-parse", "--is-shallow-repository"],
        cwd=goldens.ROOT, capture_output=True, text=True,
    )
    return out.returncode == 0 and out.stdout.strip() == "false"


class GoldenIndexTests(unittest.TestCase):
    def test_screen_list_matches_the_screenshot_suite_in_order(self):
        self.assertEqual(list(goldens.SCREENS), goldens.scene_names())

    def test_readme_names_each_screen_theme_and_commit(self):
        shas = {name: SHA for name in goldens.expected()}
        shas["Today_light.png"] = goldens.UNCOMMITTED
        text = goldens.readme(shas)
        for name in goldens.expected():
            screen, theme = name[:-4].rsplit("_", 1)
            cell = "uncommitted" if name == "Today_light.png" else "`0123456`"
            row = f"| {screen} | {goldens.SCREENS[screen]} | {theme} | {cell} | [{name}]({name}) |"
            self.assertIn(row, text)
        self.assertIn("-PrecordScreenshots", text)
        self.assertIn("python3 tools/goldens.py docs/screenshots/android", text)

    def test_missing_or_unknown_goldens_fail_without_a_readme(self):
        with tempfile.TemporaryDirectory() as tmp:
            names = sorted(goldens.expected())
            for name in names[1:]:
                (Path(tmp) / name).write_bytes(b"png")
            (Path(tmp) / "Stray_dark.png").write_bytes(b"png")
            self.assertEqual(
                [f"missing {names[0]}", "unexpected Stray_dark.png"], goldens.check(tmp)
            )
            self.assertEqual(1, goldens.main([tmp]))
            self.assertFalse((Path(tmp) / "README.md").exists())

    def test_committed_folder_is_complete_and_indexed(self):
        self.assertEqual([], goldens.check(FOLDER))
        text = (FOLDER / "README.md").read_text(encoding="utf-8")
        rows = re.findall(r"^\| (\w+) \| .+ \| (dark|light) \| (`[0-9a-f]{7}`) \| \[(\S+)\]", text, re.M)
        self.assertEqual(sorted(goldens.expected()), sorted(r[3] for r in rows))
        for name in goldens.expected():
            self.assertEqual(b"\x89PNG", (FOLDER / name).read_bytes()[:4], name)

    @unittest.skipUnless(full_history(), "needs full git history to resolve recording commits")
    def test_committed_readme_matches_the_recording_commits(self):
        shas = goldens.commits(FOLDER)
        if goldens.UNCOMMITTED in shas.values():
            self.skipTest("goldens changed in the working tree; regenerate after committing")
        self.assertEqual(goldens.readme(shas), (FOLDER / "README.md").read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
