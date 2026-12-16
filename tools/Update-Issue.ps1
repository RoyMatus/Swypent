<#
.SYNOPSIS
Updates a Swypent issue and its GitHub Project fields through the GitHub API.
.EXAMPLE
./tools/Update-Issue.ps1 -IssueNumber 70 -Status 'In Progress' -WorkType Design -Priority Medium
.EXAMPLE
./tools/Update-Issue.ps1 -IssueNumber 70 -Status Testing -Comment 'Verified on emulator-5554.' -WhatIf
.EXAMPLE
./tools/Update-Issue.ps1 -IssueNumber 39 -Inspect -IncludeContent
.EXAMPLE
./tools/Update-Issue.ps1 -IssueNumber 112 -CreateLinkedBranch codex/issue-112 -EpicIssueNumber 111 -EpicBranch codex/issue-111 -ExpectedBaseCommit $epicTip -WhatIf
.EXAMPLE
./tools/Update-Issue.ps1 -IssueNumber 112 -State closed -EpicIssueNumber 111 -EpicBranch codex/issue-111 -SourceBranch codex/issue-112 -SourceCommit $tested -IntegrationCommit $integrated -ScopedEvidenceFile ./scoped-checks.json -WhatIf
.NOTES
Scoped evidence is a JSON object with commit and checks. Each check has name, result (passed),
durationSeconds, and optional details. Use the clean tested source commit for commit.
#>
[CmdletBinding(SupportsShouldProcess)]
param(
    [Parameter(Mandatory)][ValidateRange(1, 1000000)][int]$IssueNumber,
    [string]$Repository = 'RoyMatus/Swypent',
    [ValidateRange(1, 1000000)][int]$ProjectNumber,
    [string]$Status,
    [string]$WorkType,
    [string]$Priority,
    [string[]]$AddLabels,
    [string[]]$AddAssignees,
    [ValidateRange(1, 1000000)][int]$MilestoneNumber,
    [string]$MilestoneTitle,
    [int]$ParentIssueNumber,
    [int[]]$BlockedByIssueNumbers,
    [int[]]$BlocksIssueNumbers,
    [string]$CreateLinkedBranch,
    [ValidateRange(1, 1000000)][int]$EpicIssueNumber,
    [string]$EpicBranch,
    [ValidatePattern('^[a-fA-F0-9]{40}\z')][string]$ExpectedBaseCommit,
    [string]$SourceBranch,
    [ValidatePattern('^[a-fA-F0-9]{40}\z')][string]$SourceCommit,
    [ValidatePattern('^[a-fA-F0-9]{40}\z')][string]$IntegrationCommit,
    [ValidatePattern('^[a-fA-F0-9]{40}\z')][string]$IntegrationBaseCommit,
    [string]$ScopedEvidenceFile,
    [ValidateSet('open', 'closed')][string]$State,
    [string]$Comment,
    [string]$PullRequestUrl,
    [switch]$Inspect,
    [switch]$IncludeContent,
    [switch]$ListOptions
)

$ErrorActionPreference = 'Stop'
if (($IncludeContent -or $ListOptions) -and -not $Inspect) {
    throw '-IncludeContent and -ListOptions require -Inspect.'
}
$parts = $Repository.Split('/')
if ($parts.Count -ne 2 -or !$parts[0] -or !$parts[1]) { throw 'Repository must have the form owner/name.' }
$completionMarker = "<!-- swypent-completion $($Repository.ToLowerInvariant())#$IssueNumber -->"
Import-Module (Join-Path $PSScriptRoot 'GitHub-Api.psm1') -Force
$client = New-GitHubClient -Repository $Repository

function Get-ProjectItem {
    if (!$ProjectNumber) { throw "Specify the dedicated Swypent Project number." }
    $query = @'
query($owner: String!, $repo: String!, $number: Int!) {
  repository(owner: $owner, name: $repo) {
    issue(number: $number) {
      projectItems(first: 100) {
        nodes {
          id
          project { id number }
          fieldValues(first: 100) {
            nodes {
              ... on ProjectV2ItemFieldSingleSelectValue {
                name
                field { ... on ProjectV2FieldCommon { name } }
              }
            }
          }
        }
      }
    }
  }
}
'@
    try {
        $data = Invoke-GitHubGraphQL -Client $client -Query $query -Variables @{ owner = $parts[0]; repo = $parts[1]; number = $IssueNumber }
    } catch {
        if ($_.Exception.Message -notmatch 'INSUFFICIENT_SCOPES') { throw }
        throw 'GitHub Project access is unavailable. Set GH_TOKEN with read:project for inspection and project for updates.'
    }
    if (!$data.repository.issue) { throw "Issue $Repository#$IssueNumber was not found." }
    $items = @($data.repository.issue.projectItems.nodes | Where-Object { $_.project.number -eq $ProjectNumber })
    if ($items.Count -ne 1) { throw "Expected one project item for issue #$IssueNumber in project #$ProjectNumber; found $($items.Count)." }
    return $items[0]
}

function Get-ProjectValues {
    $item = Get-ProjectItem
    $values = @{}
    foreach ($value in $item.fieldValues.nodes) {
        if ($value.field.name -in @('Status', 'Work Type', 'Priority')) { $values[$value.field.name] = $value.name }
    }
    return [pscustomobject]@{
        Item = $item
        Status = $values['Status']
        WorkType = $values['Work Type']
        Priority = $values['Priority']
    }
}


function Get-IssueLinks([int]$Number) {
    $query = @'
query($owner: String!, $repo: String!, $number: Int!, $after: String) {
  repository(owner: $owner, name: $repo) {
    id nameWithOwner
    issue(number: $number) {
      id number
      parent { number repository { nameWithOwner } }
      linkedBranches(first: 100, after: $after) {
        nodes { ref { name repository { nameWithOwner } } }
        pageInfo { hasNextPage endCursor }
      }
    }
  }
}
'@
    $after = $null
    $branches = @(
        do {
            $data = (Invoke-GitHubGraphQL -Client $client -Query $query -Variables @{
                owner = $parts[0]; repo = $parts[1]; number = $Number; after = $after
            }).repository
            if ($data.nameWithOwner -ne $Repository -or !$data.id -or $data.issue.number -ne $Number -or !$data.issue.id) {
                throw "Could not verify $Repository issue #$Number and its linked branches."
            }
            $data.issue.linkedBranches.nodes | ForEach-Object { $_.ref } | Where-Object { $_ }
            $after = $data.issue.linkedBranches.pageInfo.endCursor
            if ($data.issue.linkedBranches.pageInfo.hasNextPage -and !$after) { throw 'Linked branch pagination is missing its cursor.' }
        } while ($data.issue.linkedBranches.pageInfo.hasNextPage)
    )
    [pscustomobject]@{ RepositoryId = $data.id; IssueId = $data.issue.id; Parent = $data.issue.parent; Branches = $branches }
}

function Assert-LinkedBranch($Links, [string]$Branch, [int]$Number) {
    $matching = @($Links.Branches | Where-Object { $_.name -ceq $Branch -and $_.repository.nameWithOwner -eq $Repository })
    if ($matching.Count -ne 1) { throw "Branch '$Branch' must be linked to $Repository issue #$Number." }
}

function Get-BranchHead([string]$Branch, [switch]$AllowMissing) {
    try {
        $ref = Invoke-GitHubRest -Client $client -Method Get -Path "git/ref/heads/$Branch"
    } catch {
        if ($AllowMissing -and [int]$_.Exception.Response.StatusCode -eq 404) { return }
        throw
    }
    if ($ref.ref -cne "refs/heads/$Branch" -or $ref.object.type -ne 'commit' -or $ref.object.sha -notmatch '^[a-f0-9]{40}\z') {
        throw "Could not verify branch ref 'refs/heads/$Branch' in $Repository."
    }
    $ref.object.sha
}

function Invoke-IssueGit([string[]]$Arguments) {
    $output = & git --no-replace-objects -C (Join-Path $PSScriptRoot '..') @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Git could not verify integration ($($Arguments[0])). Fetch the required commit history before retrying." }
    $output
}

function Assert-Integration([string]$EpicHead, [string]$TopicHead) {
    if ($topicHead -ne $SourceCommit) { throw "The linked source branch '$SourceBranch' does not point to the tested commit." }

    $line = @(Invoke-IssueGit @('rev-list', '--parents', '-1', $IntegrationCommit))
    $parents = $line[0] -split ' '
    if ($parents.Count -lt 2) { throw 'The integration commit must have a parent.' }
    $before = if ($IntegrationBaseCommit) { $IntegrationBaseCommit } else { $parents[1] }
    $history = @(Invoke-IssueGit @('rev-list', '--first-parent', $epicHead))
    $integratedAt = [array]::IndexOf($history, $IntegrationCommit.ToLowerInvariant())
    $baseAt = [array]::IndexOf($history, $before.ToLowerInvariant())
    if ($integratedAt -lt 0 -or $baseAt -le $integratedAt) {
        throw "The integration commit and its preceding base must be on the first-parent history of '$EpicBranch'."
    }
    if ($parents.Count -gt 2 -and ($parents.Count -ne 3 -or $parents[2] -ne $SourceCommit -or $parents[1] -ne $before)) {
        throw 'The integration merge must have the verified base and tested source as its two parents.'
    }
    $sourceBases = @(Invoke-IssueGit @('merge-base', '--all', $before, $SourceCommit))
    if ($sourceBases.Count -ne 1) { throw 'Integration requires one unambiguous common base for the topic changes.' }
    # Raw object IDs and modes preserve whitespace, binaries and mode changes. Reject any extra or omitted file change.
    $diffArgs = @('diff-tree', '--no-commit-id', '-r', '--raw', '--no-abbrev', '--no-renames')
    $sourceDelta = @(Invoke-IssueGit ($diffArgs + @($sourceBases[0], $SourceCommit, '--')))
    $integratedDelta = @(Invoke-IssueGit ($diffArgs + @($before, $IntegrationCommit, '--')))
    if (!$sourceDelta.Count -or ($sourceDelta -join "`n") -cne ($integratedDelta -join "`n")) {
        throw 'The integration delta does not match the linked source changes.'
    }
    $before
}

function Get-CompletionIssue {
    $actual = Invoke-GitHubRest -Client $client -Method Get -Path "issues/$IssueNumber"
    if (!$actual.id -or $actual.number -ne $IssueNumber -or $actual.pull_request -or
        $actual.html_url -ne "https://github.com/$Repository/issues/$IssueNumber" -or $actual.state -notin @('open', 'closed')) {
        throw "Could not verify $Repository issue #$IssueNumber."
    }
    $actual
}

function Assert-CompletionState($Actual) {
    if ($Actual.state -eq 'closed' -and $Actual.state_reason -ne 'completed') {
        throw "Issue #$IssueNumber is closed with reason '$($Actual.state_reason)'. Its existing closure is preserved."
    }
}

function Test-CompletionComment {
    $comments = @(Invoke-GitHubRestPaged -Client $client -Path "issues/$IssueNumber/comments")
    foreach ($entry in $comments) {
        if ($entry.author_association -in @('OWNER', 'MEMBER', 'COLLABORATOR') -and
            ($entry.body -like "*$completionMarker*" -or $entry.body -ceq $legacyCompletionBody)) { return $true }
    }
    return $false
}

$issue = if ($State -eq 'closed') { Get-CompletionIssue } else {
    Invoke-GitHubRest -Client $client -Method Get -Path "issues/$IssueNumber"
}
if (!$issue.id) { throw "Issue $Repository#$IssueNumber was not found." }
$milestones = @()
if ($ListOptions -or $MilestoneTitle) {
    $milestones = @(Invoke-GitHubRestPaged -Client $client -Path 'milestones?state=all')
}
if ($Inspect) {
    $blockedBy = @(Invoke-GitHubRestPaged -Client $client -Path "issues/$IssueNumber/dependencies/blocked_by")
    $blocking = @(Invoke-GitHubRestPaged -Client $client -Path "issues/$IssueNumber/dependencies/blocking")
    $availableLabels = if ($ListOptions) { @(Invoke-GitHubRestPaged -Client $client -Path 'labels') } else { @() }
    $comments = if ($IncludeContent) { @(Invoke-GitHubRestPaged -Client $client -Path "issues/$IssueNumber/comments") } else { @() }
    $linksQuery = @'
query($owner: String!, $repo: String!, $number: Int!) {
  repository(owner: $owner, name: $repo) {
    issue(number: $number) {
      parent { number }
      linkedBranches(first: 100) { totalCount nodes { ref { name } } }
      closedByPullRequestsReferences(first: 2) {
        totalCount pageInfo { hasNextPage }
        nodes { id number state baseRefName headRefName headRefOid headRepository { nameWithOwner } }
      }
    }
  }
}
'@
    $links = (Invoke-GitHubGraphQL -Client $client -Query $linksQuery -Variables @{ owner = $parts[0]; repo = $parts[1]; number = $IssueNumber }).repository.issue
    $project = $null
    $projectAccessError = $null
    try { if ($ProjectNumber) { $project = Get-ProjectValues } } catch {
        if ($_.Exception.Message -notmatch 'GitHub Project access is unavailable') { throw }
        $projectAccessError = $_.Exception.Message
    }
    $inspection = [ordered]@{
        Issue = "$Repository#$IssueNumber"
        Title = $issue.title
        State = $issue.state
        StateReason = $issue.state_reason
        Labels = @($issue.labels | ForEach-Object { $_.name })
        Assignees = @($issue.assignees | ForEach-Object { $_.login })
        Milestone = $issue.milestone.title
        BlockedBy = @($blockedBy | Where-Object { $_ } | ForEach-Object { $_.number })
        Blocking = @($blocking | Where-Object { $_ } | ForEach-Object { $_.number })
        ParentIssue = $links.parent.number
        LinkedBranches = @($links.linkedBranches.nodes | ForEach-Object { $_.ref.name })
        ClosingPullRequest = if ($links.linkedBranches.totalCount -eq 0 -and !$links.linkedBranches.nodes.Count) {
            Get-GitHubClosingPullRequest $links.closedByPullRequestsReferences $Repository $IssueNumber
        }
        ProjectStatus = $project.Status
        ProjectWorkType = $project.WorkType
        ProjectPriority = $project.Priority
        ProjectAccessError = $projectAccessError
        AvailableMilestones = @($milestones | ForEach-Object { "#$($_.number) $($_.title) [$($_.state); $($_.description)]" })
        AvailableLabels = @($availableLabels | ForEach-Object { foreach ($label in @($_)) { $label.name } })
    }
    if ($IncludeContent) {
        $inspection.CompletionCommentUrls = @($comments | Where-Object {
            $_.author_association -in @('OWNER', 'MEMBER', 'COLLABORATOR') -and $_.body -like "*$completionMarker*"
        } | ForEach-Object html_url)
        $inspection.Body = $issue.body
        $inspection.Comments = @($comments | ForEach-Object {
            [pscustomobject]@{ Author = $_.user.login; Body = $_.body; CreatedAt = $_.created_at; Url = $_.html_url }
        })
    }
    [pscustomobject]$inspection
}
if ($MilestoneTitle -and $PSBoundParameters.ContainsKey('MilestoneNumber')) {
    throw 'Specify MilestoneTitle or MilestoneNumber, not both.'
}
if ($MilestoneTitle) {
    $match = @($milestones | Where-Object title -eq $MilestoneTitle)
    if ($match.Count -ne 1) { throw "Expected one milestone titled '$MilestoneTitle'; found $($match.Count)." }
    $MilestoneNumber = $match[0].number
}

$childClosure = $State -eq 'closed' -and [bool]$EpicIssueNumber
$completion = $State -eq 'closed'
if ($PullRequestUrl) {
    $repositoryPattern = [regex]::Escape($Repository)
    if ($PullRequestUrl -notmatch "^https://github\.com/$repositoryPattern/pull/[1-9][0-9]*\z") {
        throw 'PullRequestUrl must be a GitHub pull request URL in the requested repository.'
    }
}
if ($EpicIssueNumber -and (!$EpicBranch -or (!$CreateLinkedBranch -and !$completion))) {
    throw 'Using -EpicIssueNumber requires -EpicBranch and either linked branch creation or completion.'
}
if ($EpicBranch -and !$EpicIssueNumber) { throw '-EpicBranch requires -EpicIssueNumber.' }
if ($childClosure -and (!$SourceBranch -or !$SourceCommit -or !$IntegrationCommit -or !$ScopedEvidenceFile)) {
    throw 'Epic child closure requires -SourceBranch, -SourceCommit, -IntegrationCommit and -ScopedEvidenceFile.'
}
if ($childClosure -and ($PullRequestUrl -or $CreateLinkedBranch -or $ParentIssueNumber)) {
    throw 'Epic child closure requires the existing parent and linked branches and cannot be combined with a PR URL.'
}
if (!$childClosure -and ($SourceBranch -or $SourceCommit -or $IntegrationCommit -or $IntegrationBaseCommit -or $ScopedEvidenceFile)) {
    throw 'Integration evidence requires epic child closure.'
}
if ($completion -and !$childClosure -and !$PullRequestUrl) {
    throw 'Closing an issue requires -PullRequestUrl or verified epic integration evidence.'
}
if ($ExpectedBaseCommit -and !$CreateLinkedBranch) { throw '-ExpectedBaseCommit requires -CreateLinkedBranch.' }
if ($EpicIssueNumber -and $CreateLinkedBranch -and !$ExpectedBaseCommit) {
    throw 'Creating from an epic branch requires -ExpectedBaseCommit from the intended integration tip.'
}
if ($EpicIssueNumber -eq $IssueNumber -or $ParentIssueNumber -eq $IssueNumber) { throw 'An issue cannot be its own parent.' }
foreach ($branch in @($CreateLinkedBranch, $EpicBranch, $SourceBranch) | Where-Object { $_ }) {
    if ($branch -notmatch '^[A-Za-z0-9][A-Za-z0-9_./-]*$') { throw "Invalid branch name '$branch'." }
    $null = & git check-ref-format --branch $branch
    if ($LASTEXITCODE -ne 0) { throw "Invalid branch name '$branch'." }
}
if ($EpicBranch -and ($EpicBranch -ceq $CreateLinkedBranch -or $EpicBranch -ceq $SourceBranch)) {
    throw 'The epic integration branch and child branch must be distinct.'
}

$childLinks = if ($CreateLinkedBranch -or $childClosure) { Get-IssueLinks $IssueNumber }
if ($childLinks -and $childLinks.IssueId -ne $issue.node_id) { throw 'Linked branch issue identity mismatch.' }
if ($EpicIssueNumber) {
    if ($childLinks.Parent.number -ne $EpicIssueNumber -or $childLinks.Parent.repository.nameWithOwner -ne $Repository) {
        throw "Issue #$IssueNumber must already be a child of $Repository issue #$EpicIssueNumber."
    }
    $epicLinks = Get-IssueLinks $EpicIssueNumber
    if ($epicLinks.RepositoryId -ne $childLinks.RepositoryId) { throw 'Epic and child repository identities do not match.' }
    Assert-LinkedBranch $epicLinks $EpicBranch $EpicIssueNumber
}

$createBranch = $false
if ($CreateLinkedBranch) {
    $branchBase = if ($EpicBranch) { $EpicBranch } else { 'main' }
    $baseHead = Get-BranchHead $branchBase
    if ($ExpectedBaseCommit -and $ExpectedBaseCommit -ne $baseHead) { throw "Base '$branchBase' changed from the expected commit." }
    $existingHead = Get-BranchHead $CreateLinkedBranch -AllowMissing
    if ($existingHead) {
        Assert-LinkedBranch $childLinks $CreateLinkedBranch $IssueNumber
        if ($existingHead -ne $baseHead) { throw "Existing linked branch '$CreateLinkedBranch' is at a different commit than the verified base." }
    } else {
        $createBranch = $true
    }
}

$completionAlreadyPosted = $false
if ($completion) {
    Assert-CompletionState $issue
    if ($childClosure) {
        Assert-LinkedBranch $childLinks $SourceBranch $IssueNumber
        $bundle = Get-Content -LiteralPath $ScopedEvidenceFile -Raw | ConvertFrom-Json
        if ($bundle.commit -ne $SourceCommit -or !$bundle.checks) {
            throw 'Scoped evidence must identify the tested source commit and contain passing checks.'
        }
        foreach ($check in $bundle.checks) {
            if ($check.name -isnot [string] -or [string]::IsNullOrWhiteSpace($check.name) -or $check.result -ne 'passed' -or
                $null -eq $check.durationSeconds -or $check.durationSeconds -is [string] -or $check.durationSeconds -is [bool] -or
                ![double]::IsFinite([double]$check.durationSeconds) -or [double]$check.durationSeconds -lt 0) {
                throw 'Each scoped check requires a name, passing result and a finite nonnegative duration in seconds.'
            }
        }
        $epicHead = Get-BranchHead $EpicBranch
        $topicHead = Get-BranchHead $SourceBranch
        $integrationBase = Assert-Integration $epicHead $topicHead
        $repoUrl = "https://github.com/$Repository"
        $evidenceLines = foreach ($check in $bundle.checks) {
            $duration = ([double]$check.durationSeconds).ToString('0.###', [Globalization.CultureInfo]::InvariantCulture)
            $detail = if ($check.details) { " — $($check.details)" } else { '' }
            "- $($check.name) — passed ($duration s)$detail"
        }
        $delivery = @(
            "Integrated into $EpicBranch for #$EpicIssueNumber at [$IntegrationCommit]($repoUrl/commit/$IntegrationCommit)."
            "Tested source [$SourceCommit]($repoUrl/commit/$SourceCommit) from $SourceBranch; integration base [$integrationBase]($repoUrl/commit/$integrationBase)."
            ''
            'Focused checks'
            $evidenceLines
            ''
            'Final combined verification is pending.'
        ) -join "`n"
        $Comment = if ($Comment) { "$Comment`n`n$delivery" } else { $delivery }
    }
}
if ($PullRequestUrl) {
    $Comment = if ($Comment) { "$Comment`n`nPR: $PullRequestUrl" } else { "PR: $PullRequestUrl" }
}
if ($completion) {
    $legacyCompletionBody = $Comment
    $completionAlreadyPosted = Test-CompletionComment
    $Comment = "$Comment`n`n$completionMarker"
}

$projectUpdates = @{ Status = $Status; 'Work Type' = $WorkType; Priority = $Priority }
$requestedFields = @()
$project = if (($completion -and $ProjectNumber) -or $Status -or $WorkType -or $Priority) { Get-ProjectValues }
if ($project.Status -eq 'On Hold' -and ($completion -or $Status -eq 'Done')) {
    throw "Issue #$IssueNumber is On Hold. Resume it explicitly before completing it."
}
if (@($projectUpdates.Values | Where-Object { $_ }).Count -gt 0) {
    $item = $project.Item
    $projectId = $item.project.id
    $fieldQuery = @'
query($id: ID!) {
  node(id: $id) {
    ... on ProjectV2 {
      fields(first: 100) {
        nodes { ... on ProjectV2SingleSelectField { id name options { id name } } }
      }
    }
  }
}
'@
    $fields = (Invoke-GitHubGraphQL -Client $client -Query $fieldQuery -Variables @{ id = $projectId }).node.fields.nodes
    $updateMutation = @'
mutation($project: ID!, $item: ID!, $field: ID!, $option: String!) {
  updateProjectV2ItemFieldValue(input: {
    projectId: $project, itemId: $item, fieldId: $field,
    value: { singleSelectOptionId: $option }
  }) { projectV2Item { id } }
}
'@
    foreach ($fieldName in @('Status', 'Work Type', 'Priority')) {
        $wanted = $projectUpdates[$fieldName]
        $currentValue = switch ($fieldName) { 'Status' { $project.Status } 'Work Type' { $project.WorkType } 'Priority' { $project.Priority } }
        if (!$wanted -or $wanted -eq $currentValue) { continue }
        $field = @($fields | Where-Object name -eq $fieldName)
        if ($field.Count -ne 1) { throw "Project field '$fieldName' was not found or is not a single-select field." }
        $option = @($field[0].options | Where-Object name -eq $wanted)
        if ($option.Count -ne 1) {
            $available = ($field[0].options | ForEach-Object name) -join ', '
            throw "Invalid $fieldName '$wanted'. Available values: $available"
        }
        $requestedFields += [pscustomobject]@{ Name = $fieldName; Value = $wanted; FieldId = $field[0].id; OptionId = $option[0].id }
    }
}

$issuePatch = @{}
if ($AddLabels) {
    $oldLabels = @($issue.labels | ForEach-Object { $_.name })
    foreach ($label in $AddLabels | Where-Object { $_ -notin $oldLabels } | Select-Object -Unique) {
        $null = Invoke-GitHubRest -Client $client -Method Get -Path "labels/$([uri]::EscapeDataString($label))"
    }
    $labels = @(($oldLabels + $AddLabels) | Select-Object -Unique)
    if ($labels.Count -ne $oldLabels.Count) { $issuePatch.labels = $labels }
}
if ($AddAssignees) {
    $oldAssignees = @($issue.assignees | ForEach-Object { $_.login })
    foreach ($login in $AddAssignees | Where-Object { $_ -notin $oldAssignees } | Select-Object -Unique) {
        $null = Invoke-GitHubRest -Client $client -Method Get -Path "assignees/$([uri]::EscapeDataString($login))"
    }
    $assignees = @(($oldAssignees + $AddAssignees) | Select-Object -Unique)
    if ($assignees.Count -ne $oldAssignees.Count) { $issuePatch.assignees = $assignees }
}
if (($PSBoundParameters.ContainsKey('MilestoneNumber') -or $MilestoneTitle) -and $issue.milestone.number -ne $MilestoneNumber) {
    $null = Invoke-GitHubRest -Client $client -Method Get -Path "milestones/$MilestoneNumber"
    $issuePatch.milestone = $MilestoneNumber
}
if ($State -and $issue.state -ne $State) {
    $issuePatch.state = $State
    if ($completion) { $issuePatch.state_reason = 'completed' }
}
$parentId = $null
if ($ParentIssueNumber) {
    $parent = Invoke-GitHubRest -Client $client -Method Get -Path "issues/$ParentIssueNumber"
    if (!$parent.id -or $parent.number -ne $ParentIssueNumber -or $parent.pull_request) { throw "Invalid parent issue #$ParentIssueNumber." }
    $knownParent = (Get-IssueLinks $IssueNumber).Parent
    if ($knownParent.number -ne $ParentIssueNumber -or $knownParent.repository.nameWithOwner -ne $Repository) {
        if ($knownParent) { throw "Issue #$IssueNumber already has a different parent." }
        $parentId = $parent.id
    }
}
$relationships = @(
    foreach ($kind in @('blocked_by', 'blocking')) {
        $numbers = if ($kind -eq 'blocked_by') { $BlockedByIssueNumbers } else { $BlocksIssueNumbers }
        if (!$numbers) { continue }
        $existing = @(Invoke-GitHubRestPaged -Client $client -Path "issues/$IssueNumber/dependencies/$kind")
        foreach ($number in ($numbers | Select-Object -Unique)) {
            if ($number -eq $IssueNumber) { throw 'An issue cannot block itself.' }
            if ($number -le 0) { throw "Invalid dependency issue number $number." }
            if ($number -in $existing.number) { continue }
            $other = Invoke-GitHubRest -Client $client -Method Get -Path "issues/$number"
            if (!$other.id -or $other.number -ne $number -or $other.pull_request) { throw "Invalid dependency issue #$number." }
            $path = if ($kind -eq 'blocked_by') { "issues/$IssueNumber/dependencies/blocked_by" } else { "issues/$number/dependencies/blocked_by" }
            $id = if ($kind -eq 'blocked_by') { $other.id } else { $issue.id }
            $message = if ($kind -eq 'blocked_by') { "Blocked by #$number" } else { "Blocks #$number" }
            [pscustomobject]@{ Path = $path; Id = $id; Message = $message }
        }
    }
)
if ($BlockedByIssueNumbers -and $BlocksIssueNumbers -and @($BlockedByIssueNumbers | Where-Object { $_ -in $BlocksIssueNumbers }).Count) {
    throw 'The same issue cannot both block and be blocked by this issue.'
}
if ($Comment.Length -gt 65536) { throw 'The requested issue comment exceeds 65536 characters.' }

if ($childClosure -and ((Get-BranchHead $EpicBranch) -ne $epicHead -or (Get-BranchHead $SourceBranch) -ne $topicHead)) {
    throw 'The epic or source branch changed during integration verification.'
}

# All requested fields, references and evidence have been validated before the first mutation.
if ($createBranch -and $PSCmdlet.ShouldProcess("$Repository#$IssueNumber", "Create linked branch $CreateLinkedBranch at $baseHead")) {
    if ((Get-BranchHead $branchBase) -ne $baseHead) { throw "Base '$branchBase' changed during validation." }
    $mutation = @'
mutation($issue: ID!, $repository: ID!, $name: String!, $oid: GitObjectID!) {
  createLinkedBranch(input: { issueId: $issue, repositoryId: $repository, name: $name, oid: $oid }) {
    linkedBranch { id }
  }
}
'@
    $null = Invoke-GitHubGraphQL -Client $client -Query $mutation -Variables @{
        issue = $issue.node_id; repository = $childLinks.RepositoryId; name = $CreateLinkedBranch; oid = $baseHead
    }
    Assert-LinkedBranch (Get-IssueLinks $IssueNumber) $CreateLinkedBranch $IssueNumber
    if ((Get-BranchHead $CreateLinkedBranch) -ne $baseHead) { throw 'The created branch does not match the verified base.' }
    Write-Output "Linked branch = $CreateLinkedBranch"
}

if ($issuePatch.Count) {
    if ($PSCmdlet.ShouldProcess("$Repository#$IssueNumber", 'Update issue fields')) {
        if ($completion) {
            $current = Get-CompletionIssue
            Assert-CompletionState $current
            if ($current.state -eq 'closed') {
                $issuePatch.Remove('state')
                $issuePatch.Remove('state_reason')
            }
        }
        if ($issuePatch.Count) {
            $null = Invoke-GitHubRest -Client $client -Method Patch -Path "issues/$IssueNumber" -Body $issuePatch
            Write-Output 'Issue fields updated'
        }
        if ($completion) {
            $current = Get-CompletionIssue
            Assert-CompletionState $current
            if ($current.state -ne 'closed') { throw 'Issue closure was not confirmed.' }
        }
    } elseif ($completion -and !$WhatIfPreference) {
        return
    }
}

foreach ($requested in $requestedFields) {
    if (!$PSCmdlet.ShouldProcess("$Repository#$IssueNumber", "Set project $($requested.Name) to $($requested.Value)")) { continue }
    try {
        $null = Invoke-GitHubGraphQL -Client $client -Query $updateMutation -Variables @{
            project = $project.Item.project.id; item = $project.Item.id; field = $requested.FieldId; option = $requested.OptionId
        }
    } catch {
        if ($_.Exception.Message -notmatch 'INSUFFICIENT_SCOPES') { throw }
        throw 'GitHub Project update requires GH_TOKEN with the project scope.'
    }
    $actual = Get-ProjectValues
    $actualValue = switch ($requested.Name) { 'Status' { $actual.Status } 'Work Type' { $actual.WorkType } 'Priority' { $actual.Priority } }
    if ($actualValue -ne $requested.Value) { throw "Project $($requested.Name) update was not confirmed: expected '$($requested.Value)', got '$actualValue'." }
    Write-Output "Project $($requested.Name) = $($requested.Value)"
}
if ($parentId -and $PSCmdlet.ShouldProcess("$Repository#$IssueNumber", "Set parent issue #$ParentIssueNumber")) {
    $null = Invoke-GitHubRest -Client $client -Method Post -Path "issues/$ParentIssueNumber/sub_issues" -Body @{ sub_issue_id = $issue.id }
    Write-Output "Parent issue = #$ParentIssueNumber"
}
foreach ($relationship in $relationships) {
    if ($PSCmdlet.ShouldProcess("$Repository#$IssueNumber", $relationship.Message)) {
        $null = Invoke-GitHubRest -Client $client -Method Post -Path $relationship.Path -Body @{ issue_id = $relationship.Id }
        Write-Output $relationship.Message
    }
}
if ($Comment -and !$completionAlreadyPosted -and $PSCmdlet.ShouldProcess("$Repository#$IssueNumber", 'Post issue comment')) {
    if ($completion) {
        $actual = Get-CompletionIssue
        Assert-CompletionState $actual
        if ($actual.state -ne 'closed') { throw 'Issue closure was not confirmed.' }
        if (Test-CompletionComment) { return }
    }
    $null = Invoke-GitHubRest -Client $client -Method Post -Path "issues/$IssueNumber/comments" -Body @{ body = $Comment }
    if ($completion -and !(Test-CompletionComment)) { throw 'Issue completion comment was not confirmed.' }
    Write-Output 'Issue comment posted'
}
