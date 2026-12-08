# Epic #71 development review

[Epic #71](https://github.com/RoyMatus/Swypent/issues/71) combines a continuous Marathon run, control changes, and theme-specific game art. The changes replay saved games from earlier builds and preserve the existing 12 × 20 field, score calculation, theme backgrounds, and app identity.

## Merged changes and local checks

| Issue | Pull request | Passing evidence |
| --- | --- | --- |
| #64 | [#72](https://github.com/RoyMatus/Swypent/pull/72) | 90 JVM, 88 API 35. An old save at the round boundary resumes the same run. A loss only opens the new-record screen on a strict improvement, and full-board victory has its own outcome. |
| #62 | [#73](https://github.com/RoyMatus/Swypent/pull/73) | 90 JVM, 88 API 35. The head keeps the original horizontal size in all four directions. |
| #67 | [#74](https://github.com/RoyMatus/Swypent/pull/74) | 90 JVM, 16 selected API 35. All 12 approved wordmark PNGs match their staged hashes and were inspected in the running menu. [Source assets](https://github.com/RoyMatus/Swypent/commit/37068d3081a1f865f804f70eefecd96c5a702e43). |
| #63 | [#76](https://github.com/RoyMatus/Swypent/pull/76) | 92 JVM, 88 API 35. Continuing a swipe changes the former 346/310/175 ms accelerated intervals to 115/103/58 ms at the same levels. Base speed and stationary hold remain the same. |
| #68 | [#77](https://github.com/RoyMatus/Swypent/pull/77) | 92 JVM, 88 API 35. The score uses the existing seven-segment font and fits the available width. Fruit counting continues in the underlying game. |
| #66 | [#80](https://github.com/RoyMatus/Swypent/pull/80) | 136 Python, 183 Pester (2 skipped), 92 JVM, 94 API 35. Verified 134 pack checksums and 24 themed renderings. Both record screens render live controls and numbers, including the saved pre-run best. [Source assets](https://github.com/RoyMatus/Swypent/commit/a21a41a9cd63d140e70bc1cf35dda2147edb8816). |
| #70 | [#81](https://github.com/RoyMatus/Swypent/pull/81) | 95 JVM, 96 API 35. The tongue cue plays for a fruit two cells ahead in the committed direction when the intervening cell is empty. Android cases cover ordinary play, the 58 ms continued swipe, and turning away. |
| #69 | [#82](https://github.com/RoyMatus/Swypent/pull/82) | 99 JVM, 96 API 35. One highlight follows the body through bends. The original batched and per-tile paths match within the existing RGB tolerance under active and reduced-motion lighting. |

These are per-PR counts, with overlap. Every row passed the local SonarQube Quality Gate and the repository's exact-head/current-base merge check.

## Rework and check costs

- The menu smoke test exposed an emulator focus and frame-scheduling race. The revised test waits for focus, uses the existing UI semantics to invoke the same actions, drives Compose frames, and asserts both model state and the visible board. The 12 runtime wordmarks were reviewed separately.
- Several instrumented runs hit emulator timeouts during PixelCopy or Activity teardown. On #68 the host was fully loaded. After the other work stopped, the existing API 35 AVD was restarted and its original animation settings restored. On #66 a separate restart resolved the Activity teardown failure. The passing runs exercised all required device stages for their exact heads.
- On #82, detekt required a simpler renderer entry point. The full instrumented run then exposed a smoke test that expected the paused menu after one Compose frame. The test now verifies the paused model state and waits for each screen to be placed. The retry passed with all assertions.
- Successful instrumentation took 308 s for #72, 479 s for #73, 82 s for the selected suite in #74, 352 s for #76, 286 s for #77, 320 s for #80, 568 s for #81, and 481 s for #82. Gate evidence identifies cached local stages. These durations reflect the individual runs and their host conditions.

## Physical lighting comparison

The APK already installed on the Pixel 7 matched the retained signed build of [PR #65](https://github.com/RoyMatus/Swypent/pull/65) by SHA-256. The fixture used that renderer and the #69 renderer with the same Dracula theme, texture seed, 160-segment closed route, local ahead-of-time compilation and 58 ms movement interval. On the baseline alone, the fixture set the existing held interval to 58 ms so it used the candidate's cadence. This did not change the renderer. The four order-matched runs used no screen recording.

| Run | Frames | p95 frame time | p99 frame time | At or beyond Android's deadline |
| --- | ---: | ---: | ---: | ---: |
| Previous 1 | 642 | 15.558 ms | 17.728 ms | 17 |
| New 1 | 639 | 15.629 ms | 16.899 ms | 11 |
| New 2 | 639 | 15.458 ms | 17.200 ms | 10 |
| Previous 2 | 641 | 16.285 ms | 19.160 ms | 24 |

Across each pair, the deadline-miss rates were 3.20% and 1.64%. Thermal status was 0 throughout. The p95 intended-vsync spacing remained around 22.24 ms. The CSV logger omitted one delimiter between the drop count and draw duration. Every affected row had an unambiguous leading zero for the drop count. The local archive retains the raw rows and the delimiter recovery, with no samples discarded.

The separate visual pass checked Dracula, GitHub Light, Gruvbox, and SynthWave '84 at ordinary playback, including six- and 160-segment snakes and 90° turns. All 12 candidate themes were viewed. The same bend can contain a continuous highlight while an adjacent coil remains at base brightness. The source refactor following the performance runs left the lighting calculations and rendering path unchanged.

## Integrated release checks

[PR #83](https://github.com/RoyMatus/Swypent/pull/83) prepared version 1.1.0, updated the privacy disclosures, and packaged the existing update SDK's required MIT notice. A known emulator Activity teardown failure in the first PR attempt passed after an AVD restart. The exact-head gate passed 99 JVM and 96 API 35 tests.

The single integrated Full run passed on [9d47a0bce00ca06bac92c7d9f71f57a57c202cb2](https://github.com/RoyMatus/Swypent/commit/9d47a0bce00ca06bac92c7d9f71f57a57c202cb2): 136 Python, 183 passing Pester and 2 skipped, 99 JVM, and 96 API 35 tests. Debug build, lint, detekt, JaCoCo output validation, and SonarQube Quality Gate passed. The Python and Pester stages took 57 and 50 seconds respectively. Sonar took 168 seconds and the Android stage took 393 seconds.

An isolated suite on Pixel 7 passed 11 Android tests covering normal movement, stationary hold and continued swipe, the tongue cue at the boosted interval, and wall and body collisions. Its hardware snapshots showed the tongue during the 480 ms ordinary step and 58 ms boosted step. The tongue was absent with an adjacent fruit.

The exact signed APK/AAB run passed release lint, both pinned certificate checks and signed emulator smoke. Additional emulator checks exercised the clean offline launch, menu and saved game in a 360 dp portrait layout at 130% font scale using Classic and Solarized Light.

On Pixel 7, version 1.1.0 replaced the existing installation of 1.0.0 in place. The old menu had no active save when the control was created. The save reopened after a cold launch on 1.0.0 and continued on 1.1.0 with the same Dracula theme, score, body length and cherry location. The earlier capture session had disappeared by the time the installation was attempted, so a fresh control was verified on the old build immediately before replacement. The resumed game showed the centered score and finished normally. The installed APK matched the signed release hash and the original install timestamp was preserved.

GitHub published four assets for v1.1.0. Independent download verification confirmed the tag, metadata, size, checksums and APK certificate. The old app offered the new release and opened a browser intent to GitHub. The downloaded APK updated the emulator's 1.0.0 install, continued its save, and reported version 1.1.0 as current. [GitHub Release](https://github.com/RoyMatus/Swypent/releases/tag/v1.1.0), [release compliance review](release-v1.1.0-compliance.md).
