# #19 · Wiring for the ordered epic

From pinned Swypent main `f3ad13be931ddf0b5c6e58fa644d052eed01ca9d`, previously apply #16, #17, #18, #20, #21 with `wiring/after-16.patch`, then #22 with `wiring/after-16.patch`. Issue #20 replaces artwork only. When installing #19 in **that order**, keep the exact two runtime files from `swypent-segment-fireworks-v1.zip`'s `drop-in/` folder, but use `game-board-after-epic-prefix.patch` **instead of** the archive's original `wiring/game-board.patch` (which remains available for a standalone install on untouched pinned main).

From the repository worktree root:

```sh
git apply --check /path/to/game-board-after-epic-prefix.patch
git apply /path/to/game-board-after-epic-prefix.patch
python /path/to/extracted/fireworks/verify.py --repo .
```

Actual checks on the exact pinned source fixture: each of the five preceding code patches and the new patch passed plain `git apply --check` then applied, without 3-way fallback, hunk editing or replacement of production files. All seven supplied drop-ins were installed. The #19, #20, #21 and #22 installation verifiers passed; reverse-apply and whitespace checks passed. The existing live interpolation and both facial transforms are byte-identical across the #19 patch. The effect consumes the committed `state.body`, not interpolated coordinates, and draws before restoration of the existing board clip. Both idle overlays are suppressed while impact is active, and the complete head/armor are hidden at each segment's authored launch. No device build or runtime test is claimed by this cumulative patch check.

Patch SHA-256: `4bfb33da98a92206fa0a4bab253b28f8a3914fa1e654c9dd7be3b35ba5994ed4`. The original #19 ZIP is unchanged.
