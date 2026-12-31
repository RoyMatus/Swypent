"""Regression cases for CI path classification and report validation."""

import tempfile
import unittest
from pathlib import Path

from check_plan import build_plan
from select_checks import FULL_SOURCES, GROUP_TESTS, SOURCE_GROUPS, LOCAL_VERIFICATION_TOOLS, select
from verify_android_results import verify


class SelectionTests(unittest.TestCase):
    def test_chatter_sources_and_both_corpora_run_voice_and_session_checks(self):
        package = "app/src/main/java/ru/itoltec/swypent/"
        for path in ("tools/chatter/ru.txt", "tools/chatter/en.txt", "app/src/main/assets/chatter/voice.bin",
                     package + "audio/AndroidSnakeVoice.kt", package + "chatter/ChatterController.kt",
                     package + "chatter/SnakeChatter.kt", package + "chatter/SnakeNetwork.kt"):
            with self.subTest(path=path):
                result = select([path])
                self.assertEqual("selected", result["mode"])
                for test in ("ChatterCorpusTest", "SnakeChatterTest"):
                    self.assertIn("ru.itoltec.swypent.chatter." + test, result["jvm"].split(","))
                for test in ("AndroidSnakeVoiceTest", "ChatterLayoutTest", "SnakeChatterIntegrationTest", "SmokeTest"):
                    self.assertIn("ru.itoltec.swypent." + test, result["android"].split(","))

    def test_board_fruit_image_runs_pixel_check_and_smoke(self):
        result = select(['app/src/main/res/drawable-nodpi/board_fruit_nord_apple.png'])
        self.assertEqual('selected', result['mode'])
        self.assertEqual(
            {'ru.itoltec.swypent.BoardFruitArtTest', 'ru.itoltec.swypent.SmokeTest'},
            set(result['android'].split(',')),
        )

    def test_local_runner_requires_its_own_suites_in_pr_mode(self):
        plan = build_plan(['tools/Invoke-LocalChecks.ps1'])
        self.assertTrue({'python', 'pester'} <= set(plan['required_stages']))

    def test_fruit_quantity_labels_cover_formatting_and_rendered_hud(self):
        result = select(["app/src/main/java/ru/itoltec/swypent/board/FruitQuantityLabel.kt"])
        self.assertEqual("selected", result["mode"])
        self.assertIn("ru.itoltec.swypent.board.FruitQuantityLabelTest", result["jvm"].split(","))
        for name in ("LaunchIntroTest", "SmokeTest"):
            self.assertIn("ru.itoltec.swypent." + name, result["android"].split(","))

    def test_record_screens_cover_name_entry_and_ordinary_outcomes(self):
        for name in ("RecordScreens.kt", "ResultsScreen.kt"):
            with self.subTest(source=name):
                selected = select(["app/src/main/java/ru/itoltec/swypent/screens/records/" + name])
                self.assertEqual("selected", selected["mode"])
                for test in ("RecordScreensTest", "NewRecordImeTest", "ResultsScreenTest"):
                    self.assertIn("ru.itoltec.swypent." + test, selected["android"].split(","))

    def test_docs_and_ai_instructions_need_no_tests(self):
        result = select(["README.md", "AGENTS.md", ".agents/skills/demo/SKILL.md", ".codex/agents/scout.toml"])
        self.assertEqual("none", result["mode"])
        self.assertEqual("", result["android"])

    def test_windows_release_tools_path_selection(self):
        for path in ("tools/release/Build-Release.ps1", "tools/tests/Release-Verification.Tests.ps1",
                     "tools/ci/select_checks.py", ".github/workflows/ci.yml", "unresolved-change-set"):
            with self.subTest(path=path):
                self.assertEqual("true", select([path])["windows_release_tools"])
        for path in ("README.md", "tools/release/README.md", "AGENTS.md",
                     "app/src/main/java/ru/itoltec/swypent/game/GameEngine.kt"):
            with self.subTest(path=path):
                self.assertEqual("false", select([path])["windows_release_tools"])

    def test_app_groups_combine_and_add_smoke(self):
        result = select([
            "app/src/main/java/ru/itoltec/swypent/audio/GameMusic.kt",
            "app/src/main/java/ru/itoltec/swypent/game/GameEngine.kt",
        ])
        self.assertEqual("selected", result["mode"])
        self.assertIn("ru.itoltec.swypent.game.GameEngineTest", result["jvm"])
        self.assertIn("ru.itoltec.swypent.MusicIntegrationTest", result["android"])
        self.assertIn("ru.itoltec.swypent.SmokeTest", result["android"])

    def test_unknown_and_shared_inputs_get_full_regression(self):
        self.assertEqual("full", select(["app/src/main/java/ru/itoltec/swypent/NewFeature.kt"])["mode"])
        self.assertEqual("full", select(["app/src/main/java/ru/itoltec/swypent/new/GameEngine.kt"])["mode"])
        self.assertEqual("full", select(["app/build.gradle.kts"])["mode"])
        workflow = select([".github/workflows/ci.yml"])
        self.assertEqual("full", workflow["mode"])
        self.assertEqual("true", workflow["ci_scripts"])

    def test_menu_audio_changes_cover_asynchronous_preparation(self):
        for source in ("audio/GameMusic.kt", "audio/MenuTheme.kt"):
            with self.subTest(source=source):
                result = select(["app/src/main/java/ru/itoltec/swypent/" + source])
                self.assertEqual("selected", result["mode"])
                self.assertIn("ru.itoltec.swypent.MenuPreparationTest", result["android"].split(","))

    def test_update_policy_changes_cover_durable_asynchronous_writes(self):
        for source in ("updates/AppUpdates.kt", "updates/UpdateCheckPolicy.kt"):
            with self.subTest(source=source):
                result = select(["app/src/main/java/ru/itoltec/swypent/" + source])
                self.assertEqual("selected", result["mode"])
                self.assertIn("ru.itoltec.swypent.UpdatePersistenceTest", result["android"].split(","))

    def test_full_mode_discards_accumulated_android_filter_in_any_path_order(self):
        paths = ["app/src/main/java/ru/itoltec/swypent/game/GameEngine.kt",
                 "app/src/androidTest/java/ru/itoltec/swypent/AbsoluteVictoryUiTest.kt",
                 "app/src/main/AndroidManifest.xml"]
        for changes in (paths, list(reversed(paths))):
            with self.subTest(changes=changes):
                result = select(changes)
                self.assertEqual("full", result["mode"])
                self.assertEqual("", result["android"])

    def test_digital_score_runs_layout_and_pixel_checks(self):
        result = select(["app/src/main/java/ru/itoltec/swypent/board/DigitalScore.kt"])
        self.assertEqual("selected", result["mode"])
        self.assertEqual(
            {"ru.itoltec.swypent." + name for name in ("BoardFruitArtTest", "GameplayOverlayTest", "SmokeTest")},
            set(result["android"].split(",")),
        )

    def test_settings_changes_cover_vibration_and_existing_flows(self):
        for source in ("screens/settings/SettingsScreen.kt", "game/Difficulty.kt", "appearance/GamePalette.kt"):
            with self.subTest(source=source):
                result = select(["app/src/main/java/ru/itoltec/swypent/" + source])
                self.assertEqual("selected", result["mode"])
                for name in ("StartingLevelTest", "VibrationSettingsTest", "SmokeTest"):
                    self.assertIn("ru.itoltec.swypent." + name, result["android"].split(","))

    def test_tools_use_own_checks(self):
        result = select(["tools/GitHub-Api.psm1", "tools/Sync-IssueProject.ps1", "tools/release/Build-Release.ps1"])
        self.assertEqual("none", result["mode"])
        self.assertEqual("true", result["github_scripts"])
        self.assertEqual("true", result["release_scripts"])
        self.assertEqual("false", result["ci_scripts"])

    def test_ci_scripts_require_pipeline_regression(self):
        result = select(["tools/ci/run_android_checks.sh"])
        self.assertEqual("full", result["mode"])
        self.assertEqual("true", result["ci_scripts"])

    def test_local_verification_tools_run_behavior_checks_without_android(self):
        for path in LOCAL_VERIFICATION_TOOLS:
            with self.subTest(path=path):
                result = select([path])
                self.assertEqual("none", result["mode"])
                self.assertEqual("true", result["github_scripts"])
                self.assertEqual("", result["android"])

    def test_release_helper_alone_runs_behavior_checks_and_syntax(self):
        result = select(["tools/release/Release-Verification.ps1"])
        self.assertEqual("none", result["mode"])
        self.assertEqual("true", result["github_scripts"])
        self.assertEqual("true", result["release_scripts"])

    def test_local_tools_cannot_mask_app_changes_or_unknown_tools(self):
        for path in ("tools/NewTool.ps1", "app/src/main/AndroidManifest.xml", "tools/ci/select_checks.py"):
            with self.subTest(path=path):
                self.assertEqual("full", select(["tools/Verify-Tests.ps1", path])["mode"])
        result = select(["tools/Verify-Tests.ps1", "app/src/main/java/ru/itoltec/swypent/game/GameEngine.kt"])
        self.assertEqual("selected", result["mode"])
        self.assertIn("SmokeTest", result["android"])

    def test_gradle_and_quality_config_require_full_checks(self):
        for path in ("build.gradle.kts", "settings.gradle.kts", "gradle.properties",
                     "gradle/wrapper/gradle-wrapper.properties", "config/detekt/detekt.yml",
                     "app/src/main/res/values/strings.xml"):
            with self.subTest(path=path):
                self.assertEqual("full", select([path])["mode"])

    def test_menu_sky_changes_run_motion_and_artwork_checks(self):
        for path in (
            "app/src/main/java/ru/itoltec/swypent/menu/motion/MenuSkyMotion.kt",
            "app/src/main/java/ru/itoltec/swypent/menu/GameArt.kt",
            "app/src/main/res/drawable-nodpi/menu_cloud_day_0.png",
            "app/src/main/res/raw/menu_sky_registration.json",
        ):
            with self.subTest(path=path):
                result = select([path])
                self.assertEqual("selected", result["mode"])
                self.assertIn("ru.itoltec.swypent.menu.motion.MenuSkyMotionTest", result["jvm"].split(","))
                self.assertIn("ru.itoltec.swypent.LaunchIntroTest", result["android"].split(","))

    def test_test_change_runs_itself_and_smoke(self):
        result = select(["app/src/test/java/ru/itoltec/swypent/game/GameEngineTest.kt"])
        self.assertEqual("selected", result["mode"])
        self.assertEqual("ru.itoltec.swypent.game.GameEngineTest", result["jvm"])
        self.assertIn("SmokeTest", result["android"])

    def test_collision_changes_cover_placement_and_terminal_routing(self):
        for path in (
            "app/src/main/java/ru/itoltec/swypent/board/CollisionImpactPose.kt",
            "app/src/main/java/ru/itoltec/swypent/board/ImpactAtlases.kt",
            "app/src/main/java/ru/itoltec/swypent/game/GameEngine.kt",
            "app/src/main/assets/swypent_impact/atlases.json",
            "app/src/main/res/drawable-nodpi/impact_nord_wall.webp",
        ):
            with self.subTest(path=path):
                result = select([path])
                self.assertEqual("selected", result["mode"])
                self.assertIn("ru.itoltec.swypent.board.CollisionImpactPoseTest", result["jvm"].split(","))
                for name in ("CollisionLifecycleTest", "ImpactArtworkTest", "SmokeTest"):
                    self.assertIn("ru.itoltec.swypent." + name, result["android"].split(","))

    def test_all_current_sources_are_classified(self):
        source_dir = Path("app/src/main/java/ru/itoltec/swypent")
        paths = {file.relative_to(source_dir).as_posix() for file in source_dir.rglob("*.kt")}
        self.assertEqual(paths, SOURCE_GROUPS.keys() | FULL_SOURCES)

    def test_shared_material_owner_requires_full_regression(self):
        result = select(["app/src/main/java/ru/itoltec/swypent/appearance/BlockMaterial.kt"])
        self.assertEqual("full", result["mode"])
        self.assertEqual("", result["android"])

    def test_mapped_test_classes_exist(self):
        unit_dir = Path("app/src/test/java/ru/itoltec/swypent")
        device_dir = Path("app/src/androidTest/java/ru/itoltec/swypent")
        for unit, device in GROUP_TESTS.values():
            for name in unit:
                self.assertRegex((unit_dir / (name.replace(".", "/") + ".kt")).read_text(encoding="utf-8"),
                                 rf"\bclass\s+{name.rsplit('.', 1)[-1]}\b")
            for name in device:
                self.assertRegex((device_dir / f"{name}.kt").read_text(encoding="utf-8"), rf"\bclass\s+{name}\b")


class AndroidReportTests(unittest.TestCase):
    def test_rejects_missing_selected_class(self):
        with tempfile.TemporaryDirectory() as temporary:
            report = Path(temporary) / "TEST-device.xml"
            report.write_text('<testsuite><testcase classname="ru.itoltec.swypent.SmokeTest" name="smoke"/></testsuite>')
            verify("selected", "ru.itoltec.swypent.SmokeTest", Path(temporary))
            with self.assertRaises(ValueError):
                verify("selected", "ru.itoltec.swypent.GameUiTest", Path(temporary))


if __name__ == "__main__":
    unittest.main()
