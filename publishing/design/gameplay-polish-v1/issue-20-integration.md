# #20 · Uniform armored body per theme

Replace the existing `snake_armor_<theme>.webp` for each of the 12 palettes. **No code patch.** Each file is a lossless transparent 1344 × 768 WebP with the original 7 × 4 layout. Every column is now byte-identical in each row; the original row selector, anatomical slot logic, four shaped contours, turn direction, tail point and 192 px tile / 128 px pitch remain valid. One authored material and shaded color ramp per theme, tied to the existing head palette. HUD, menu and head pixels are not changed.

Check the straight, left bend, right bend and tail rows and compare the selected palette against `preview/all-themes.jpg`. Test a snake longer than seven segments, a U-turn and a palette change. This task does not depend on #16, #21 or #22.

Pinned base: `RoyMatus/Swypent@f3ad13be931ddf0b5c6e58fa644d052eed01ca9d` (includes the #5 artwork and #6 collision renderer). This is an integration packet, not an app build. Keep only the contents of `drop-in/` in production. Do not copy previews, fixtures or the ZIP to Android resources.

Unzip outside the checkout. Run `python verify.py` there (standard library), or `python verify.py --pixels` for decoded-pixel measurements (Pillow). Copy `drop-in/` **contents** to your checkout root with paths preserved. Verify from the packet with `python verify.py --repo /path/to/Swypent --pixels`. On Windows use `py` or `python`. Existing files listed in the manifest are replaced deliberately; do not generate, redraw, recolor or derive art at runtime.
