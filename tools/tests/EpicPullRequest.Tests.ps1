BeforeAll {
    $fixtureTools = Join-Path $TestDrive 'tools'
    New-Item -ItemType Directory -Path $fixtureTools | Out-Null
    $toolSource = Join-Path $PSScriptRoot '..'
    foreach ($name in @('Manage-PullRequest.ps1', 'LocalVerification.psm1')) {
        Copy-Item (Join-Path $toolSource $name) $fixtureTools
    }

    $github = @'
function Invoke-RestMethod {
    param($Uri, $Method = 'Get', $Headers, $ContentType, $Body, $TimeoutSec, $ErrorAction)
    if ($Uri -eq 'https://api.github.com/graphql') {
        $request = ConvertFrom-Json -InputObject $Body
        $operation = [regex]::Match($request.query, '^query (\w+)').Groups[1].Value
        $cursor = $request.variables.cursor
        $number = $request.variables.number
        $route = "GraphQL $operation $number $cursor"
    } else {
        $route = "$Method $($Uri -replace '^https://api.github.com/repos/RoyMatus/Swypent/', '')"
    }
    $global:EpicPrFixture.Calls.Add($route)
    if (!$global:EpicPrFixture.Routes.ContainsKey($route)) { throw "Unexpected fixture request: $route" }
    $response = $global:EpicPrFixture.Routes[$route]
    if ($response -is [System.Collections.Generic.Queue[object]]) { return $response.Dequeue() }
    if ($response -is [scriptblock]) { return & $response $Body }
    if ($Method -eq 'Put') { $global:EpicPrFixture.MergeBody = ConvertFrom-Json -InputObject $Body }
    $response
}
'@
    $github + [Environment]::NewLine + (Get-Content (Join-Path $toolSource 'GitHub-Api.psm1') -Raw) |
        Set-Content (Join-Path $fixtureTools 'GitHub-Api.psm1')

    $gate = Join-Path $fixtureTools 'Verify-EvidenceFixture.ps1'
    @'
$global:EpicPrFixture.Checks.Add(@($args))
$evidence = Get-Content -LiteralPath $args[$args.IndexOf('--evidence') + 1] -Raw | ConvertFrom-Json
if ($args -contains '--full' -and $evidence.mode -ne 'Full') { exit 1 }
exit 0
'@ | Set-Content $gate

    $script:originalGhToken = $env:GH_TOKEN
    $env:GH_TOKEN = 'fixture-token'
    $script:managePr = Join-Path $fixtureTools 'Manage-PullRequest.ps1'

    function New-PrFixture {
        [pscustomobject]@{
            number = 301; state = 'open'; merged = $false; draft = $false
            mergeable = $true; mergeable_state = 'clean'; body = 'Closes #111'
            head = [pscustomobject]@{ ref = 'codex/issue-111-harness'; sha = 'a' * 40; repo = @{ full_name = 'RoyMatus/Swypent' } }
            base = [pscustomobject]@{ ref = 'main'; sha = 'b' * 40; repo = @{ full_name = 'RoyMatus/Swypent' } }
        }
    }

    function New-GitHubFixtureConnection {
        param([array]$Nodes = @(), [string]$Cursor, [int]$TotalCount = $Nodes.Count)
        @{
            totalCount = $TotalCount; nodes = $Nodes
            pageInfo = @{ hasNextPage = [bool]$Cursor; endCursor = $Cursor }
        }
    }

    function New-IssueFixture {
        param([int]$Number, [string]$State = 'CLOSED', [string]$StateReason = 'COMPLETED')
        @{
            id = "ISSUE_$Number"; number = $Number; repository = @{ nameWithOwner = 'RoyMatus/Swypent' }
            state = $State; stateReason = $StateReason
        }
    }

    function New-FixtureResponseSequence($First, $Second) {
        $responses = [System.Collections.Generic.Queue[object]]::new()
        $responses.Enqueue($First)
        $responses.Enqueue($Second)
        return ,$responses
    }

    function New-FixtureIssuePage([string]$Name, $Connection) {
        @{ data = @{ repository = @{ issue = @{ id = 'ISSUE_111'; $Name = $Connection } } } }
    }

    function Set-EvidenceFixture([string]$Mode) {
        @{ mode = $Mode; selection = @{ mode = 'full' } } | ConvertTo-Json | Set-Content $script:evidencePath
    }

    function Invoke-PrFixture([string]$Action, [switch]$WhatIf, [int[]]$KeepOpen) {
        $parameters = @{ Action = $Action; PullRequestNumber = 301; EvidencePath = $script:evidencePath; Python = $gate }
        if ($KeepOpen) { $parameters.KeepOpenIssueNumbers = $KeepOpen }
        & $script:managePr @parameters -WhatIf:$WhatIf -Confirm:$false
    }
}

AfterAll {
    Get-Module -All | Where-Object {
        $_.Path -in @((Join-Path $fixtureTools 'GitHub-Api.psm1'), (Join-Path $fixtureTools 'LocalVerification.psm1'))
    } | Remove-Module
    $env:GH_TOKEN = $script:originalGhToken
    Remove-Variable EpicPrFixture -Scope Global -ErrorAction SilentlyContinue
}

Describe 'Epic pull request verification' {
    BeforeEach {
        $script:evidencePath = Join-Path $TestDrive 'evidence.json'
        Set-EvidenceFixture Full
        $pr = New-PrFixture
        $epic = New-IssueFixture -Number 111 -State OPEN -StateReason ''
        $epic.body = @'
## Ordered sub-issues
| Order | Work | Direct blockers |
| --- | --- | --- |
| H1 | #112 · First child | None |
| H2 | #113 · Second child | None |

The epic owner keeps the written queue and native order in sync.

## Delivery
'@
        $epic.subIssues = @{ totalCount = 2 }
        $routes = @{
            'Get pulls/301' = $pr
            "Get commits/$($pr.head.sha)/check-runs?per_page=100" = @{ check_runs = @(); total_count = 0 }
            "Get commits/$($pr.head.sha)/status?per_page=100" = @{ statuses = @(); total_count = 0 }
            'Get rules/branches/main?per_page=100&page=1' = @()
            'Get branches/main/protection' = @{}
            'Get git/ref/heads/main' = @{ object = @{ sha = $pr.base.sha } }
            'Put pulls/301/merge' = @{ merged = $true; sha = 'd' * 40 }
            'GraphQL PullRequestClosingIssues 301 ' = @{
                data = @{ repository = @{ pullRequest = @{
                    number = 301
                    closingIssuesReferences = New-GitHubFixtureConnection -Nodes @($epic)
                } } }
            }
            'GraphQL PullRequestEpicCandidate 111 ' = @{ data = @{ repository = @{ issue = $epic } } }
            'GraphQL EpicLinkedBranches 111 ' = @{ data = @{ repository = @{ issue = @{
                id = $epic.id; linkedBranches = New-GitHubFixtureConnection -Nodes @(@{
                    id = 'BRANCH_111'; ref = @{ name = $pr.head.ref; repository = @{ nameWithOwner = 'RoyMatus/Swypent' } }
                })
            } } } }
            'GraphQL EpicSubIssues 111 ' = @{ data = @{ repository = @{ issue = @{
                id = $epic.id; subIssues = New-GitHubFixtureConnection -Nodes @((New-IssueFixture 112), (New-IssueFixture 113))
            } } } }
        }
        $global:EpicPrFixture = @{
            Routes = $routes; Calls = [System.Collections.Generic.List[string]]::new()
            PullRequest = $pr; EvidencePath = $script:evidencePath
            Checks = [System.Collections.Generic.List[object]]::new()
        }
    }

    Context 'when GitHub exposes the open closing PR instead of a branch link' {
        BeforeEach {
            $pr | Add-Member -NotePropertyName node_id -NotePropertyValue 'PR_301'
            $closing = @{ id = 'PR_301'; number = 301; state = 'OPEN'; baseRefName = 'main'
                headRefName = $pr.head.ref; headRefOid = $pr.head.sha
                headRepository = @{ nameWithOwner = 'RoyMatus/Swypent' } }
            $links = $routes['GraphQL EpicLinkedBranches 111 '].data.repository.issue
            $links.linkedBranches = New-GitHubFixtureConnection
            $links.closedByPullRequestsReferences = New-GitHubFixtureConnection -Nodes @($closing)
        }

        It 'requires Full throughout the reciprocal PR link and rejects PR evidence' {
            (Invoke-PrFixture Inspect).RequiredVerificationMode | Should -BeExactly 'Full'
            Invoke-PrFixture Merge -WhatIf
            Set-EvidenceFixture PR
            { Invoke-PrFixture Merge } | Should -Throw '*evidence rejected*'
            $global:EpicPrFixture.Calls | Should -Not -Contain 'Put pulls/301/merge'
        }

        It 'blocks a different or incomplete reciprocal link (<Field>)' -ForEach @(
            @{ Field = 'id'; Value = 'PR_302' }
            @{ Field = 'headRefOid'; Value = 'c' * 40 }
            @{ Field = 'headRefName'; Value = 'codex/issue-111-other' }
            @{ Field = 'headRepository'; Value = @{ nameWithOwner = 'Fork/Swypent' } }
            @{ Field = 'state'; Value = 'CLOSED' }
            @{ Field = 'baseRefName'; Value = 'other' }
        ) {
            $closing[$Field] = $Value
            { Invoke-PrFixture Merge } | Should -Throw '*not a linked integration branch*'
            $global:EpicPrFixture.Calls | Should -Not -Contain 'Put pulls/301/merge'
        }

        It 'rejects loss of the reciprocal link on the last read' {
            $route = 'GraphQL EpicLinkedBranches 111 '
            $routes[$route] = New-FixtureResponseSequence $routes[$route] (
                New-FixtureIssuePage 'linkedBranches' (New-GitHubFixtureConnection))
            { Invoke-PrFixture Merge } | Should -Throw '*not a linked integration branch*'
            $global:EpicPrFixture.Calls | Should -Not -Contain 'Put pulls/301/merge'
        }

        It 'never overrides a conflicting linked branch or truncated closing list' {
            $links.closedByPullRequestsReferences.pageInfo.hasNextPage = $true
            (Invoke-PrFixture Inspect).ReadyToMerge | Should -BeFalse
            $links.closedByPullRequestsReferences.pageInfo.hasNextPage = $false
            $links.linkedBranches = New-GitHubFixtureConnection -Nodes @(@{ id = 'other'; ref = @{ name = 'other' } })
            (Invoke-PrFixture Inspect).ReadyToMerge | Should -BeFalse
        }
    }

    It 'rejects PR mode with a full Android selection during Inspect without an epic hint' {
        Set-EvidenceFixture PR
        $result = Invoke-PrFixture Inspect
        $result.ReadyToMerge | Should -BeFalse
        $result.Blockers | Should -Contain 'Local verification evidence rejected.'
        $global:EpicPrFixture.Checks[0] | Should -Contain '--full'
    }

    It 'rejects PR mode with a full Android selection before sending a merge request' {
        Set-EvidenceFixture PR
        { Invoke-PrFixture Merge } | Should -Throw '*evidence rejected*'
        $global:EpicPrFixture.Calls | Should -Not -Contain 'Put pulls/301/merge'
    }

    It 'uses Full at inspection and both merge gates and passes the expected head to GitHub' {
        $result = Invoke-PrFixture Inspect
        $result.ReadyToMerge | Should -BeTrue
        $result.RequiredVerificationMode | Should -BeExactly 'Full'
        $result.EpicIssueNumber | Should -Be 111
        $result.RequiredChildIssueNumbers | Should -Be @(112, 113)

        $result = Invoke-PrFixture Merge
        $result.Merged | Should -BeTrue
        $global:EpicPrFixture.Checks.Count | Should -Be 3
        foreach ($check in $global:EpicPrFixture.Checks) {
            $check | Should -Contain '--full'
            $check | Should -Contain ('a' * 40)
            $check | Should -Contain ('b' * 40)
        }
        $global:EpicPrFixture.MergeBody.sha | Should -Be ('a' * 40)
        $global:EpicPrFixture.MergeBody.merge_method | Should -BeExactly 'squash'
        $global:EpicPrFixture.Calls[-2] | Should -BeExactly 'Get git/ref/heads/main'
    }

    It 'completes the final merge preview without API mutations' {
        Invoke-PrFixture Merge -WhatIf
        $global:EpicPrFixture.Checks.Count | Should -Be 1
        $global:EpicPrFixture.Checks[0] | Should -Contain '--full'
        @($global:EpicPrFixture.Calls | Where-Object { $_ -match '^(Post|Patch|Put|Delete) ' }).Count | Should -Be 0
    }

    It 'preserves PR mode for an unlinked standalone documentation PR' {
        Set-EvidenceFixture PR
        $pr.head.ref = 'chore/verification-documentation'
        $pr.body = 'Documents local verification.'
        $routes['GraphQL PullRequestClosingIssues 301 '].data.repository.pullRequest.closingIssuesReferences = New-GitHubFixtureConnection

        $result = Invoke-PrFixture Inspect
        $result.ReadyToMerge | Should -BeTrue
        $result.RequiredVerificationMode | Should -BeExactly 'PR'
        $result.EpicIssueNumber | Should -BeNullOrEmpty
        (Invoke-PrFixture Merge).Merged | Should -BeTrue
        foreach ($check in $global:EpicPrFixture.Checks) { $check | Should -Not -Contain '--full' }
    }

    It 'preserves PR mode for a numbered standalone issue branch' {
        Set-EvidenceFixture PR
        $pr.head.ref = 'codex/issue-140-single-change'
        $pr.body = 'Closes #140'
        $issue = New-IssueFixture -Number 140 -State OPEN -StateReason ''
        $issue.body = 'A standalone issue.'
        $issue.subIssues = @{ totalCount = 0 }
        $routes['GraphQL PullRequestClosingIssues 301 '].data.repository.pullRequest.closingIssuesReferences = New-GitHubFixtureConnection -Nodes @($issue)
        $routes['GraphQL PullRequestEpicCandidate 140 '] = @{ data = @{ repository = @{ issue = $issue } } }

        $result = Invoke-PrFixture Inspect
        $result.ReadyToMerge | Should -BeTrue
        $result.RequiredVerificationMode | Should -BeExactly 'PR'
        (Invoke-PrFixture Merge).Merged | Should -BeTrue
        $global:EpicPrFixture.Checks[0] | Should -Not -Contain '--full'
    }

    It 'preserves preparatory PR issues and rejects a live closing reference added during merge' {
        Set-EvidenceFixture PR
        $pr.head.ref = 'chore/epic-preparation'
        $pr.body = 'Preparatory work for #140.'
        $issue = New-IssueFixture -Number 140 -State OPEN -StateReason ''
        $empty = New-GitHubFixtureConnection
        $routes['GraphQL PullRequestClosingIssues 301 '].data.repository.pullRequest.closingIssuesReferences = $empty
        $routes['Get issues/140'] = @{ state = 'open' }
        $noClosing = @{ data = @{ repository = @{ pullRequest = @{ closingIssuesReferences = $empty } } } }
        $nowClosing = @{ data = @{ repository = @{ pullRequest = @{
            closingIssuesReferences = New-GitHubFixtureConnection -Nodes @($issue)
        } } } }
        $routes['GraphQL  301 '] = New-FixtureResponseSequence $noClosing $nowClosing
        Invoke-PrFixture Merge -WhatIf -KeepOpen 140
        $global:EpicPrFixture.Calls | Should -Contain 'Get issues/140'
        $global:EpicPrFixture.Calls | Should -Not -Contain 'Put pulls/301/merge'

        $routes['GraphQL  301 '] = New-FixtureResponseSequence $noClosing $nowClosing
        { Invoke-PrFixture Merge -KeepOpen 140 } | Should -Throw '*would close issue #140*'
        $global:EpicPrFixture.Calls | Should -Not -Contain 'Put pulls/301/merge'
    }

    It 'finds an open required child on the second native page and prevents merge' {
        $routes['GraphQL EpicSubIssues 111 '] = New-FixtureIssuePage 'subIssues' (
            New-GitHubFixtureConnection -Nodes @((New-IssueFixture 112)) -Cursor 'second' -TotalCount 2)
        $routes['GraphQL EpicSubIssues 111 second'] = New-FixtureIssuePage 'subIssues' (
            New-GitHubFixtureConnection -Nodes @((New-IssueFixture -Number 113 -State OPEN -StateReason '')) -TotalCount 2)

        $result = Invoke-PrFixture Inspect
        $result.ReadyToMerge | Should -BeFalse
        $result.Blockers | Should -Contain 'Epic #111 required child #113 is open.'
        $global:EpicPrFixture.Calls | Should -Contain 'GraphQL EpicSubIssues 111 second'
        { Invoke-PrFixture Merge } | Should -Throw '*required child #113 is open*'
        $global:EpicPrFixture.Calls | Should -Not -Contain 'Put pulls/301/merge'
    }

    It 'blocks a truncated native child connection' {
        $routes['GraphQL EpicSubIssues 111 '] = New-FixtureIssuePage 'subIssues' (
            New-GitHubFixtureConnection -Nodes @((New-IssueFixture 112)) -TotalCount 2)
        { Invoke-PrFixture Merge } | Should -Throw '*native sub-issues has incomplete pagination*'
        $global:EpicPrFixture.Calls | Should -Not -Contain 'Put pulls/301/merge'
    }

    It 'blocks disagreement between the written order and native children' {
        $routes['GraphQL EpicSubIssues 111 '] = New-FixtureIssuePage 'subIssues' (
            New-GitHubFixtureConnection -Nodes @((New-IssueFixture 113), (New-IssueFixture 112)))
        $result = Invoke-PrFixture Inspect
        $result.ReadyToMerge | Should -BeFalse
        ($result.Blockers -join ' ') | Should -Match 'ordered children .* disagree with native sub-issues'
    }

    It 'recognizes a documented cancellation only with NOT_PLANNED closure' {
        $cancelled = New-IssueFixture -Number 113 -State CLOSED -StateReason NOT_PLANNED
        $routes['GraphQL EpicSubIssues 111 '] = New-FixtureIssuePage 'subIssues' (
            New-GitHubFixtureConnection -Nodes @((New-IssueFixture 112), $cancelled))
        $result = Invoke-PrFixture Inspect
        $result.ReadyToMerge | Should -BeFalse
        ($result.Blockers -join ' ') | Should -Match 'needs a COMPLETED closure or an explicit cancellation'

        $epic.body += @'

## Cancelled children

| Child | Decision | Impact |
| --- | --- | --- |
| #113 | Owner removed the optional fixture | Manual acceptance coverage remains. |
'@
        $result = Invoke-PrFixture Inspect
        $result.ReadyToMerge | Should -BeTrue
        $result.RequiredChildIssueNumbers | Should -Be 112
        $result.CancelledChildIssueNumbers | Should -Be 113

        $cancelled.stateReason = 'COMPLETED'
        $result = Invoke-PrFixture Inspect
        $result.ReadyToMerge | Should -BeFalse
        ($result.Blockers -join ' ') | Should -Match 'cancelled child #113 must be closed as NOT_PLANNED'
    }

    It 'rejects Full evidence when existing remote protection gates are unsatisfied' {
        $routes['Get branches/main/protection'] = @{
            required_status_checks = @{ contexts = @('independent-check') }
        }
        (Invoke-PrFixture Inspect).ReadyToMerge | Should -BeFalse
        { Invoke-PrFixture Merge } | Should -Throw '*missing required check*independent-check*'
        $global:EpicPrFixture.Calls | Should -Not -Contain 'Put pulls/301/merge'
    }

    It 'rejects a head change during merge before sending a request' {
        $latest = New-PrFixture
        $latest.head.sha = 'e' * 40
        $routes['Get pulls/301'] = New-FixtureResponseSequence $pr $latest
        { Invoke-PrFixture Merge } | Should -Throw '*head or base branch changed*'
        $global:EpicPrFixture.Calls | Should -Not -Contain 'Put pulls/301/merge'
    }

    It 'rejects a base SHA change during merge before sending a request' {
        $routes['Get git/ref/heads/main'] = New-FixtureResponseSequence @{
            object = @{ sha = 'b' * 40 }
        } @{
            object = @{ sha = 'e' * 40 }
        }
        { Invoke-PrFixture Merge } | Should -Throw '*Base advanced*'
        $global:EpicPrFixture.Calls | Should -Not -Contain 'Put pulls/301/merge'
    }

    It 'rejects an epic link lost after initial verification' {
        $route = 'GraphQL EpicLinkedBranches 111 '
        $routes[$route] = New-FixtureResponseSequence $routes[$route] (
            New-FixtureIssuePage 'linkedBranches' (New-GitHubFixtureConnection))
        { Invoke-PrFixture Merge } | Should -Throw '*not a linked integration branch*'
        $global:EpicPrFixture.Calls | Should -Not -Contain 'Put pulls/301/merge'
    }

    It 'rejects a downgrade to standalone if epic metadata and closing references disappear after inspection' {
        $latest = New-PrFixture
        $latest.body = 'Updated description'
        $routes['Get pulls/301'] = New-FixtureResponseSequence $pr $latest
        $route = 'GraphQL PullRequestClosingIssues 301 '
        $routes[$route] = New-FixtureResponseSequence $routes[$route] @{
            data = @{ repository = @{ pullRequest = @{
                closingIssuesReferences = New-GitHubFixtureConnection
            } } }
        }
        $nowStandalone = New-IssueFixture -Number 111 -State OPEN -StateReason ''
        $nowStandalone.body = 'Updated issue'
        $nowStandalone.subIssues = @{ totalCount = 0 }
        $route = 'GraphQL PullRequestEpicCandidate 111 '
        $routes[$route] = New-FixtureResponseSequence $routes[$route] @{
            data = @{ repository = @{ issue = $nowStandalone } }
        }

        { Invoke-PrFixture Merge } | Should -Throw '*PR epic scope changed*'
        $global:EpicPrFixture.Calls | Should -Not -Contain 'Put pulls/301/merge'
    }

    It 'blocks if the numbered epic branch lacks a native closing reference' {
        $pr.body = 'Missing closing reference'
        $routes['GraphQL PullRequestClosingIssues 301 '].data.repository.pullRequest.closingIssuesReferences = New-GitHubFixtureConnection
        $result = Invoke-PrFixture Inspect
        $result.ReadyToMerge | Should -BeFalse
        $result.RequiredVerificationMode | Should -BeNullOrEmpty
        ($result.Blockers -join ' ') | Should -Match 'no native closing reference to epic #111'
    }

    It 'blocks missing epic issue metadata' {
        $routes['GraphQL PullRequestEpicCandidate 111 '].data.repository.issue = $null
        { Invoke-PrFixture Merge } | Should -Throw '*Issue #111 is unavailable*'
        $global:EpicPrFixture.Calls | Should -Not -Contain 'Put pulls/301/merge'
    }

    It 'accepts the ordered list and native order of the actual #111 issue-body snapshot' {
        $epic.body = @'
## Outcome

An agent can resume an issue or epic from its number, explain the required checks and recommend the next action. Git supplies commit history, GitHub supplies current issue and pull request state, and a portable summary preserves local context. Running checks and changing GitHub state stay under the agent’s explicit control.

## Evidence

- The [epic workflow](https://github.com/RoyMatus/Swypent/blob/388b1f437209ee59f6f7c2e5303c5c90bd5c510f/publishing/CI.md#L42-L46) closes integrated children with commit evidence. The [issue script](https://github.com/RoyMatus/Swypent/blob/388b1f437209ee59f6f7c2e5303c5c90bd5c510f/tools/Update-Issue.ps1#L156-L158) currently requires a PR URL.
- A single fruit artwork change misses BoardFruitArtTest. A PR changing only Invoke-LocalChecks.ps1 selects full Android coverage while omitting its Python and Pester suites. See the [selector](https://github.com/RoyMatus/Swypent/blob/388b1f437209ee59f6f7c2e5303c5c90bd5c510f/tools/ci/select_checks.py#L165-L282) and [runner](https://github.com/RoyMatus/Swypent/blob/388b1f437209ee59f6f7c2e5303c5c90bd5c510f/tools/Invoke-LocalChecks.ps1#L165-L177).
- [Local test summaries](https://github.com/RoyMatus/Swypent/blob/388b1f437209ee59f6f7c2e5303c5c90bd5c510f/tools/Verify-Tests.ps1#L27-L36) live under ignored build output and include machine-specific details. A fresh checkout cannot recover them from Git.

## Ordered sub-issues

| Order | Work | Direct blockers | Priority |
| --- | --- | --- | --- |
| H1 | #112 · Close integrated child issues with verified commit evidence | None | High |
| H2 | #113 · Explain and correct check selection for changed files | None | High |
| H3 | #114 · Run and validate the same required checks | #113 | High |
| H4 | #115 · Require full verification for the final epic pull request | None | High |
| H5 | #116 · Capture task handoffs without local machine details | None | High |
| H6 | #117 · Transfer handoffs through a shared folder or a single file | #116 | Medium |
| H7 | #118 · Recommend the next action from Git, GitHub and handoffs | #112, #113, #115, #117 | High |
| H8 | #119 · Align agent instructions and templates with the epic workflow | #114, #118 | Medium |
| H9 | #120 · Verify end-to-end recovery and delivery in isolated fixtures | #114, #118 | High |

Start H1, H2, H4 and H5 independently when capacity permits. Integrate H1 first so the coordinator can use the verified script to close H1 itself. H3 can follow H2 and H6 can follow H5 independently. H7 needs the planning interface from H2. H8 and H9 can proceed in parallel once H3 and H7 are integrated. The table order is a scheduling preference. Only the listed blockers are technical dependencies.

## Delivery

- Give each child a separate worker, linked branch and worktree. Record ownership, resource budget and selected checks before implementation. The coordinator serializes heavy Gradle and device checks and integrates children into a dedicated epic branch.
- Start H1 and the epic branch from the same verified main commit. Integrate each child after focused checks, verify the integration commit, close the child with evidence and note that combined verification is pending. Keep one final PR to main.
- Use the existing process until H7 is available. Then compare its advice with this epic’s actual state, including a handoff to a different worktree. Retain the source reports before cleanup.

## Acceptance

- [ ] All nine required children are integrated, verified and closed with traceable evidence. Cancellations require an explicit scope decision and documented impact.
- [ ] A new agent can distinguish completed, stale, unknown and blocked work without triggering builds or network writes during inspection.
- [ ] A shared-folder handoff and a manual transfer give equivalent advice. Repeated, delayed and conflicting copies preserve independent results. Summaries omit secrets, source, full logs, local paths and device identifiers.
- [ ] The runner and validator agree on mandatory checks. Independent fixtures reject missing tool suites, stale evidence and a PR-mode report for the final epic.
- [ ] After child closure, verify the clean final PR head against current main with the local Windows Full gate, the PR number, Sonar Quality Gate and API 35 Android regression. Merge only through Manage-PullRequest.ps1 with a fresh read of head and base.
- [ ] Verify closure and post one consolidated evidence summary. Link the development review for substantial cross-issue findings. Report actual results, reuse, limitations and failures.

## Boundaries

Keep game behavior, artwork, dependency upgrades, main protections and publishing unchanged. No release, phone installation, hosted CI or automatic execution of recommended actions. The owner chooses the folder and sync service. Real two-computer delivery needs separate observation.

RoyMatus owns delivery. Track this epic in Backlog with High priority and no scheduled milestone.
'@
        $epic.subIssues.totalCount = 9
        $children = @(112..120 | ForEach-Object { New-IssueFixture $_ })
        $routes['GraphQL EpicSubIssues 111 '] = New-FixtureIssuePage 'subIssues' (
            New-GitHubFixtureConnection -Nodes $children[0..4] -Cursor 'remaining' -TotalCount 9)
        $routes['GraphQL EpicSubIssues 111 remaining'] = New-FixtureIssuePage 'subIssues' (
            New-GitHubFixtureConnection -Nodes $children[5..8] -TotalCount 9)
        $result = Invoke-PrFixture Inspect
        $result.ReadyToMerge | Should -BeTrue
        $result.RequiredChildIssueNumbers | Should -Be @(112..120)
    }

    It 'rejects evidence changed to PR mode between the first and last merge checks' {
        $routes['Get pulls/301'] = {
            if (($global:EpicPrFixture.Calls | Where-Object { $_ -eq 'Get pulls/301' }).Count -eq 2) {
                @{ mode = 'PR'; selection = @{ mode = 'full' } } | ConvertTo-Json |
                    Set-Content $global:EpicPrFixture.EvidencePath
            }
            $global:EpicPrFixture.PullRequest
        }
        { Invoke-PrFixture Merge } | Should -Throw '*evidence rejected*'
        $global:EpicPrFixture.Checks.Count | Should -Be 2
        $global:EpicPrFixture.Checks[1] | Should -Contain '--full'
        $global:EpicPrFixture.Calls | Should -Not -Contain 'Put pulls/301/merge'
    }

    It 'checks a child again if it is reopened before the merge request' {
        $open = New-IssueFixture -Number 113 -State OPEN -StateReason ''
        $route = 'GraphQL EpicSubIssues 111 '
        $routes[$route] = New-FixtureResponseSequence $routes[$route] (New-FixtureIssuePage 'subIssues' (
            New-GitHubFixtureConnection -Nodes @((New-IssueFixture 112), $open)))
        { Invoke-PrFixture Merge } | Should -Throw '*required child #113 is open*'
        $global:EpicPrFixture.Calls | Should -Not -Contain 'Put pulls/301/merge'
    }
}
