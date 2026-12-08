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
    "GameEngine.kt": ("engine", "collision"),
    "GameRules.kt": ("engine",),
    "GestureController.kt": ("input",),
    "GameMusic.kt": ("music",),
    "MusicSelection.kt": ("music",),
    "PlaylistClock.kt": ("music",),
    "MenuTheme.kt": ("music",),
    "MusicPicker.kt": ("music",),
    "GameResults.kt": ("results",),
    "ResultsScreen.kt": ("results",),
    "RecordScreens.kt": ("results",),
    "RecordScreenLayout.kt": ("results",),
    "RecordScreenTheme.kt": ("results",),
    "VictoryMotion.kt": ("results",),
    "VictoryScreen.kt": ("results",),
    "FruitQuantityLabel.kt": ("visual",),
    "DigitalScore.kt": ("visual",),
    "GameArt.kt": ("visual", "collision"),
    "CollisionImpactPose.kt": ("collision",),
    "ImpactAtlases.kt": ("collision",),
    "GameBrand.kt": ("visual",),
    "MenuSkyMotion.kt": ("visual",),
    "PixelFruit.kt": ("visual",),
    "ScreenDecor.kt": ("visual",),
    "MenuMosaicShapeBackdrop.kt": ("visual",),
    "MosaicShape.kt": ("visual",),
    "ui/theme/Color.kt": ("visual",),
    "ui/theme/Theme.kt": ("visual",),
    "ui/theme/Type.kt": ("visual",),
    "Difficulty.kt": ("settings",),
    "GamePalette.kt": ("settings",),
    "SettingsScreen.kt": ("settings",),
    "GameTimer.kt": ("lifecycle", "collision"),
    "GameStorage.kt": ("lifecycle",),
    "AndroidGameFeedback.kt": ("feedback",),
    "GameFeedback.kt": ("feedback",),
    "HapticPulse.kt": ("feedback",),
    "ActionStyle.kt": ("navigation",),
    "AppActionButton.kt": ("navigation",),
    "HelpScreen.kt": ("navigation",),
    "LaunchIntro.kt": ("intro",),
    "LaunchIntroMotion.kt": ("intro",),
    "DeveloperContact.kt": ("legal",),
    "ContactsScreen.kt": ("legal",),
    "LegalScreen.kt": ("legal",),
    "PrivacyScreen.kt": ("legal",),
    "ShareAppDialog.kt": ("legal",),
    "AppUpdates.kt": ("updates",),
    "UpdateCheckPolicy.kt": ("updates",),
}

# Shared rendering, state and navigation changes require full regression.
FULL_SOURCES = {
    "AbsolutePostcard.kt",
    "AppNavigation.kt",
    "BackgroundCrop.kt",
    "BackgroundPicker.kt",
    "BackgroundStore.kt",
    "BlockAppearance.kt",
    "BlockMaterial.kt",
    "BoardFruitArt.kt",
    "CollisionPopPlayback.kt",
    "CommittedSnakeMotion.kt",
    "CustomBackground.kt",
    "GameBoard.kt",
    "GameContent.kt",
    "GameSession.kt",
    "GameTimeline.kt",
    "GameViewModel.kt",
    "LegacyUpdateCleanup.kt",
    "MainActivity.kt",
    "MainMenu.kt",
    "MenuAction.kt",
    "MenuControls.kt",
    "MenuControlState.kt",
    "MenuDialogs.kt",
    "MenuMotion.kt",
    "MenuProgress.kt",
    "MenuScene.kt",
    "MenuSkin.kt",
    "MenuSurfaces.kt",
    "MenuToggleControls.kt",
    "MenuUiButtons.kt",
    "MenuVectorDrawable.kt",
    "RecordArtwork.kt",
    "RecordHistoryCard.kt",
    "RecordShareAction.kt",
    "SegmentFireworks.kt",
    "SegmentPopWaveform.kt",
    "SnakeArmorOrder.kt",
    "SnakeArmorLightingRenderer.kt",
    "SnakeLightingBatch.kt",
    "SnakeScaleLighting.kt",
    "SnakeArtwork.kt",
    "SnakeBlinkArt.kt",
    "SnakeTongueArt.kt",
    "ThemeSounds.kt",
    "UpdateApk.kt",
    "UpdateDownload.kt",
    "UpdateFailure.kt",
    "VictoryArtwork.kt",
    "VictoryFireworks.kt",
    "VictoryLayout.kt",
    "WidePalettePicker.kt",
}

GROUP_TESTS = {
    "engine": (('GameEngineTest',), ('SnakeLifecycleTest', 'StartingLevelTest')),
    "collision": (('CollisionImpactPoseTest',), ('CollisionLifecycleTest', 'ImpactArtworkTest')),
    "input": (('GestureControllerTest',), ('SnakeLifecycleTest',)),
    "music": (('PlaylistClockTest',), ('MenuPreparationTest', 'MusicIntegrationTest')),
    "results": (('FruitQuantityLabelTest', 'VictoryMotionTest'), ('SnakeLifecycleTest', 'RecordScreensTest')),
    "visual": (('FruitQuantityLabelTest', 'MenuSkyMotionTest', 'MenuSkinTest'), ('SmokeTest', 'LaunchIntroTest')),
    "settings": (('PaletteCycleTest', 'PlaylistClockTest'), ('StartingLevelTest', 'VibrationSettingsTest')),
    "lifecycle": (('GestureControllerTest',), ('SnakeLifecycleTest', 'StartingLevelTest')),
    "feedback": (('ThemeSoundGainTest',), ('SnakeLifecycleTest', 'MusicIntegrationTest')),
    "navigation": (('MenuPresentationTest',), ('SmokeTest', 'LaunchIntroTest')),
    "intro": (('LaunchIntroMotionTest',), ('LaunchIntroTest',)),
    "legal": ((), ('LegalScreenTest', 'ShareDialogInteractionTest')),
    "updates": (('UpdateCheckPolicyTest', 'UpdateDownloadTest'), ('UpdatePersistenceTest',)),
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
            if "/" in test or not Path(path).is_file():
                full = True
            else:
                jvm.add(name.removesuffix(".kt"))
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
