"""The recorder writes a point the ratchet can compare, or nothing at all.

A point that names no scope cannot set a floor, so tools/coverage_point.py refuses to record one.
That guard is only useful if every reader attaches a scope: on tangkai the jacoco half was at
100.00% and the run was red because the point carried none (#17).
"""

import json
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SCRIPT = ROOT / "tools" / "coverage_point.py"

JACOCO = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<report name="app"><package name="com/vanipy/tangkai">
<class name="com/vanipy/tangkai/Prefs" sourcefilename="Prefs.java">
<method name="get" desc="()I" line="3">
<counter type="INSTRUCTION" missed="0" covered="4"/>
<counter type="LINE" missed="0" covered="1"/>
<counter type="METHOD" missed="0" covered="1"/>
<counter type="BRANCH" missed="1" covered="1"/>
</method>
<counter type="INSTRUCTION" missed="0" covered="4"/>
<counter type="BRANCH" missed="1" covered="1"/>
<counter type="LINE" missed="0" covered="1"/>
<counter type="METHOD" missed="0" covered="1"/>
</class>
<counter type="INSTRUCTION" missed="0" covered="4"/>
<counter type="BRANCH" missed="1" covered="1"/>
<counter type="LINE" missed="0" covered="1"/>
<counter type="METHOD" missed="0" covered="1"/>
</package>
<counter type="INSTRUCTION" missed="0" covered="4"/>
<counter type="BRANCH" missed="1" covered="1"/>
<counter type="LINE" missed="0" covered="1"/>
<counter type="METHOD" missed="0" covered="1"/>
</report>
"""


class CoveragePointTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.mkdtemp()
        self.jacoco = Path(self.dir) / "report.xml"
        self.jacoco.write_text(JACOCO)
        self.history = Path(self.dir) / "history.json"
        self.history.write_text(json.dumps({"points": []}))
        head = subprocess.run(["git", "rev-parse", "HEAD"], cwd=str(ROOT),
                              capture_output=True, text=True, check=True).stdout.strip()
        self.env = dict(os.environ, GITHUB_RUN_ID="1234", GITHUB_SHA=head, GITHUB_RUN_ATTEMPT="1")

    def run_point(self, *args):
        return subprocess.run([sys.executable, str(SCRIPT), "--jacoco", str(self.jacoco),
                               "--history", str(self.history), "--source-path", "app", *args],
                              capture_output=True, text=True, env=self.env, cwd=str(ROOT))

    def test_a_jacoco_point_names_its_scope(self):
        result = self.run_point()
        self.assertEqual(result.returncode, 0, result.stderr)
        doc = json.loads(self.history.read_text())
        self.assertEqual(len(doc["points"]), 1, "one point was recorded")
        self.assertEqual(doc["points"][0]["scope"], "coverage-gate")

    def test_the_totals_file_names_the_same_scope(self):
        totals = Path(self.dir) / "totals.json"
        result = self.run_point("--totals-json", str(totals))
        self.assertEqual(result.returncode, 0, result.stderr)
        written = json.loads(totals.read_text())
        self.assertEqual(written["scope"], "coverage-gate")
        self.assertEqual(json.loads(self.history.read_text())["points"], [],
                         "the totals call records no point")

    def test_a_scope_can_be_named_for_this_repository(self):
        result = self.run_point("--scope", "unit-half")
        self.assertEqual(result.returncode, 0, result.stderr)
        point = json.loads(self.history.read_text())["points"][0]
        self.assertEqual(point["scope"], "unit-half")

    def test_an_empty_report_is_still_refused(self):
        empty = Path(self.dir) / "empty.xml"
        empty.write_text('<report name="app"></report>')
        result = subprocess.run([sys.executable, str(SCRIPT), "--jacoco", str(empty),
                                 "--history", str(self.history), "--source-path", "app"],
                                capture_output=True, text=True, env=self.env, cwd=str(ROOT))
        self.assertEqual(result.returncode, 1)
        self.assertIn("no counters found", result.stderr)


if __name__ == "__main__":
    unittest.main()
