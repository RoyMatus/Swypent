# Epic #23 development review

The seven gameplay polish tickets merged in the requested order. Rendering follows the committed grid, ordinary taps are silent, real collision and fruit events have distinct sounds, and the snake uses the published v3 scale textures. Blinks and fork flicks share the existing active-play time. Segment fireworks use the existing contact and result route.

## Local verification

| Issue | PR | Tested head | JVM passed | Android passed | Android stage |
| --- | --- | --- | ---: | ---: | ---: |
| #16 | [#24](https://github.com/RoyMatus/Swypent/pull/24) | `58779b4` | 75 | 56 | 336 s |
| #17 | [#25](https://github.com/RoyMatus/Swypent/pull/25) | `4eec2bf` | 75 | 57 | 332 s |
| #18 | [#26](https://github.com/RoyMatus/Swypent/pull/26) | `342b006` | 75 | 62 | 338 s |
| #20 | [#27](https://github.com/RoyMatus/Swypent/pull/27) | `d7c6d96` | 75 | 62 | 323 s |
| #21 | [#28](https://github.com/RoyMatus/Swypent/pull/28) | `b575b6f` | 75 | 64 | 316 s |
| #22 | [#29](https://github.com/RoyMatus/Swypent/pull/29) | `8c2a209` | 76 | 64 | 348 s |
| #19 | [#30](https://github.com/RoyMatus/Swypent/pull/30) | `42efd60` | 77 | 64 | 347 s |

Every gate passed debug builds, lint, detekt, JaCoCo, Sonar Quality Gate and launcher smoke. All seven Android runs used the same portrait API 35 emulator. Counts are per run. Android stage durations include harness overhead. Active work and waiting time were not instrumented.

The motion fixture reproduced the original interpolation trajectory. The first #16 full instrumentation run found a Continue smoke failure. Moving redraw invalidation to Android display frames resolved it in the focused check and the repeated exact-head gate. The supplied #17 test observed a feedback call before the silent-tap change, then zero calls with the same movement and score assertions. #18 reproduced missing collision and terminal-fruit cues and verified all 24 shipped WAVs.

For #20, the 480 v3 tile alpha masks matched the prior atlases. The emulator captured a restored long snake in each of the 12 themes. The #21 and #22 packets passed decoded-pixel and timing checks. Combined gameplay recordings showed the blink and tongue together; those recordings cover selected headings and palettes. For #19, the atlas passed all 64 decoded frame checks. Wall and self-hit recordings showed contact, segment emission and the result screen. The first Full gate timed out connecting to a Gradle JVM test executor. The resumed gate reused passing Python and Pester stages and completed all remaining checks on the same head.

The squash-merged gameplay main commit is the same tree as the Full-gated #19 PR. The repository promotion tool validated the report hashes and ran fresh main Sonar analysis. Existing JVM, Android and tool results were reused from the identical tree.

## Signed APK and Pixel 7

The verified gameplay commit is f7d62eb4f5f9f2b2f0bea79e03a3048dfd4e3364. The repository's signed local verification passed certificate and artifact checks, release lint, and a signed emulator smoke covering the menu, settings, new game, pause and Continue.

The APK for ru.itoltec.swypent 1.0.0 (versionCode 1) updated the existing installation on a physical Google Pixel 7 running API 37. The installed APK matched SHA-256 61f952b427dbb24e35d62360be17a007c40be217a7cb7a476612c55d0d10ef08. The first-install timestamp remained unchanged, and the main menu opened with Continue available. The phone check covered the installed artifact, update compatibility and launch. The emulator handled the gameplay and regression checks. Handset loudness was not measured.

The build and device checks were local. No release was published.
