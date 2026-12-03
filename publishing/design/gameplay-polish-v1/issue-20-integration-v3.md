# Swypent #20 · Themed armor v3

**Ten distinct scale designs per theme, one coherent theme color and finish.** V2 remains available as a separate fallback. V3 includes 120 individually authored surface patterns and 480 finished RGBA sprites (10 variants × 4 shapes × 12 themes). These are final assets, not individual recolors of one plate. Classic uses molded sockets, machined grooves and stamped ribs; Gruvbox has different grain structures; VS Code has different circuit layouts; Nord has cracks, bubbles, crystals and frost currents; the other material families preserve their own finishes and colorways.

## Install

1. Unzip outside the app checkout; run `python verify.py`. Copy the **contents** of `drop-in/` into the repository root, preserving paths. Replace the twelve `app/src/main/res/drawable-nodpi/snake_armor_<theme>.webp` files and add `SnakeArmorOrder.kt`. Do not copy the ZIP, preview, source pattern reference, or tests into Android resources.
2. In the epic sequence use `git apply --check /path/to/packet/wiring/after-16.patch` then `git apply /path/to/packet/wiring/after-16.patch`. On the original isolated baseline only (without #16), use `wiring/base.patch` instead. Never apply both. The epic patch preserves the original post-#16 wiring for #21, #22 and #19; do not modify those patches.
3. Run `python verify.py --repo /path/to/Swypent`; add `--pixels` when Pillow/NumPy are available. Run the new `SnakeArtworkTest.armorOrderIsStableAndNeverRepeatsNeighbors` and the normal portrait-device/Gradle gate before merging.

## Runtime contract

- Atlas: 1920 × 768 lossless WebP, 10 columns in the documented order, then four rows: straight, rear-left, rear-right, pointed tail. Tile remains 192 × 192, anchor (96,96), pitch 128. Alpha is identical to the original for all four shapes in all 10 columns of all 12 themes. Existing rotations, tile extents, draw order, overlap and head/background assets are unchanged.
- The already-persisted game session ID supplies a deterministic rendering-only seed. A new game gets a new order; restored games use the saved ID. Assign one slot per one-based anatomical body index. Growth adds another slot without changing existing slots. Consecutive slots are never identical, and there is no 7- or 10-plate loop. The head doesn't use the selector. No changes to engine random generation, hitbox, input, scoring, game clock, or saved game schema.
- The ready-to-install plates are only the provided WebPs. Never shuffle every frame, retint, redraw, or regenerate at runtime. The optional pattern source is supplied as provenance, not as app code.

## Evidence and acceptance

- `preview/01-randomized-board-scale.jpg`: all 12 themes at 50 px pitch. The head-first 24-cell fixture uses the checked Kotlin sequence for seed 1 and includes both bend directions. The row next to it lists the actual slots drawn. It is an offline reference, not a phone screenshot.
- `preview/02-catalog-1.jpg` and `preview/03-catalog-2.jpg`: close views of all 120 surface designs with labels. `preview/metrics.json` lists the 48 theme × shape measurements. Verify individual patterns at game scale without the snake reading multicolored.
- Android AAPT2 smoke checks and Kotlin deterministic selector checks were run independently of the app. In the running game verify a long snake and rapid turns, growth, pause/Continue, loss, reselecting a theme, process restoration and starting over. Confirm no plate reselection while moving and no edge flash.

## Roll back to preserved v2

Prefer a separate v3-only integration commit so it can be reverted without touching later history. Otherwise, in a clean worktree run `git apply -R --check /path/to/v3/wiring/after-16.patch` and then `git apply -R /path/to/v3/wiring/after-16.patch` (or its `base.patch` counterpart if that was applied). The reverse patch also restores the original seven-column selection test. Replacing the WebPs alone is **not** enough, because the v3 selector still addresses ten columns.

Delete only the added v3 `SnakeArmorOrder.kt` after reversing its wiring. Copy the twelve original v2 WebPs from the preserved V2 ZIP, SHA-256 `2976c19db8a3bf6f771986577c57256a8e209213e9927d8538d1ce10a8b80f65`, then run v2's `verify.py --repo <checkout>`. No other resources, notes, or tickets are rolled back. If a reverse apply fails because later code changed the same lines, do not force/reset; revert only the v3 integration in a new change and rerun the gates.

