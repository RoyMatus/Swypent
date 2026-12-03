# #19 · Segment fireworks / Android handoff

A real wall or self-hit keeps its themed contact animation, then the head and every committed body segment burst into pixel fireworks from their own positions. These are final pixels and final timings, not a style guide. Do not generate any new artwork, move the burst to the collision contact, or play the preview movie in the app.

## Install

1. Extract the archive **outside** the checkout. Run `python verify.py` (Python 3 + Pillow). From the root of the checkout, copy the contents of `drop-in/` preserving paths. This adds exactly two runtime files:
   * `app/src/main/res/drawable-nodpi/segment_firework_v1.png` · transparent 1536 × 384, 4 rows of 16 authored samples. Original resolution; no trimming, rescaling, tinting or density variants.
   * `app/src/main/java/ru/itoltec/swypent/SegmentFireworks.kt` · compiled native-Canvas renderer and clock sampling. Only one atlas is decoded per collision pose. Source/destination rectangles are reused.
2. On the inspected base, run `git apply --check /path/to/pack/wiring/game-board.patch` and `git apply /path/to/pack/wiring/game-board.patch`. On a later base, preserve all intervening changes. In the **terminal, non-interpolated render path only**, reproduce these four hooks from the patch:
   * Construct `val fireworks = SegmentFireworks(resources, paletteId, pose)` inside ImpactArtwork, not in the draw loop.
   * Draw each armor plate (including the tail) only while there is no collision effect or `elapsedMs < SegmentFireworkTiming.start(index, state.body.lastIndex)`.
   * The same test with index 0 controls the entire head, including any eye/tongue overlays. Live-only facial motion stops at collision. Do not hide based on the first *visible* spark.
   * After the existing contact overlay and before the board clip is restored, call `effect?.fireworks?.draw(canvas, state.body, cellSize.width, cellSize.height, elapsedMs)`. The fade and frame selection are already in the sprite sheet.
3. Run `python /path/to/pack/verify.py --repo .` and the project's local Android checks. Do not ship reference media, this manifest, the patch or the verifier in app resources.

## Fixed motion / geometry

* Eligible trigger: the existing transient #6 `collisionImpact` (wall or true self-hit). The engine rejects the attempted move and preserves the last committed body. Use the existing impact clock, not a new timer. The atlas has **no rocket launch**, no sound, no vibration and no board-wide flash. Do not play for a legal move into a vacating tail, fruit pickup, full board, round win, or restored terminal result.
* Keep the original #6 contact pose and atlas. The head begins the breakup at **240 ms**, the tail at **360 ms** for length >1. For head-first index i, onset = 240 + floor(120 × i / max(1,lastIndex)) ms. Each segment disappears on its own first burst frame. It has exactly 16 non-looping frames at 30 ms, for 480 ms. A one-cell snake starts at 240 ms. The latest burst is finished at 840 ms; do **not** extend or duplicate the original loss route, score write or result transition. Disabled/reduced motion follows the pre-existing bypass.
* Each source frame is 96 × 96; center pivot (48,48), 40 reference pixels per board cell. Draw 2.4 cells wide × 2.4 cells tall using both board pitches, axis-aligned and clipped to the board. The helper adds the exact head/armor #6 offset at that segment's birth then freezes that origin. No global screen origin, randomization, per-frame atlas loading or repeated emission. The placement is independent of #16 live interpolation and #20 material choice.
* Rows 0/2 are warm, rows 1/3 cool; variation is deterministic from the starting cell/index formula in the helper. All 12 palettes intentionally use the same two-tone Swypetris firework families with contrasting contour. The underlying #6 impact remains palette-specific.
* Art reference: [Swypetris VictoryFireworks.kt](https://github.com/RoyMatus/Swypetris/blob/bb2403f18e46d56e27321522e74c7fc8333eb8ed/app/src/main/java/ru/itoltec/swypetris/VictoryFireworks.kt). The original shows detached square sparks, historical broken trails, pale cores and warm/cool bursts. This is a new short, compact board-scale interpretation, not a copied full-screen victory effect or line-clear sequence.
* Swypent baseline: [GameBoard.kt](https://github.com/RoyMatus/Swypent/blob/f3ad13be931ddf0b5c6e58fa644d052eed01ca9d/app/src/main/java/ru/itoltec/swypent/GameBoard.kt), [CollisionImpactPose.kt](https://github.com/RoyMatus/Swypent/blob/f3ad13be931ddf0b5c6e58fa644d052eed01ca9d/app/src/main/java/ru/itoltec/swypent/CollisionImpactPose.kt), [GameViewModel.kt](https://github.com/RoyMatus/Swypent/blob/f3ad13be931ddf0b5c6e58fa644d052eed01ca9d/app/src/main/java/ru/itoltec/swypent/GameViewModel.kt). #5 and #6 runtime art are present on this base.

## Acceptance

- Record the actual game for wall and self-hit, short and long bodies, corner and rectangular board. Observe head, tail and each intermediate segment vanish at their emitters. Inspect a dark theme, a light theme and a photo-backed board. All use identical frozen burst art and normal board clipping.
- Confirm normal play, pause/resume, legal tail entry, fruit, full-board/round completion, existing impact audio, one result write and direct reduced-motion routing remain unchanged. After process restoration never replay a fresh burst. Keep elapsed time and navigation owned by #6.
- `references/wall-self.mp4` (offline render study) and `wall-self-stages.jpg` use the genuine Nord head, existing armor and #6 contact artwork; they illustrate the two cases. The multicolored pre-hit body in these references is from the inspected pre-#20 baseline; it is **not** a requirement to keep multicolored body armor. Compare the burst timing/geometry, not the pre-#20 paint. Do not bundle either preview.
