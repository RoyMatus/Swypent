# <English epic objective>

Problem/evidence: <confirmed need and dated sources>. Unknowns: <unverified assumptions>. Authorized outcome and exclusions: <scope boundaries>. Delivery owner/assignee: RoyMatus. Work Type, Priority, labels and milestone: <each value with evidence; no invented deadline>.

## Ordered native children

| Order | Child | Boundary/outcome | Actual technical blocker |
| ---: | --- | --- | --- |
| 1 | #N | <scope> | <issue or none> |

Native sub-issue order must match this table. Preparation leaves unstarted children and epic Backlog; actual execution moves the relevant item and epic to In Progress. Keep an explicitly paused item On Hold. Order is a scheduling preference, not a dependency. Run independent children in separate worktrees in parallel; coordinate overlapping ownership and integrate into the linked epic branch with [scoped evidence](../CI.md#epic-verification). Do not manufacture dependency links from schedule order.

## Completion and delivery

- [ ] Each required child has an integration commit, verified closure and one evidence comment with actual scoped results. Unrecorded work time is Unknown.
- [ ] The single final PR to `main` comes from the linked epic branch, has `Closes #N` for this epic, and passes the exact-head, current-main `Full` gate.
- [ ] The local exact-main release gate passes, when applicable.
- [ ] Published artifact/release and post-publication verification complete, when required.
- [ ] A concise English summary links real evidence. Add a separate development review for release epics or substantial cross-ticket findings, and a compliance report when applicable. Re-read applicable Project state and native closure.

Report/evidence links: <child integration commits, final PR, retained local evidence references, published review and release URL>. Remaining unknowns: <limits>. Follow the [delivery workflow](../DEVELOPMENT-WORKFLOW.md#delivery-paths).

## Cancelled children

Remove the placeholder row if there are no authorized cancellations. Use the native child's issue number and confirm the `not_planned` closure.

| Child | Decision | Impact |
| --- | --- | --- |
| #N | <explicit cancellation reason> | <effect on the epic objective> |
