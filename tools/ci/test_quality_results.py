"""Negative cases for the required-check and report evidence gates."""

import copy
import tempfile
import unittest
from pathlib import Path

from verify_quality_results import verify_dependencies, verify_reports, verify_steps


class RequiredStepTests(unittest.TestCase):
    def outputs(self, mode):
        return dict(mode=mode, github_scripts="false", release_scripts="false", ci_scripts="false")

    def test_documentation_needs_only_successful_selection(self):
        verify_steps(self.outputs("none"), {"changes": {"outcome": "success"}})

    def test_missing_mode_or_flags_fails(self):
        for outputs in ({}, {"mode": "none"}):
            with self.assertRaises(ValueError):
                verify_steps(outputs, {"changes": {"outcome": "success"}})

    def test_skipped_missing_failed_or_masked_step_fails(self):
        keys = ("changes", "detekt", "build", "jvm", "quality_reports", "device", "sonar")
        for mode in ("selected", "full"):
            for key in keys:
                for outcome in ("skipped", "failure", "cancelled", None):
                    steps = {k: {"outcome": "success"} for k in keys}
                    steps[key] = {"outcome": outcome, "conclusion": "success"}
                    with self.subTest(mode=mode, key=key, outcome=outcome):
                        with self.assertRaises(ValueError):
                            verify_steps(self.outputs(mode), steps)
            verify_steps(self.outputs(mode), {k: {"outcome": "success"} for k in keys})

    def test_report_step_must_be_present_for_app_checks(self):
        steps = {key: {"outcome": "success"}
                 for key in ("changes", "detekt", "build", "jvm", "device", "sonar")}
        for mode in ("selected", "full"):
            with self.subTest(mode=mode), self.assertRaisesRegex(ValueError, "quality_reports"):
                verify_steps(self.outputs(mode), steps)

    def test_report_failure_preserves_successful_jvm_outcome(self):
        steps = {key: {"outcome": "success"}
                 for key in ("changes", "detekt", "build", "jvm", "device", "sonar")}
        steps["quality_reports"] = {"outcome": "failure"}
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            QualityReportTests().populate(root)
            (root / "reports/lint-results-debug.xml").write_text(
                '<issues><issue severity="Error"/></issues>')
            with self.assertRaisesRegex(ValueError, "Lint XML contains errors"):
                verify_reports(root)
        self.assertEqual("success", steps["jvm"]["outcome"])
        for mode in ("selected", "full"):
            with self.subTest(mode=mode), self.assertRaisesRegex(ValueError, "quality_reports"):
                verify_steps(self.outputs(mode), steps)

    def test_local_gate_assigns_report_validation_to_its_own_step(self):
        runner = Path("tools/Invoke-LocalChecks.ps1").read_text(encoding="utf-8-sig")
        quality = runner.index("Invoke-Check 'quality' ")
        reports = runner.index("Invoke-Check 'quality-reports' ", quality)
        sonar = runner.index("Invoke-Check 'sonar' ", reports)
        self.assertIn("jacocoDebugUnitTestReport", runner[quality:reports])
        self.assertIn("verify_quality_results.py", runner[reports:sonar])

    def test_selected_script_check_must_execute(self):
        outputs = self.outputs("none")
        outputs["github_scripts"] = "true"
        with self.assertRaises(ValueError):
            verify_steps(outputs, {"changes": {"outcome": "success"}})


class DependencyTests(unittest.TestCase):
    def needs(self, selected):
        return {"selection": {"result": "success", "outputs": {"windows_release_tools": selected}},
                "windows-release-tools": {"result": "success" if selected == "true" else "skipped"}}

    def test_docs_skip_windows_and_release_changes_require_it(self):
        for selected in ("true", "false"):
            verify_dependencies({"windows_release_tools": selected}, self.needs(selected))

    def test_failed_missing_cancelled_or_skipped_required_windows_fails(self):
        for status in ("failure", "cancelled", "skipped", None):
            needs = self.needs("true")
            needs["windows-release-tools"]["result"] = status
            with self.subTest(status=status), self.assertRaises(ValueError):
                verify_dependencies({"windows_release_tools": "true"}, needs)

    def test_preselection_must_succeed_and_agree(self):
        valid = self.needs("false")
        for status in ("failure", "cancelled", "skipped", None):
            needs = copy.deepcopy(valid)
            needs["selection"]["result"] = status
            with self.assertRaises(ValueError):
                verify_dependencies({"windows_release_tools": "false"}, needs)
        with self.assertRaises(ValueError):
            verify_dependencies({"windows_release_tools": "true"}, valid)
        with self.assertRaises(ValueError):
            verify_dependencies({}, valid)

    def test_final_assertion_requires_dependency_step(self):
        outputs = dict(mode="none", github_scripts="false", release_scripts="false",
                       ci_scripts="false", windows_release_tools="true")
        for status in ("failure", "cancelled", "skipped", None):
            with self.assertRaises(ValueError):
                verify_steps(outputs, {"changes": {"outcome": "success"}, "dependencies": {"outcome": status}})

    def test_local_runner_requires_tools_before_the_app_gate(self):
        runner = Path("tools/Invoke-LocalChecks.ps1").read_text(encoding="utf-8-sig")
        required = runner.index("if ($toolsRequired)")
        python = runner.index("Invoke-Check 'python' ", required)
        pester = runner.index("Invoke-Check 'pester' ", python)
        quality = runner.index("Invoke-Check 'quality' ", pester)
        self.assertIn("run_local_tool_tests.py", runner[python:pester])
        self.assertIn("Invoke-LocalToolTests.ps1", runner[pester:quality])
        self.assertFalse(Path(".github/workflows").exists())


class QualityReportTests(unittest.TestCase):
    def populate(self, root):
        files = {
            "test-results/testDebugUnitTest/TEST-demo.xml": '<testsuite><testcase name="passed"/></testsuite>',
            "reports/jacoco/jacocoDebugUnitTestReport/jacocoDebugUnitTestReport.xml": '<report><counter type="LINE" covered="1" missed="2"/></report>',
            "reports/lint-results-debug.xml": '<issues/>',
            "reports/detekt/detekt.html": '<html/>',
            "reports/detekt/detekt.sarif": '{}',
        }
        for name, content in files.items():
            path = root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content)

    def test_valid_reports(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            self.populate(root)
            verify_reports(root)

    def test_empty_coverage_skipped_tests_and_lint_errors_fail(self):
        invalid = {
            "test-results/testDebugUnitTest/TEST-demo.xml": '<testsuite><testcase><skipped/></testcase></testsuite>',
            "reports/jacoco/jacocoDebugUnitTestReport/jacocoDebugUnitTestReport.xml": '<report><counter type="LINE" covered="0"/></report>',
            "reports/lint-results-debug.xml": '<issues><issue severity="Error"/></issues>',
        }
        for name, content in invalid.items():
            with self.subTest(name=name), tempfile.TemporaryDirectory() as directory:
                root = Path(directory)
                self.populate(root)
                (root / name).write_text(content)
                with self.assertRaises(ValueError):
                    verify_reports(root)

    def test_missing_report_fails(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            self.populate(root)
            (root / "reports/detekt/detekt.sarif").unlink()
            with self.assertRaises(ValueError):
                verify_reports(root)
