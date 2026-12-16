# <Concrete English outcome>

## Request and evidence

Problem/request: <trigger and current behavior>. Evidence: <observed source, date, link/log>. Unknowns: <what remains unverified>.

## Outcome and boundaries

Intended behavior: <observable before/after>. Authorized files/systems: <scope>. Exclusions: <adjacent behavior to preserve>. Delivery owner/assignee: RoyMatus; original author: <GitHub author, never rewritten>. Parent epic: <native issue number or not applicable>. Execution position: <queue position>; technical dependencies: <only real blockers, or none>.

## Acceptance and verification

- [ ] <measurable behavior, including edge cases and preserved behavior>
- [ ] <measurable delivery/closure condition>

Risk and selected local check: <risk -> check and evidence>. Delivery path under [the workflow](../DEVELOPMENT-WORKFLOW.md#delivery-paths): <standalone PR gate or epic child scoped evidence and integration commit>. Release gate: <required when releasing, otherwise not applicable>. Testing Project value: <choose only if the current Project schema exposes it; otherwise not applicable>.

TDD plan, when applicable: <acceptance scenario and selected test level for RED/GREEN, or exception reason and alternative checks under [TESTING.md](../../TESTING.md#tdd-for-behavior-changes)>.

## Metadata decision

Work Type: <value and reason>. Priority: <value and reason>. Status: Backlog until actual execution; In Progress when started; Testing during final verification; Done after delivery. Preserve On Hold until resumed. Labels: <values/reasons>. Milestone: <approved target, Unscheduled, Merged - unreleased, Historical - release unverified or Not planned, with evidence>. Project membership: <verified Project number or access limitation>. Derived/inapplicable fields: <reviewer, repository, timestamps, PRs, parent/progress as applicable>. Cancellation: <reason, `not_planned`, and decision summary only if cancelled>.

API write record: <`-WhatIf` preview, applied fields, re-read result/native order>. Closure evidence: <standalone PR with `Closes #N` or child integration and verified closure>. Preparatory merge: use `-KeepOpenIssueNumbers N` and confirm the issue remains open.
