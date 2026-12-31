"""Read-only CI and epic-child check planning. Plans are never execution evidence."""

import argparse
import json
import os
import subprocess
from collections import defaultdict
from collections.abc import Iterable
from dataclasses import dataclass
from pathlib import Path

PACKAGE = "ru.itoltec.swypent."
SMOKE = "SmokeTest"

# Local-only launchers and diagnostics do not execute in required app CI.
# Their command selection/report/failure behavior is covered by tools/tests.
LOCAL_VERIFICATION_TOOLS = {
    "tools/Verify-Tests.ps1", "tools/Verification.psm1",
    "tools/Get-ExecutionProfile.ps1", "tools/ExecutionProfile.psm1",
    "tools/Invoke-RemoteChecks.ps1",
    "tools/harness/TaskSummary.psm1",
    "tools/harness/HandoffStore.psm1", "tools/Save-TaskHandoff.ps1",
    "tools/harness/TaskGuidance.psm1", "tools/Get-TaskGuidance.ps1",
}

# Each entry is deliberately explicit. A new production file gets full regression
# until its dependencies are reviewed and recorded here.
SOURCE_GROUPS = {
    "game/GameEngine.kt": ("engine", "collision"),
    "game/GameRules.kt": ("engine",),
    "game/control/GestureController.kt": ("input",),
    "audio/GameMusic.kt": ("music",),
    "audio/MusicSelection.kt": ("music",),
    "audio/PlaylistClock.kt": ("music",),
    "audio/MenuTheme.kt": ("music",),
    "screens/settings/MusicPicker.kt": ("music",),
    "game/GameResults.kt": ("results",),
    "screens/records/ResultsScreen.kt": ("results",),
    "screens/records/RecordScreens.kt": ("results",),
    "screens/records/RecordScreenLayout.kt": ("results",),
    "screens/records/RecordScreenTheme.kt": ("results",),
    "screens/records/VictoryMotion.kt": ("results",),
    "screens/records/VictoryScreen.kt": ("results",),
    "board/FruitQuantityLabel.kt": ("visual",),
    "board/DigitalScore.kt": ("score",),
    "menu/GameArt.kt": ("visual", "collision"),
    "board/CollisionImpactPose.kt": ("collision",),
    "board/ImpactAtlases.kt": ("collision",),
    "screens/menu/GameBrand.kt": ("visual",),
    "menu/motion/MenuSkyMotion.kt": ("visual",),
    "screens/records/PixelFruit.kt": ("visual",),
    "screens/records/RecordArtwork.kt": ("record_art",),
    "menu/ScreenDecor.kt": ("visual", "settings"),
    "menu/MenuMosaicShapeBackdrop.kt": ("visual",),
    "appearance/MosaicShape.kt": ("visual",),
    "ui/theme/Color.kt": ("visual",),
    "ui/theme/Theme.kt": ("visual",),
    "ui/theme/Type.kt": ("visual",),
    "game/Difficulty.kt": ("settings",),
    "appearance/GamePalette.kt": ("settings",),
    "screens/settings/SettingsScreen.kt": ("settings",),
    "game/control/GameTimer.kt": ("lifecycle", "collision"),
    "game/GameStorage.kt": ("lifecycle",),
    "audio/AndroidGameFeedback.kt": ("feedback",),
    "audio/GameFeedback.kt": ("feedback",),
    "audio/HapticPulse.kt": ("feedback",),
    "audio/AndroidSnakeVoice.kt": ("chatter",),
    "chatter/ChatterController.kt": ("chatter",),
    "chatter/SnakeChatter.kt": ("chatter",),
    "chatter/SnakeNetwork.kt": ("chatter",),
    "menu/ActionStyle.kt": ("navigation",),
    "menu/AppActionButton.kt": ("navigation",),
    "screens/info/HelpScreen.kt": ("navigation",),
    "screens/menu/LaunchIntro.kt": ("intro",),
    "menu/motion/LaunchIntroMotion.kt": ("intro",),
    "screens/info/DeveloperContact.kt": ("legal",),
    "screens/info/ContactsScreen.kt": ("legal",),
    "screens/info/LegalScreen.kt": ("legal",),
    "screens/info/PrivacyScreen.kt": ("legal",),
    "screens/info/ShareAppDialog.kt": ("legal",),
    "updates/AppUpdates.kt": ("updates",),
    "updates/UpdateCheckPolicy.kt": ("updates",),
}

# Shared rendering, state and navigation changes require full regression.
FULL_SOURCES = {
    "AppNavigation.kt",
    "GameLanguage.kt",
    "MainActivity.kt",
    "PageArtwork.kt",
    "PostcardProvider.kt",
    "appearance/BlockAppearance.kt",
    "appearance/BlockMaterial.kt",
    "appearance/SystemAnimations.kt",
    "audio/CollisionPopPlayback.kt",
    "audio/SegmentPopWaveform.kt",
    "audio/ThemeSounds.kt",
    "background/BackgroundCrop.kt",
    "background/BackgroundImageLayer.kt",
    "background/BackgroundStore.kt",
    "background/CustomBackground.kt",
    "board/BoardFruitArt.kt",
    "board/CommittedSnakeMotion.kt",
    "board/GameBoard.kt",
    "board/PlayfieldLayout.kt",
    "board/SegmentFireworks.kt",
    "board/SnakeArmorLightingRenderer.kt",
    "board/SnakeArmorOrder.kt",
    "board/SnakeArtwork.kt",
    "board/SnakeBlinkArt.kt",
    "board/SnakeLightingBatch.kt",
    "board/SnakeScaleLighting.kt",
    "board/SnakeTongueArt.kt",
    "game/GameSession.kt",
    "game/control/CollisionTiming.kt",
    "game/control/GameTimeline.kt",
    "menu/MenuControlState.kt",
    "menu/MenuControls.kt",
    "menu/MenuDialogs.kt",
    "menu/MenuProgress.kt",
    "menu/MenuScene.kt",
    "menu/MenuSkin.kt",
    "menu/MenuSurfaces.kt",
    "menu/MenuToggleControls.kt",
    "menu/MenuUiButtons.kt",
    "menu/MenuVectorDrawable.kt",
    "menu/motion/MenuMotion.kt",
    "screens/menu/MainMenu.kt",
    "screens/menu/MenuAction.kt",
    "screens/play/GameContent.kt",
    "screens/play/GameHud.kt",
    "screens/play/SnakeFaceClock.kt",
    "screens/records/AbsolutePostcard.kt",
    "screens/records/RecordHistoryCard.kt",
    "screens/records/RecordShareAction.kt",
    "screens/records/VictoryArtwork.kt",
    "screens/records/VictoryFireworks.kt",
    "screens/records/VictoryLayout.kt",
    "screens/settings/BackgroundPicker.kt",
    "screens/settings/WidePalettePicker.kt",
    "session/GameViewModel.kt",
    "updates/LegacyUpdateCleanup.kt",
    "updates/UpdateApk.kt",
    "updates/UpdateDownload.kt",
    "updates/UpdateFailure.kt",
}

# These still require full PR regression. The mappings give epic children a starting point.
FOCUSED_SHARED_SOURCES = {
    "board/BoardFruitArt.kt": ("fruit_art",),
    "screens/play/GameContent.kt": ("fruit_art", "input", "score"),
    "screens/play/GameHud.kt": ("score",),
}

GROUP_TESTS = {
    "fruit_art": ((), ('BoardFruitArtTest',)),
    "score": ((), ('BoardFruitArtTest', 'GameplayOverlayTest')),
    "record_art": ((), ('RecordScreensTest', 'ResultsScreenTest', 'NewRecordImeTest')),
    "engine": (('game.GameEngineTest',), ('SnakeLifecycleTest', 'StartingLevelTest')),
    "collision": (('board.CollisionImpactPoseTest',), ('CollisionLifecycleTest', 'ImpactArtworkTest')),
    "input": (('game.control.GestureControllerTest',), ('ResponsiveTurnTest', 'SilentTapTest', 'SnakeLifecycleTest')),
    "music": (('audio.PlaylistClockTest',), ('MenuPreparationTest', 'MusicIntegrationTest')),
    "results": (('board.FruitQuantityLabelTest', 'screens.records.VictoryMotionTest'), ('SnakeLifecycleTest', 'RecordScreensTest', 'NewRecordImeTest', 'ResultsScreenTest')),
    "visual": (('board.FruitQuantityLabelTest', 'menu.motion.MenuSkyMotionTest', 'menu.MenuSkinTest'), ('SmokeTest', 'LaunchIntroTest')),
    "settings": (('appearance.PaletteCycleTest', 'audio.PlaylistClockTest'), ('StartingLevelTest', 'VibrationSettingsTest')),
    "lifecycle": (('game.control.GestureControllerTest',), ('SnakeLifecycleTest', 'StartingLevelTest')),
    "feedback": (('audio.ThemeSoundGainTest',), ('SnakeLifecycleTest', 'MusicIntegrationTest')),
    "chatter": (('chatter.ChatterCorpusTest', 'chatter.SnakeChatterTest'),
                ('AndroidSnakeVoiceTest', 'ChatterLayoutTest', 'SnakeChatterIntegrationTest')),
    "navigation": (('menu.MenuPresentationTest',), ('SmokeTest', 'LaunchIntroTest')),
    "intro": (('menu.motion.LaunchIntroMotionTest',), ('LaunchIntroTest',)),
    "legal": ((), ('LegalScreenTest', 'ShareDialogInteractionTest', 'ContactsShareLinksTest')),
    "updates": (('updates.UpdateCheckPolicyTest', 'updates.UpdateDownloadTest'), ('UpdatePersistenceTest',)),
}

API_TOOLS = {
    "tools/GitHub-Api.psm1", "tools/Update-Issue.ps1",
    "tools/Manage-PullRequest.ps1", "tools/Sync-IssueProject.ps1",
}
# These entrypoints are invoked only by local tooling, outside the app checks.
# Neither adding a release helper nor adding a test helper implicitly exempts it.
RELEASE_TOOLS = {
    "tools/release/Build-Release.ps1",
    "tools/release/Development-Review.psm1",
    "tools/release/Emulator-Diagnostics.psm1",
    "tools/release/Export-Privacy.ps1",
    "tools/release/Export-SigningBackup.ps1",
    "tools/release/Initialize-Signing.ps1",
    "tools/release/Local-Release.ps1",
    "tools/release/New-EpicReview.ps1",
    "tools/release/New-TicketCompletion.ps1",
    "tools/release/Promote-LocalEvidence.ps1",
    "tools/release/Publication-Provenance.ps1",
    "tools/release/Publish-LocalRelease.ps1",
    "tools/release/Record-EpicWork.ps1",
    "tools/release/Release-Transaction.ps1",
    "tools/release/Release-Verification.ps1",
    "tools/release/Restore-SigningBackup.ps1",
    "tools/release/Save-EmulatorDiagnostics.ps1",
    "tools/release/Test-DeliveryEnvironment.ps1",
    "tools/release/Verify-LocalRelease.ps1",
    "tools/release/Verify-PublishedRelease.ps1",
}
TOOL_TESTS = {
    "tools/tests/Delivery-Environment.Tests.ps1",
    "tools/tests/Development-Workflow.Tests.ps1",
    "tools/tests/DirectInstrumentation.Tests.ps1",
    "tools/tests/Emulator-Readiness.Tests.ps1",
    "tools/tests/ExecutionProfile.Tests.ps1",
    "tools/tests/GitHub-Api.Tests.ps1",
    "tools/tests/LocalVerification.Tests.ps1",
    "tools/tests/Promotion-Coverage.Tests.ps1",
    "tools/tests/Release-Local.Tests.ps1",
    "tools/tests/Release-SigningRestore.Tests.ps1",
    "tools/tests/Release-Transaction.Tests.ps1",
    "tools/tests/Release-Verification.Tests.ps1",
    "tools/tests/Sync-IssueProject.Checks.ps1",
    "tools/tests/Verification-Preflight.Tests.ps1",
    "tools/tests/Verification.Tests.ps1",
    "tools/tests/EpicIssue.Tests.ps1",
    "tools/tests/EpicPullRequest.Tests.ps1",
    "tools/tests/TaskSummary.Tests.ps1",
    "tools/tests/HandoffStore.Tests.ps1",
    "tools/tests/TaskGuidance.Tests.ps1",
    "tools/tests/HarnessWorkflow.Tests.ps1",
}

APP = "app/src/main/"
ASSETS = APP + "assets/"
RES = APP + "res/"
FRUIT_MANIFEST = ASSETS + "swypent_fruits/manifest.json"
PACKAGE_PATH = "java/ru/itoltec/swypent/"
STAGE_REASONS = {
    "whitespace": "Review the change for whitespace errors.",
    "source-inventory": "Verify that every production Kotlin source is classified.",
    "quality": "Build debug and test APKs, run lint and detekt, and run the complete JVM suite and JaCoCo.",
    "quality-reports": "Validate the build, JVM coverage and static analysis reports.",
    "sonar": "Wait for the local scanner's Sonar Quality Gate.",
    "install-debug": "Install the verified debug APK on the API 35 emulator.",
    "launcher-smoke": "Check that the debug APK launches before instrumentation.",
    "android": "Run instrumentation using the plan's Android scope.",
}
GROUP_REASONS = {
    "engine": "Game rules, startup and snake lifecycle.",
    "collision": "Collision placement, art and terminal routing.",
    "input": "Gesture input includes accepted and buffered swipes and taps without feedback.",
    "music": "Playlist timing, menu preparation and music playback.",
    "results": "Persisted outcomes, replay and record entry.",
    "visual": "Shared or menu visuals and launch presentation.",
    "settings": "Settings, palette and starting-level interaction.",
    "lifecycle": "Timer, startup and saved-session lifecycle.",
    "feedback": "Playback gain and gameplay sound/vibration behavior.",
    "chatter": "Generated reactions, offline speech and session lifecycle.",
    "navigation": "Navigation and launch presentation.",
    "intro": "Intro motion and launch presentation.",
    "legal": "Legal text, contacts and sharing.",
    "updates": "Update policy and asynchronous persistence.",
    "fruit_art": "Board fruit sprite pixels, alpha, bite targets and board stability.",
    "score": "Score rendering, fixed field bounds and gameplay gestures across digit changes.",
    "record_art": "Record and results artwork, records layout and new-record name entry with the keyboard.",
}
LEGACY_FLAGS = ("github_scripts", "release_scripts", "ci_scripts", "windows_release_tools")


@dataclass(frozen=True)
class PathRule:
    scope: str
    reason: str
    groups: tuple[str, ...] = ()
    jvm: tuple[str, ...] = ()
    android: tuple[str, ...] = ()
    flags: tuple[str, ...] = ()
    unmapped: bool = False


def changed_paths(base: str, head: str, root: Path | None = None) -> list[str]:
    def commit(ref: str) -> str:
        return subprocess.check_output(
            ["git", "rev-parse", "--verify", "--end-of-options", f"{ref}^{{commit}}"], cwd=root,
            stderr=subprocess.PIPE,
        ).decode("ascii").strip()

    result = subprocess.run(
        ["git", "diff", "--name-only", "-z", "--no-renames", commit(base), commit(head)],
        cwd=root, check=True, capture_output=True,
    )
    paths = [os.fsdecode(path) for path in result.stdout.split(b"\0") if path]
    if not paths:
        raise ValueError("No changed paths could be determined")
    return paths


def classify(path: str, root: Path) -> PathRule:
    if any(part in {"", ".", ".."} for part in path.split("/")) or ":" in path:
        return PathRule("full", "Invalid repository-relative path.", flags=("windows_release_tools",), unmapped=True)
    name = path.rsplit("/", 1)[-1]
    if path.startswith((".agents/", ".codex/")) or (path.endswith(".md") and not path.startswith("app/")):
        return PathRule("none", "Repository documentation or agent instructions.")
    if path in LOCAL_VERIFICATION_TOOLS | API_TOOLS:
        flags = ("github_scripts", "ci_scripts") if path == "tools/Invoke-RemoteChecks.ps1" else ("github_scripts",)
        return PathRule("none", "Reviewed local tooling exercises its contract through tool suites.", flags=flags)
    if path in RELEASE_TOOLS:
        return PathRule("none", "Reviewed release tooling includes the Windows release tool tests.",
                        flags=("github_scripts", "release_scripts", "windows_release_tools"))
    if path in TOOL_TESTS:
        return PathRule("none", "Reviewed tool test exercised by the local tool suites.",
                        flags=("github_scripts", "windows_release_tools"))
    if path.startswith(("tools/ci/", ".github/workflows/")) or path == "tools/Invoke-LocalChecks.ps1":
        return PathRule("full", "Shared verification inputs affect the app gate and tool suites.",
                        flags=("ci_scripts", "windows_release_tools"))
    unit_prefix = "app/src/test/" + PACKAGE_PATH
    device_prefix = "app/src/androidTest/" + PACKAGE_PATH
    if path.startswith((unit_prefix, device_prefix)) and name.endswith(".kt"):
        if name.endswith("Test.kt") and (root / path).is_file():
            if path.startswith(unit_prefix):
                unit = path.removeprefix(unit_prefix).removesuffix(".kt").replace("/", ".")
                return PathRule("selected", "Changed JVM test class.", jvm=(unit,))
            if path == device_prefix + name:
                if name == "EnergyScenarioTest.kt":
                    return PathRule("selected", "Opt-in measurement is outside correctness instrumentation.")
                return PathRule("selected", "Changed instrumentation test class.", android=(name.removesuffix(".kt"),))
        return PathRule("full", "Removed test or shared test infrastructure requires regression.")
    if path.startswith(APP + PACKAGE_PATH) and name.endswith(".kt"):
        source = path.removeprefix(APP + PACKAGE_PATH)
        if source in SOURCE_GROUPS:
            return PathRule("selected", "Mapped production source.", SOURCE_GROUPS[source])
        if source in FULL_SOURCES:
            return PathRule("full", "Shared production source affects multiple app behaviors.",
                            FOCUSED_SHARED_SOURCES.get(source, ()))
    if path == FRUIT_MANIFEST or (path.startswith(RES + "drawable-nodpi/") and name.startswith("board_fruit_")):
        # Match the resource family even if the image has been renamed or removed.
        return PathRule("selected", "Board fruit manifest or drawable.", ("fruit_art",))
    if path == ASSETS + "swypent_impact/atlases.json" or (
        path.startswith(RES + "drawable-nodpi/impact_") and name.endswith(".webp")
    ):
        return PathRule("selected", "Collision impact atlas or drawable.", ("collision",))
    if path in {ASSETS + "record_artwork_layout_v1.json", ASSETS + "swypent_records/manifest.json"} or (
        path.startswith(RES + "drawable") and name.startswith("record_")
    ):
        return PathRule("selected", "Record artwork layout, manifest or drawable.", ("record_art",))
    if path.startswith(RES + "raw/"):
        group = "visual" if name == "menu_sky_registration.json" else "music" if name.endswith(".ogg") else "feedback"
        return PathRule("selected", "Raw resource classified by its app usage.", (group,))
    if path.startswith(RES + "drawable"):
        return PathRule("selected", "App drawable with general visual coverage.", ("visual", "intro"))
    if path.startswith((ASSETS + "chatter/", "tools/chatter/")):
        return PathRule("selected", "Local snake network, vocabulary and training material.", ("chatter",))
    if path.startswith(ASSETS):
        if "privacy" in name or "license" in path or "legal" in name:
            return PathRule("selected", "Packaged notices and licenses.", ("legal",))
        if "music" in name:
            return PathRule("selected", "Packaged music notices or sources.", ("music",))
        return PathRule("selected", "Packaged asset with general visual coverage.", ("visual",))
    if path == "unresolved-change-set":
        return PathRule("full", "Changed paths could not be resolved. Verify the base, head and checkout.",
                        flags=("windows_release_tools",), unmapped=True)
    if name.endswith((".gradle.kts", ".gradle")) or path in {
        "gradle.properties", "gradlew", "gradlew.bat", APP + "AndroidManifest.xml",
    } or path.startswith(("gradle/", "config/detekt/")):
        return PathRule("full", "Shared build configuration requires complete app and tool regression.",
                        flags=("windows_release_tools",))
    return PathRule("full", "Unmapped input requires complete app and tool regression.",
                    flags=("windows_release_tools",), unmapped=True)


def build_plan(paths: Iterable[str], purpose: str = "PR", root: Path | None = None) -> dict:
    """Return schema-one planning data without executing checks or authorizing a merge."""
    if purpose not in ("PR", "Full", "EpicChild"):
        raise ValueError(f"Unsupported verification purpose: {purpose}")
    root = Path.cwd() if root is None else Path(root)
    normalized = sorted({path.replace("\\", "/") for path in paths}) or ["unresolved-change-set"]
    rules = {path: classify(path, root) for path in normalized}
    scope = max((rule.scope for rule in rules.values()), key=("none", "selected", "full").index)
    if purpose == "Full":
        scope = "full"
    child = purpose == "EpicChild"
    class_reasons = {kind: defaultdict(set) for kind in ("jvm", "android")}
    groups = set()
    for path, rule in rules.items():
        groups.update(rule.groups)
        for kind in class_reasons:
            for name in getattr(rule, kind):
                class_reasons[kind][PACKAGE + name].add(rule.reason)
    for group in groups:
        for kind, classes in zip(class_reasons, GROUP_TESTS[group]):
            for name in classes:
                class_reasons[kind][PACKAGE + name].add(GROUP_REASONS[group])
    if scope == "selected" or (child and (groups or any(rule.scope == "selected" for rule in rules.values()))):
        class_reasons["android"][PACKAGE + SMOKE].add("App changes require a gameplay smoke check.")
    jvm_classes = sorted(class_reasons["jvm"])
    android_classes = sorted(class_reasons["android"]) if scope != "full" or child else []
    flags = {flag for rule in rules.values() for flag in rule.flags}
    tool_suites = ["python", "pester"] if flags or purpose == "Full" else []
    required_stages = ["whitespace"]
    suggested_stages = []
    gaps = []
    stage_reasons = {"whitespace": STAGE_REASONS["whitespace"]}
    if child:
        suggested_stages.extend(tool_suites)
        if jvm_classes:
            suggested_stages.append("focused-jvm")
            stage_reasons["focused-jvm"] = "Run the mapped JVM classes relevant to the changed behavior."
        if android_classes:
            suggested_stages.append("focused-android")
            stage_reasons["focused-android"] = "Run the mapped instrumentation classes relevant to the changed behavior."
        if scope != "none":
            gaps.append("Focused suggestions leave the integrated full JVM, Android and quality gates pending.")
        gaps.extend(f"{path}: {rule.reason} Assess focused behavior and checks before integration."
                    for path, rule in rules.items() if rule.scope == "full")
    else:
        if scope != "none":
            required_stages.append("source-inventory")
        required_stages.extend(tool_suites)
        if scope != "none":
            required_stages.extend(("quality", "quality-reports", "sonar", "install-debug", "launcher-smoke", "android"))
            stage_reasons.update(STAGE_REASONS)
    flag_paths = [path for path, rule in rules.items() if rule.flags]
    tool_reason = ("Full verification requires both local tool suites." if purpose == "Full" else
                   "These inputs affect local tool contracts: " + ", ".join(flag_paths))
    stage_reasons.update({suite: tool_reason for suite in tool_suites})
    legacy = {"mode": scope, "jvm": ",".join(jvm_classes),
              "android": ",".join(android_classes) if scope == "selected" else ""}
    legacy.update({flag: str(flag in flags).lower() for flag in LEGACY_FLAGS})
    return {
        "schema": 1,
        "purpose": purpose,
        "paths": normalized,
        "merge_authorized": False,
        "android_scope": ("selected" if android_classes else "none") if child else scope,
        "android_classes": android_classes,
        "jvm_scope": ("selected" if jvm_classes else "none") if child else ("full" if scope != "none" else "none"),
        "jvm_classes": jvm_classes,
        "required_stages": required_stages,
        "suggested_stages": suggested_stages,
        "tool_suites": tool_suites,
        "reasons": {
            "scope": ("Full verification explicitly requested." if purpose == "Full" else
                      "Epic children receive focused suggestions and report deferred coverage." if child else
                      "The PR uses the broadest scope required by any changed path."),
            "paths": {path: {"scope": rule.scope, "reason": rule.reason, "groups": list(rule.groups),
                             "unmapped": rule.unmapped}
                      for path, rule in rules.items()},
            "stages": stage_reasons,
            "jvm_classes": {name: sorted(class_reasons["jvm"][name]) for name in jvm_classes},
            "android_classes": {name: sorted(class_reasons["android"][name]) for name in android_classes},
        },
        "gaps": gaps,
        "legacy_selection": legacy,
    }


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path.cwd())
    parser.add_argument("--purpose", choices=("PR", "Full", "EpicChild"), default="PR")
    source = parser.add_mutually_exclusive_group()
    source.add_argument("--base", help="Use the changed paths between this commit and --head.")
    source.add_argument("--path", action="append", help="Preview a changed path. May be repeated.")
    parser.add_argument("--head", default="HEAD")
    args = parser.parse_args()
    if not args.base and args.path is None and args.purpose != "Full":
        parser.error("--base or --path is required for PR and EpicChild plans")
    paths = args.path or []
    if args.base:
        try:
            paths = changed_paths(args.base, args.head, args.root)
        except (OSError, subprocess.CalledProcessError, ValueError):
            paths = ["unresolved-change-set"]
    print(json.dumps(build_plan(paths, args.purpose, args.root), sort_keys=True))


if __name__ == "__main__":
    main()
