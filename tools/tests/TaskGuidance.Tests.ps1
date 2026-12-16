BeforeAll {
    $fixtureRoot = (New-Item -ItemType Directory -Path (Join-Path $TestDrive 'checkout')).FullName
    function Invoke-FixtureGit {
        $result = & git -C $fixtureRoot @args
        if ($LASTEXITCODE -ne 0) { throw "Git fixture command failed: $args" }
        $result
    }
    function Add-FixtureCommit($Name, $Content) {
        Set-Content -LiteralPath (Join-Path $fixtureRoot $Name) -Value $Content
        $null = Invoke-FixtureGit add -- $Name
        $null = Invoke-FixtureGit commit --quiet -m "Update $Name"
        Invoke-FixtureGit rev-parse HEAD
    }
    $null = Invoke-FixtureGit init --quiet --initial-branch main
    $null = Invoke-FixtureGit config user.name Fixture
    $null = Invoke-FixtureGit config user.email fixture@example.test
    $null = Invoke-FixtureGit config commit.gpgsign false
    $main = Add-FixtureCommit 'main.md' 'Shared ancestor'
    $null = Invoke-FixtureGit switch --quiet -c codex/issue-11-child
    $source = Add-FixtureCommit 'child.md' 'Child work'
    $null = Invoke-FixtureGit switch --quiet -c moving
    $sourceAfter = Add-FixtureCommit 'revision.md' 'New child head'
    $null = Invoke-FixtureGit switch --quiet main
    $mainAfter = Add-FixtureCommit 'advanced.md' 'Main advanced'
    $null = Invoke-FixtureGit switch --quiet -c codex/issue-10-epic $main
    $epicBase = Add-FixtureCommit 'earlier.md' 'Earlier epic work'
    $null = Invoke-FixtureGit cherry-pick $source
    $integration = Invoke-FixtureGit rev-parse HEAD
    $toolRoot = (New-Item -ItemType Directory -Path (Join-Path $fixtureRoot 'tools')).FullName
    $null = New-Item -ItemType Directory -Path (Join-Path $toolRoot 'harness')
    $null = New-Item -ItemType Directory -Path (Join-Path $toolRoot 'ci')
    Copy-Item (Join-Path $PSScriptRoot '../harness/*.psm1') (Join-Path $toolRoot 'harness')
    Copy-Item (Join-Path $PSScriptRoot '../ci/check_plan.py') (Join-Path $toolRoot 'ci')
    Copy-Item (Join-Path $PSScriptRoot '../Get-TaskGuidance.ps1') $toolRoot
    $entry = Join-Path $toolRoot 'Get-TaskGuidance.ps1'
    foreach ($command in 'Invoke-LocalChecks','Verify-Tests','Publish-LocalRelease','Build-Release') {
        Set-Content -LiteralPath (Join-Path $toolRoot "$command.ps1") -Value @'
$global:GuidanceFixture.Heavyweight.Add($PSCommandPath)
throw 'Unexpected heavyweight command.'
'@
    }
    # Fixture services accept only the read-only entry points and record every invocation.
    Set-Content -LiteralPath (Join-Path $toolRoot 'Update-Issue.ps1') -Value @'
[CmdletBinding()]
param($IssueNumber, $Repository, [switch]$Inspect, [switch]$IncludeContent, $ProjectNumber)
$state = $global:GuidanceFixture
if (!$Inspect -or !$IncludeContent -or ($ProjectNumber -and $ProjectNumber -ne 9)) {
    $state.Writes.Add("Issue $IssueNumber")
    throw 'Unsafe issue invocation.'
}
$state.IssueReads.Add([pscustomobject]@{ Number = $IssueNumber; Project = $ProjectNumber })
if ($state.Unavailable) { throw 'Fixture GitHub outage.' }
[pscustomobject]$state.Issues[[int]$IssueNumber]
'@
    Set-Content -LiteralPath (Join-Path $toolRoot 'Manage-PullRequest.ps1') -Value @'
[CmdletBinding()]
param($Action, $Repository, $PullRequestNumber, $EvidencePath, $Python)
$state = $global:GuidanceFixture
if ($Action -ne 'Inspect') {
    $state.Writes.Add("PR $Action")
    throw 'Unsafe PR invocation.'
}
$state.PRReads.Add([pscustomobject]@{ Number = $PullRequestNumber; Evidence = $EvidencePath })
[pscustomobject]$state.PR
'@
    Set-Content -LiteralPath (Join-Path $toolRoot 'GitHub-Api.psm1') -Value @'
function New-GitHubClient { param($Repository) @{ Repository = $Repository } }
function Invoke-GitHubRestPaged {
    param($Client, $Path)
    $state = $global:GuidanceFixture
    $state.RestReads.Add($Path)
    if ($Path -match '^issues/(\d+)/sub_issues$') {
        if ([int]$Matches[1] -eq 10) {
            foreach ($child in $state.NativeChildren) {
                @{ number = $child; html_url = "https://github.com/$($Client.Repository)/issues/$child" }
            }
        }
        return
    }
    if ($Path -like 'pulls?state=open&head=*') { return }
    throw "Unexpected fixture read $Path"
}
function Invoke-GitHubRest {
    param($Client, $Method, $Path)
    $state = $global:GuidanceFixture
    if ($Method -ne 'Get') {
        $state.Writes.Add($Method)
        throw 'Unexpected write.'
    }
    $state.RestReads.Add($Path)
    $branch = $Path -replace '^git/ref/heads/', ''
    return @{ ref = "refs/heads/$branch"; object = @{ type = 'commit'; sha = $state.Refs[$branch] } }
}
'@
    Import-Module (Join-Path $toolRoot 'harness/TaskSummary.psm1') -Force
    Import-Module (Join-Path $toolRoot 'harness/HandoffStore.psm1') -Force
    $store = (New-Item -ItemType Directory -Path (Join-Path $TestDrive 'store')).FullName
    $manual = Join-Path $TestDrive 'manual.json'
    $single = Join-Path $TestDrive 'single.json'
    $overlapFile = Join-Path $TestDrive 'overlap.json'
    $different = Join-Path $TestDrive 'different.json'
    $report = Join-Path $TestDrive 'actual-checks.json'
    $gate = Join-Path $TestDrive 'pr-evidence.json'
    @{ commit = $source; checks = @(@{ name = 'Pester 6.2.0 focused local tool tests'
        result = 'passed'; durationSeconds = 1.25; count = 6 }) } |
        ConvertTo-Json -Depth 6 | Set-Content -LiteralPath $report
    $task11 = New-TaskSummary -Repository RoyMatus/Swypent -Issue 11 -ParentIssue 10 -BaseCommit $main -TestedCommit $source -IntegrationCommit $integration -Dirty $false -OwnedFiles child.md
    $task12 = New-TaskSummary -Repository RoyMatus/Swypent -Issue 12 -ParentIssue 10 -OwnedFiles separate.md
    $task13 = New-TaskSummary -Repository RoyMatus/Swypent -Issue 13 -ParentIssue 10 -Dependencies 12 -OwnedFiles shared.md
    $overlapping12 = New-TaskSummary -Repository RoyMatus/Swypent -Issue 12 -ParentIssue 10 -OwnedFiles shared.md
    $predecessor = New-EpicTaskSummary -Repository RoyMatus/Swypent -EpicIssue 10 -Tasks @($task11, $task12)
    $epic = New-EpicTaskSummary -Repository RoyMatus/Swypent -EpicIssue 10 -Tasks @($task11, $task12, $task13) -PredecessorId $predecessor.snapshotId
    $competing = New-EpicTaskSummary -Repository RoyMatus/Swypent -EpicIssue 10 -Tasks @($task11, $overlapping12, $task13) -PredecessorId $predecessor.snapshotId
    $predecessorPath = Join-Path $TestDrive 'predecessor.json'
    ConvertTo-TaskSummaryJson $predecessor | Set-Content -LiteralPath $predecessorPath
    ConvertTo-TaskSummaryJson $epic | Set-Content -LiteralPath $manual
    ConvertTo-TaskSummaryJson $task11 | Set-Content -LiteralPath $single
    ConvertTo-TaskSummaryJson $competing | Set-Content -LiteralPath $overlapFile
    $other = New-EpicTaskSummary -Repository RoyMatus/Swypent -EpicIssue 10 -Tasks @($task11, $task13)
    ConvertTo-TaskSummaryJson $other | Set-Content -LiteralPath $different
    $null = Save-TaskHandoff -SourcePath $predecessorPath -StoreRoot $store
    $null = Save-TaskHandoff -SourcePath $manual -StoreRoot $store
    # The Pester runner can be launched with Python outside PATH. Exercise the
    # read-only planner adapter here; H2's suite verifies the actual selection.
    $python = Join-Path $toolRoot 'PreviewFixture.ps1'
    Set-Content -LiteralPath $python -Value @'
if ($args.Count -notin 6, 10 -or $args[0] -cne '-B' -or
    $args[1] -cne (Join-Path $PSScriptRoot 'ci/check_plan.py') -or
    $args[2] -cne '--root' -or $args[3] -cne (Split-Path $PSScriptRoot) -or $args[4] -cne '--purpose' -or
    $args[5] -cnotin 'EpicChild','PR','Full' -or ($args.Count -eq 10 -and
        ($args[6] -cne '--base' -or $args[8] -cne '--head' -or $args[7] -notmatch '^[a-f0-9]{40}$' -or
        $args[9] -notmatch '^[a-f0-9]{40}$'))) { throw 'Unexpected planner invocation.' }
$global:GuidanceFixture.Plans.Add([pscustomobject]@{ Purpose = $args[5]; Base = $args[7]; Head = $args[9] })
@{ schema = 1; purpose = $args[5]; required_stages = @('whitespace'); suggested_stages = @()
    reasons = @{ scope = 'Fixture scope'; paths = @{ 'child.md' = @{ reason = 'Repository documentation.' } } }
} | ConvertTo-Json -Depth 6 -Compress
exit 0
'@
    function Invoke-FixtureGuidance([hashtable]$Parameters) {
        & $entry @Parameters -Python $python -Format Object
    }
}
AfterAll {
    # Release only the fixture's modules before other suites mock the real GitHub API.
    if ($toolRoot) {
        $prefix = $toolRoot + [IO.Path]::DirectorySeparatorChar
        Get-Module -All | Where-Object { $_.Path -and $_.Path.StartsWith($prefix, [StringComparison]::OrdinalIgnoreCase) } |
            Remove-Module
    }
    # Git for Windows writes loose objects read-only. Let TestDrive remove the fixture.
    if ($fixtureRoot) {
        Get-ChildItem -LiteralPath (Join-Path $fixtureRoot '.git/objects') -File -Recurse -Force -ErrorAction SilentlyContinue |
            Where-Object IsReadOnly | ForEach-Object { $_.IsReadOnly = $false }
    }
    Remove-Variable GuidanceFixture -Scope Global -ErrorAction SilentlyContinue
}
Describe 'Task guidance read-only entry point' {
    BeforeEach {
        $epicBody = @'
## Ordered sub-issues
| Order | Work |
| --- | --- |
| H1 | #11 |
| H2 | #12 |
| H3 | #13 |
'@
        $global:GuidanceFixture = @{
            Writes = [System.Collections.Generic.List[string]]::new()
            Heavyweight = [System.Collections.Generic.List[string]]::new()
            RestReads = [System.Collections.Generic.List[string]]::new()
            IssueReads = [System.Collections.Generic.List[object]]::new()
            PRReads = [System.Collections.Generic.List[object]]::new()
            Plans = [System.Collections.Generic.List[object]]::new()
            NativeChildren = @(11, 12, 13)
            Refs = @{ main = $mainAfter; 'codex/issue-10-epic' = $integration; 'codex/issue-11-child' = $source }
            Issues = @{
                10 = @{ Issue = 'RoyMatus/Swypent#10'; State = 'open'; ProjectStatus = 'In Progress'; ProjectWorkType = 'Epic'
                    LinkedBranches = @('codex/issue-10-epic'); Body = $epicBody; CompletionCommentUrls = @() }
                11 = @{ Issue = 'RoyMatus/Swypent#11'; State = 'closed'; StateReason = 'completed'; ProjectStatus = 'Done'; ParentIssue = 10
                    LinkedBranches = @('codex/issue-11-child'); CompletionCommentUrls = @(); Assignees = @('fixture') }
                12 = @{ Issue = 'RoyMatus/Swypent#12'; State = 'open'; ProjectStatus = 'Backlog'; ParentIssue = 10; CompletionCommentUrls = @() }
                13 = @{ Issue = 'RoyMatus/Swypent#13'; State = 'open'; ProjectStatus = 'On Hold'; ParentIssue = 10
                    BlockedBy = @(12); CompletionCommentUrls = @() }
            }
        }
    }
    AfterEach {
        $global:GuidanceFixture.Writes.Count | Should -Be 0
        $global:GuidanceFixture.Heavyweight.Count | Should -Be 0
        Test-Path (Join-Path $toolRoot 'ci/__pycache__') | Should -BeFalse
    }
    It 'exposes issue number and structured output parameters' {
        (Get-Command (Join-Path $PSScriptRoot '../Get-TaskGuidance.ps1')).Parameters.Keys | Should -Contain 'IssueNumber'
    }
    It 'recovers an interrupted completion from Git and a real-shaped scoped report' {
        $result = Invoke-FixtureGuidance @{ IssueNumber = 11; HandoffPath = $single; ReportPath = $report }
        $result.Recommendation.Code | Should -Be 'PostMissingCompletionComment'
        $result.Task.Git.ActualBase | Should -Be $main
        $result.Task.Git.Integration.Commit | Should -Be $integration
        $result.Task.Git.Integration.Base | Should -Be $epicBase
        $result.Task.Git.Integration.Status | Should -Be 'Verified'
        $result.Task.Reports.Report.Checks.Name | Should -Be 'Pester 6.2.0 focused local tool tests'
        $global:GuidanceFixture.Plans[0].Base | Should -Be $main
        $global:GuidanceFixture.Plans[0].Head | Should -Be $source
        $result.Task.CheckPlan.purpose | Should -Be 'EpicChild'
        $result.Task.CheckPlan.reasons.paths.'child.md'.reason | Should -Match 'documentation'
    }
    It 'does not repeat completion when the comment already exists twice' {
        $global:GuidanceFixture.Issues[11].CompletionCommentUrls = @('https://example.test/1', 'https://example.test/2')
        $result = Invoke-FixtureGuidance @{ IssueNumber = 11; HandoffPath = $single }
        $result.Recommendation.Code | Should -Be 'Complete'
        $result.Task.CompletionCommentUrls.Count | Should -Be 2
    }
    It 'requires original reports even when the imported summary identifies an integration' {
        $result = Invoke-FixtureGuidance @{ IssueNumber = 11; HandoffPath = $single }
        $result.Recommendation.Code | Should -Be 'VerifyCompletionEvidence'
        $result.Task.Unknown -join ' ' | Should -Match 'Original verification report'
    }
    It 'rejects a supposed integration on the first-parent chain that did not integrate the child' {
        $invalid = New-TaskSummary -Repository RoyMatus/Swypent -Issue 11 -ParentIssue 10 -BaseCommit $main -TestedCommit $source -IntegrationCommit $epicBase -Dirty $false
        $file = Join-Path $TestDrive 'wrong-integration.json'
        ConvertTo-TaskSummaryJson $invalid | Set-Content -LiteralPath $file
        $result = Invoke-FixtureGuidance @{ IssueNumber = 11; HandoffPath = $file; ReportPath = $report }
        $result.Task.Git.Integration.Status | Should -Be 'DeltaMismatch'
        $result.Recommendation.Code | Should -Be 'VerifyCompletionEvidence'
    }
    It 'shows both a newer head and reports made stale by that head' {
        $global:GuidanceFixture.Refs['codex/issue-11-child'] = $sourceAfter
        $result = Invoke-FixtureGuidance @{ IssueNumber = 11; HandoffPath = $single; ReportPath = $report }
        $result.Task.Git.Head | Should -Be $sourceAfter
        $result.Task.Stale.Field | Should -Contain 'Head'
        $result.Task.Reports.State | Should -Be 'StaleHead'
        $result.Recommendation.Code | Should -Be 'VerifyCompletionEvidence'
    }
    It 'recovers the epic branch and child integration from a reciprocal closing PR' {
        $issue = $global:GuidanceFixture.Issues[10]
        $issue.LinkedBranches = @()
        $issue.ClosingPullRequest = @{ number = 55; headRefName = 'codex/issue-10-epic'; headRefOid = $integration }
        $global:GuidanceFixture.PR = @{ Number = 55; Head = $integration; HeadRef = 'codex/issue-10-epic'; BaseRef = 'main'
            State = 'open'; RequiredVerificationMode = 'Full'; EpicIssueNumber = 10; ReadyToMerge = $false }
        $result = Invoke-FixtureGuidance @{ IssueNumber = 10; HandoffPath = $overlapFile; ReportPath = $report }
        $result.PullRequest.Number | Should -Be 55
        $result.Task.PullRequestApplies | Should -BeTrue
        $result.Children[0].Git.TargetBranch.GitHubTip | Should -Be $integration
        $global:GuidanceFixture.PR.Head = $sourceAfter
        (Invoke-FixtureGuidance @{ IssueNumber = 10 }).Task.PullRequestApplies | Should -BeFalse
    }
    It 'shows actual current PR base and rejects stale or PR-mode reports for the final epic' {
        $global:GuidanceFixture.PR = @{ Number = 55; Head = $integration; HeadRef = 'codex/issue-10-epic'; BaseRef = 'main'
            State = 'open'; RequiredVerificationMode = 'Full'; EpicIssueNumber = 10; ReadyToMerge = $false
            Blockers = @('Full verification required.') }
        $reportContent = @{ schema = 1; mode = 'PR'; result = 'passed'; head = $integration; base = $main
            checks = @(@{ name = 'pester'; result = 'passed'; durationSeconds = 0.4 }) }
        $reportContent | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath $gate
        $parameters = @{ IssueNumber = 10; PullRequestNumber = 55; PullRequestEvidencePath = $gate }
        $result = Invoke-FixtureGuidance $parameters
        $result.Task.Git.TargetBranch.GitHubTip | Should -Be $mainAfter
        $result.Task.Git.TargetAdvanced | Should -BeTrue
        $result.Task.Reports.State | Should -Be 'StaleBase'
        $result.Task.CheckPlan.purpose | Should -Be 'Full'
        $reportContent.base = $mainAfter
        $reportContent | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath $gate
        (Invoke-FixtureGuidance $parameters).Task.Reports.State | Should -Be 'WrongMode'
        $global:GuidanceFixture.PRReads.Count | Should -Be 2
    }
    It 'keeps live dependencies separate from preferred order and shows overlapping files' {
        $global:GuidanceFixture.Issues[13].ProjectStatus = 'Backlog'
        $result = Invoke-FixtureGuidance @{ IssueNumber = 10; HandoffPath = $overlapFile; ReportPath = $report }
        ($result.PreferredOrder -join ',') | Should -Be '11,12,13'
        $result.Children[1].TechnicalDependencies.Count | Should -Be 0
        $result.Children[2].TechnicalDependencies.IssueNumber | Should -Be 12
        $result.Children[2].Recommendation.Code | Should -Be 'ResolveDependencies'
        $result.Children[1].Recommendation.Code | Should -Be 'CoordinateOwnership'
        $result.FileOverlaps.Path | Should -Be 'shared.md'
        $global:GuidanceFixture.IssueReads.Count | Should -Be 4
        @($global:GuidanceFixture.RestReads | Where-Object { $_ -eq 'git/ref/heads/codex/issue-10-epic' }).Count | Should -Be 1
    }
    It 'preserves On Hold and keeps an independent Backlog task eligible for planning' {
        $result = Invoke-FixtureGuidance @{ IssueNumber = 10; HandoffPath = $manual; ReportPath = $report }
        $result.Children[1].Recommendation.Code | Should -Be 'PlanWork'
        $result.Children[2].Recommendation.Code | Should -Be 'PreserveOnHold'
    }
    It 'uses GitHub issue ownership before a worker has produced a handoff' {
        $body = @('## Change ownership', ('- {0}shared.md{0}' -f [char]96),
            ('- {0}tools/tests/fixtures/{0}' -f [char]96)) -join [Environment]::NewLine
        $global:GuidanceFixture.Issues[12].Body = $body
        $global:GuidanceFixture.Issues[13].Body = $body
        $result = Invoke-FixtureGuidance @{ IssueNumber = 10 }
        $result.Children[1].GitHubDeclaredFiles | Should -Contain 'shared.md'
        $result.Children[1].OwnershipPatterns | Should -Contain 'tools/tests/fixtures/'
        $result.FileOverlaps.Path | Should -Be 'shared.md'
        $result.Children[1].Recommendation.Code | Should -Be 'CoordinateOwnership'
        $result.BlockedChildren | Should -Contain 13
        $result.OnHoldChildren | Should -Contain 13
    }
    It 'associates multiple original reports with their own child commit' {
        $secondReport = Join-Path $TestDrive 'other-checks.json'
        @{ commit = $sourceAfter; checks = @(@{ name = 'Focused regression'; result = 'passed'; durationSeconds = 1.0 }) } |
            ConvertTo-Json -Depth 6 | Set-Content -LiteralPath $secondReport
        $global:GuidanceFixture.Issues[12].LinkedBranches = @('codex/issue-12-child')
        $global:GuidanceFixture.Refs['codex/issue-12-child'] = $sourceAfter
        $result = Invoke-FixtureGuidance @{ IssueNumber = 10; HandoffPath = $manual; ReportPath = @($report, $secondReport) }
        $result.Children[0].Reports.Report.Path | Should -Be $report
        $result.Children[1].Reports.Report.Path | Should -Be $secondReport
        $result.Children[2].Reports.Count | Should -Be 0
        $result.ReadyChildren | Should -Contain 12
    }
    It 'preserves a cancellation and reports the recorded decision and impact' {
        $global:GuidanceFixture.Issues[11].StateReason = 'not_planned'
        $global:GuidanceFixture.Issues[10].Body += [Environment]::NewLine + @'
## Cancelled children
| Child | Decision | Impact |
| --- | --- | --- |
| #11 | Removed by the owner | Leave the old behavior in the release |
'@
        $result = Invoke-FixtureGuidance @{ IssueNumber = 11; HandoffPath = $single; ReportPath = $report }
        $result.Recommendation.Code | Should -Be 'PreserveClosure'
        $result.Task.Cancellation.Impact | Should -Be 'Leave the old behavior in the release'
    }
    It 'gives equivalent and repeatable advice for an equivalent folder and manual snapshot' {
        $folder = Invoke-FixtureGuidance @{ IssueNumber = 10; StoreRoot = $store; ReportPath = $report }
        $file = Invoke-FixtureGuidance @{ IssueNumber = 10; HandoffPath = $manual; ReportPath = $report }
        $repeat = Invoke-FixtureGuidance @{ IssueNumber = 10; HandoffPath = $manual; ReportPath = $report }
        $folder.Handoff.Lineage | Should -Be 'Complete'
        $file.Handoff.Lineage | Should -Be 'MissingPredecessor'
        ($folder.Children.Recommendation.Code -join ',') | Should -Be ($file.Children.Recommendation.Code -join ',')
        ($file | ConvertTo-Json -Depth 25 -Compress) | Should -BeExactly ($repeat | ConvertTo-Json -Depth 25 -Compress)
    }
    It 'holds back conflicting handoffs while retaining live facts' {
        $result = Invoke-FixtureGuidance @{ IssueNumber = 10; StoreRoot = $store; HandoffPath = $different; ReportPath = $report }
        $result.Handoff.Conflict | Should -BeTrue
        $result.Handoff.AffectedIssues | Should -Contain 12
        $result.Children[1].State | Should -Be 'open'
        $result.Children[1].Recommendation.Code | Should -Be 'ResolveHandoffConflict'
    }
    It 'shows local integration during a GitHub outage without confirming delivery' {
        $global:GuidanceFixture.Unavailable = $true
        $result = Invoke-FixtureGuidance @{ IssueNumber = 11; HandoffPath = $single; ReportPath = $report; HostChanged = $true }
        $result.GitHubAvailable | Should -BeFalse
        $result.Task.Git.Integration.Status | Should -Be 'LocalOnly'
        $result.Task.Git.ActualBase | Should -Be $main
        $result.HostAssessment | Should -Match 'Get-ExecutionProfile'
        $result.Recommendation.Code | Should -Be 'ConfirmGitHubState'
        $global:GuidanceFixture.IssueReads.Count | Should -Be 1
        $global:GuidanceFixture.RestReads.Count | Should -Be 0
    }
    It 'stops further Project operations after the first Project access failure' {
        $global:GuidanceFixture.Issues[10].ProjectAccessError = 'Project denied'
        $result = Invoke-FixtureGuidance @{ IssueNumber = 10; HandoffPath = $manual }
        $result.ProjectAccess | Should -Be 'Stopped'
        @($global:GuidanceFixture.IssueReads | Where-Object Project).Count | Should -Be 1
        $result.Unknown -join ' ' | Should -Match 'SkipProject'
    }
    It 'requires the expected complete native child list before final epic delivery' {
        $global:GuidanceFixture.NativeChildren = @(11, 12)
        $result = Invoke-FixtureGuidance @{ IssueNumber = 10; HandoffPath = $manual }
        $result.EpicScopeVerified | Should -BeFalse
        $result.Recommendation.Code | Should -Be 'ConfirmEpicScope'
    }
}
