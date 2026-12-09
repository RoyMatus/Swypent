"""Choose CI checks from changed paths; unknown build inputs get full regression."""

import argparse
import os
import subprocess
from pathlib import Path


PACKAGE = "ru.itoltec.swypent."
SMOKE = "SmokeTest"

# Local-only launchers and diagnostics do not execute in required app CI.
# Their command selection/report/failure behavior is covered by tools/tests.
LOCAL_VERIFICATION_TOOLS = {
    "tools/Verify-Tests.ps1", "tools/Verification.psm1",
    "tools/Get-ExecutionProfile.ps1", "tools/ExecutionProfile.psm1",
    "tools/Invoke-RemoteChecks.ps1",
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
    "board/DigitalScore.kt": ("visual",),
    "menu/GameArt.kt": ("visual", "collision"),
    "board/CollisionImpactPose.kt": ("collision",),
    "board/ImpactAtlases.kt": ("collision",),
    "screens/menu/GameBrand.kt": ("visual",),
    "menu/motion/MenuSkyMotion.kt": ("visual",),
    "screens/records/PixelFruit.kt": ("visual",),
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
    "MainActivity.kt",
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
    "screens/records/RecordArtwork.kt",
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

GROUP_TESTS = {
    "engine": (('game.GameEngineTest',), ('SnakeLifecycleTest', 'StartingLevelTest')),
    "collision": (('board.CollisionImpactPoseTest',), ('CollisionLifecycleTest', 'ImpactArtworkTest')),
    "input": (('game.control.GestureControllerTest',), ('SnakeLifecycleTest',)),
    "music": (('audio.PlaylistClockTest',), ('MenuPreparationTest', 'MusicIntegrationTest')),
    "results": (('board.FruitQuantityLabelTest', 'screens.records.VictoryMotionTest'), ('SnakeLifecycleTest', 'RecordScreensTest', 'NewRecordImeTest', 'ResultsScreenTest')),
    "visual": (('board.FruitQuantityLabelTest', 'menu.motion.MenuSkyMotionTest', 'menu.MenuSkinTest'), ('SmokeTest', 'LaunchIntroTest')),
    "settings": (('appearance.PaletteCycleTest', 'audio.PlaylistClockTest'), ('StartingLevelTest', 'VibrationSettingsTest')),
    "lifecycle": (('game.control.GestureControllerTest',), ('SnakeLifecycleTest', 'StartingLevelTest')),
    "feedback": (('audio.ThemeSoundGainTest',), ('SnakeLifecycleTest', 'MusicIntegrationTest')),
    "navigation": (('menu.MenuPresentationTest',), ('SmokeTest', 'LaunchIntroTest')),
    "intro": (('menu.motion.LaunchIntroMotionTest',), ('LaunchIntroTest',)),
    "legal": ((), ('LegalScreenTest', 'ShareDialogInteractionTest', 'ContactsShareLinksTest')),
    "updates": (('updates.UpdateCheckPolicyTest', 'updates.UpdateDownloadTest'), ('UpdatePersistenceTest',)),
}


def changed_paths(base: str, head: str) -> list[str]:
    subprocess.run(["git", "cat-file", "-e", f"{base}^{{commit}}"], check=True, capture_output=True)
    result = subprocess.run(
        ["git", "diff", "--name-only", "-z", "--no-renames", base, head],
        check=True, capture_output=True,
    )
    paths = [os.fsdecode(path) for path in result.stdout.split(b"\0") if path]
    if not paths:
        raise ValueError("No changed paths could be determined")
    return paths


def select(paths: list[str]) -> dict[str, str]:
    jvm: set[str] = set()
    android: set[str] = set()
    app = False
    full = False
    github_scripts = False
    release_scripts = False
    ci_scripts = False
    windows_release_tools = False
    for raw_path in paths:
        path = raw_path.replace("\\", "/")
        name = Path(path).name
        if path == "AGENTS.md" or path.startswith((".agents/", ".codex/")) or (
            path.endswith(".md") and not path.startswith("app/")
        ):
            continue
        if path.startswith(("tools/release/", "tools/tests/", "tools/ci/", ".github/workflows/")) or path == "unresolved-change-set":
            windows_release_tools = True
        if path.startswith("tools/"):
            if path.startswith("tools/ci/"):
                ci_scripts = True
                full = True
                continue
            if path in LOCAL_VERIFICATION_TOOLS or path in {"tools/GitHub-Api.psm1", "tools/Update-Issue.ps1", "tools/Manage-PullRequest.ps1", "tools/Sync-IssueProject.ps1"} or path.startswith("tools/tests/"):
                github_scripts = True
                if path == "tools/Invoke-RemoteChecks.ps1":
                    ci_scripts = True  # Dispatch contract tests; no Android app input changed.
                continue
            if path.startswith("tools/release/"):
                release_scripts = True
                github_scripts = True
                continue
            full = True
            continue
        if path.startswith(".github/workflows/"):
            ci_scripts = True
            full = True
            continue
        if path.startswith("app/src/test/java/ru/itoltec/swypent/") and name.endswith(".kt"):
            app = True
            test = path.removeprefix("app/src/test/java/ru/itoltec/swypent/")
            if not name.endswith("Test.kt") or not Path(path).is_file():
                full = True
            else:
                jvm.add(test.removesuffix(".kt").replace("/", "."))
            continue
        if path.startswith("app/src/androidTest/java/ru/itoltec/swypent/") and name.endswith(".kt"):
            app = True
            test = path.removeprefix("app/src/androidTest/java/ru/itoltec/swypent/")
            if "/" in test or not Path(path).is_file() or name == "IsolatedStorageRule.kt":
                full = True
            elif name != "EnergyScenarioTest.kt":
                android.add(name.removesuffix(".kt"))
            else:
                # Opt-in measurement is not a release correctness test.
                pass
            continue
        if path.startswith("app/src/main/java/ru/itoltec/swypent/") and name.endswith(".kt"):
            app = True
            source = path.removeprefix("app/src/main/java/ru/itoltec/swypent/")
            if source in FULL_SOURCES or source not in SOURCE_GROUPS:
                full = True
            else:
                for group in SOURCE_GROUPS[source]:
                    unit, device = GROUP_TESTS[group]
                    jvm.update(unit)
                    android.update(device)
            continue
        if path.startswith("app/src/main/res/raw/"):
            app = True
            group = "visual" if name == "menu_sky_registration.json" else "music" if name.endswith(".ogg") else "feedback"
            unit, device = GROUP_TESTS[group]
            jvm.update(unit)
            android.update(device)
            continue
        if (path == "app/src/main/assets/swypent_impact/atlases.json" or
                path.startswith("app/src/main/res/drawable-nodpi/impact_") and name.endswith(".webp")):
            app = True
            unit, device = GROUP_TESTS["collision"]
            jvm.update(unit)
            android.update(device)
            continue
        if path.startswith("app/src/main/res/drawable"):
            app = True
            for group in ("visual", "intro"):
                unit, device = GROUP_TESTS[group]
                jvm.update(unit)
                android.update(device)
            continue
        if path.startswith("app/src/main/assets/"):
            app = True
            for group in (("legal",) if "privacy" in name or "license" in path or "legal" in name else ("music",) if "music" in name else ("visual",)):
                unit, device = GROUP_TESTS[group]
                jvm.update(unit)
                android.update(device)
            continue
        # Manifest, Gradle, CI workflow, certificates and unknown inputs can
        # affect the whole app or the validity of the release pipeline.
        full = True
    if full:
        mode = "full"
        # Full mode runs unfiltered instrumentation. Do not expose accumulated
        # selected classes as a filter in its environment or release evidence.
        android.clear()
    elif app:
        mode = "selected"
        android.add(SMOKE)
    else:
        mode = "none"
    return {
        "mode": mode,
        "jvm": ",".join(PACKAGE + item for item in sorted(jvm)),
        "android": ",".join(PACKAGE + item for item in sorted(android)),
        "github_scripts": str(github_scripts).lower(),
        "release_scripts": str(release_scripts).lower(),
        "ci_scripts": str(ci_scripts).lower(),
        "windows_release_tools": str(windows_release_tools).lower(),
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", required=True)
    parser.add_argument("--head", default="HEAD")
    parser.add_argument("--output", required=True)
    args = parser.parse_args()
    try:
        result = select(changed_paths(args.base, args.head))
    except (OSError, subprocess.CalledProcessError, ValueError):
        result = select(["unresolved-change-set"])
    with open(args.output, "a", encoding="utf-8") as output:
        for key, value in result.items():
            output.write(f"{key}={value}\n")
    print(result)


if __name__ == "__main__":
    main()
