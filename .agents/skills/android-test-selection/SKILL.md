---
name: android-test-selection
description: Choose risk-based local checks for Swypent changes and distinguish development checks from final PR and release gates.
---

# Android test selection

Map each changed behavior to a plausible failure mode and choose the smallest check that can detect it. Visual checks need appearance evidence at the affected portrait sizes and font scales.

Use [CI.md](../../../publishing/CI.md) for mandatory final scope/commands, `tools/ci/select_checks.py` for conservative path mappings, and [TESTING.md](../../../TESTING.md) for inventory, TDD exceptions and supplemental release scenarios. Follow [Epic verification](../../../publishing/CI.md#epic-verification) for scoped child checks and the final Full PR gate. Preserve exact-head standalone PR and exact-main release evidence.

Run `tools/Verify-Tests.ps1 -Suite FocusedJvm|FocusedAndroid -TestClass <classes>` with `-JavaHome`, explicit `-Serial` for device work and `-MaxWorkers` from the [host profile](../../../publishing/EXECUTION-PROFILES.md). Direct narrower Gradle/adb checks are allowed. Preserve RED logs/XML before GREEN overwrites them; full regression/Sonar/signing is not required for each TDD cycle.

Reuse applicable passing results and coordinate with the single heavy-check owner under [AGENTS.md](../../../AGENTS.md). Record executed versus cached results and remaining coverage; build/install success is not exercised behavior.
