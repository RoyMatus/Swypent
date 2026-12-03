# #17 · Silence ordinary taps

Base: RoyMatus/Swypent main `f3ad13be931ddf0b5c6e58fa644d052eed01ca9d`. **No sound asset needs to be installed to make a tap silent.**

1. Extract outside the repo. In the feature worktree run `git apply --check /path/to/silent-taps.patch` and `git apply /path/to/silent-taps.patch`. Copy the contents of `drop-in/` into repo root (the focused Android test).
2. The patch removes only `Simulation.step`'s ordinary `manual -> feedback.play(...)` fallback in `GameViewModel.kt`. Both pointer taps and the accessible Step action already enter `Input.tap`. Do not replace that function, change manual score or timer retiming, or attach feedback to pointer-down/up. The inspected menu/control sources contain no explicit tap-associated sound or haptic calls.
3. Preserve deliberate settings vibration preview when turning vibration on, TalkBack/OS cues, and gameplay feedback for an actual fruit/collision that happened as the result of a tap. Do not blanket-mute the application, music player, OS or device.
4. Integration verification: run `SilentTapTest.ordinaryTapMovesAndScoresWithoutAnyAppFeedback` on an isolated Android device/test store and exercise physical touch plus accessible Step. With sound and vibration enabled, ordinary board/control taps must remain silent while tap-to-step and scoring still work. Check an actual fruit tap once; #18 adds terminal collision and pickup sound coverage without bringing taps back.

The patch applies cleanly to the inspected source, also after #16. The Android instrumentation test is provided, not claimed executed. Ship #17 before applying the #18 routing patch.
