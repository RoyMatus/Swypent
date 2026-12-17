# Themed screen edges for [#108](https://github.com/RoyMatus/Swypent/issues/108)

These full-window screenshots show the Classic theme on the API 35 emulator at 1080 × 2400 with gesture navigation. The same test drove the [original app](https://github.com/RoyMatus/Swypent/commit/a7cdacb75f9047b1b7c3d7b212e6699bb202957f) and [the background change](https://github.com/RoyMatus/Swypent/commit/fae01acd275f3a219cca8bc2a695fb6c4bfb9352). The mode label belongs to this intermediate build. Its removal is tracked separately in [#110](https://github.com/RoyMatus/Swypent/issues/110).

| Page | Before | After |
| --- | --- | --- |
| Game Over | ![Game Over before](game-over-before.png) | ![Game Over after](game-over-after.png) |
| Settings | ![Settings before](settings-before.png) | ![Settings after](settings-after.png) |
| How to Play | ![Help before](help-before.png) | ![Help after](help-after.png) |
| Contacts | ![Contacts before](contacts-before.png) | ![Contacts after](contacts-after.png) |

The test checked the artwork against the actual window bounds and verified foreground elements against the system bars and cutout. The four combinations covered all 12 themes on these pages, all records, privacy and licenses. The compact screen used 720 × 1280 at 320 dpi and 1.3× text. Both sizes ran with gestures and three-button navigation. The separate keyboard tests exercised record entry. No phone screenshots or personal game history are included.
