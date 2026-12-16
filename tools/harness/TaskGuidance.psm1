$toolRoot = Split-Path $PSScriptRoot
Import-Module (Join-Path $PSScriptRoot 'HandoffStore.psm1')
Import-Module (Join-Path $toolRoot 'GitHub-Api.psm1')

function Invoke-GuidanceGit($Context, [string[]]$Arguments) {
    $PSNativeCommandUseErrorActionPreference = $false
    $output = & git --no-optional-locks --no-replace-objects -c core.fsmonitor=false -C $Context.Root @Arguments 2>$null
    if ($LASTEXITCODE -eq 0) { $output }
}

function Resolve-GuidanceCommit($Context, [string]$Ref) {
    if ($Ref) { Invoke-GuidanceGit $Context @('rev-parse', '--verify', '--end-of-options', "$Ref^{commit}") }
}

function Read-GuidanceIssue($Context, [int]$Number) {
    if ($Context.Offline) { return }
    if (!$Context.Issues.ContainsKey($Number)) {
        $parameters = @{ Repository = $Context.Repository; IssueNumber = $Number; Inspect = $true; IncludeContent = $true }
        if ($Context.ProjectAccess -eq 'Enabled') { $parameters.ProjectNumber = $Context.ProjectNumber }
        try {
            $issue = & (Join-Path $toolRoot 'Update-Issue.ps1') @parameters
            if ($issue.Issue -ne "$($Context.Repository)#$Number" -or $issue.State -notin 'open', 'closed') {
                throw 'Issue identity or state is unverified.'
            }
            if ($issue.ProjectAccessError) {
                $Context.ProjectAccess = 'Stopped'
                $Context.Unknown.Add("GitHub Project access failed at #$Number. Use -SkipProject until access changes.")
            }
        } catch {
            $issue = $null
            $Context.Unknown.Add("GitHub issue #$Number is unavailable. Its current state and relationships are unknown.")
        }
        $Context.Issues[$Number] = $issue
    }
    $Context.Issues[$Number]
}

function Get-GuidanceClient($Context) {
    if (!$Context.Client) { $Context.Client = New-GitHubClient -Repository $Context.Repository }
    $Context.Client
}

function Read-GuidanceChildren($Context, [int]$Number) {
    $rows = @(Invoke-GitHubRestPaged -Client (Get-GuidanceClient $Context) -Path "issues/$Number/sub_issues")
    $numbers = @(foreach ($row in $rows) {
        if ($row.number -notmatch '^[1-9]\d*$' -or
            $row.html_url -ne "https://github.com/$($Context.Repository)/issues/$($row.number)") {
            throw 'Unexpected sub-issue identity.'
        }
        [int]$row.number
    })
    if ($numbers.Count -ne @($numbers | Sort-Object -Unique).Count) { throw 'Duplicate native sub-issue.' }
    $numbers
}

function Read-GuidanceBranch($Context, [string]$Branch, [bool]$LocalOnly) {
    if (!$Branch) { return }
    if (!$Context.Branches.ContainsKey($Branch)) {
        $local = Resolve-GuidanceCommit $Context "refs/heads/$Branch"
        $tracking = Resolve-GuidanceCommit $Context "refs/remotes/origin/$Branch"
        $remote = $null
        $status = 'Unknown'
        if (!$Context.NoRemote -and !$LocalOnly) {
            try {
                $path = (($Branch -split '/') | ForEach-Object { [uri]::EscapeDataString($_) }) -join '/'
                $ref = Invoke-GitHubRest -Client (Get-GuidanceClient $Context) -Method Get -Path "git/ref/heads/$path"
                if ($ref.ref -cne "refs/heads/$Branch" -or $ref.object.type -ne 'commit' -or
                    $ref.object.sha -notmatch '^[a-f0-9]{40}$') { throw 'Branch response is unverified.' }
                $remote = $ref.object.sha
                $status = 'Verified'
            } catch {
                if ($_.Exception.Response.StatusCode -eq 404) { $status = 'Missing' }
            }
        }
        $Context.Branches[$Branch] = [pscustomobject]@{
            Name = $Branch; GitHubTip = $remote; GitHubStatus = $status; TrackingTip = $tracking; LocalTip = $local
        }
    }
    $Context.Branches[$Branch]
}

function Read-GuidancePullRequest($Context, $Issue, [int]$Number, [string]$EvidencePath) {
    if ($Context.NoRemote) { return }
    try {
        if (!$Number -and $Issue.ClosingPullRequest) { $Number = $Issue.ClosingPullRequest.number }
        if (!$Number) {
            $branch = Get-GuidanceSingleBranch $Issue
            if (!$branch) { return }
            $owner = $Context.Repository.Split('/')[0]
            $head = [uri]::EscapeDataString("$($owner):$branch")
            $matches = @(Invoke-GitHubRestPaged -Client (Get-GuidanceClient $Context) -Path "pulls?state=open&head=$head")
            if ($matches.Count -gt 1) { throw 'More than one open PR matches the linked branch.' }
            if ($matches.Count -eq 0) { return }
            $Number = [int]$matches[0].number
            if (!$Number) { throw 'No PR number was returned.' }
        }
        $parameters = @{ Action = 'Inspect'; Repository = $Context.Repository
            PullRequestNumber = $Number; Python = $Context.Python }
        if ($EvidencePath) { $parameters.EvidencePath = $EvidencePath }
        $previousBytecodePreference = $env:PYTHONDONTWRITEBYTECODE
        try {
            $env:PYTHONDONTWRITEBYTECODE = '1'
            $pr = & (Join-Path $toolRoot 'Manage-PullRequest.ps1') @parameters 6>$null 2>$null
        } finally { $env:PYTHONDONTWRITEBYTECODE = $previousBytecodePreference }
        if ($pr.Number -ne $Number) { throw 'Unexpected PR identity.' }
        $pr
    } catch { $Context.Unknown.Add('PR state or scope is unavailable. Inspect the intended PR explicitly.') }
}

function Get-GuidanceSingleBranch($Issue) {
    $branches = @($Issue.LinkedBranches | Where-Object { $_ })
    if ($branches.Count -eq 1) { $branches[0] }
    elseif (!$branches.Count -and $Issue.ClosingPullRequest) { $Issue.ClosingPullRequest.headRefName }
}

function Find-GuidanceLocalBranch($Context, [int]$Number) {
    if (!$Number) { return }
    $names = @(Invoke-GuidanceGit $Context @('for-each-ref', '--format=%(refname)',
        'refs/heads/codex/', 'refs/remotes/origin/codex/') | ForEach-Object {
        if ($_ -cmatch "^refs/(?:heads/|remotes/origin/)(codex/(?:issue|epic)-$Number(?:[-/].*)?)$") { $Matches[1] }
    } | Sort-Object -Unique)
    if ($names.Count -eq 1) { $names[0] }
}

function Get-GuidanceMergeBase($Context, [string]$Left, [string]$Right) {
    if ($Left -and $Right) {
        $bases = @(Invoke-GuidanceGit $Context @('merge-base', '--all', $Left, $Right))
        if ($bases.Count -eq 1) { $bases[0] }
    }
}

function Read-GuidanceIntegration($Context, [string]$Source, [string]$Integration, $TargetBranch) {
    $result = [ordered]@{ Status = 'Unknown'; Commit = $Integration; Base = $null; SourceBase = $null }
    $target = $TargetBranch.GitHubTip ?? $TargetBranch.TrackingTip ?? $TargetBranch.LocalTip
    if (!$Source -or !$Integration -or !$target) { return [pscustomobject]$result }
    $history = @(Invoke-GuidanceGit $Context @('rev-list', '--first-parent', $target))
    if (!$history.Count) { return [pscustomobject]$result }
    if ($Integration -notin $history) {
        $result.Status = 'NotOnTarget'
        return [pscustomobject]$result
    }
    $parents = (Invoke-GuidanceGit $Context @('rev-list', '--parents', '-1', $Integration)) -split ' '
    if ($parents.Count -lt 2) { return [pscustomobject]$result }
    $before = $parents[1]
    $base = Get-GuidanceMergeBase $Context $before $Source
    if (!$base) { return [pscustomobject]$result }
    $result.Base = $before
    $result.SourceBase = $base
    $diff = @('diff-tree', '--no-commit-id', '-r', '--raw', '--no-abbrev', '--no-renames')
    $sourceDelta = @(Invoke-GuidanceGit $Context ($diff + @($base, $Source, '--')))
    $integrationDelta = @(Invoke-GuidanceGit $Context ($diff + @($before, $Integration, '--')))
    if (($parents.Count -gt 2 -and ($parents.Count -ne 3 -or $parents[2] -ne $Source)) -or
        !$sourceDelta.Count -or ($sourceDelta -join [Environment]::NewLine) -cne ($integrationDelta -join [Environment]::NewLine)) {
        $result.Status = 'DeltaMismatch'
    } else {
        $result.Status = if ($TargetBranch.GitHubTip) { 'Verified' } else { 'LocalOnly' }
    }
    [pscustomobject]$result
}

function Read-GuidanceReports($Context, [string[]]$Paths) {
    foreach ($path in ($Paths | Where-Object { $_ } | Select-Object -Unique)) {
        try {
            $report = Get-Content -LiteralPath $path -Raw -ErrorAction Stop | ConvertFrom-Json -AsHashtable -NoEnumerate
            if ($report -isnot [System.Collections.IDictionary]) { throw 'Expected a report object.' }
            $kind = 'Scoped'
            if ($report.schema -in 1, 2 -and $report.mode -cin 'PR','Full') {
                $kind = 'PRGate'
                $commit = $report.head
                $checks = $report.checks
            } elseif ($report.suite -cin 'Fast','Android','FocusedJvm','FocusedAndroid') {
                $kind = 'TestReport'
                $commit = $report.commit
                $checks = @(@{ name = $report.suite; result = $report.result; durationSeconds = $report.durationSeconds
                    count = $report.tests.tests; reused = $report.reusedTestResults })
            } elseif (!$report.Contains('schema') -and $report.checks -is [array]) {
                $commit = $report.commit
                $checks = $report.checks
            } else { throw 'Unrecognized verification format.' }
            if ($commit -notmatch '^[a-f0-9]{40}$' -or ($report.base -and $report.base -notmatch '^[a-f0-9]{40}$') -or
                ($null -ne $report.dirty -and $report.dirty -isnot [bool]) -or !$checks.Count) {
                throw 'Incomplete verification report.'
            }
            $projectedChecks = @(foreach ($check in $checks) {
                if ($check.name -isnot [string] -or [string]::IsNullOrWhiteSpace($check.name) -or
                    $check.result -cnotin 'passed','failed','interrupted','unexecuted' -or
                    $null -eq $check.durationSeconds -or $check.durationSeconds -is [string] -or
                    $check.durationSeconds -is [bool] -or ![double]::IsFinite([double]$check.durationSeconds) -or
                    [double]$check.durationSeconds -lt 0) { throw 'Invalid original check.' }
                [pscustomobject]@{ Name = $check.name; Result = $check.result; DurationSeconds = $check.durationSeconds
                    Count = $check.count; Reused = ($check.reused -eq $true -or $check.reuse -is [System.Collections.IDictionary]) }
            })
            [pscustomobject]@{ Path = $path; Kind = $kind; Commit = $commit; Base = $report.base; Dirty = $report.dirty
                Mode = $report.mode; Result = $report.result; Checks = $projectedChecks }
        } catch { $Context.Unknown.Add("Original verification report '$path' could not be read or has an invalid shape.") }
    }
}

function Get-GuidancePlan($Context, [string]$Base, [string]$Head, [string]$Purpose) {
    if ((!$Base -or !$Head -or $Base -eq $Head) -and $Purpose -ne 'Full') { return }
    $arguments = @('-B', (Join-Path $toolRoot 'ci/check_plan.py'), '--root', $Context.Root, '--purpose', $Purpose)
    if ($Base -and $Head) { $arguments += @('--base', $Base, '--head', $Head) }
    try {
        $PSNativeCommandUseErrorActionPreference = $false
        $json = & $Context.Python @arguments 2>$null
        if ($LASTEXITCODE -ne 0) { throw 'Check planner failed.' }
        $json | ConvertFrom-Json -AsHashtable -ErrorAction Stop
    } catch { $Context.Unknown.Add("The $Purpose check plan could not be resolved locally.") }
}

function Get-GuidanceSection([string]$Body, [string]$Heading) {
    $match = [regex]::Match($Body, "(?im)^ {0,3}#{1,6}\s+(?:$Heading)[ \t]*\r?$")
    if ($match.Success) {
        ($Body.Substring($match.Index + $match.Length) -split '(?m)^ {0,3}#{1,6}[ \t]+', 2)[0]
    }
}

function Get-GuidanceCancellation([string]$Body, [int]$Number) {
    $section = Get-GuidanceSection $Body 'Cancelled children'
    $pattern = "(?m)^\s*\|\s*#$Number\s*\|\s*([^|\r\n]+)\|\s*([^|\r\n]+)\|\s*$"
    $matches = [regex]::Matches([string]$section, $pattern)
    if ($matches.Count -eq 1) {
        [pscustomobject]@{ Decision = $matches[0].Groups[1].Value.Trim(); Impact = $matches[0].Groups[2].Value.Trim() }
    }
}

function Get-GuidanceDeclaredFiles($Issue) {
    $section = [string](Get-GuidanceSection $Issue.Body 'Change ownership')
    $quote = [char]96
    foreach ($match in [regex]::Matches($section, "$quote([^$quote\r\n]+)$quote")) {
        $path = $match.Groups[1].Value
        if ($path -match '^[A-Za-z0-9._/-][A-Za-z0-9._/{},*?\[\]-]+$' -and
            $path -notmatch '^(?:/|[.]{1,2}/)|(?:^|/)[.]{1,2}(?:/|$)') { $path }
    }
}

function Find-GuidanceIntegration($Context, $Issue, [string]$Source, $TargetBranch) {
    if (!$Source -or !$TargetBranch) { return }
    $target = $TargetBranch.GitHubTip ?? $TargetBranch.TrackingTip ?? $TargetBranch.LocalTip
    if (!$target) { return }
    $comments = @($Issue.Comments | Where-Object { $_.Url -in $Issue.CompletionCommentUrls })
    $links = @(foreach ($comment in $comments) {
        $branch = [regex]::Escape($TargetBranch.Name)
        $repo = [regex]::Escape("https://github.com/$($Context.Repository)/commit/")
        $pattern = "(?m)^Integrated into $branch for #$($Issue.ParentIssue) at \[([a-f0-9]{40})\]\($repo\1\)\."
        if ($comment.Body -match $pattern) { $Matches[1] }
    })
    $links = @($links | Sort-Object -Unique)
    if ($links.Count -eq 1) { return $links[0] }
    $merges = @(Invoke-GuidanceGit $Context @('log', '--first-parent', '--merges', '--format=%H %P', $target) |
        Where-Object { $_ -match "^[a-f0-9]{40} [a-f0-9]{40} $Source$" })
    if ($merges.Count -eq 1) { ($merges[0] -split ' ')[0] }
}

function Get-GuidanceTask($Context, [int]$Number, $Issue, $Snapshot, $Parent, $PullRequest, [bool]$IsEpic) {
    $parentNumber = if ($Issue) { $Issue.ParentIssue } else { $Snapshot.parentIssue }
    $linkedBranch = Get-GuidanceSingleBranch $Issue
    $sourceRef = if ($Issue) { Read-GuidanceBranch $Context $linkedBranch }
        else { Read-GuidanceBranch $Context (Find-GuidanceLocalBranch $Context $Number) $true }
    $prApplies = $PullRequest -and $linkedBranch -and $PullRequest.HeadRef -ceq $linkedBranch
    if ($prApplies -and $Issue.ClosingPullRequest) {
        $prApplies = $PullRequest.Number -eq $Issue.ClosingPullRequest.number -and
            $PullRequest.Head -ceq $Issue.ClosingPullRequest.headRefOid -and $PullRequest.Head -ceq $sourceRef.GitHubTip
    }
    $sourceTip = if ($prApplies) { $PullRequest.Head } else { $sourceRef.GitHubTip }
    $head = $sourceTip ?? $sourceRef.TrackingTip ?? $sourceRef.LocalTip ?? $Snapshot.testedCommit
    # Integration proof always uses the linked epic branch, even for a child with a PR.
    $integrationRef = if ($Parent) { Read-GuidanceBranch $Context (Get-GuidanceSingleBranch $Parent) }
        elseif ($parentNumber) { Read-GuidanceBranch $Context (Find-GuidanceLocalBranch $Context $parentNumber) $true }
    $targetRef = if ($prApplies) { Read-GuidanceBranch $Context $PullRequest.BaseRef }
        elseif ($parentNumber) { $integrationRef } else { Read-GuidanceBranch $Context 'main' }
    $targetName = $targetRef.Name
    $testedSource = $Snapshot.testedCommit ?? $head
    $integrationCommit = $Snapshot.integrationCommit
    if (!$integrationCommit -and $parentNumber) {
        $integrationCommit = Find-GuidanceIntegration $Context $Issue $testedSource $integrationRef
    }
    $integration = Read-GuidanceIntegration $Context $testedSource $integrationCommit $integrationRef
    $targetTip = $targetRef.GitHubTip ?? $targetRef.TrackingTip ?? $targetRef.LocalTip
    $integratedSource = $integration.Status -in 'Verified','LocalOnly' -and $head -eq $testedSource
    $base = if ($integratedSource -and !$prApplies) { $integration.SourceBase } else { Get-GuidanceMergeBase $Context $targetTip $head }
    $scope = if (($IsEpic -and (!$prApplies -or $targetName -eq 'main')) -or
        ($prApplies -and $PullRequest.RequiredVerificationMode -eq 'Full')) { 'Full' }
        elseif ($parentNumber -and !$prApplies) { 'EpicChild' } else { 'PR' }
    $plan = Get-GuidancePlan $Context $base $head $scope
    $actualPaths = @()
    if ($base -and $head -and $base -ne $head) {
        $actualPaths = @(Invoke-GuidanceGit $Context @('-c', 'core.quotePath=false', 'diff', '--name-only', '--no-renames', $base, $head, '--'))
    }
    $stale = [System.Collections.Generic.List[object]]::new()
    if ($Snapshot) {
        if ($sourceTip -and $Snapshot.testedCommit -and $sourceTip -ne $Snapshot.testedCommit) {
            $stale.Add([pscustomobject]@{ Field = 'Head'; Handoff = $Snapshot.testedCommit; Observed = $sourceTip; Source = 'GitHub' })
        }
        if ($Snapshot.baseCommit -and $base -and $base -ne $Snapshot.baseCommit) {
            $stale.Add([pscustomobject]@{ Field = 'Base'; Handoff = $Snapshot.baseCommit; Observed = $base; Source = 'Git' })
        }
        if ($Issue -and $Snapshot.parentIssue -ne $Issue.ParentIssue) {
            $stale.Add([pscustomobject]@{ Field = 'ParentIssue'; Handoff = $Snapshot.parentIssue; Observed = $Issue.ParentIssue; Source = 'GitHub' })
        }
        if ($Issue -and (($Snapshot.dependencies | Sort-Object) -join ',') -ne (($Issue.BlockedBy | Sort-Object) -join ',')) {
            $stale.Add([pscustomobject]@{ Field = 'Dependencies'; Handoff = @($Snapshot.dependencies); Observed = @($Issue.BlockedBy); Source = 'GitHub' })
        }
    }
    $baseAdvanced = [bool]($base -and $targetTip -and $base -ne $targetTip -and (!$integratedSource -or $prApplies))
    $evidenceBase = if ($prApplies) { $targetRef.GitHubTip } else { $base }
    $reports = @(foreach ($report in $Context.Reports) {
        if ($report.Commit -ne $head -and $report.Commit -ne $Snapshot.testedCommit) { continue }
        $state = if ($report.Commit -ne $head) { 'StaleHead' }
            elseif ($report.Base -and $evidenceBase -and $report.Base -ne $evidenceBase) { 'StaleBase' }
            elseif ($report.Dirty -or ($report.Kind -eq 'PRGate' -and $report.Result -ne 'passed') -or
                @($report.Checks | Where-Object Result -ne 'passed').Count) { 'FailedOrIncomplete' }
            elseif ($prApplies -and $report.Kind -eq 'PRGate' -and $scope -eq 'Full' -and $report.Mode -ne 'Full') { 'WrongMode' }
            elseif ($report.Kind -eq 'PRGate') { 'RequiresPRValidation' }
            else { 'ReportedPassed' }
        [pscustomobject]@{ State = $state; Report = $report }
    })
    $scopedPassed = [bool](@($reports | Where-Object State -eq 'ReportedPassed').Count -and
        !@($reports | Where-Object State -eq 'FailedOrIncomplete').Count -and
        $Snapshot.dirty -ne $true)
    $blockers = @(foreach ($dependency in ($Issue.BlockedBy | Where-Object { $_ } | Sort-Object -Unique)) {
        $related = Read-GuidanceIssue $Context $dependency
        [pscustomobject]@{ IssueNumber = $dependency; State = $related.State; StateReason = $related.StateReason
            Satisfied = ($related.State -eq 'closed' -and $related.StateReason -eq 'completed') }
    })
    $commentState = if (!$Issue -or !$Issue.PSObject.Properties['CompletionCommentUrls']) { 'Unknown' }
        elseif (@($Issue.CompletionCommentUrls | Where-Object { $_ }).Count) { 'Present' } else { 'Missing' }
    $declared = @(Get-GuidanceDeclaredFiles $Issue)
    $ownership = @(@($Snapshot.ownedFiles | Where-Object { $_ }) + @($declared | Where-Object {
        $_ -notmatch '[{*?\[]|/\z'
    }) | Sort-Object -CaseSensitive -Unique)
    $ownershipPatterns = @($declared | Where-Object { $_ -match '[{*?\[]|/\z' } | Sort-Object -CaseSensitive -Unique)
    $unknown = @(
        if (!$Issue -and $sourceRef) { 'The local numbered branch could not be tied to a live issue link.' }
        if (!$Parent -and $integrationRef) { 'The local numbered integration branch could not be tied to a live epic link.' }
        if (!$ownership.Count -and !$ownershipPatterns.Count -and !$IsEpic -and $Issue.State -eq 'open') { 'Declared file ownership.' }
        if (!$Issue) { 'Current issue state, Project status and dependencies.' }
        if ($head -and !$base) { 'A unique Git base for the candidate head.' }
        if ($sourceRef -and !$sourceTip) { 'Current GitHub source tip.' }
        if ($targetRef -and !$targetRef.GitHubTip) { 'Current GitHub target tip.' }
        if ($parentNumber -and !$integration.Commit) { 'Integration commit.' }
        if ($integration.Commit -and $integration.Status -ne 'Verified') { 'Integration against the current linked epic branch.' }
        if ($commentState -eq 'Unknown') { 'Completion comment status.' }
        if ($head -and !$reports.Count) { 'Original verification report for the candidate commit.' }
        if ($head -and !$plan) { 'Check selection for the candidate changes.' }
    )
    [pscustomobject]@{
        IssueNumber = $Number; State = $Issue.State; StateReason = $Issue.StateReason; ProjectStatus = $Issue.ProjectStatus
        Assignees = @($Issue.Assignees | Where-Object { $_ })
        ParentIssue = $Issue.ParentIssue; LinkedBranches = @($Issue.LinkedBranches | Where-Object { $_ })
        TechnicalDependencies = $blockers; Blocking = @($Issue.Blocking | Where-Object { $_ })
        CompletionComment = $commentState; CompletionCommentUrls = @($Issue.CompletionCommentUrls | Where-Object { $_ })
        Cancellation = $(if ($Issue.State -eq 'closed' -and $Issue.StateReason -eq 'not_planned') {
            Get-GuidanceCancellation $Parent.Body $Number
        })
        Git = [pscustomobject]@{ Head = $head; ActualBase = $base; SourceBranch = $sourceRef; TargetBranch = $targetRef
            TargetAdvanced = $baseAdvanced; Integration = $integration; ChangedFiles = $actualPaths
            HandoffBaseAvailable = [bool](Resolve-GuidanceCommit $Context $Snapshot.baseCommit)
            HandoffHeadAvailable = [bool](Resolve-GuidanceCommit $Context $Snapshot.testedCommit) }
        Ownership = $ownership; OwnershipPatterns = $ownershipPatterns; GitHubDeclaredFiles = $declared
        CheckPlan = $plan; Reports = $reports; PassingScopedEvidence = $scopedPassed
        Stale = $stale.ToArray(); Unknown = $unknown
        Handoff = $Snapshot; PullRequestApplies = [bool]$prApplies
        Recommendation = $null
    }
}

function Get-GuidanceOverlap($Tasks) {
    $byPath = [System.Collections.Generic.Dictionary[string, object]]::new([StringComparer]::Ordinal)
    foreach ($task in ($Tasks | Where-Object { $_.State -ne 'closed' })) {
        foreach ($path in @($task.Ownership) + @($task.Git.ChangedFiles)) {
            if (!$byPath.ContainsKey($path)) { $byPath[$path] = [System.Collections.Generic.HashSet[int]]::new() }
            $null = $byPath[$path].Add($task.IssueNumber)
        }
    }
    foreach ($path in ($byPath.Keys | Sort-Object -CaseSensitive)) {
        if ($byPath[$path].Count -gt 1) {
            [pscustomobject]@{ Path = $path; Issues = @($byPath[$path] | Sort-Object) }
        }
    }
}

function New-GuidanceAction([string]$Code, [string]$Message) {
    [pscustomobject]@{ Code = $Code; Message = $Message }
}

function Select-GuidanceTaskAction($Task, $ConflictIssues, $Overlaps, $PullRequest, [bool]$ProjectKnown) {
    if ($Task.State -eq 'closed') {
        if (!$Task.StateReason) { return New-GuidanceAction 'ConfirmClosureReason' 'Confirm the GitHub closure reason.' }
        if ($Task.StateReason -ne 'completed') { return New-GuidanceAction 'PreserveClosure' 'Preserve the closure and confirm its effect on scope.' }
        if ($Task.CompletionComment -eq 'Present') { return New-GuidanceAction 'Complete' 'The completed issue already has its evidence comment.' }
        if ($Task.CompletionComment -eq 'Missing' -and $Task.Git.Integration.Status -eq 'Verified' -and
            $Task.PassingScopedEvidence -and $Task.IssueNumber -notin $ConflictIssues -and !$Task.Stale.Count) {
            return New-GuidanceAction 'PostMissingCompletionComment' 'Post the missing evidence comment for the verified integration.'
        }
        return New-GuidanceAction 'VerifyCompletionEvidence' 'Confirm the integration, original reports and completion comment before any follow-up.'
    }
    if ($Task.ProjectStatus -eq 'On Hold') { return New-GuidanceAction 'PreserveOnHold' 'Wait for an explicit decision to resume.' }
    if (!$Task.State) { return New-GuidanceAction 'ConfirmGitHubState' 'Confirm current GitHub state before making a delivery decision.' }
    if ($Task.IssueNumber -in $ConflictIssues) {
        return New-GuidanceAction 'ResolveHandoffConflict' 'Compare the conflicting handoff versions with Git and original reports.'
    }
    if (@($Task.TechnicalDependencies | Where-Object { !$_.Satisfied }).Count) {
        return New-GuidanceAction 'ResolveDependencies' 'Resolve or confirm the direct GitHub dependencies before resuming.'
    }
    if (@($Overlaps | Where-Object { $Task.IssueNumber -in $_.Issues }).Count) {
        return New-GuidanceAction 'CoordinateOwnership' 'Split ownership of the overlapping files or sequence the affected issues.'
    }
    if ($Task.PullRequestApplies) {
        if ($PullRequest.Merged) { return New-GuidanceAction 'VerifyMergedPullRequest' 'Review the merged PR and the issue state.' }
        if ($PullRequest.ReadyToMerge -and !$Task.Git.TargetAdvanced -and $Task.Git.TargetBranch.GitHubTip) {
            return New-GuidanceAction 'ReviewMergeGate' 'Review the current PR evidence before any separately authorized merge.'
        }
        return New-GuidanceAction 'ResolvePullRequestBlockers' 'Resolve the PR inspection blockers with current head and base evidence.'
    }
    if ($Task.Stale.Count -or @($Task.Reports | Where-Object State -in 'StaleHead','StaleBase').Count) {
        return New-GuidanceAction 'ReconcileEvidence' 'Compare the current Git and GitHub inputs with the older evidence.'
    }
    if (!$ProjectKnown -and !$Task.ProjectStatus) {
        return New-GuidanceAction 'ConfirmProjectStatus' 'Confirm whether the issue is paused before resuming.'
    }
    if ($Task.ParentIssue -and $Task.PassingScopedEvidence -and $Task.Git.Integration.Status -eq 'Verified' -and
        $Task.Git.SourceBranch.GitHubTip -and $Task.CompletionComment -eq 'Missing') {
        return New-GuidanceAction 'ReviewChildCompletion' 'Review the verified integration and scoped evidence for child completion.'
    }
    if ($Task.Git.Head) {
        return New-GuidanceAction 'ReviewCheckPlan' 'Review the check plan and obtain applicable original results for this candidate.'
    }
    if ($Task.LinkedBranches.Count) {
        return New-GuidanceAction 'ConfirmBranch' 'Confirm the linked branch and relevant Git history.'
    }
    New-GuidanceAction 'PlanWork' 'Plan the issue from current GitHub state and verified target history.'
}


function Select-GuidanceEpicAction($Task, $Children, [bool]$ScopeVerified, $PullRequest, $ConflictIssues) {
    if (!$Task.State -or $Task.State -eq 'closed' -or $Task.ProjectStatus -eq 'On Hold' -or
        $Task.IssueNumber -in $ConflictIssues -or @($Task.TechnicalDependencies | Where-Object { !$_.Satisfied }).Count) {
        return $Task.Recommendation
    }
    if (!$ScopeVerified) { return New-GuidanceAction 'ConfirmEpicScope' 'Match the preferred order and live native children before final delivery.' }
    $open = @($Children | Where-Object State -ne 'closed')
    if ($open.Count) {
        return New-GuidanceAction 'ReviewOpenChildren' 'Review the open children, their direct dependencies and file ownership.'
    }
    $unresolved = @($Children | Where-Object { $_.Recommendation.Code -ne 'Complete' -and
        !($_.StateReason -eq 'not_planned' -and $_.Cancellation.Decision -and $_.Cancellation.Impact) })
    if ($unresolved.Count) {
        return New-GuidanceAction 'ResolveChildFollowUp' 'Resolve missing child evidence comments or cancellation decisions before final verification.'
    }
    if ($Task.PullRequestApplies) {
        if ($PullRequest.BaseRef -ne 'main') {
            return New-GuidanceAction 'ReviewPreparatoryPullRequest' 'Review the preparatory PR. Final epic delivery requires a PR to main and Full verification.'
        }
        if ($PullRequest.RequiredVerificationMode -ne 'Full' -or $PullRequest.EpicIssueNumber -ne $Task.IssueNumber) {
            return New-GuidanceAction 'ConfirmFinalPullRequestScope' 'Confirm the final epic PR relationship and Full verification scope.'
        }
        return $Task.Recommendation
    }
    if (!$Task.Git.SourceBranch.GitHubTip -or $Task.Recommendation.Code -eq 'ConfirmProjectStatus') {
        return New-GuidanceAction 'ConfirmFinalInputs' 'Confirm the epic branch and Project status before preparing final verification.'
    }
    New-GuidanceAction 'PrepareFinalEpicPullRequest' 'Check for an existing final PR and prepare Full verification for the current candidate and main.'
}

function Get-TaskGuidance {
    [CmdletBinding()]
    param(
        [Parameter(Mandatory)][string]$Root,
        [Parameter(Mandatory)][ValidateRange(1, 1000000)][int]$IssueNumber,
        [ValidatePattern('^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$')][string]$Repository = 'RoyMatus/Swypent',
        [ValidateRange(1, 1000000)][int]$ProjectNumber = 9,
        [string]$StoreRoot,
        [string]$HandoffPath,
        [switch]$GitHubHandoff,
        [string[]]$ReportPath,
        [int]$PullRequestNumber,
        [string]$PullRequestEvidencePath,
        [string]$Python = 'python',
        [switch]$HostChanged,
        [switch]$Offline,
        [switch]$SkipProject
    )

    $context = [pscustomobject]@{
        Root = (Resolve-Path -LiteralPath $Root -ErrorAction Stop).Path
        Repository = $Repository; ProjectNumber = $ProjectNumber; Python = $Python; Client = $null
        Offline = [bool]$Offline; NoRemote = [bool]$Offline; Issues = @{}; Branches = @{}; Reports = @()
        ProjectAccess = $(if ($Offline -or $SkipProject) { 'Skipped' } else { 'Enabled' })
        Unknown = [System.Collections.Generic.List[string]]::new()
    }
    $handoff = $null
    if ($GitHubHandoff) {
        if ($Offline -or $StoreRoot -or $HandoffPath -or $Repository -cne 'RoyMatus/Swypent') {
            throw 'GitHub handoff requires online Swypent guidance without a local handoff source.'
        }
        $handoff = Get-GitHubEpicHandoff -EpicNumber $IssueNumber
    } elseif ($StoreRoot -or $HandoffPath) {
        $handoff = Get-TaskHandoff -Repository $Repository -Issue $IssueNumber -StoreRoot $StoreRoot -Path $HandoffPath
    }
    $snapshot = $handoff.Preferred
    $context.Reports = @(Read-GuidanceReports $context (@($ReportPath) + @($PullRequestEvidencePath)))
    $issue = Read-GuidanceIssue $context $IssueNumber
    if (!$issue) {
        $context.NoRemote = $true
        if ($Offline) { $context.Unknown.Add('Offline mode. GitHub state and relationships were not inspected.') }
    }
    $nativeChildren = @()
    $nativeKnown = $false
    if ($issue) {
        try {
            $nativeChildren = @(Read-GuidanceChildren $context $IssueNumber)
            $nativeKnown = $true
        } catch { $context.Unknown.Add("The native children of #$IssueNumber could not be verified.") }
    }
    $orderedSection = Get-GuidanceSection $issue.Body 'Ordered (?:native children|sub-issues)'
    $preferredOrder = @(foreach ($line in ($orderedSection -split '\r?\n')) {
        if ($line -match '^\s*\|[^|\r\n]+\|\s*(?:\[#([1-9]\d*)\]\([^)]+\)|#([1-9]\d*)\b)[^|\r\n]*\|') {
            [int]($Matches[1] + $Matches[2])
        }
    })
    $isEpic = [bool]($snapshot.epicIssue -or $nativeChildren.Count -or $issue.ProjectWorkType -eq 'Epic' -or $orderedSection)
    $scopeVerified = $isEpic -and $nativeKnown -and $nativeChildren.Count -and
        ($nativeChildren -join ',') -ceq ($preferredOrder -join ',')
    if ($isEpic -and $nativeKnown -and !$scopeVerified) {
        $context.Unknown.Add('The preferred epic order and the live native child list disagree.')
    }
    $parentNumber = if ($issue) { $issue.ParentIssue } else { $snapshot.parentIssue }
    $parent = if ($parentNumber -and $issue) { Read-GuidanceIssue $context $parentNumber }
    $pr = Read-GuidancePullRequest $context $issue $PullRequestNumber $PullRequestEvidencePath
    $task = Get-GuidanceTask $context $IssueNumber $issue $(if (!$isEpic) { $snapshot } else { $snapshot.coordinator }) $parent $pr $isEpic
    if ($pr -and !$task.PullRequestApplies) { $context.Unknown.Add("PR #$($pr.Number) could not be tied to the issue's unique linked branch.") }
    $childNumbers = if ($nativeKnown) { $nativeChildren } else { @($snapshot.tasks | ForEach-Object issue) }
    $children = @(foreach ($number in $childNumbers) {
        $childIssue = if ($issue) { Read-GuidanceIssue $context $number }
        if ($childIssue -and $childIssue.ParentIssue -ne $IssueNumber) {
            $context.Unknown.Add("The native child list and parent link for #$number disagree.")
            $scopeVerified = $false
        }
        $childSnapshot = $snapshot.tasks | Where-Object issue -eq $number
        Get-GuidanceTask $context $number $childIssue $childSnapshot $issue $null $false
    })
    if ($GitHubHandoff -and $nativeKnown -and @($snapshot.tasks | Where-Object { $_ -and $_.issue -notin $nativeChildren }).Count) {
        $scopeVerified = $false
        $context.Unknown.Add('Saved child no longer belongs to the live epic. Reconcile membership before saving.')
    }
    $overlaps = @(Get-GuidanceOverlap $children)
    $conflicts = @($handoff.AffectedIssues | Where-Object { $_ })
    if ($handoff.HasConflict -and !$conflicts.Count) { $conflicts = @($IssueNumber) + @($childNumbers) }
    $projectKnown = $context.ProjectAccess -eq 'Enabled'
    foreach ($child in $children) {
        $child.Recommendation = Select-GuidanceTaskAction $child $conflicts $overlaps $null $projectKnown
    }
    $task.Recommendation = Select-GuidanceTaskAction $task $conflicts $overlaps $pr $projectKnown
    if ($isEpic) { $task.Recommendation = Select-GuidanceEpicAction $task $children $scopeVerified $pr $conflicts }
    $readyChildren = @($children | Where-Object { $_.Recommendation.Code -in 'PlanWork','ReviewCheckPlan','ReviewChildCompletion' } |
        ForEach-Object IssueNumber)
    $blockedChildren = @($children | Where-Object {
        $_.State -eq 'open' -and @($_.TechnicalDependencies | Where-Object { !$_.Satisfied }).Count
    } | ForEach-Object IssueNumber)
    $heldChildren = @($children | Where-Object ProjectStatus -eq 'On Hold' | ForEach-Object IssueNumber)
    $checkoutHead = Resolve-GuidanceCommit $context 'HEAD'
    $checkoutDirty = $null
    if ($checkoutHead) {
        $changes = @(Invoke-GuidanceGit $context @('status', '--porcelain', '--untracked-files=normal'))
        if ($LASTEXITCODE -eq 0) { $checkoutDirty = [bool]$changes.Count }
    }
    [pscustomobject]@{
        Repository = $Repository; IssueNumber = $IssueNumber; IsEpic = $isEpic; AdvisoryOnly = $true
        GitHubAvailable = [bool]$issue; ProjectAccess = $context.ProjectAccess
        Checkout = [pscustomobject]@{ Head = $checkoutHead; Dirty = $checkoutDirty }
        Task = $task; Children = $children; PullRequest = $pr
        PreferredOrder = $preferredOrder; NativeChildren = $nativeChildren; EpicScopeVerified = [bool]$scopeVerified
        ReadyChildren = $readyChildren; BlockedChildren = $blockedChildren; OnHoldChildren = $heldChildren
        FileOverlaps = $overlaps
        Handoff = [pscustomobject]@{
            SnapshotId = $snapshot.snapshotId; Lineage = $handoff.PreferredLineage
            Conflict = [bool]$handoff.HasConflict; AffectedIssues = $conflicts
            Warnings = @($handoff.Warnings | Where-Object { $_ })
        }
        Unknown = $context.Unknown.ToArray()
        HostAssessment = if ($HostChanged) { 'Assess the new local host with Get-ExecutionProfile.ps1 before running checks.' }
        Recommendation = $task.Recommendation
    }
}

function Format-TaskGuidance {
    [CmdletBinding()]
    param([Parameter(Mandatory)]$Guidance)

    "$($Guidance.Repository)#$($Guidance.IssueNumber) | $($Guidance.Recommendation.Message)"
    if ($Guidance.Handoff.Lineage -eq 'GitHub') {
        "Private GitHub checkpoint: $($Guidance.Handoff.SnapshotId)"
    }
    if ($Guidance.HostAssessment) { $Guidance.HostAssessment }
    if ($Guidance.Checkout.Head) { "Local checkout $($Guidance.Checkout.Head) (dirty = $($Guidance.Checkout.Dirty))" }
    if ($Guidance.IsEpic) {
        $order = ($Guidance.PreferredOrder | ForEach-Object { "#$_" }) -join ', '
        $native = ($Guidance.NativeChildren | ForEach-Object { "#$_" }) -join ', '
        "Preferred order: $order | Native children: $native"
        "Eligible children: $($Guidance.ReadyChildren -join ', ') | Dependencies pending: $($Guidance.BlockedChildren -join ', ') | On Hold: $($Guidance.OnHoldChildren -join ', ')"
    }
    foreach ($warning in $Guidance.Handoff.Warnings) { "Handoff warning: $($warning.Code)" }
    foreach ($overlap in $Guidance.FileOverlaps) { "Overlap: $($overlap.Path) ($($overlap.Issues -join ', '))" }
    foreach ($task in @($Guidance.Task) + @($Guidance.Children)) {
        "#$($task.IssueNumber) | GitHub $($task.State ?? 'unknown') $($task.StateReason) | Project $($task.ProjectStatus ?? 'unknown')"
        if ($task.Handoff) {
            if ($task.Handoff.nextStep) { "  Saved next step (advisory): $($task.Handoff.nextStep)" }
            if ($task.Handoff.stopReason) { "  Stopped: $($task.Handoff.stopReason)" }
            foreach ($risk in $task.Handoff.risks) { "  Saved risk: $risk" }
            foreach ($check in $task.Handoff.checks) { "  Saved check (advisory): $($check.name) $($check.result)" }
        }
        if ($task.Git.Head) {
            "  Candidate $($task.Git.Head) | Git base $($task.Git.ActualBase ?? 'unknown')"
        }
        if ($task.Git.TargetBranch) {
            "  Target $($task.Git.TargetBranch.Name) | GitHub tip $($task.Git.TargetBranch.GitHubTip ?? 'unknown')"
        }
        if ($task.Git.TargetAdvanced) { '  The candidate does not include the current target tip.' }
        if ($task.Git.Integration.Commit) {
            "  Integration $($task.Git.Integration.Commit) | $($task.Git.Integration.Status)"
        }
        if ($task.Ownership.Count) {
            "  Declared file ownership ($($task.Assignees -join ', ')): $($task.Ownership -join ', ')"
        }
        if ($task.OwnershipPatterns.Count) {
            "  Ownership patterns to review: $($task.OwnershipPatterns -join ', ')"
        }
        if ($task.TechnicalDependencies.Count) {
            $links = @($task.TechnicalDependencies | ForEach-Object { "#$($_.IssueNumber) ($($_.State ?? 'unknown') $($_.StateReason))" })
            "  Direct dependencies: $($links -join ', ')"
        }
        if ($task.Cancellation) { "  Cancellation: $($task.Cancellation.Decision) | $($task.Cancellation.Impact)" }
        if ($task.CheckPlan) {
            "  $($task.CheckPlan.purpose) check plan | $($task.CheckPlan.reasons.scope)"
            foreach ($stage in @($task.CheckPlan.required_stages) + @($task.CheckPlan.suggested_stages)) {
                "    $stage | $($task.CheckPlan.reasons.stages[$stage])"
            }
        }
        foreach ($report in $task.Reports) {
            "  Original report: $($report.State) | $($report.Report.Commit) | $($report.Report.Path)"
        }
        foreach ($fact in $task.Stale) {
            "  Changed $($fact.Field): handoff [$($fact.Handoff -join ', ')] | $($fact.Source) [$($fact.Observed -join ', ')]"
        }
        foreach ($gap in $task.Unknown) { "  Unknown: $gap" }
        if ($task.IssueNumber -ne $Guidance.IssueNumber) { "  $($task.Recommendation.Message)" }
    }
    if ($Guidance.PullRequest) {
        "PR #$($Guidance.PullRequest.Number) | required mode $($Guidance.PullRequest.RequiredVerificationMode ?? 'unknown')"
        foreach ($blocker in $Guidance.PullRequest.Blockers) { "  PR blocker: $blocker" }
    }
    foreach ($gap in $Guidance.Unknown) { "Unknown: $gap" }
}

Export-ModuleMember -Function Get-TaskGuidance, Format-TaskGuidance
