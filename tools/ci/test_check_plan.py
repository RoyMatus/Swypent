"""Independent fixtures for verification planning and its read-only interface."""

import contextlib
import io
import json
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

from check_plan import build_plan, changed_paths, main
from local_verification import required
from select_checks import select


ROOT = Path(__file__).resolve().parents[2]
PREFIX = "ru.itoltec.swypent."
SOURCE = "app/src/main/java/ru/itoltec/swypent/"
FRUIT_MANIFEST = "app/src/main/assets/swypent_fruits/manifest.json"
DRAWABLE = "app/src/main/res/drawable-nodpi/"
RECORD_LAYOUT = "app/src/main/assets/record_artwork_layout_v1.json"
APP_STAGES = {
    "whitespace", "source-inventory", "quality", "quality-reports", "sonar",
    "install-debug", "launcher-smoke", "android",
}
TOOLS = {"python", "pester"}


def qualified(*classes):
    return {PREFIX + name for name in classes}


class CheckPlanTests(unittest.TestCase):
    def test_docs_and_named_local_tools(self):
        docs = build_plan(["AGENTS.md", "publishing/CI.md", ".agents/skills/ci-policy/SKILL.md"])
        self.assertEqual("none", docs["android_scope"])
        self.assertEqual("none", docs["jvm_scope"])
        self.assertEqual(["whitespace"], docs["required_stages"])
        self.assertEqual([], docs["tool_suites"])
        for path in (
            "tools/harness/TaskSummary.psm1", "tools/harness/HandoffStore.psm1", "tools/Save-TaskHandoff.ps1",
            "tools/Get-TaskGuidance.ps1", "tools/harness/TaskGuidance.psm1",
            "tools/tests/TaskGuidance.Tests.ps1", "tools/release/Build-Release.ps1",
        ):
            with self.subTest(path=path):
                plan = build_plan([path])
                self.assertEqual("none", plan["android_scope"])
                self.assertEqual(TOOLS | {"whitespace"}, set(plan["required_stages"]))
                self.assertEqual(TOOLS, set(plan["tool_suites"]))
                self.assertIn(path, plan["reasons"]["stages"]["pester"])

    def test_shared_unknown_and_mixed_changes_are_conservative(self):
        for path in (
            "tools/Invoke-LocalChecks.ps1", "build.gradle.kts", "app/src/main/AndroidManifest.xml",
            "app/src/main/java/ru/itoltec/swypent/Unknown.kt", "tools/harness/Unknown.psm1",
            "tools/release/Unknown.ps1", "tools/tests/Unknown.ps1", "something.new",
            ".agents/../app/src/main/AndroidManifest.xml",
        ):
            with self.subTest(path=path):
                for paths in ([path], ["tools/Get-TaskGuidance.ps1", FRUIT_MANIFEST, path]):
                    plan = build_plan(paths)
                    self.assertEqual("full", plan["android_scope"])
                    self.assertEqual("full", plan["jvm_scope"])
                    self.assertEqual([], plan["android_classes"])
                    self.assertEqual(APP_STAGES | TOOLS, set(plan["required_stages"]))
                    self.assertEqual(APP_STAGES | TOOLS, required("PR", select(paths)))
                    self.assertEqual(plan, build_plan(reversed(paths)))
                    self.assertEqual("full", plan["reasons"]["paths"][path]["scope"])

    def test_selected_app_stages_keep_full_jvm_requirement_and_smoke(self):
        paths = [SOURCE + "board/DigitalScore.kt", SOURCE + "game/control/GestureController.kt", "AGENTS.md"]
        plan = build_plan(paths)
        self.assertEqual(APP_STAGES, set(plan["required_stages"]))
        self.assertEqual("full", plan["jvm_scope"])
        self.assertEqual("selected", plan["android_scope"])
        self.assertEqual(qualified("game.control.GestureControllerTest"), set(plan["jvm_classes"]))
        self.assertEqual(qualified("BoardFruitArtTest", "GameplayOverlayTest", "SmokeTest",
                                   "ResponsiveTurnTest", "SilentTapTest", "SnakeLifecycleTest"),
                         set(plan["android_classes"]))
        self.assertEqual(set(plan["android_classes"]), set(plan["reasons"]["android_classes"]))
        self.assertEqual(set(plan["jvm_classes"]), set(plan["reasons"]["jvm_classes"]))
        self.assertEqual(plan, build_plan(reversed(paths)))
        self.assertEqual(plan["legacy_selection"], select(paths))

    def test_each_manifest_sprite_and_record_surface(self):
        manifest = json.loads((ROOT / FRUIT_MANIFEST).read_text(encoding="utf-8"))
        sprite_paths = {DRAWABLE + entry["file"] for theme in manifest["themes"].values()
                        for entry in theme["sprites"].values()}
        self.assertTrue(sprite_paths)
        for path in sorted(sprite_paths | {FRUIT_MANIFEST}):
            with self.subTest(path=path):
                self.assertTrue((ROOT / path).is_file())
                plan = build_plan([path])
                self.assertEqual(qualified("BoardFruitArtTest", "SmokeTest"), set(plan["android_classes"]))
        for path in (RECORD_LAYOUT, "app/src/main/assets/swypent_records/manifest.json",
                     DRAWABLE + "record_trophy.png", SOURCE + "screens/records/RecordArtwork.kt"):
            with self.subTest(path=path):
                plan = build_plan([path])
                self.assertEqual(qualified("RecordScreensTest", "ResultsScreenTest", "NewRecordImeTest", "SmokeTest"),
                                 set(plan["android_classes"]))

    def test_epic_child_gets_focused_suggestions_and_explicit_gaps(self):
        paths = [SOURCE + "board/DigitalScore.kt", SOURCE + "game/control/GestureController.kt",
                 "tools/Invoke-LocalChecks.ps1", "new-shared.conf"]
        plan = build_plan(paths, "EpicChild")
        self.assertTrue(plan["reasons"]["paths"]["new-shared.conf"]["unmapped"])
        self.assertFalse(plan["reasons"]["paths"]["tools/Invoke-LocalChecks.ps1"]["unmapped"])
        self.assertEqual("selected", plan["jvm_scope"])
        self.assertEqual("selected", plan["android_scope"])
        self.assertEqual(qualified("game.control.GestureControllerTest"), set(plan["jvm_classes"]))
        self.assertEqual(qualified("BoardFruitArtTest", "GameplayOverlayTest", "SmokeTest",
                                   "ResponsiveTurnTest", "SilentTapTest", "SnakeLifecycleTest"),
                         set(plan["android_classes"]))
        self.assertEqual(["whitespace"], plan["required_stages"])
        self.assertEqual(TOOLS | {"focused-jvm", "focused-android"}, set(plan["suggested_stages"]))
        self.assertTrue(any("new-shared.conf" in gap for gap in plan["gaps"]))
        self.assertTrue(any("tools/Invoke-LocalChecks.ps1" in gap for gap in plan["gaps"]))
        self.assertTrue(any("integrated full JVM" in gap for gap in plan["gaps"]))

    def test_full_request_overrides_docs_and_keeps_scope_unfiltered(self):
        plan = build_plan(["README.md"], "Full")
        self.assertEqual("full", plan["jvm_scope"])
        self.assertEqual("full", plan["android_scope"])
        self.assertEqual([], plan["android_classes"])
        self.assertEqual(APP_STAGES | TOOLS, set(plan["required_stages"]))
        self.assertFalse(plan["merge_authorized"])

    def test_cli_preview_only_writes_json_to_stdout(self):
        output = io.StringIO()
        args = ["check_plan.py", "--root", str(ROOT), "--purpose", "EpicChild", "--path", FRUIT_MANIFEST]
        with patch("sys.argv", args), patch("check_plan.changed_paths") as diff, contextlib.redirect_stdout(output):
            main()
        diff.assert_not_called()
        self.assertEqual(build_plan([FRUIT_MANIFEST], "EpicChild", ROOT), json.loads(output.getvalue()))
        self.assertFalse(json.loads(output.getvalue())["merge_authorized"])

    def test_git_diff_covers_additions_removals_and_both_sides_of_renames(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)

            def git(*args):
                return subprocess.check_output(("git", *args), cwd=root).decode().strip()

            def write(path, content):
                (root / path).parent.mkdir(parents=True, exist_ok=True)
                (root / path).write_text(content, encoding="utf-8")

            git("init", "--quiet")
            git("config", "user.name", "Plan Fixture")
            git("config", "user.email", "plan@example.invalid")
            renamed = DRAWABLE + "board_fruit_retired.png"
            destination = DRAWABLE + "record_fixture.png"
            removed = "app/src/androidTest/java/ru/itoltec/swypent/FixtureTest.kt"
            added = SOURCE + "board/DigitalScore.kt"
            write(renamed, "rename me")
            write(removed, "class FixtureTest")
            git("add", ".")
            git("commit", "--quiet", "-m", "Before")
            base = git("rev-parse", "HEAD")
            (root / renamed).rename(root / destination)
            (root / removed).unlink()
            write(added, "class DigitalScore")
            git("add", "--all")
            git("commit", "--quiet", "-m", "After")
            paths = changed_paths(base, "HEAD", root)
            self.assertEqual({renamed, destination, removed, added}, set(paths))
            mapped = build_plan([renamed, destination, added], root=root)
            self.assertEqual(qualified("BoardFruitArtTest", "GameplayOverlayTest", "RecordScreensTest",
                                       "ResultsScreenTest", "NewRecordImeTest", "SmokeTest"),
                             set(mapped["android_classes"]))
            plan = build_plan(paths, root=root)
            self.assertEqual("full", plan["android_scope"])
            self.assertEqual([], plan["android_classes"])
            self.assertEqual(plan, build_plan(reversed(paths), root=root))


if __name__ == "__main__":
    unittest.main()
