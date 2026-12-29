"""Structure checks for docs/ui-audit/android.md.

Every defect needs an ID, a severity and a reference, appears once in the
summary table, and points only at files and line ranges that exist. A fixed
defect has a Status line naming an existing test, and the summary agrees.
"""

import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
AUDIT = ROOT / "docs" / "ui-audit" / "android.md"
SOURCES = ROOT / "app" / "src" / "main" / "java" / "dev" / "fifthbrain"
HEADING = re.compile(r"^### (A-\d{2}) · .+$", re.M)
SUMMARY_ROW = re.compile(r"^\| (A-\d{2}) \| (S[123]) \|", re.M)
SUMMARY_STATUS = re.compile(r"^\| (A-\d{2}) \| S[123] \|.*\| (Open|Fixed) \|$", re.M)
TEST_REF = re.compile(r"`(app/src/(?:test|androidTest)/[\w./-]+Test\.kt)`")
FIELD = re.compile(r"^- \*\*(\w+):\*\* (.+)$", re.M)
CODE_REF = re.compile(r"`([\w./-]+\.(?:kt|xml|png|sh|yml))(?::(\d+)(?:-(\d+))?)?`")


def resolve(path):
    return ROOT / path if path.split("/")[0] in {"app", "docs", "tools", ".github"} else SOURCES / path


def defects(text):
    marks = list(HEADING.finditer(text))
    for i, mark in enumerate(marks):
        end = marks[i + 1].start() if i + 1 < len(marks) else len(text)
        block = text[mark.end() : end].split("\n## ")[0]
        yield mark.group(1), dict(FIELD.findall(block))


class AuditTests(unittest.TestCase):
    def setUp(self):
        self.text = AUDIT.read_text(encoding="utf-8")
        self.defects = list(defects(self.text))

    def test_defect_ids_are_unique_and_sequential(self):
        ids = [i for i, _ in self.defects]
        self.assertTrue(ids)
        self.assertEqual(ids, [f"A-{n:02d}" for n in range(1, len(ids) + 1)])

    def test_each_defect_has_required_fields(self):
        for defect, fields in self.defects:
            with self.subTest(defect=defect):
                for name in ("Severity", "Reference", "Evidence", "Code", "Expected", "Actual"):
                    self.assertIn(name, fields)
                self.assertIn(fields["Severity"], {"S1", "S2", "S3"})

    def test_summary_lists_every_defect_with_its_severity(self):
        summary = dict(SUMMARY_ROW.findall(self.text))
        body = {d: f["Severity"] for d, f in self.defects}
        self.assertEqual(summary, body)

    def test_fixed_defects_name_a_test_and_match_the_summary(self):
        summary = dict(SUMMARY_STATUS.findall(self.text))
        self.assertEqual(set(summary), {d for d, _ in self.defects})
        for defect, fields in self.defects:
            with self.subTest(defect=defect):
                status = fields.get("Status", "")
                fixed = status.startswith("Fixed.")
                self.assertEqual(summary[defect], "Fixed" if fixed else "Open")
                if status:
                    self.assertTrue(fixed, status)
                    tests = TEST_REF.findall(status)
                    self.assertTrue(tests, "a fixed defect names its test")
                    for test in tests:
                        self.assertTrue((ROOT / test).is_file(), test)

    def test_code_and_evidence_references_exist(self):
        refs = CODE_REF.findall(self.text)
        self.assertTrue(refs)
        for path, start, end in refs:
            if path.endswith(".png") and "/" not in path:
                continue  # Stitch reference screen in website_frontend.
            target = resolve(path)
            with self.subTest(ref=path):
                self.assertTrue(target.is_file(), target)
                if start:
                    lines = len(target.read_text(encoding="utf-8").splitlines())
                    first, last = int(start), int(end or start)
                    self.assertLessEqual(first, last)
                    self.assertLessEqual(last, lines)


if __name__ == "__main__":
    unittest.main()
