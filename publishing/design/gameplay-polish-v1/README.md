# Swypent gameplay polish · integration handoff

Prepared for the seven existing open issues. This branch carries the exact design and integration handoff only; no Android application files were changed on main. The packages are not an APK or a release. Implementation and portrait-device acceptance are still open.

| Queue | Issue | Download | Notes |
| ---: | --- | --- | --- |
| 1 | [#16: smooth movement](https://github.com/RoyMatus/Swypent/issues/16) | [ZIP](swypent-16-smooth-movement-v1.zip) | [Integration](issue-16-movement.md), [motion reference](movement-preview.webp) |
| 2 | [#17: silent taps](https://github.com/RoyMatus/Swypent/issues/17) | [ZIP](swypent-17-silent-taps-v1.zip) | [Integration](issue-17-taps.md); no artwork or sound asset needed |
| 3 | [#18: event sounds](https://github.com/RoyMatus/Swypent/issues/18) | [ZIP](swypent-18-event-sounds-v1.zip) | [Integration](issue-18-sounds.md), [listen](event-sounds-preview.wav) |
| 4 | [#20: ten themed scale textures, stable random placement](https://github.com/RoyMatus/Swypent/issues/20) | [ZIP](swypent-20-themed-armor-v3.zip) | [Integration](issue-20-integration-v3.md), [12 themes](issue-20-all-themes-v3.jpg), [detail comparison](issue-20-comparison-v3.jpg) |
| 5 | [#21: blink](https://github.com/RoyMatus/Swypent/issues/21) | [ZIP](swypent-21-blink.zip) | [Integration](issue-21-integration.md), [12 themes](issue-21-all-themes.jpg), [motion](issue-21-animation.webp) |
| 6 | [#22: forked tongue](https://github.com/RoyMatus/Swypent/issues/22) | [ZIP](swypent-22-tongue.zip) | [Integration](issue-22-integration.md), [12 themes](issue-22-all-themes.jpg), [motion](issue-22-animation.webp) |
| 7 | [#19: segment fireworks](https://github.com/RoyMatus/Swypent/issues/19) | [ZIP](swypent-segment-fireworks-v1.zip) | [Integration](issue-19-fireworks.md), [ordered wiring patch](game-board-after-epic-prefix.patch), [preview](wall-self.mp4) |

For #20 use the v3 package above: ten visibly different texture designs in the palette and material of each of the 12 existing themes, in a stable pseudo-random order. The previous [v2 ZIP](https://github.com/RoyMatus/Swypent/raw/effaa876f1a56b6379fdb20514fda22a8c731b7f/publishing/design/gameplay-polish-v1/swypent-20-themed-armor-v2.zip) and its [guide](https://github.com/RoyMatus/Swypent/blob/effaa876f1a56b6379fdb20514fda22a8c731b7f/publishing/design/gameplay-polish-v1/issue-20-integration-v2.md) are preserved for rollback, not normal installation. See the v3 guide for safe rollback of both the assets and selector. Other issue packages are not replaced.

Use the [SHA-256 inventory](SHA256SUMS.txt). Extract each ZIP outside the repository. Copy only its identified drop-in files and use its integration patch, not the reference media or verification scripts in runtime resources. Follow the individual tickets and existing local gates. For #21 and #22 use the supplied after-#16 patches. For #19, in this queue, use the separate ordered wiring patch **instead of** the base GameBoard patch inside the ZIP. Both alternatives use the same finished runtime artwork and helper.

The original patch sequence was checked on a fresh isolated fixture against the inspected Swypent main `f3ad13be931ddf0b5c6e58fa644d052eed01ca9d`. The #20 v3 package extends the runtime atlas and updates the slot selector while preserving resource paths and tile geometry. Use v3’s own readiness checks and the ordered patch guidance for later tickets. It is not evidence that the Android application has been built, run, merged or released with these changes.
