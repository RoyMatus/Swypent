BeforeAll {
    $tools = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
    $fixture = Join-Path $PSScriptRoot 'fixtures/harness'
    $expected = Get-Content (Join-Path $fixture 'expected.json') -Raw | ConvertFrom-Json
    $python = Get-Command python, python3 -CommandType Application -All -ErrorAction SilentlyContinue |
        Where-Object { $_.Source -notmatch '[\\/]Microsoft[\\/]WindowsApps[\\/]' } |
        Select-Object -First 1 -ExpandProperty Source
    if (!$python) {
        $runtime = Join-Path $HOME '.cache/codex-runtimes/codex-primary-runtime/dependencies/python/python.exe'
        if (Test-Path -LiteralPath $runtime) { $python = $runtime }
    }
    if (!$python) { throw 'Harness acceptance requires Python 3 on PATH.' }

    $producer = (New-Item -ItemType Directory -Path (Join-Path $TestDrive 'producer')).FullName
    $consumer = Join-Path $TestDrive 'consumer'
    function Invoke-HarnessGit([string]$Root) {
        $output = & git -C $Root @args
        if ($LASTEXITCODE -ne 0) { throw "Git fixture command failed: $args" }
        $output
    }
    function Add-HarnessCommit($Name, $Content) {
        $file = Join-Path $producer $Name
        New-Item -ItemType Directory -Force -Path (Split-Path $file) | Out-Null
        Set-Content -LiteralPath $file -Value $Content
        Invoke-HarnessGit $producer add -- $Name
        Invoke-HarnessGit $producer commit --quiet -m $Content
        Invoke-HarnessGit $producer rev-parse HEAD
    }
    Invoke-HarnessGit $producer init -q -b main
    Invoke-HarnessGit $producer config user.name Fixture
    Invoke-HarnessGit $producer config user.email fixture@example.invalid
    Invoke-HarnessGit $producer config commit.gpgsign false
    Invoke-HarnessGit $producer config core.hooksPath (Join-Path $TestDrive 'no-hooks')
    $main = Add-HarnessCommit 'README.md' 'Base'
    $epicBranch = 'codex/issue-95-epic'
    $geometryBranch = 'codex/issue-96-geometry'
    $fruitBranch = 'codex/issue-97-fruit'
    $standaloneBranch = 'codex/issue-98-tool'
    Invoke-HarnessGit $producer switch -q -c $geometryBranch
    $geometry = Add-HarnessCommit 'geometry.md' 'Geometry delivered'
    Invoke-HarnessGit $producer switch -q -c $epicBranch main
    Invoke-HarnessGit $producer merge --quiet --no-ff -m 'Integrate geometry' $geometryBranch
    $integration = Invoke-HarnessGit $producer rev-parse HEAD
    Invoke-HarnessGit $producer switch -q -c $fruitBranch
    $testedFruit = Add-HarnessCommit $expected.fruit 'Checked fruit pixels'
    $changedFruit = Add-HarnessCommit $expected.fruit 'Revised fruit pixels'
    Invoke-HarnessGit $producer switch -q -c $standaloneBranch main
    $standalone = Add-HarnessCommit $expected.toolPath 'Standalone tool change'
    Copy-Item -LiteralPath $producer -Destination $consumer -Recurse

    # Execute the shipping entry points from the receiver's repository. Keep the
    # fixture's tool installation outside the tracked synthetic change set.
    $receiverTools = Join-Path $consumer 'tools'
    Copy-Item (Join-Path $tools 'harness') $receiverTools -Recurse
    foreach ($name in 'Get-TaskGuidance.ps1', 'Save-TaskHandoff.ps1', 'Manage-PullRequest.ps1', 'LocalVerification.psm1') {
        Copy-Item (Join-Path $tools $name) $receiverTools
    }
    # Keep the private Contents API entirely inside the synthetic receiver.
    Add-Content (Join-Path $receiverTools 'harness/HandoffStore.psm1') @'
function Invoke-WebRequest {
    param($Uri,$Method,$Headers,$MaximumRedirection,$TimeoutSec,$ErrorAction,$SkipHttpErrorCheck,$Body,$ContentType)
    $state = $global:HarnessWorkflowFixture
    $base = 'https://api.github.com/repos/RoyMatus/Swypent-Handoffs'
    if ($Uri -ceq $base -and $Method -ceq 'Get') {
        $data = @{ full_name = 'RoyMatus/Swypent-Handoffs'; id = 1499444651; private = $true
            visibility = 'private'; default_branch = 'main'; archived = $false; disabled = $false }
    } elseif ($Uri -ceq "$base/contents/epics/95.json?ref=main" -and $Method -ceq 'Get') {
        if (!$state.Checkpoint) { return @{ StatusCode = 404 } }
        $data = $state.Checkpoint
    } elseif ($Uri -ceq "$base/contents/epics/95.json" -and $Method -ceq 'Put') {
        $payload = $Body | ConvertFrom-Json
        if ($state.Checkpoint -and $payload.sha -cne $state.Checkpoint.sha) { return @{ StatusCode = 409 } }
        $bytes = [Convert]::FromBase64String($payload.content)
        $prefix = [Text.Encoding]::ASCII.GetBytes("blob $($bytes.Length)`0")
        $hash = [Convert]::ToHexString([Security.Cryptography.SHA1]::HashData([byte[]]($prefix + $bytes)))
        $data = @{ path = 'epics/95.json'; type = 'file'; size = $bytes.Length; encoding = 'base64'
            content = $payload.content; sha = $hash.ToLowerInvariant() }
        $state.Checkpoint = $data
    } else { throw 'Unexpected private GitHub route' }
    @{ StatusCode = 200; Content = ($data | ConvertTo-Json -Compress) }
}
'@
    Copy-Item (Join-Path $tools 'ci') $receiverTools -Recurse
    Copy-Item (Join-Path $fixture 'Update-Issue.ps1') $receiverTools
    $api = (Get-Content (Join-Path $fixture 'GitHub-Transport.ps1') -Raw) +
        [Environment]::NewLine + (Get-Content (Join-Path $tools 'GitHub-Api.psm1') -Raw)
    Set-Content (Join-Path $receiverTools 'GitHub-Api.psm1') $api
    Add-Content (Join-Path $consumer '.git/info/exclude') "/tools/"
    Import-Module (Join-Path $receiverTools 'harness/TaskSummary.psm1') -Force

    $sender = (New-Item -ItemType Directory (Join-Path $TestDrive 'sender-handoffs')).FullName
    $recipient = (New-Item -ItemType Directory (Join-Path $TestDrive 'received-handoffs')).FullName
    $geometrySummary = New-TaskSummary -Repository RoyMatus/Swypent -Issue 96 -ParentIssue 95 -Dirty $false -BaseCommit $main -TestedCommit $geometry -IntegrationCommit $integration
    $firstFruit = New-TaskSummary -Repository RoyMatus/Swypent -Issue 97 -ParentIssue 95 -Dependencies 96 -Dirty $false -BaseCommit $integration -TestedCommit $testedFruit
    $nextFruit = New-TaskSummary -Repository RoyMatus/Swypent -Issue 97 -ParentIssue 95 -Dependencies 96 -Dirty $false -BaseCommit $integration -TestedCommit $changedFruit -PredecessorId $firstFruit.snapshotId
    foreach ($row in @(@('geometry', $geometrySummary), @('fruit-checked', $firstFruit), @('fruit-revised', $nextFruit))) {
        ConvertTo-TaskSummaryJson $row[1] | Set-Content (Join-Path $sender "$($row[0]).json")
    }
    foreach ($row in @(@('geometry', $geometry, 'Focused geometry'), @('fruit', $testedFruit, 'BoardFruitArtTest'))) {
        @{ commit = $row[1]; checks = @(@{ name = $row[2]; result = 'passed'; durationSeconds = 1.5; count = 1 }) } |
            ConvertTo-Json -Depth 5 | Set-Content (Join-Path $recipient "$($row[0])-report.json")
    }

    $previousToken = $env:GH_TOKEN
    $previousBytecode = $env:PYTHONDONTWRITEBYTECODE
    $env:GH_TOKEN = 'local-fixture-token'
    $env:PYTHONDONTWRITEBYTECODE = '1'

    function Invoke-HarnessAdvice([int]$Issue, [hashtable]$Parameters = @{}) {
        & (Join-Path $receiverTools 'Get-TaskGuidance.ps1') -IssueNumber $Issue -Python $python -Format Object @Parameters
    }
    function Receive-HarnessSnapshot([string]$Name, [string]$Folder) {
        $manual = Join-Path $recipient "$Name.json"
        Copy-Item (Join-Path $sender "$Name.json") $manual
        & (Join-Path $receiverTools 'Save-TaskHandoff.ps1') -SourcePath $manual -StoreRoot $Folder
    }
    function New-HarnessConnection([object[]]$Nodes = @(), [int]$TotalCount = $Nodes.Count) {
        @{ nodes = $Nodes; totalCount = $TotalCount; pageInfo = @{ hasNextPage = $false } }
    }
    function New-HarnessIssueNode([int]$Number, [string]$Body = '') {
        @{ number = $Number; id = "FIXTURE_$Number"; body = $Body; state = 'CLOSED'; stateReason = 'COMPLETED'
            repository = @{ nameWithOwner = 'RoyMatus/Swypent' }; subIssues = @{ totalCount = 0 } }
    }
    function Write-HarnessPrReport($Directory, $Head, $Base, $Stages = $expected.toolStages, $Selection = $expected.toolSelection) {
        New-Item -ItemType Directory -Force $Directory | Out-Null
        $log = Join-Path $Directory 'fixture.log'
        Set-Content $log 'Synthetic tooling result'
        $report = Join-Path $Directory 'evidence.json'
        @{
            schema = 1; platform = 'Windows'; mode = 'PR'; result = 'passed'; head = $Head; base = $Base
            selection = $Selection
            files = @{ 'fixture.log' = (Get-FileHash $log -Algorithm SHA256).Hash.ToLowerInvariant() }
            checks = @($Stages | ForEach-Object { @{ name = $_; result = 'passed'; log = 'fixture.log'; durationSeconds = 1.5 } })
        } | ConvertTo-Json -Depth 5 | Set-Content $report
        $report
    }
    function Invoke-HarnessPr([string]$Action, [string]$Evidence, [hashtable]$Parameters = @{}) {
        & (Join-Path $receiverTools 'Manage-PullRequest.ps1') -Action $Action -PullRequestNumber 301 -Python $python -EvidencePath $Evidence @Parameters
    }
}

AfterAll {
    # Release only the fixture's modules before other suites mock the real GitHub API.
    if ($receiverTools) {
        $prefix = $receiverTools + [IO.Path]::DirectorySeparatorChar
        Get-Module -All | Where-Object { $_.Path -and $_.Path.StartsWith($prefix, [StringComparison]::OrdinalIgnoreCase) } |
            Remove-Module
    }
    $env:GH_TOKEN = $previousToken
    $env:PYTHONDONTWRITEBYTECODE = $previousBytecode
    Remove-Variable HarnessWorkflowFixture -Scope Global -ErrorAction SilentlyContinue
    foreach ($checkout in $producer, $consumer) {
        if ($checkout) {
            Get-ChildItem (Join-Path $checkout '.git/objects') -File -Recurse -Force -ErrorAction SilentlyContinue |
                Where-Object IsReadOnly | ForEach-Object { $_.IsReadOnly = $false }
        }
    }
}

Describe 'Integrated harness workflow' {
    BeforeEach {
        $work = (New-Item -ItemType Directory (Join-Path $TestDrive ([guid]::NewGuid()))).FullName
        $store = Join-Path $work 'store'
        $report = Join-Path $recipient 'geometry-report.json'
        $body = @'
## Ordered sub-issues
| Order | Work |
| --- | --- |
| H1 | #96 |
| H2 | #97 |
'@
        $repo = @{ full_name = 'RoyMatus/Swypent' }
        $pr = @{
            number = 301; state = 'open'; merged = $false; draft = $false
            mergeable = $true; mergeable_state = 'clean'; body = 'Closes #98'
            head = @{ ref = $standaloneBranch; sha = $standalone; repo = $repo }
            base = @{ ref = 'main'; sha = $main; repo = $repo }
        }
        $closing = @{ closingIssuesReferences = New-HarnessConnection @((New-HarnessIssueNode 98)) }
        $routes = @{
            'Get pulls/301' = $pr
            'Get issues/97' = @{ state = 'open' }
            'Get issues/96/sub_issues?per_page=100&page=1' = @()
            'Get issues/97/sub_issues?per_page=100&page=1' = @()
            'Get issues/98/sub_issues?per_page=100&page=1' = @()
            'Get branches/main/protection' = @{}
            'Get rules/branches/main?per_page=100&page=1' = @()
            'GraphQL PullRequestClosingIssues 301' = @{ data = @{ repository = @{ pullRequest = $closing } } }
            'GraphQL  301' = @{ data = @{ repository = @{ pullRequest = $closing } } }
            'GraphQL PullRequestEpicCandidate 98' = @{ data = @{ repository = @{ issue = (New-HarnessIssueNode 98) } } }
        }
        foreach ($head in $standalone, $integration) {
            $routes["Get commits/$head/check-runs?per_page=100"] = @{ check_runs = @(); total_count = 0 }
            $routes["Get commits/$head/status?per_page=100"] = @{ statuses = @(); total_count = 0 }
        }
        foreach ($row in @(@('main', $main), @($epicBranch, $integration), @($geometryBranch, $geometry),
                           @($fruitBranch, $changedFruit), @($standaloneBranch, $standalone))) {
            $routes["Get git/ref/heads/$($row[0])"] = @{ ref = "refs/heads/$($row[0])"; object = @{ sha = $row[1]; type = 'commit' } }
        }
        $global:HarnessWorkflowFixture = @{
            Routes = $routes; Children = @(96, 97); Checkpoint = $null
            Unexpected = [System.Collections.Generic.List[string]]::new()
            Calls = [System.Collections.Generic.List[string]]::new()
            Issues = @{
                95 = @{ Issue = 'RoyMatus/Swypent#95'; State = 'open'; ProjectStatus = 'In Progress'; ProjectWorkType = 'Epic'
                    Body = $body; LinkedBranches = @($epicBranch); CompletionCommentUrls = @() }
                96 = @{ Issue = 'RoyMatus/Swypent#96'; State = 'open'; ProjectStatus = 'In Progress'; ParentIssue = 95
                    LinkedBranches = @($geometryBranch); CompletionCommentUrls = @() }
                97 = @{ Issue = 'RoyMatus/Swypent#97'; State = 'open'; ProjectStatus = 'Testing'; ParentIssue = 95; BlockedBy = @(96)
                    LinkedBranches = @($fruitBranch); CompletionCommentUrls = @() }
                98 = @{ Issue = 'RoyMatus/Swypent#98'; State = 'open'; ProjectStatus = 'Testing'
                    LinkedBranches = @($standaloneBranch); CompletionCommentUrls = @() }
            }
        }
    }

    AfterEach {
        $global:HarnessWorkflowFixture.Unexpected | Should -BeNullOrEmpty
    }

    It 'restores by number, carries sibling progress and rejects a stale computer' {
        $cli = Join-Path $receiverTools 'Save-TaskHandoff.ps1'
        $params = @{ EpicNumber = 95; Python = $python; ExpectedSnapshotId = 'new'; NextStep = 'Check geometry' }
        $initialBranch = Invoke-HarnessGit $consumer branch --show-current
        try {
            Invoke-HarnessGit $consumer switch -q $epicBranch
            & $cli @params -WhatIf
            $global:HarnessWorkflowFixture.Checkpoint | Should -BeNullOrEmpty
            $first = & $cli @params
            $first.Status | Should -Be 'VerifiedOnGitHub'
            $params.ExpectedSnapshotId = $first.SnapshotId
            Invoke-HarnessGit $consumer switch -q $geometryBranch
            $params.IssueNumber = 96
            $params.NextStep = 'Review the geometry'
            $portable = Join-Path $work 'checks.json'
            (Get-Content $report -Raw).Replace('Focused geometry','FocusedGeometry') | Set-Content $portable
            $second = & $cli @params -ReportPath $portable -Reasons @{ FocusedGeometry = 'Check geometry' }
            $params.IssueNumber = 97
            $params.NextStep = 'Check fruit'
            Invoke-HarnessGit $consumer switch -q $fruitBranch
            { & $cli @params } | Should -Throw '*Stale handoff*'
            $params.ExpectedSnapshotId = $second.SnapshotId
            $third = & $cli @params
            $view = Invoke-HarnessAdvice 95 @{ GitHubHandoff = $true; HostChanged = $true }
            $view.Handoff.SnapshotId | Should -BeExactly $third.SnapshotId
            $view.Task.Handoff.nextStep | Should -BeExactly 'Check geometry'
            $view.Children[0].Handoff.nextStep | Should -BeExactly 'Review the geometry'
            $view.Children[0].Handoff.checks[0].count | Should -Be 1
            $view.Children[0].PassingScopedEvidence | Should -BeFalse
            $view.Children[1].Handoff.nextStep | Should -BeExactly 'Check fruit'
            $view.Children[1].Recommendation.Code | Should -BeExactly $expected.recovery.blocked
            $view.HostAssessment | Should -Match 'Get-ExecutionProfile'
        } finally { Invoke-HarnessGit $consumer switch -q $initialBranch }
    }

    It 'reads the real dependency and identifies the stale fruit check with the focused replacement' {
        $null = Receive-HarnessSnapshot fruit-checked $store
        $epic = Invoke-HarnessAdvice 95
        $epic.PreferredOrder -join ',' | Should -BeExactly '96,97'
        $fruit = $epic.Children | Where-Object IssueNumber -eq 97
        $fruit.TechnicalDependencies.IssueNumber | Should -Be 96
        $fruit.TechnicalDependencies.Satisfied | Should -BeFalse
        $fruit.Recommendation.Code | Should -BeExactly $expected.recovery.blocked

        $state = $global:HarnessWorkflowFixture
        $state.Issues[96].State = 'closed'
        $state.Issues[96].StateReason = 'completed'
        $result = Invoke-HarnessAdvice 97 @{ StoreRoot = $store; ReportPath = (Join-Path $recipient 'fruit-report.json') }
        $result.Task.TechnicalDependencies.Satisfied | Should -BeTrue
        $result.Task.Reports.State | Should -BeExactly 'StaleHead'
        $result.Task.Stale.Handoff | Should -Contain $testedFruit
        $result.Task.Git.Head | Should -Be $changedFruit
        $result.Recommendation.Code | Should -BeExactly $expected.recovery.stale
        $result.Task.CheckPlan.android_classes -join ',' | Should -BeExactly ($expected.fruitClasses -join ',')
        $result.Task.CheckPlan.suggested_stages | Should -Contain 'focused-android'
    }

    It 'recovers only the missing comment after closure and gives no repeated completion action' {
        $null = Receive-HarnessSnapshot geometry $store
        $state = $global:HarnessWorkflowFixture
        $state.Issues[96].State = 'closed'
        $state.Issues[96].StateReason = 'completed'
        $parameters = @{ StoreRoot = $store; ReportPath = $report }
        $result = Invoke-HarnessAdvice 96 $parameters
        $result.Task.Git.Integration.Commit | Should -Be $integration
        $result.Task.Git.Integration.Status | Should -BeExactly 'Verified'
        $result.Recommendation.Code | Should -BeExactly $expected.recovery.commentMissing
        # The fixture stands in for a different agent completing the missing step.
        $state.Issues[96].CompletionCommentUrls = @('https://example.invalid/evidence-comment')
        foreach ($repeat in 1, 2) {
            (Invoke-HarnessAdvice 96 $parameters).Recommendation.Code | Should -BeExactly $expected.recovery.commentPresent
        }
    }

    It 'deduplicates delivery, resolves a late predecessor, and stops on competing versions or unavailable GitHub' {
        $revised = Receive-HarnessSnapshot fruit-revised $store
        $manual = Join-Path $recipient 'fruit-revised.json'
        $gap = Invoke-HarnessAdvice 97 @{ StoreRoot = $store; HandoffPath = $manual }
        $gap.Handoff.Lineage | Should -BeExactly 'MissingPredecessor'
        (Receive-HarnessSnapshot fruit-revised $store).Status | Should -BeExactly 'AlreadyPresent'
        $null = Receive-HarnessSnapshot fruit-checked $store
        $received = Invoke-HarnessAdvice 97 @{ StoreRoot = $store; HandoffPath = $manual }
        $received.Handoff.Lineage | Should -BeExactly 'Complete'
        $received.Handoff.SnapshotId | Should -Be $revised.SnapshotId
        $received.Handoff.Conflict | Should -BeFalse

        $competing = New-TaskSummary -Repository RoyMatus/Swypent -Issue 97 -ParentIssue 95 -Dependencies 96 -Dirty $false -BaseCommit $integration -TestedCommit $testedFruit -PredecessorId $firstFruit.snapshotId
        $competingFile = Join-Path $work 'competing.json'
        ConvertTo-TaskSummaryJson $competing | Set-Content $competingFile
        $result = Invoke-HarnessAdvice 97 @{ StoreRoot = $store; HandoffPath = $competingFile }
        $result.Handoff.Conflict | Should -BeTrue
        $result.Handoff.AffectedIssues | Should -Contain 97
        $result.Recommendation.Code | Should -BeExactly $expected.recovery.conflict

        $global:HarnessWorkflowFixture.Unavailable = $true
        $unavailable = Invoke-HarnessAdvice 97 @{ StoreRoot = $store }
        $unavailable.Recommendation.Code | Should -BeExactly $expected.recovery.offline
        $unavailable.Task.State | Should -BeNullOrEmpty
    }

    It 'validates standalone delivery and guards a preparatory PR that must leave the issue open' {
        $evidence = Write-HarnessPrReport $work $standalone $main
        $status = Invoke-HarnessAdvice 98 @{ PullRequestNumber = 301; PullRequestEvidencePath = $evidence }
        $status.Recommendation.Code | Should -BeExactly 'ReviewMergeGate'
        (Invoke-HarnessPr Inspect $evidence).RequiredVerificationMode | Should -BeExactly 'PR'

        $pr.body = 'Preparation for #97'
        $closing.closingIssuesReferences = New-HarnessConnection
        Invoke-HarnessPr Merge $evidence @{ WhatIf = $true; KeepOpenIssueNumbers = @(97) }
        $global:HarnessWorkflowFixture.Calls | Should -Contain 'Get issues/97'
        $closing.closingIssuesReferences = New-HarnessConnection @((New-HarnessIssueNode 97))
        $routes['GraphQL PullRequestEpicCandidate 97'] = @{ data = @{ repository = @{ issue = (New-HarnessIssueNode 97) } } }
        { Invoke-HarnessPr Merge $evidence @{ WhatIf = $true; KeepOpenIssueNumbers = @(97) } } |
            Should -Throw '*would close issue #97*'
    }

    It 'rejects incomplete native children and PR-mode evidence for the final epic' {
        $state = $global:HarnessWorkflowFixture
        $state.Children = @(96)
        $result = Invoke-HarnessAdvice 95
        $result.EpicScopeVerified | Should -BeFalse
        $result.Recommendation.Code | Should -BeExactly 'ConfirmEpicScope'

        $pr.head.ref = $epicBranch
        $pr.head.sha = $integration
        $pr.body = 'Closes #95'
        $epic = New-HarnessIssueNode 95 $body
        $epic.state = 'OPEN'
        $epic.subIssues.totalCount = 2
        $closing.closingIssuesReferences = New-HarnessConnection @($epic)
        $routes['GraphQL PullRequestEpicCandidate 95'] = @{ data = @{ repository = @{ issue = $epic } } }
        $routes['GraphQL EpicLinkedBranches 95'] = @{ data = @{ repository = @{ issue = @{
            id = $epic.id; linkedBranches = New-HarnessConnection @(@{ id = 'FIXTURE_BRANCH'; ref = @{
                name = $epicBranch; repository = @{ nameWithOwner = 'RoyMatus/Swypent' }
            } })
        } } } }
        $native = @{ id = $epic.id; subIssues = New-HarnessConnection @((New-HarnessIssueNode 96)) -TotalCount 2 }
        $routes['GraphQL EpicSubIssues 95'] = @{ data = @{ repository = @{ issue = $native } } }
        $documentationSelection = @{ mode = 'none'; jvm = ''; android = ''; github_scripts = 'false'
            release_scripts = 'false'; ci_scripts = 'false'; windows_release_tools = 'false' }
        $evidence = Write-HarnessPrReport $work $integration $main @('whitespace') $documentationSelection
        $incomplete = Invoke-HarnessPr Inspect $evidence
        $incomplete.ReadyToMerge | Should -BeFalse
        $incomplete.Blockers -join ' ' | Should -Match 'incomplete pagination'

        $native.subIssues = New-HarnessConnection @((New-HarnessIssueNode 96), (New-HarnessIssueNode 97))
        Invoke-HarnessGit $consumer switch -q --detach $integration
        try {
            & $python -B (Join-Path $receiverTools 'ci/local_verification.py') validate --root $consumer `
                --head $integration --base $main --evidence $evidence
            $LASTEXITCODE | Should -Be 0
            $wrongMode = Invoke-HarnessPr Inspect $evidence
            $wrongMode.ReadyToMerge | Should -BeFalse
            $wrongMode.RequiredVerificationMode | Should -BeExactly 'Full'
            $wrongMode.Blockers | Should -Contain 'Local verification evidence rejected.'
        } finally {
            Invoke-HarnessGit $consumer switch -q $standaloneBranch
        }
    }
}
