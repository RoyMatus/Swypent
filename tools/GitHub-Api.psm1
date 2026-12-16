function New-GitHubClient {
    param([Parameter(Mandatory)][string]$Repository)

    if ($Repository -notmatch '^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$') {
        throw 'Repository must have the form owner/name.'
    }
    $token = if ($env:GH_TOKEN) { $env:GH_TOKEN } elseif ($env:GITHUB_TOKEN) { $env:GITHUB_TOKEN } else {
        $credential = "protocol=https`nhost=github.com`n`n" | & git credential fill
        if ($LASTEXITCODE -ne 0) { throw 'Git Credential Manager did not return a GitHub credential.' }
        ($credential | Where-Object { $_ -like 'password=*' } | Select-Object -First 1) -replace '^password=', ''
    }
    if (!$token) { throw 'Set GH_TOKEN/GITHUB_TOKEN or sign in through Git Credential Manager.' }
    [pscustomobject]@{
        Repository = $Repository
        Headers = @{
            Authorization = "Bearer $token"
            Accept = 'application/vnd.github+json'
            'X-GitHub-Api-Version' = '2022-11-28'
        }
    }
}

function Get-GitHubRepositoryCapabilities {
    param([Parameter(Mandatory)]$Client)
    $repository = Invoke-RestMethod -Uri "https://api.github.com/repos/$($Client.Repository)" -Headers $Client.Headers -TimeoutSec 30 -ErrorAction Stop
    if ($repository.full_name -cne $Client.Repository) { throw 'Repository identity mismatch.' }
    # Repository permissions are advisory: fine-grained tokens may further restrict endpoint writes.
    [pscustomobject]@{ repository=$repository.full_name; readable=$true;
        push=[bool]$repository.permissions.push; admin=[bool]$repository.permissions.admin;
        writeEndpointAccess='Not proven by a read-only probe' }
}

function Invoke-GitHubRest {
    param(
        [Parameter(Mandatory)]$Client,
        [Parameter(Mandatory)][ValidateSet('Get', 'Post', 'Patch', 'Put', 'Delete')][string]$Method,
        [Parameter(Mandatory)][string]$Path,
        [hashtable]$Body
    )

    $uri = "https://api.github.com/repos/$($Client.Repository)/$Path"
    if ($Method -eq 'Get') { return Invoke-RestMethod -Uri $uri -Method Get -Headers $Client.Headers -TimeoutSec 60 -ErrorAction Stop }
    if ($PSBoundParameters.ContainsKey('Body')) {
        $json = $Body | ConvertTo-Json -Depth 12 -Compress
        return Invoke-RestMethod -Uri $uri -Method $Method -Headers $Client.Headers -ContentType 'application/json' -Body $json -TimeoutSec 60 -ErrorAction Stop
    }
    return Invoke-RestMethod -Uri $uri -Method $Method -Headers $Client.Headers -TimeoutSec 60 -ErrorAction Stop
}

function Invoke-GitHubRestPaged {
    param(
        [Parameter(Mandatory)]$Client,
        [Parameter(Mandatory)][string]$Path
    )

    $separator = if ($Path.Contains('?')) { '&' } else { '?' }
    $page = 1
    do {
        $response = @(Invoke-GitHubRest -Client $Client -Method Get -Path "${Path}${separator}per_page=100&page=$page")
        $items = @(foreach ($entry in $response) { foreach ($item in @($entry)) { $item } })
        foreach ($item in $items) { Write-Output $item }
        $page++
    } while ($items.Count -eq 100)
}

function Invoke-GitHubGraphQL {
    param(
        [Parameter(Mandatory)]$Client,
        [Parameter(Mandatory)][string]$Query,
        [Parameter(Mandatory)][hashtable]$Variables
    )

    $body = @{ query = $Query; variables = $Variables } | ConvertTo-Json -Depth 12 -Compress
    $result = Invoke-RestMethod -Uri 'https://api.github.com/graphql' -Method Post -Headers $Client.Headers -ContentType 'application/json' -Body $body
    if ($result.errors) {
        $messages = @($result.errors | ForEach-Object { $_.message })
        if (@($result.errors | Where-Object { $_.type -eq 'INSUFFICIENT_SCOPES' }).Count -gt 0) {
            throw 'GitHub GraphQL access is unavailable (INSUFFICIENT_SCOPES). Check the token permissions.'
        }
        throw ($messages -join '; ')
    }
    return $result.data
}

function Get-GitHubConnectionNodes {
    param([string]$Relationship, [scriptblock]$ReadPage)

    $cursor = $null
    $total = $null
    $cursors = [System.Collections.Generic.HashSet[string]]::new()
    $nodes = [System.Collections.Generic.HashSet[string]]::new()
    do {
        $page = & $ReadPage $cursor
        if ($null -eq $page -or $page.nodes -isnot [array] -or
            $page.pageInfo.hasNextPage -isnot [bool] -or $page.totalCount -notmatch '^\d+$') {
            throw "$Relationship is unavailable or has incomplete pagination metadata."
        }
        if ($null -eq $total) { $total = $page.totalCount }
        if ($total -ne $page.totalCount) { throw "$Relationship changed during pagination." }
        foreach ($node in $page.nodes) {
            if (!$node.id -or !$nodes.Add([string]$node.id)) {
                throw "$Relationship has a missing or duplicate entry."
            }
            $node
        }
        $cursor = $page.pageInfo.endCursor
        if ($page.pageInfo.hasNextPage -and (!$page.nodes.Count -or !$cursor -or !$cursors.Add($cursor) -or $nodes.Count -ge $total)) {
            throw "$Relationship has incomplete pagination."
        }
    } while ($page.pageInfo.hasNextPage)
    if ($nodes.Count -ne $total) { throw "$Relationship has incomplete pagination." }
}

function Get-GitHubEpicBodySection {
    param([string]$Body, [string]$Heading)

    $headings = [regex]::Matches($Body, "(?im)^ {0,3}#{1,6}[ \t]+(?:$Heading)[ \t]*\r?$")
    if ($headings.Count -gt 1) { throw "Epic body contains more than one '$Heading' section." }
    if ($headings.Count -eq 1) {
        ($Body.Substring($headings[0].Index + $headings[0].Length) -split '(?m)^ {0,3}#{1,6}[ \t]+', 2)[0]
    }
}

# Once a PR is opened GitHub can replace the issue's linked branch with the
# closing PR. Only an unambiguous open same-repository head can identify it.
function Get-GitHubClosingPullRequest {
    param($Connection, [string]$Repository, [int]$IssueNumber)
    if ($Connection.totalCount -ne 1 -or $Connection.nodes -isnot [array] -or
        $Connection.nodes.Count -ne 1 -or $Connection.pageInfo.hasNextPage -isnot [bool] -or
        $Connection.pageInfo.hasNextPage) { return }
    $link = $Connection.nodes[0]
    if ($link.id -and $link.number -match '^[1-9]\d*$' -and $link.state -ceq 'OPEN' -and
        $link.headRepository.nameWithOwner -eq $Repository -and $link.baseRefName -ceq 'main' -and
        $link.headRefName -cmatch "^codex/(?:issue|epic)-$IssueNumber(?:[-/]|$)" -and
        $link.headRefOid -cmatch '^[a-f0-9]{40}$') { $link }
}

function Get-GitHubPullRequestEpic {
    [CmdletBinding()]
    param([Parameter(Mandatory)]$Client, [Parameter(Mandatory)]$PullRequest)

    if (!$PullRequest.base.ref -or $PullRequest.base.repo.full_name -ne $Client.Repository -or
        !$PullRequest.head.ref -or !$PullRequest.head.repo.full_name) {
        throw 'PR head or base branch identity is unavailable.'
    }
    if ($PullRequest.base.ref -cne 'main') { return }

    $parts = $Client.Repository.Split('/')
    $prVariables = @{ owner = $parts[0]; repo = $parts[1]; number = [int]$PullRequest.number }
    $prQuery = @'
query PullRequestClosingIssues($owner: String!, $repo: String!, $number: Int!, $cursor: String) {
  repository(owner: $owner, name: $repo) {
    pullRequest(number: $number) {
      closingIssuesReferences(first: 100, after: $cursor) {
        totalCount
        nodes { id number repository { nameWithOwner } }
        pageInfo { hasNextPage endCursor }
      }
    }
  }
}
'@
    $references = @(Get-GitHubConnectionNodes -Relationship "PR #$($PullRequest.number) native closing issues" -ReadPage {
        param($cursor)
        $prVariables.cursor = $cursor
        (Invoke-GitHubGraphQL -Client $Client -Query $prQuery -Variables $prVariables).repository.pullRequest.closingIssuesReferences
    })
    if (@($references | Where-Object { !$_.repository.nameWithOwner -or $_.number -notmatch '^[1-9]\d*$' }).Count) {
        throw "PR #$($PullRequest.number) has an incomplete native closing issue reference."
    }
    $nativeNumbers = @($references | Where-Object { $_.repository.nameWithOwner -eq $Client.Repository } | ForEach-Object { [int]$_.number })
    $candidateNumbers = [System.Collections.Generic.HashSet[int]]::new()
    foreach ($number in $nativeNumbers) { $null = $candidateNumbers.Add($number) }

    # The numbered issue branch and body can still identify a candidate when GitHub's closing link disappears.
    $repo = [regex]::Escape($Client.Repository)
    foreach ($match in [regex]::Matches([string]$PullRequest.body, "(?im)\b(?:close[sd]?|fix(?:e[sd])?|resolve[sd]?)\s+(?:$repo)?#([1-9]\d*)\b")) {
        $null = $candidateNumbers.Add([int]$match.Groups[1].Value)
    }
    if ($PullRequest.head.repo.full_name -eq $Client.Repository -and $PullRequest.head.ref -cmatch '^codex/(issue|epic)-([1-9]\d*)(?:[-/]|$)') {
        $null = $candidateNumbers.Add([int]$Matches[2])
    }

    $issueQuery = @'
query PullRequestEpicCandidate($owner: String!, $repo: String!, $number: Int!) {
  repository(owner: $owner, name: $repo) {
    issue(number: $number) {
      id number body state
      repository { nameWithOwner }
      issueType { name }
      subIssues(first: 1) { totalCount }
    }
  }
}
'@
    $orderedHeading = 'Ordered (?:native children|sub-issues)'
    $epics = @(foreach ($number in $candidateNumbers) {
        $issue = (Invoke-GitHubGraphQL -Client $Client -Query $issueQuery -Variables @{
            owner = $parts[0]; repo = $parts[1]; number = $number
        }).repository.issue
        if (!$issue.id -or $issue.number -ne $number -or $issue.repository.nameWithOwner -ne $Client.Repository -or
            $issue.body -isnot [string] -or $issue.subIssues.totalCount -notmatch '^\d+$') {
            throw "Issue #$number is unavailable or has incomplete epic metadata."
        }
        $ordered = Get-GitHubEpicBodySection -Body $issue.body -Heading $orderedHeading
        if ($issue.subIssues.totalCount -gt 0 -or $null -ne $ordered -or $issue.issueType.name -eq 'Epic' -or
            $PullRequest.head.ref -cmatch "^codex/epic-$number(?:[-/]|$)") {
            $issue
        }
    })
    if ($epics.Count -eq 0) { return }
    if ($epics.Count -ne 1) { throw "PR #$($PullRequest.number) references multiple epic issues." }

    $epic = $epics[0]
    $epicNumber = $epic.number
    if ($epic.state -cne 'OPEN') { throw "Epic #$epicNumber must be open before its final PR merges." }
    if ($epicNumber -notin $nativeNumbers) { throw "PR #$($PullRequest.number) has no native closing reference to epic #$epicNumber." }

    $epicVariables = @{ owner = $parts[0]; repo = $parts[1]; number = $epicNumber }
    $branchState = @{}
    $branchesQuery = @'
query EpicLinkedBranches($owner: String!, $repo: String!, $number: Int!, $cursor: String) {
  repository(owner: $owner, name: $repo) {
    issue(number: $number) {
      id
      closedByPullRequestsReferences(first: 2) {
        totalCount pageInfo { hasNextPage }
        nodes { id number state baseRefName headRefName headRefOid headRepository { nameWithOwner } }
      }
      linkedBranches(first: 100, after: $cursor) {
        totalCount
        nodes { id ref { name repository { nameWithOwner } } }
        pageInfo { hasNextPage endCursor }
      }
    }
  }
}
'@
    $branches = @(Get-GitHubConnectionNodes -Relationship "Epic #$epicNumber linked branches" -ReadPage {
        param($cursor)
        $epicVariables.cursor = $cursor
        $result = (Invoke-GitHubGraphQL -Client $Client -Query $branchesQuery -Variables $epicVariables).repository.issue
        if ($result.id -cne $epic.id) { throw "Epic #$epicNumber identity changed while reading linked branches." }
        $branchState.Closing = $result.closedByPullRequestsReferences
        $result.linkedBranches
    })
    $linked = $branches | Where-Object { $_.ref.name -ceq $PullRequest.head.ref -and $_.ref.repository.nameWithOwner -eq $Client.Repository }
    if (!$branches.Count) {
        $closing = Get-GitHubClosingPullRequest $branchState.Closing $Client.Repository $epicNumber
        $linked = $closing -and $closing.id -ceq $PullRequest.node_id -and $closing.number -eq $PullRequest.number -and
            $closing.headRefName -ceq $PullRequest.head.ref -and $closing.headRefOid -ceq $PullRequest.head.sha
    }
    if (!$linked -or $PullRequest.head.repo.full_name -ne $Client.Repository) {
        throw "PR #$($PullRequest.number) head '$($PullRequest.head.ref)' is not a linked integration branch for epic #$epicNumber."
    }

    $ordered = Get-GitHubEpicBodySection -Body $epic.body -Heading $orderedHeading
    $orderedChildren = @(foreach ($line in ($ordered -split '\r?\n')) {
        if ($line -match '^\s*\|\s*#?\s*(?:Order\b|:?-{3,})') { continue }
        if ($line -notmatch '^\s*\|') { continue }
        if ($line -notmatch '^\s*\|[^|\r\n]+\|\s*(?:\[#([1-9]\d*)\]\([^)]+\)|#([1-9]\d*)\b)[^|\r\n]*\|') {
            throw "Epic #$epicNumber has an unreadable ordered child row."
        }
        [int]($Matches[1] + $Matches[2])
    })
    if (!$orderedChildren.Count -or ($orderedChildren | Select-Object -Unique).Count -ne $orderedChildren.Count) {
        throw "Epic #$epicNumber needs a nonempty ordered child list without duplicates."
    }

    $childrenQuery = @'
query EpicSubIssues($owner: String!, $repo: String!, $number: Int!, $cursor: String) {
  repository(owner: $owner, name: $repo) {
    issue(number: $number) {
      id
      subIssues(first: 100, after: $cursor) {
        totalCount
        nodes { id number state stateReason repository { nameWithOwner } }
        pageInfo { hasNextPage endCursor }
      }
    }
  }
}
'@
    $children = @(Get-GitHubConnectionNodes -Relationship "Epic #$epicNumber native sub-issues" -ReadPage {
        param($cursor)
        $epicVariables.cursor = $cursor
        $result = (Invoke-GitHubGraphQL -Client $Client -Query $childrenQuery -Variables $epicVariables).repository.issue
        if ($result.id -cne $epic.id) { throw "Epic #$epicNumber identity changed while reading native sub-issues." }
        $result.subIssues
    })
    if (@($children | Where-Object { $_.repository.nameWithOwner -ne $Client.Repository -or $_.number -notmatch '^[1-9]\d*$' }).Count) {
        throw "Epic #$epicNumber has an incomplete or foreign native sub-issue."
    }
    $nativeChildren = @($children | ForEach-Object { [int]$_.number })
    if ($children.Count -ne $epic.subIssues.totalCount -or ($orderedChildren -join ',') -cne ($nativeChildren -join ',')) {
        throw "Epic #$epicNumber ordered children ($($orderedChildren -join ', ')) disagree with native sub-issues ($($nativeChildren -join ', '))."
    }
    $otherClosingIssues = @($nativeChildren | Where-Object { $_ -in $nativeNumbers })
    if ($otherClosingIssues.Count) {
        throw "PR #$($PullRequest.number) would close epic #$epicNumber child issues ($($otherClosingIssues -join ', ')). Close them with integration evidence first."
    }

    $cancellation = Get-GitHubEpicBodySection -Body $epic.body -Heading 'Cancelled children'
    $cancelled = [System.Collections.Generic.HashSet[int]]::new()
    foreach ($line in ($cancellation -split '\r?\n')) {
        if ($line -match '^\s*\|\s*(?:Child\b|:?-{3,})') { continue }
        if ($line -notmatch '^\s*\|') { continue }
        if ($line -notmatch '^\s*\|\s*#([1-9]\d*)\s*\|\s*([^|\r\n]+)\|\s*([^|\r\n]+)\|\s*$' -or
            [string]::IsNullOrWhiteSpace($Matches[2]) -or [string]::IsNullOrWhiteSpace($Matches[3])) {
            throw "Epic #$epicNumber cancellations need a Child, Decision and Impact row per cancelled issue."
        }
        $number = [int]$Matches[1]
        if ($number -notin $nativeChildren -or !$cancelled.Add($number)) {
            throw "Epic #$epicNumber cancellation for issue #$number has no unique native child."
        }
    }

    $blockers = @(foreach ($child in $children) {
        $number = [int]$child.number
        if ($cancelled.Contains($number)) {
            if ($child.state -cne 'CLOSED' -or $child.stateReason -cne 'NOT_PLANNED') {
                "Epic #$epicNumber cancelled child #$number must be closed as NOT_PLANNED."
            }
        } elseif ($child.state -ceq 'OPEN') {
            "Epic #$epicNumber required child #$number is open."
        } elseif ($child.state -cne 'CLOSED' -or $child.stateReason -cne 'COMPLETED') {
            "Epic #$epicNumber required child #$number needs a COMPLETED closure or an explicit cancellation decision and impact."
        }
    })

    [pscustomobject]@{
        IssueNumber = $epicNumber
        RequiredChildIssueNumbers = @($orderedChildren | Where-Object { !$cancelled.Contains($_) })
        CancelledChildIssueNumbers = @($orderedChildren | Where-Object { $cancelled.Contains($_) })
        Blockers = $blockers
    }
}

function Assert-GitHubIssuesRemainOpen {
    param([Parameter(Mandatory)]$Client, [Parameter(Mandatory)]$PullRequest,
          [Parameter(Mandatory)][int[]]$IssueNumbers)
    if (!$IssueNumbers.Count) { throw 'Specify at least one issue to preserve.' }
    $parts = $Client.Repository.Split('/')
    $query = @'
query($owner: String!, $repo: String!, $number: Int!) {
  repository(owner: $owner, name: $repo) {
    pullRequest(number: $number) {
      closingIssuesReferences(first: 100) {
        nodes { number repository { nameWithOwner } }
        pageInfo { hasNextPage }
      }
    }
  }
}
'@
    $data = Invoke-GitHubGraphQL -Client $Client -Query $query -Variables @{owner=$parts[0];repo=$parts[1];number=[int]$PullRequest.number}
    $references = $data.repository.pullRequest.closingIssuesReferences
    if ($null -eq $references -or $references.pageInfo.hasNextPage) { throw 'Native closing issue references are unavailable or incomplete.' }
    foreach ($issueNumber in ($IssueNumbers | Sort-Object -Unique)) {
        $issue = Invoke-GitHubRest -Client $Client -Method Get -Path "issues/$issueNumber"
        if ($issue.state -cne 'open' -or $issue.pull_request) { throw "Issue #$issueNumber is not an open issue." }
        $native = @($references.nodes | Where-Object { $_.number -eq $issueNumber -and $_.repository.nameWithOwner -ceq $Client.Repository })
        $pattern = "(?im)\b(?:close[sd]?|fix(?:e[sd])?|resolve[sd]?)\s+(?:$([regex]::Escape($Client.Repository)))?\s*#$issueNumber\b"
        if ($native.Count -or $PullRequest.body -match $pattern) {
            throw "Preparatory PR #$($PullRequest.number) would close issue #$issueNumber. Remove the closing keyword/native link and verify it remains open before merging."
        }
    }
}

function Get-GitHubPullRequestBlockers {
    param(
        [Parameter(Mandatory)]$PullRequest,
        [array]$Checks = @(),
        [array]$Statuses = @(),
        [array]$RequiredChecks = @(),
        [switch]$LocalVerificationPassed
    )

    $number = $PullRequest.number
    $blockers = [System.Collections.Generic.List[string]]::new()
    if ($PullRequest.merged) {
        $blockers.Add("PR #$number is already merged.")
        return $blockers.ToArray()
    }
    if ($PullRequest.state -ne 'open') {
        $blockers.Add("PR #$number is closed.")
        return $blockers.ToArray()
    }
    if ($PullRequest.draft) {
        $blockers.Add("PR #$number is a draft.")
    }
    if ($PullRequest.mergeable -ne $true -or $PullRequest.mergeable_state -ne 'clean') {
        $blockers.Add("PR #$number is not ready to merge (state: $($PullRequest.mergeable_state)).")
    }
    if (!$LocalVerificationPassed -and $Checks.Count -eq 0 -and $Statuses.Count -eq 0) {
        $blockers.Add("PR #$number has no check runs or commit statuses; refusing to merge without CI evidence.")
    }
    $badChecks = @($Checks | Where-Object { $_.status -ne 'completed' -or $_.conclusion -notin @('success', 'neutral', 'skipped') })
    if ($badChecks.Count -gt 0) {
        $summary = @($badChecks | ForEach-Object { "$($_.name): $($_.status)/$($_.conclusion)" }) -join '; '
        $blockers.Add("PR #$number has incomplete or failed checks: $summary")
    }
    $badStatuses = @($Statuses | Where-Object { $_.state -ne 'success' })
    if ($badStatuses.Count -gt 0) {
        $summary = @($badStatuses | ForEach-Object { "$($_.context): $($_.state)" }) -join '; '
        $blockers.Add("PR #$number has pending or failed commit statuses: $summary")
    }
    foreach ($required in $RequiredChecks) {
        $matchingChecks = @($Checks | Where-Object {
            $_.name -eq $required.context -and
            ($null -eq $required.app_id -or $required.app_id -eq -1 -or $_.app.id -eq $required.app_id)
        })
        $matchingStatuses = if ($null -eq $required.app_id -or $required.app_id -eq -1) {
            @($Statuses | Where-Object { $_.context -eq $required.context })
        } else { @() }
        if ($matchingChecks.Count -eq 0 -and $matchingStatuses.Count -eq 0) {
            $blockers.Add("PR #$number is missing required check '$($required.context)' (app: $($required.app_id)).")
        } elseif (@($matchingChecks | Where-Object { $_.status -eq 'completed' -and $_.conclusion -eq 'success' }).Count -eq 0 -and
                  @($matchingStatuses | Where-Object state -eq 'success').Count -eq 0) {
            $blockers.Add("PR #$number required check '$($required.context)' has no successful result.")
        }
    }
    return $blockers.ToArray()
}

function Assert-GitHubPullRequestReady {
    param(
        [Parameter(Mandatory)]$PullRequest,
        [array]$Checks = @(),
        [array]$Statuses = @(),
        [array]$RequiredChecks = @(),
        [switch]$LocalVerificationPassed
    )

    $blockers = @(Get-GitHubPullRequestBlockers -PullRequest $PullRequest -Checks $Checks -Statuses $Statuses -RequiredChecks $RequiredChecks -LocalVerificationPassed:$LocalVerificationPassed)
    if ($blockers.Count -gt 0) { throw ($blockers -join '; ') }
}


function Get-GitHubRequiredChecks {
    param([Parameter(Mandatory)]$Client, [Parameter(Mandatory)][string]$Branch)

    $encoded = [uri]::EscapeDataString($Branch)
    # This endpoint includes active repository/inherited rulesets, not classic protection.
    $rules = @(Invoke-GitHubRestPaged -Client $Client -Path "rules/branches/$encoded")
    $checks = @(foreach ($rule in $rules) {
        if ($rule.type -eq 'required_status_checks') {
            foreach ($check in $rule.parameters.required_status_checks) {
                [pscustomobject]@{ context = $check.context; app_id = $check.integration_id }
            }
        }
    })
    try {
        $classic = Invoke-GitHubRest -Client $Client -Method Get -Path "branches/$encoded/protection"
    } catch {
        if ([int]$_.Exception.Response.StatusCode -ne 404) { throw }
        $classic = $null
    }
    $checks += @($classic.required_status_checks.checks | Where-Object { $_ })
    foreach ($context in @($classic.required_status_checks.contexts | Where-Object { $_ })) {
        if (@($checks | Where-Object context -eq $context).Count -eq 0) {
            $checks += [pscustomobject]@{ context = $context; app_id = $null }
        }
    }
    # Keep distinct sources for the same name: every applicable restriction must hold.
    $checks | Sort-Object context, app_id -Unique
}

Export-ModuleMember -Function Get-GitHubClosingPullRequest, Get-GitHubRequiredChecks, New-GitHubClient, Invoke-GitHubRest, Invoke-GitHubRestPaged, Invoke-GitHubGraphQL, Get-GitHubPullRequestBlockers, Assert-GitHubPullRequestReady, Assert-GitHubIssuesRemainOpen, Get-GitHubRepositoryCapabilities, Get-GitHubPullRequestEpic
