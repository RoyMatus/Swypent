# Epic #102 development review

This release brings together eight issues in a single Android release candidate. Each issue used a dedicated worktree and branch. #97 started from the integrated geometry from #96. The ordinary Results implementation was rebased after #98, keeping record entry and the ordinary loss screen on separate navigation routes. #95 began from the seven integrated changes at 9f7542ae0a95e46f370c820f08fa649df2ae0e76.

## Implementation evidence

| Issue | What changed and how it was checked |
| --- | --- |
| [#90](https://github.com/RoyMatus/Swypent/issues/90) | Both hold modes share the current movement timer. Two baseline timing failures reproduced. The fix passed 33 focused JVM cases in 12.924 s. Synthetic intervals covered a crossover that the current Marathon tuning never reaches. |
| [#92](https://github.com/RoyMatus/Swypent/issues/92) | The approved ZIP and all 24 WAV files matched their hashes. All 12 palette mappings, 24 Android IDs and the packaged audio bytes were verified. The old gain failed the updated check. Five JVM tests and the debug build passed in 25 s. Sound design and subjective listening remained with the owner. |
| [#96](https://github.com/RoyMatus/Swypent/issues/96) | The actual grid, snake, food and gesture region moved below the unchanged score. Both baseline gap assertions failed. Seven Android cases passed in 20.767 s at Pixel 7 geometry and a compact 320 × 495 dp viewport with 2× text. At full size the grid top moved from y=135–136 to y=235–236, with the digit rows and board bottom preserved. [Before](epic-102/issue-96-playfield-before.png) · [After](epic-102/issue-96-playfield-after.png) |
| [#97](https://github.com/RoyMatus/Swypent/issues/97) | The original corner showed four missing horizontal fruit pixels and a misplaced bite target. Five Android cases covered edges, corners, collection and bite placement on two board sizes, including all 96 authored bite points. Fifteen focused JVM cases passed. |
| [#98](https://github.com/RoyMatus/Swypent/issues/98) | Both baseline IME cases failed. With artwork fixed, the compact viewport still exposed only three pixels of the focused field. After correcting foreground scrolling, eight Android cases passed with Gboard in 88.299 s. They covered all 12 themes, name editing, persistence across IME dismissal and a real Save touch. The final topic added only a comment and a line wrap after that run. |
| [#99](https://github.com/RoyMatus/Swypent/issues/99) | The Dracula menu WebP exactly matched the pinned 74,208-byte asset. AAPT2 resolved one drawable. At 1080 × 2400 actual menu swipes reached Dracula, switched to Nord, returned and restored the starting theme. The castle, wordmark, buttons and motion were visible. |
| [#100](https://github.com/RoyMatus/Swypent/issues/100) | The 80 referenced resources matched the pinned tree. A comparison of 12 Android captures with the design previews exposed a decorative line crossing metric labels. After fixing the inset, six focused Android scenarios passed in 41.508 s and 12 release-smoke parser tests passed. TalkBack touch exploration on the ordinary loss screen produced a visible focus outline on the game-over heading. |
| [#95](https://github.com/RoyMatus/Swypent/issues/95) | Reorganized the source into 17 acyclic packages. The launcher, postcard provider, test runner, storage contracts and all 111 Android test method identities remained intact. The exact child commit built both APKs, passed detekt and 13 JVM cases in 10 s. Tool tests passed 69 Python cases in 12.532 s and 18 Windows Pester cases in 4.037 s, with one Unix-only skip. |

## Combined verification

The first candidate stopped in Python tool tests before Android regression began. Three mock environments restored the entire native Windows process environment and lost empty Git configuration values for later child processes. Scoping those mocks to the code under test preserved native Git configuration. All 140 Python checks passed on the corrected candidate.

The final PR head was `8f116267bcc3ee3c03754c632a6db968e23b4b9f`, compared with main `9acb4ac8b550896c6f8c0a90e784fe06fd46acf8`. Python checks took 27.23 s. PowerShell checks took 61.82 s with 183 passed and two allowed platform skips. The Gradle quality stage took 118.84 s, with 57 tasks executed and 30 from cache. The verified reports included 108 JVM cases, JaCoCo, lint and detekt. PR Sonar took 98.05 s including local analysis and server confirmation. [PR Quality Gate](https://sonarcloud.io/dashboard?id=RoyMatus_Swypent&pullRequest=103)

After the launcher smoke, the complete Android suite ran once on the final tree. All 111 Android cases passed with zero skips, failures or errors. The test XML reports 711.716 s, while the enclosing Android stage took 727.61 s.

## Signed build and runtime

The merge commit was `6d3a6da19380fffd82517a49c992623672cb5af9`. Its Git tree matched the PR head. A fresh main analysis passed in 111.94 s. The exact-main release gate took 258.49 s and verified the app-signed APK and upload-signed AAB. Signed emulator smoke reached the menu, settings, new game, pause, Continue and an ordinary game-over score. Additional offline checks covered a clean cold start through the intro, 360 × 640 dp portrait at 1.3× font scale, GitHub Light and Dracula, visible system bar insets, an upward turn, pause and Continue. The emulator's display, animation and connectivity settings were restored.

On Pixel 7 the upgrade retained the prior session, the Monokai theme, Marathon history and the original install timestamp. Continue opened the live board with 8,800 points. A new level-2 game collected a fruit and reached New Record with 800 points. On-screen Russian Gboard keys entered a test name. The score and name survived dismissal and reopening. Save opened the ordinary results screen, and Quick Start history contained the new entry. Menu swipes reached Dracula and Nord and returned to the original Monokai theme.

A distinct zero-point loss on the phone opened ordinary results directly. At start level 8, a recording captured normal movement, stationary hold, continued swipe and release. In comparable 0.20 s windows the head covered approximately 0.7 cells at normal speed, 2.7 during stationary hold, 0.4 after release, 2.6 during the continued swipe and 0.6 after release. These observations describe what was rendered on the phone. The JVM suite covers exact movement timing. The original theme and configured start level were restored.

The signed archive inspection verified both signers, all 24 approved sound samples, Dracula's castle and the 80 results resources. The original sound ZIP had no remaining branch ancestor when checked. Three archive tags now preserve the exact originals for [sound](https://github.com/RoyMatus/Swypent/tree/archive/themed-sfx-24-v1), [Dracula's castle](https://github.com/RoyMatus/Swypent/tree/archive/dracula-start-castle-art-v1) and [game-over results](https://github.com/RoyMatus/Swypent/tree/archive/game-over-results-art-v1). See [archive verification](epic-111-development-review.md#archive-verification).

## Delivery

[GitHub Release v1.3.0](https://github.com/RoyMatus/Swypent/releases/tag/v1.3.0) contains the APK and three metadata files. The independently downloaded 98,582,216-byte APK and the APK installed on the Pixel 7 both have SHA-256 `9017c24f7c2b101abd5dfa344226d75fe99fe3d3c8e637bc2cb775e18efa3f7f`. The two signing roles, complete source and archive findings, policy review and public verification are in the [release compliance report](release-v1.3.0-compliance.md).

After public verification, all eight child worktrees and their local and remote topic branches were removed. The local archive retains the exact signed release, complete PR/main evidence and independently downloaded public files. [Epic #102](https://github.com/RoyMatus/Swypent/issues/102) tracks final cleanup and local-main verification.

The previous release exercised the live update channel after GitHub's stated retry period. It offered 1.3.0 and opened that version's release page in Chrome. The archived public download updated the old installation in place through ADB. Continue resumed its saved game with the same first-install timestamp. Subjective listening was outside the sound integration checks.
