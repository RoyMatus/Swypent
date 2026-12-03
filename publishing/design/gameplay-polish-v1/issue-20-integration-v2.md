# Swypent #20 · Themed armor v2

**One base color and finish per theme, seven subtly different scale textures.** This package replaces #20 v1, which repeated a single identical scale. V2 uses the existing theme artwork to keep both straight and curved scales visibly different without bringing back the alternating Swypetris colors. Classic receives seven faint engraved finishes while keeping its molded ring. Shape edges, shine, and overlapping bevels keep their existing position and texture.

## Install

1. Unzip outside the app checkout and run `python verify.py`. Copy the **contents** of `drop-in/` into the repository root, preserving paths. Replace only the twelve `app/src/main/res/drawable-nodpi/snake_armor_<theme>.webp` files. V2 can be placed over the original multicolor art or over v1. Don't copy this guide, previews, manifest, templates, or ZIP into Android resources.
2. Run `python verify.py --repo /path/to/Swypent`. If Pillow and NumPy are already available, add `--pixels` for the extra decoded-pixel checks.
3. No Kotlin changes are needed. Keep the existing layout: lossless RGBA WebP at 1344 × 768, seven I/O/T/S/Z/J/L columns, four rows (straight, rear-left, rear-right, pointed tail), 192 × 192 tile, (96,96) anchor, 128-pixel pitch. The existing `(anatomicalIndex − 1) % 7` selects which stationary finish is shown. Never shuffle at runtime, retint, mirror, redraw, or regenerate. #16 / #21 / #22 / #19 can stay as they are.

## Evidence and acceptance

- `preview/01-board-scale-v1-v2.jpg`: all 12 themes, v1 beside v2, board-scale 50 px pitch. The fixture uses GameBoard's anatomical slot order, snapping of centers, 1.5-cell head, and tail-to-head drawing.
- `preview/02-texture-slots-zoom.jpg`: all seven straight textures for each theme at 2× board scale. `preview/board-comparison-metrics.json` includes the 48 theme × shape measurements. These are rendered art references, not handset screenshots.
- `manifest.json`: SHA-256 per file, original atlas alpha digest, original and previous atlas digests, and exact v1 opaque RGB distribution hash for each shape. V2 changes interior texture placement only: the source shape alpha in all 336 tiles and each palette/shape's opaque color statistics match exactly.
- On device, compare a long snake with turns in all themes and at least one rectangular pitch. Keep one coherent color along the snake but show discernible variations in relief; confirm no outlines shift, no asset seam, no color cycling at turns and no changed collisions. Use app-native AAPT2 / Gradle gate before merging; this kit received packaging and offline image checks, not a device launch.

Base artwork: `RoyMatus/Swypent@f3ad13be931ddf0b5c6e58fa644d052eed01ca9d` (#5). Reference v1: SHA-256 `47b1c5b8ca6d123ef6611687e1d55098b7ff9aaecf55adabc9e1e774bc21b1bf`. Only v2 should be installed for #20.

