# Swypent architecture

Swypent has one Android application module, `:app`. The table follows the folders under [the production source root](app/src/main/java/ru/itoltec/swypent). Each folder is the suffix of its Kotlin package after `ru.itoltec.swypent`.

| Folder | Where a change belongs |
| --- | --- |
| Root | `MainActivity` owns the Android lifecycle and Compose host. `AppNavigation` connects destinations and dialogs. `PostcardProvider` exposes the configured postcard cache URI. The launcher and provider names are Android manifest contracts. |
| `game/` | `GameRules` owns tuning. `GameEngine` owns cells, fruit placement, movement and collisions. `GameSession`, `GameResults` and `GameStorage` own saved formats, rankings and preference keys. |
| `game/control/` | `GestureController` interprets taps, turns and holds. `GameTimeline` computes movement deadlines, `GameTimer` schedules callbacks, and `CollisionTiming` supplies the shared audio and visual cue times. |
| `session/` | `GameViewModel` coordinates a running game, navigation state, clocks, feedback, preferences and restoration across Activity recreation. |
| `board/` | Playfield geometry, grid, digital score, fruit and snake artwork, motion sampling and impact rendering. `PlayfieldLayout` supplies the same geometry to gameplay and the background preview. |
| `appearance/` and `ui/theme/` | Palette IDs, block materials, mosaic shapes and the system animation setting live in `appearance`. The Material typography and app theme live in `ui/theme`. |
| `audio/` | Playlist selection, menu music, themed event samples and vibration playback. Add an event cue beside `GameFeedback` and its Android implementation. |
| `background/` | User photo import, storage, crop coordinates and the reusable image layer. Picker controls live with the settings screen. |
| `menu/` and `menu/motion/` | Menu skins, shared screen controls, scene drawing and decoration. Deterministic intro and scene timelines live in `menu/motion`. |
| `screens/menu/`, `screens/play/` | Start menu and intro, then gameplay input binding, score HUD and the on-screen face clock. |
| `screens/settings/`, `screens/info/` | Settings and their pickers, then help, contacts, sharing, privacy and licenses. |
| `screens/records/` | `RecordScreens` owns New Record name entry. `ResultsScreen` owns ordinary outcomes and history. Their artwork, cards and postcard rendering stay together. The saved result model belongs in `game`. |
| `updates/` | Store and GitHub update checks, validation, cooldowns and legacy download cleanup. |

Dependencies follow the user flow. The Activity and navigation choose screens. Screens read the session and bind user actions to it. The session calls the engine, timing, audio and storage owners and supplies committed motion and impact state to the board. The engine is independent of screens, rendering and audio. Rendering and sound both read collision timing from `game/control`. When two consumers need the same calculation, place it with the feature that owns the input or timing contract.

## Tests

[JVM tests](app/src/test/java/ru/itoltec/swypent) mirror the production feature packages. For example, movement rules live in `game/GameEngineTest`, and playlist timing lives in `audio/PlaylistClockTest`. Register a new production path and its affected suites in [the selector](tools/ci/select_checks.py). [TESTING.md](TESTING.md) covers focused commands and release scenarios.

[Android tests](app/src/androidTest/java/ru/itoltec/swypent) share the stable runner package `ru.itoltec.swypent`. Instrumentation filters use that package plus the class name. `IsolatedStorageRule` provides fixture preferences for tests that exercise the real Activity.

| Scenario | Instrumentation classes |
| --- | --- |
| Launch, menu and offline navigation | `SmokeTest`, `LaunchIntroTest` |
| Saved games, start level, turn timing and silent taps | `SnakeLifecycleTest`, `StartingLevelTest`, `ResponsiveTurnTest`, `SilentTapTest` |
| Playfield, custom backgrounds, theme and board fruit | `GameplayOverlayTest`, `BackgroundStorageTest`, `ThemeArtTest`, `BoardFruitArtTest` |
| Impact and terminal routing | `ImpactArtworkTest`, `CollisionLifecycleTest`, `CollisionFruitRoutingTest` |
| Snake face, lighting and armor | `SnakeFaceClockTest`, `SnakeLightingBatchTest`, `TurningArmorTest` |
| Menu audio, gameplay music and vibration | `MenuPreparationTest`, `MusicIntegrationTest`, `VibrationSettingsTest` |
| Record artwork, keyboard and ordinary results | `RecordScreensTest`, `NewRecordImeTest`, `ResultsScreenTest` |
| Licenses, sharing and update persistence | `LegalScreenTest`, `ShareDialogInteractionTest`, `UpdatePersistenceTest` |

The HUD geometry and score semantics are exercised by [GameplayOverlayTest](app/src/androidTest/java/ru/itoltec/swypent/GameplayOverlayTest.kt) and [BoardFruitArtTest](app/src/androidTest/java/ru/itoltec/swypent/BoardFruitArtTest.kt). Physical Pixel 7 appearance in light and dark themes, large font scale and actual TalkBack speech require the manual acceptance in [#68](https://github.com/RoyMatus/Swypent/issues/68).

## Packaged files and delivery

- [Android resources](app/src/main/res) follow Android resource type and qualifier conventions. Add unscaled game art to `drawable-nodpi`, fonts to `font`, audio and resource-addressed motion data to `raw`, and strings to `values`. Keep resource IDs and theme prefixes used by the loaders.
- [Assets](app/src/main/assets) use literal paths. Keep fruit, collision and record contracts with the corresponding `swypent_*` art bundles. Privacy, music sources and license notices have dedicated files. [Design sources](publishing/design) contain artwork references and provenance.
- The [module build](app/build.gradle.kts) owns packaging, dependencies and variants. [Tools](tools) contains local check and GitHub entry points. [tools/ci](tools/ci) owns selection and evidence validation, [tools/tests](tools/tests) owns PowerShell contract tests, and [tools/release](tools/release) owns signing and publication. Music generation has its own [source directory](tools/music).
- [AGENTS.md](AGENTS.md) links the owners of the development, verification and release procedures in [publishing](publishing). Completed epic and release evidence belongs in [publishing/reports](publishing/reports).
