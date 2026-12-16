# Swypent — Agent Instructions

Load documentation and skills for the affected task, not as a routine checklist. Each procedure has one owner:

| Task | Primary source |
| --- | --- |
| Enforcement and merge/release trust boundaries | [publishing/POLICY.md](publishing/POLICY.md) |
| Check scope, commands, exact-head PR and exact-main release evidence | [publishing/CI.md](publishing/CI.md), `tools/ci/select_checks.py` |
| Host diagnosis, resource budget and evidence reuse | [publishing/EXECUTION-PROFILES.md](publishing/EXECUTION-PROFILES.md) |
| TDD, test inventory and supplemental release scenarios | [TESTING.md](TESTING.md) |
| Issue/epic metadata, completion comments and reviews | [publishing/DEVELOPMENT-WORKFLOW.md](publishing/DEVELOPMENT-WORKFLOW.md) |
| Request compliance and publication review | [publishing/RUSTORE-COMPLIANCE.md](publishing/RUSTORE-COMPLIANCE.md), [publishing/RELEASE-COMPLIANCE.md](publishing/RELEASE-COMPLIANCE.md) |

Keep task guidance in `.agents/skills/` and automation in `tools/`. IDE-specific rules point here rather than restating shared policy. Use built-in agents for ordinary work; `.codex/agents/store-compliance.toml` retains a specialized read-only review boundary.

## Safety and evidence

- Inspect affected code; make the smallest complete change. Preserve architecture, language, naming and dependencies. Do not edit generated files or perform unrelated cleanup/upgrades.
- Prefer repository API scripts and CLI over UI. Never print/commit credentials or signing keys, upload code/secrets to an unassigned service, or expand access without authorization.
- For a new, changed or uncertain affected API/framework contract, consult authenticated Context7 and check version/API scope; if unavailable, use official documentation. Reuse research until the contract/version changes; do not repeat exhausted-quota attempts.
- Separate confirmed defects, observed source behavior, runtime hypotheses and unknowns. Check scanner findings against their actual rule, location and reachable failure path. Never claim a build, test, analysis, setting, merge or publication without its result; installation is not a passed test.

## Scope and gameplay

- Existing design is protected: change only requested visuals, preserving adjacent placement, proportions, spacing, colors, typography, icons, textures and animations. Material product/design decisions outside authorization belong to the user.
- Preserve the portrait Activity lock; never enable/force landscape in app code or tests. Derive geometry from available space/insets with dp/sp bounds and accessibility minimums, not device-specific pixels. Check relevant portrait sizes, aspect ratios and font scales.
- Keep rules/tuning and state in their existing single owners. Preserve sessions through navigation, backgrounding and configuration changes. Check affected scoring, spawning, collisions, turn buffering, progression, victory and loss without changing unrelated mechanics.
- Marathon starts at levels 1–15. Keep the 12 × 20 field, one food, separate collection and one monotonic movement timer. Pause returns to the main menu with Continue. Keep the level inset at upper left and the existing numeric score centered above and outside the playfield, with accessible score text and no live fruit counter. See [#68](https://github.com/RoyMatus/Swypent/issues/68).
- Apply the [RuStore request gate](publishing/RUSTORE-COMPLIANCE.md) before implementation. Explain and refuse only confirmed mandatory-rule conflicts, cite provisions/evidence, offer a compliant alternative and continue independent compliant work. Investigate uncertainty; recommendations are not prohibitions. For substantial/uncertain scope and before publication, use `store_compliance`; if unavailable, give its exact instructions to an available agent without claiming the custom role is active.

## Worktrees and epic scheduling

- For an epic or a request to execute multiple issues, the main agent is the orchestrator. Before implementation, map actual dependencies, assign one distinct worker agent to each issue, and record its owned files, expected checks, linked worktree, branch and integration target. Give each worker exclusive edit ownership in its worktree. Start only conflict-free work in parallel; sequence shared files or dependent changes. Workers report commits, checks, blockers and cross-issue risks to the orchestrator rather than modifying another worker's scope.
- The orchestrator chooses and verifies the available model and reasoning effort for each worker based on the ticket's complexity, uncertainty, and regression risk. Use the least token-intensive option that can meet the same quality and verification bar; escalate when evidence warrants it. Explicit owner or ticket model requirements take precedence. If the current client cannot launch the required worker, model, or local worktree, stop at that handoff and report the exact constraint. Do not silently substitute models or collapse the issues into one shared checkout.
- The orchestrator alone coordinates dependencies and file ownership, sequences heavy local checks and merges, reviews worker evidence and cross-ticket interactions, and owns any requested release, device handoff, and cleanup. Workers do not independently merge, publish, or install.

- Use one linked `codex/*` branch and one dedicated Git worktree per issue. Use a completion PR to `main` for standalone work; for an epic, integrate child branches into a dedicated `codex/*` epic integration branch, not through individual PRs to `main`. Start independent worktrees from current `main` or the current epic integration base. Do not implement from the user's primary checkout or reuse another issue's worktree. Preserve others' changes, processes, branches, worktrees and workflow runs.
- List the epic's preferred order, actual blockers and file ownership. Independent issues may be implemented in parallel; order in the epic alone is not a dependency. Wait for a dependency to be integrated only if the issue needs that change. If issues overlap in code, resources or shared configuration, split ownership or run those issues in sequence instead.
- Keep one owner of the merge queue. Parallel implementation does not mean parallel merges. For standalone PRs and the one final epic PR to `main`, verify the exact clean head against the current `main` base. If `main` advances before merge, update the branch as required and revalidate under `publishing/CI.md`; do not merge on stale evidence.
- After confirmed merge, remove only your completed, unused worktree, merged local and GitHub topic branches, and temporary files/copies you created for the task. Check open PRs, unmerged commits, local changes and required artifacts first. Save evidence needed for reports or release verification before cleanup. Never force-remove a dirty worktree or delete protected, active or unmerged branches.

## Execution and verification

- Diagnose the execution host with `tools/Get-ExecutionProfile.ps1 -Context '<epic/ticket>'` before an epic, a continuation on another machine or standalone implementation. Follow [execution profiles](publishing/EXECUTION-PROFILES.md); recheck after resource/toolchain changes, not every command. A phone is a client, not proof of backend capacity.
- All builds, tests and release verification run locally. Missing local capacity blocks required verification; no GitHub Actions dispatch, cloud fallback or self-hosted Actions runner. SonarQube Cloud is the sole analysis-service exception: scan locally and await its Quality Gate. Preserve mandatory [PR/release gates](publishing/CI.md).
- Keep one risk-based check plan per issue and one owner of heavy Gradle/device work per host. Queue heavy Gradle runs and emulator/phone checks instead of competing across worktrees. Use `android-test-selection` for changed behavior; the selector does not replace risk assessment. For epic child issues, run focused changed-behavior checks only; see the [epic workflow in CI.md](publishing/CI.md#epic-verification). Run full regression once on the final combined tree after all child issues are closed. Instruction-only edits need review, not Android builds; local tool changes need tool tests. Preserve mandatory gates for standalone PRs and the final epic PR.
- Reuse applicable research, source findings and passing evidence across agents/checkpoints. Keep compatible caches across tickets; isolate worktree build outputs and evidence; no habitual clean/forced rerun. Broaden/rerun for changed inputs or unresolved risk. Preserve failure logs/device diagnostics and diagnose before retrying; stop only owned processes. Profile measured slow tests before changing synchronization.
- Use [TDD](TESTING.md#tdd-for-behavior-changes) for suitable behavior changes and reproducible bugs: observe the intended RED before implementation, then GREEN and affected post-refactor checks. Record exceptions and alternatives in the check plan. Build/environment failures are not behavior RED; intermediate RED never replaces the final gate.
- Delegate only useful independent work with explicit ownership and the current profile, budget and evidence. Do not require a procession of roles or duplicate discovery/checks. Simple delegated work uses `gpt-6-luna` with low effort; the parent owns integration and final verification.

## Devices

- Before device tests, inspect `adb devices -l` and identify serial/model. Start with an isolated headless emulator (`-no-window`), always selecting an explicit serial. Open a window only for required visual/manual verification.
- Use the connected Pixel 7 for real-device behavior, update compatibility or release acceptance; state the risk covered. Documentation/local-tool-only merges do not require reinstalling the game. Authorized Swypent uninstall may remove its data; never uninstall unrelated apps. Leave Swypent installed afterward.
- Install Swypent on the Pixel 7 only at the user's request and after the applicable checks pass. By default, update the existing installation in place and preserve app data. After installation, verify that the app launches. If the change affects saved sessions or the game loop, verify that Continue resumes the session.

## Delivery

- Prepare code, selected development checks, diff review, English GitHub text, release notes and applicable measurements locally before the final PR push. Use `tools/Update-Issue.ps1` and `tools/Manage-PullRequest.ps1`; preview supported writes with `-WhatIf` and read back results. A prepared draft PR may supply the number for local Sonar; complete final verification before ready/merge. Prepare completion text during checks without changing the tested commit.
- Follow the [development workflow](publishing/DEVELOPMENT-WORKFLOW.md) for issue metadata, completion and reporting, and the worktree rules above for scheduling. Keep unstarted work in Backlog and explicitly paused work On Hold until resumed. After `ProjectAccessError`, report once and stop Project operations until credentials change. Close the epic only when its required children and delivery gates are complete. Use the workflow’s read-only task guidance when taking over or recovering interrupted work.
- Merge only through `Manage-PullRequest.ps1` with passing evidence for the clean exact PR head/current main base. Never bypass missing/failed checks or main/tag protections; UI/other API merges bypass the local gate. Use `Closes #N` for standalone completion PRs. For epic child issues, close after integration with their scoped evidence and commit link as described in CI.md. Verify closure and post one consolidated epic evidence comment.
- Retain actual check counts/durations, failures/rework and logs. After epic implementation merges, summarize the results in the epic. Publish and link `publishing/reports/epic-<number>-development-review.md` for release epics or substantial cross-ticket findings. Use the workflow's optional journal/draft helpers only when useful; stop active intervals when leaving/waiting, leave missing time Unknown and never infer speedups from unlike cold/warm runs.
- Publication requires separate authorization, compliance and technical gates. Complete [supplemental release scenarios](TESTING.md#required-release-scenarios) at their pre/postpublication stages; regression skips are not acceptance. After publication run `tools/release/Verify-PublishedRelease.ps1`; artifact verification does not replace instrumentation, physical-device acceptance or the release gate.
