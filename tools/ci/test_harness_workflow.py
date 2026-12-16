"""Acceptance oracles for the harness, using clean synthetic Git commits and reports."""

import hashlib
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

from local_verification import validate


TOOLS = Path(__file__).resolve().parents[1]
FIXTURE = json.loads((TOOLS / "tests/fixtures/harness/expected.json").read_text(encoding="utf-8"))


class HarnessWorkflowTests(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name) / "checkout"
        self.root.mkdir()
        self.reports = Path(temporary.name) / "reports"
        self.reports.mkdir()
        self.git("init", "--quiet", "-b", "main")
        self.git("config", "user.name", "Harness Fixture")
        self.git("config", "user.email", "harness@example.invalid")
        self.git("config", "commit.gpgsign", "false")
        self.git("config", "core.hooksPath", str(Path(temporary.name) / "no-hooks"))
        self.base = self.commit("README.md", "Base")

    def git(self, *args):
        return subprocess.check_output(
            ["git", "-C", str(self.root), *args], text=True, stderr=subprocess.PIPE
        ).strip()

    def commit(self, name, content):
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")
        self.git("add", "--", name)
        self.git("commit", "--quiet", "-m", content)
        return self.git("rev-parse", "HEAD")

    def plan(self, script, head, purpose):
        command = ["plan", "--mode", purpose] if script == "local_verification.py" else ["--purpose", purpose]
        output = subprocess.check_output(
            [sys.executable, "-B", str(TOOLS / "ci" / script), *command,
             "--root", str(self.root), "--base", self.base, "--head", head],
            text=True,
        )
        return json.loads(output)

    def report(self, head, stages=None):
        log = self.reports / "fixture.log"
        log.write_bytes(b"Synthetic stage result\n")
        document = {
            "schema": 1, "platform": "Windows", "mode": "PR", "result": "passed",
            "base": self.base, "head": head, "selection": FIXTURE["toolSelection"],
            "checks": [{"name": stage, "result": "passed", "log": log.name}
                       for stage in (FIXTURE["toolStages"] if stages is None else stages)],
            "files": {log.name: hashlib.sha256(log.read_bytes()).hexdigest()},
        }
        report = self.reports / "evidence.json"
        report.write_text(json.dumps(document), encoding="utf-8")
        return report

    def test_selects_fruit_art_and_smoke_after_an_artwork_revision(self):
        fruit = FIXTURE["fruit"]
        self.commit(fruit, "Previously checked pixels")
        head = self.commit(fruit, "Revised pixels")
        pr = self.plan("local_verification.py", head, "PR")
        child = self.plan("check_plan.py", head, "EpicChild")
        for plan in (pr, child):
            with self.subTest(purpose=plan["purpose"]):
                self.assertEqual([fruit], plan["paths"])
                self.assertEqual(FIXTURE["fruitClasses"], plan["android_classes"])
                self.assertTrue(all(plan["reasons"]["android_classes"][name]
                                    for name in FIXTURE["fruitClasses"]))
        self.assertEqual("full", pr["jvm_scope"])
        self.assertIn("focused-android", child["suggested_stages"])

    def test_runner_plan_keeps_both_tool_stages_for_its_own_changes(self):
        head = self.commit("tools/Invoke-LocalChecks.ps1", "Runner changed")
        self.assertEqual(FIXTURE["runnerStages"],
                         self.plan("local_verification.py", head, "PR")["required_stages"])

    def test_standalone_evidence_needs_both_tool_stages(self):
        head = self.commit(FIXTURE["toolPath"], "PR tool changed")
        self.assertEqual(FIXTURE["toolStages"],
                         self.plan("local_verification.py", head, "PR")["required_stages"])
        self.assertEqual("passed", validate(self.report(head), self.root, head, self.base)["result"])
        for missing in ("python", "pester"):
            with self.subTest(missing=missing):
                incomplete = [stage for stage in FIXTURE["toolStages"] if stage != missing]
                with self.assertRaisesRegex(ValueError, "Missing or duplicated mandatory check"):
                    validate(self.report(head, incomplete), self.root, head, self.base)

    def test_rejects_stale_evidence_and_pr_mode_for_the_epic_gate(self):
        head = self.commit(FIXTURE["toolPath"], "PR tool changed")
        report = self.report(head)
        self.assertEqual("PR", validate(report, self.root, head, self.base)["mode"])
        with self.assertRaisesRegex(ValueError, "Evidence scope mismatch"):
            validate(report, self.root, head, self.base, full=True)
        new_head = self.commit(FIXTURE["fruit"], "Artwork added after verification")
        with self.assertRaisesRegex(ValueError, "Evidence identity/result mismatch"):
            validate(report, self.root, new_head, self.base)


if __name__ == "__main__":
    unittest.main()
