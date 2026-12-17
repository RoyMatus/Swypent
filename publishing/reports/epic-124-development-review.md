# Epic 124 development review

[Themed screens, language and score](https://github.com/RoyMatus/Swypent/issues/124) shipped in [1.4.0](https://github.com/RoyMatus/Swypent/releases/tag/v1.4.0) through [PR #125](https://github.com/RoyMatus/Swypent/pull/125). See the [release review](release-v1.4.0-compliance.md) for signing, platform scope and verification of public files.

## Decisions and interactions

The issues shared screen implementations. We integrated them in order on one branch with isolated child worktrees and one local Gradle and device queue. We saw no separate native blocking relationships. Each child closed after integration and scoped verification.

- [#108](https://github.com/RoyMatus/Swypent/issues/108#issuecomment-7799467631) extended the background layer behind both system bars while keeping controls inside safe bounds. The [comparison gallery](epic-124/README.md) shows four screens. Existing artwork files stayed unchanged.
- [#109](https://github.com/RoyMatus/Swypent/issues/109#issuecomment-7799734574) added a Russian default, an offline English interface and a saved one-tap language choice. We could not locate the referenced switch in Swypetris. The owner chose the lower right of the main menu, opposite the version. We checked 163 matching resource keys and formats. Previous stored names stay literal, including older placeholder strings. New unnamed entries display the current language's fallback.
- [#110](https://github.com/RoyMatus/Swypent/issues/110#issuecomment-7799919507) removed the mode label from the latest result card in both languages. Scoring, level grouping, record storage rules and card artwork remain intact.

## Focused evidence

These observations count executions. Some scenarios overlap or repeat against different builds. End-to-end effort and active phase times are unknown.

| Child | First observation and rework | Passing local checks |
| --- | --- | --- |
| #108 | The old game-over background covered y = 136 through 2183 on a 2400 px screen. An unresponsive emulator system UI invalidated early images. We restarted the isolated emulator and compared captures before export. | Seven pages across 12 themes. At 1080 × 2400 with normal text, gestures took 56.091 s and buttons 50.409 s. At 720 × 1280 with font scale 1.3, buttons took 33.308 s and gestures 37.305 s. Another 14 record, keyboard and result checks took 125.355 s. |
| #109 | The switch was absent before implementation. One of eight checks failed while returning from a reset dialog. The test now waits for focus and checks running game state. Analysis prompted smaller semantics and bounds helpers and an API guard around frame capture. | Nine Android checks in 92.808 s. A launcher journey in both directions with process restarts and English screens took 115.572 s. Lint and detekt took 84.363 s. |
| #110 | Both new tests detected the extra label at starting levels 1 and 4. | Seven result and history checks in 42.039 s, plus visual review of all 12 themes. |

The selector inventory detected two new files without a classification. Adding PageArtwork.kt and GameLanguage.kt to full coverage resolved it. All 34 focused selector checks then passed.

## Integration and delivery

The Windows Full gate started on [179073e](https://github.com/RoyMatus/Swypent/commit/179073e60c27466429b4c95377068d618361c9d4) against a7cdacb, on one API 35 emulator with four Gradle workers. Stage durations below are wall times from the runner. They exclude unmeasured queue and review time.

| Stage | Result | Seconds |
| --- | --- | ---: |
| Python | 156 passed | 54.178 |
| Pester | 321 passed, 2 platform exclusions for the Unix launcher and absence of Windows DPAPI | 93.543 |
| Android build, JVM and static checks | 108 JVM tests, nonempty JaCoCo, lint and detekt. Gradle executed 57 tasks and restored 30 from cache. | 144.101 |
| Quality report checks | Passed | 0.137 |
| PR Sonar | Passed before and after the renderer change | 102.350 and 91.368 |
| Android on SwiftShader | 116 passed, 1 failed, 0 skipped | 511.060 |
| Focused host GPU comparison | 1 passed | 21.762 |
| Android on NVIDIA host graphics | 117 passed, zero skipped or failed, XML time 715.583 s | 745.690 |
| Main promotion | Same tree f02db0d on e468d77. Fresh Sonar on main passed | 181.762 |
| Signed delivery | Release lint, app and upload signing and actual signed smoke passed. JVM task up to date. | 789.270 |

The Dracula comparison at −1 ms found ten pixels outside the three-level RGB tolerance. The lighting test and rendering path are unchanged since 1.3.2. The board diff only localized a fruit accessibility label. The same symptom occurred in [#111](epic-111-development-review.md). We kept the XML, logs and renderer identity, selected the host GPU on the same virtual device profile and ran the unchanged comparison in isolation. During the new emulator boot we dismissed a stalled messaging app prompt with Wait and removed the pre-existing version-code 3 Swypent package from that isolated instance. The original failure stays recorded. We did not change the tolerance or establish a cause for the SwiftShader difference.

Recovery verified the Python, Pester, quality and quality-report checkpoints and reused those four stages. Sonar, installation, launcher and the Android suite required fresh execution. Debug lint reported 433 warnings and no errors. Three plural suggestions cover fixed point and song counts and the collective noun “fruit”. Two suggestions concern pixel access in tests. Sonar reported binary font encoding warnings and excluded 12 build script warnings from its scope. The local lint report retains them. Gradle also flagged deprecated features.

The slowest measured instrumentation cases covered both collision effects across palettes (124.263 s), all theme menus and fixtures (57.431 s), two record screens across themes (49.735 s), and the edge checks (42.303 s). This run uses different rendering and test scope from earlier releases. No performance gain is inferred.

## Release acceptance

The [signed build](https://github.com/RoyMatus/Swypent/commit/e468d77dc1ed97a5fae15b2fe239c409e38f5608) passed the ordinary launcher journey offline, compact-screen checks and a signed upgrade from 1.3.2. The offline journey took 119.133 s. Preparing the older session took 94.776 s. After an incomplete accessibility export we preserved the screen and crash buffer, waited for the accessibility hierarchy and continued the same session in 67.512 s. The interrupted portion was not separately timed. An ADB stop command timed out during a display change. We stopped the app before resizing, waited for the launcher and checked the compact layout in 88.411 s and more themes in 43.902 s. One incomplete hierarchy export required another read.

Pixel 7 kept the previous records and original installation time. The launcher reported a cold start of 264 ms in one observation. We checked both navigation modes, normal and held movement, pause and Continue, and score placement after starts at 1 and 8. The first attempt to pause at 8 was late. The next one resumed successfully. No personal screenshots were published.

[GitHub v1.4.0](https://github.com/RoyMatus/Swypent/releases/tag/v1.4.0) was published at 09:45:15 UTC. The tag resolved to `e468d77dc1ed97a5fae15b2fe239c409e38f5608`. The release was stable and marked latest. Verify-PublishedRelease.ps1 downloaded all four assets without authentication and verified the tag, provenance, sizes, hashes, checksums, update metadata and APK certificate in 98.767 s. A separate API comparison matched all four digests. The public APK updated 1.3.2 in place on the emulator, retained the first-install timestamp and launched with 1.4.0 and the EN button. The first in-game check in 1.3.2 reported a temporary GitHub limit until 13:24 MSK. After that time a clean 1.3.2 launch automatically offered 1.4.0 with options to postpone or open the release page.
