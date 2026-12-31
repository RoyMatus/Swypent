# Swypent testing

Choose an explicit emulator serial and keep device evidence outside a worktree scheduled for removal. Use JDK 21 and the [host profile](publishing/EXECUTION-PROFILES.md).

| Behavior | Verification |
| --- | --- |
| Turns, wall/body/tail, fruit placement, full board and uninterrupted growth across former round boundaries | GameEngineTest |
| Tap, rejected/released/cancelled swipe, hold delay and tempo | GestureControllerTest and SnakeLifecycleTest |
| Save/restore, active time and result deduplication | SnakeLifecycleTest and StartingLevelTest |
| Seven-track cycles, single track, off and frozen gap | PlaylistClockTest |
| [Offline snake network](tools/chatter/README.md), read-only tool calls, voice selection, loss and record reactions, unchanged playfield | SnakeChatterTest, ChatterCorpusTest, SnakeChatterIntegrationTest, AndroidSnakeVoiceTest, ChatterLayoutTest. Check actual RU/EN speech by ear on a device with installed offline voices in airplane mode. |
| Launch, menu, play, back and Continue | SmokeTest and LaunchIntroTest |
| Theme surfaces, scale, background and vibration | JVM menu/geometry tests, StartingLevelTest, BackgroundStorageTest, VibrationSettingsTest and portrait acceptance |
| Licenses and system link sharing | LegalScreenTest and ShareDialogInteractionTest |
| Local build, analysis, selection, merge evidence and signing | [CI.md](publishing/CI.md) and Python/Pester tool suites |

Find the JVM packages and Android runner classes in the [test map](ARCHITECTURE.md#tests).

Focused development uses `tools/Verify-Tests.ps1 -Suite FocusedJvm -TestClass GameEngineTest` or `-Suite FocusedAndroid -TestClass SnakeLifecycleTest -Serial <emulator>`. Final PR verification uses Invoke-LocalChecks.ps1 with the exact PR head and current main base.

## TDD for behavior changes

For a reproducible engine, timing or storage regression, record a failing case against unfixed behavior, then run that test and its affected neighbors after the fix. For a first port, state any gap in test-first history and retain the result of the deterministic scenarios. A build or environment failure is tracked separately.

## Required release scenarios

- Build the signed APK and AAB and verify package, signature, version, checksums and manifest using local release tools.
- Install on an explicit clean emulator. Check offline start, intro, menu, settings, gestures, losing, pausing and restoring. Check one small portrait size, a light and a dark theme, increased font scale and insets.
- Check normal and held movement on the physical reference device, including a high starting level.
- Before a later update, test signed replacement of the previous release and retained data. After publication, validate the public artifacts and metadata using Verify-PublishedRelease.ps1 and exercise the applicable distribution channel.
