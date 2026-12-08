# Epic 86 development review

Epic #86 integrates the full-height playfield, themed fruit, stationary hold boost, and targeted reductions in CPU work and allocations. The development checks ran on the local Windows host. Android instrumentation used the API 35 emulator.

| Work | Integration | Verification |
| --- | --- | --- |
| #85 Playfield and score overlay | [PR #89](https://github.com/RoyMatus/Swypent/pull/89) | 99 JVM and 98 Android tests in the passing PR gate. Two layout cases reproduced the old gaps and passed after the change. |
| #75 Approved fruit artwork | [PR #91](https://github.com/RoyMatus/Swypent/pull/91) | 99 JVM and 100 Android tests in the passing PR gate. Focused checks covered the raster and opaque bite points for all 96 combinations, the two light themes, transparency and a live theme switch. |
| #78 Stationary hold boost | [5626d57](https://github.com/RoyMatus/Swypent/commit/5626d57b110e51eae5a9c33cf2ab2708976918e5) | Four expected controller failures before implementation. 29 focused JVM tests in 23.8 s, 13 Android lifecycle tests in 89.1 s, and 14 controller tests again on the clean integrated commit in 7.9 s. |
| #79 CPU and memory audit | [85a5e5e](https://github.com/RoyMatus/Swypent/commit/85a5e5e7849b3a09054536acd9f4ab0dbcf97a2e) | Astra Ultra reviewed production paths and the final diff. Four JVM tests in 37.3 s and 19 Android tests in 73.0 s passed on the clean commit. |

## Confirmed reductions in work

- Menu motion uses a binary search for the keyframe pair, with at most five comparisons on each authored track. The old and new interval selection matched at 18,816 sampled phases across all 98 tracks. Interpolation and event overrides use the same keys.
- Fruit approach eligibility is recalculated when the board state changes. Bite progress continues to use the live movement timeline.
- Repeated inactive callbacks skip serialization of the frozen session. Necessary saves still use the same JSON format and append coordinates and turns directly to the arrays. The lifecycle test verified the saved board, elapsed time and remaining interval before checking that repeated callbacks performed zero body reads.
- The audit used source review and focused tests. CPU, memory, frame-rate and battery savings were not measured.

## Verification and release handoff

The original child PR gates remained valid for #85 and #75. On SwiftShader the lighting comparison showed the same 10 out-of-tolerance pixels on the #85 candidate and the unchanged base. Reusing the API 35 profile with the host GPU resolved that comparison. A controlled clock kept the Activity smoke test from racing the first wall collision, while preserving the launch, Back and Continue assertions. The #85 inventory accepted the corrected test annotation order. A fresh emulator resolved the Activity teardown timeouts seen in the #85 and #75 gates. The failed checks and passing evidence were retained separately. The #75 style corrections did not change the sprite pack or geometry.

PR #93 supplied the two final policy documents. Under the updated workflow, #78 and #79 landed on the epic integration branch after focused verification. The final integration PR carries the release version change and one Full gate. The epic records the resulting main commit, signed artifacts, Pixel acceptance, public verification and cleanup.

[Epic #86](https://github.com/RoyMatus/Swypent/issues/86) · [Epic verification policy](../CI.md#epic-verification)
