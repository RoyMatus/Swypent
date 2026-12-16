BeforeAll {
    $fixtureRoot = (New-Item -ItemType Directory -Path (Join-Path $TestDrive 'issue-tool')).FullName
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
    $main = Add-FixtureCommit 'main.txt' 'Shared ancestor'
    $null = Invoke-FixtureGit switch --quiet -c codex/child
    $source = Add-FixtureCommit 'child.txt' 'Child work'
    $null = Invoke-FixtureGit switch --quiet main
    $null = Invoke-FixtureGit switch --quiet -c codex/epic
    $epicBase = Add-FixtureCommit 'earlier.txt' 'Earlier epic work'
    $null = Invoke-FixtureGit merge --quiet --no-ff --no-edit codex/child
    $integration = Invoke-FixtureGit rev-parse HEAD
    $epicHead = Add-FixtureCommit 'later.txt' 'Later epic work'
    $null = Invoke-FixtureGit switch --quiet -c squash $epicBase
    $null = Invoke-FixtureGit merge --quiet --squash codex/child
    $null = Invoke-FixtureGit commit --quiet -m 'Squash child'
    $squash = Invoke-FixtureGit rev-parse HEAD
    $null = Invoke-FixtureGit switch --quiet -c ignored $epicBase
    $null = Invoke-FixtureGit merge --quiet --no-ff --no-edit -s ours codex/child
    $ignored = Invoke-FixtureGit rev-parse HEAD
    $null = Invoke-FixtureGit switch --quiet -c foreign $epicBase
    $foreign = Add-FixtureCommit 'foreign.txt' 'Other work'
    $null = Invoke-FixtureGit switch --quiet codex/child
    $source2 = Add-FixtureCommit 'child2.txt' 'More child work'
    $null = Invoke-FixtureGit switch --quiet -c rebased $epicBase
    $null = Invoke-FixtureGit cherry-pick $source $source2
    $rebased = Invoke-FixtureGit rev-parse HEAD

    $toolRoot = (New-Item -ItemType Directory -Path (Join-Path $fixtureRoot 'tools')).FullName
    Copy-Item (Join-Path $PSScriptRoot '../Update-Issue.ps1') $toolRoot
    $script:issueTool = Join-Path $toolRoot 'Update-Issue.ps1'
    $module = @'
function New-GitHubClient { param($Repository) @{ Repository = $Repository } }
function Invoke-GitHubRestPaged {
    param($Client, $Path)
    if ($Path -like 'issues/10/dependencies/*') { return }
    if ($Path -ne 'issues/10/comments') { throw "Unexpected fixture read: $Path" }
    $global:EpicIssueFixture.Comments | Write-Output
}
function Invoke-GitHubRest {
    param($Client, $Method, $Path, $Body)
    $state = $global:EpicIssueFixture
    if ($Method -eq 'Patch' -and $Path -eq 'issues/10') {
        $state.Writes.Add('Close')
        $state.Issue.state = $Body.state
        $state.Issue.state_reason = $Body.state_reason
        if ($state.InterruptAfter -eq 'Close') { throw 'Fixture lost close response.' }
        return $state.Issue
    }
    if ($Method -eq 'Post' -and $Path -eq 'issues/10/comments') {
        $state.Writes.Add('Comment')
        $state.Comments.Add(@{body=$Body.body; author_association='OWNER'; html_url='https://github.com/RoyMatus/Swypent/issues/10#issuecomment-1'})
        if ($state.InterruptAfter -eq 'Comment') { throw 'Fixture lost comment response.' }
        return $state.Comments[-1]
    }
    if ($Method -ne 'Get') { throw "Unexpected fixture write: $Method $Path" }
    if ($Path -eq 'issues/10') { return $state.Issue }
    if ($Path -like 'git/ref/heads/*') {
        $branch = $Path.Substring('git/ref/heads/'.Length)
        if ($state.Refs.ContainsKey($branch)) {
            $head = $state.Refs[$branch]
            if ($branch -eq 'codex/epic' -and $state.MoveEpicAfterRead) { $state.Refs[$branch] = $state.MoveEpicAfterRead }
            return @{ref="refs/heads/$branch"; object=@{type='commit'; sha=$head}}
        }
        $missing = [Exception]::new('Fixture ref not found.')
        $missing | Add-Member -NotePropertyName Response -NotePropertyValue @{StatusCode=404}
        throw $missing
    }
    throw "Unexpected fixture read: $Path"
}
function Invoke-GitHubGraphQL {
    param($Client, $Query, $Variables)
    $state = $global:EpicIssueFixture
    if ($Query -match '^\s*mutation' -and $Query -match 'createLinkedBranch') {
        if ($Variables.repository -ne 'repo1' -or $Variables.issue -ne 'issue10') { throw 'Unverified branch identity.' }
        $state.Writes.Add('Create')
        $state.Refs[$Variables.name] = $Variables.oid
        $state.Children += @{ref=@{name=$Variables.name; repository=@{nameWithOwner='RoyMatus/Swypent'}}}
        if ($state.InterruptAfter -eq 'Create') { throw 'Fixture lost create response.' }
        return @{}
    }
    if ($Query -match '^\s*mutation' -and $Query -match 'updateProjectV2ItemFieldValue') {
        $state.Writes.Add('Project status')
        $state.Status = 'Done'
        if ($state.InterruptAfter -eq 'Project status') { throw 'Fixture lost project response.' }
        return @{}
    }
    if ($Query -match 'linkedBranches') {
        $branches = if ($Variables.number -eq 1) { $state.Epics } else { $state.Children }
        $parent = if ($Variables.number -eq 10) { $state.Parent }
        return @{repository=@{id='repo1'; nameWithOwner=$state.RepoName; issue=@{
            id="issue$($Variables.number)"; number=$Variables.number; parent=$parent; linkedBranches=@{nodes=@($branches)}
        }}}
    }
    if ($Query -match 'projectItems') {
        return @{repository=@{issue=@{projectItems=@{nodes=@(@{
            id='item'; project=@{id='project'; number=7};
            fieldValues=@{nodes=@(@{name=$state.Status; field=@{name='Status'}})}
        })}}}}
    }
    if ($Query -match 'fields\(first') {
        return @{node=@{fields=@{nodes=@(@{id='field'; name='Status'; options=@(@{id='done'; name='Done'})})}}}
    }
    throw 'Unexpected fixture GraphQL read'
}
'@
    Set-Content -LiteralPath (Join-Path $toolRoot 'GitHub-Api.psm1') -Value $module
}

AfterAll {
    $fixtureModule = Join-Path (Split-Path -Parent $issueTool) 'GitHub-Api.psm1'
    Get-Module -Name GitHub-Api -All | Where-Object Path -eq $fixtureModule | Remove-Module
    # Pester deletes TestDrive after this hook. Git makes its loose objects read-only on Windows.
    $gitDirectory = Join-Path $fixtureRoot '.git'
    if (Test-Path -LiteralPath $gitDirectory) {
        Get-ChildItem -LiteralPath $gitDirectory -Recurse -File -Force | Where-Object IsReadOnly | ForEach-Object { $_.IsReadOnly = $false }
    }
}
Describe 'Epic branch and completion workflow' {
    BeforeEach {
        $global:EpicIssueFixture = @{
            Issue=@{id=10; number=10; node_id='issue10'; state='open'; html_url='https://github.com/RoyMatus/Swypent/issues/10'}
            RepoName='RoyMatus/Swypent'
            Parent=@{number=1; repository=@{nameWithOwner='RoyMatus/Swypent'}}
            Epics=@(@{ref=@{name='codex/epic'; repository=@{nameWithOwner='RoyMatus/Swypent'}}})
            Children=@(@{ref=@{name='codex/child'; repository=@{nameWithOwner='RoyMatus/Swypent'}}})
            Refs=@{main=$main; 'codex/epic'=$epicHead; 'codex/child'=$source}
            Writes=[Collections.Generic.List[string]]::new()
            Comments=[Collections.Generic.List[hashtable]]::new()
            Status='Testing'
        }
        $state = $global:EpicIssueFixture
        $bundle = Join-Path $TestDrive 'scoped-evidence.json'
        @{commit=$source; checks=@(@{name='Pester 6.2.0'; result='passed'; durationSeconds=2.1; details='3 passed'})} |
            ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $bundle
        $closing = @{
            IssueNumber=10; State='closed'; EpicIssueNumber=1; EpicBranch='codex/epic'; SourceBranch='codex/child';
            SourceCommit=$source; IntegrationCommit=$integration; ScopedEvidenceFile=$bundle; ProjectNumber=7; Status='Done'
        }
        $creating = @{
            IssueNumber=10; EpicIssueNumber=1; EpicBranch='codex/epic'; ExpectedBaseCommit=$epicHead; CreateLinkedBranch='codex/follow-on'
        }
    }
    AfterEach { Remove-Variable EpicIssueFixture -Scope Global }

    It 'uses the integration evidence path when closing an epic child' {
        { & $issueTool -IssueNumber 10 -State closed -EpicIssueNumber 1 } | Should -Throw '*requires -EpicBranch*'
        $state.Writes.Count | Should -Be 0
    }

    It 'rejects a malformed PR URL before changing project status or issue state' {
        { & $issueTool -IssueNumber 10 -State closed -ProjectNumber 7 -Status Done -PullRequestUrl 'https://invalid.example/' } | Should -Throw '*PullRequestUrl*'
        $state.Writes.Count | Should -Be 0
    }

    It 'retains the standalone PR path and posts the completion comment once' {
        $standalone = @{IssueNumber=10; State='closed'; PullRequestUrl='https://github.com/RoyMatus/Swypent/pull/42'; Comment='Delivered.'}
        & $issueTool @standalone | Out-Null
        & $issueTool @standalone | Out-Null
        $state.Issue.state_reason | Should -Be 'completed'
        ($state.Writes -join ',') | Should -Be 'Close,Comment'
        $state.Comments[0].body | Should -Match 'PR: https://github.com/RoyMatus/Swypent/pull/42'
    }

    It 'creates a linked branch from the verified epic tip and preserves the main default' {
        & $issueTool @creating | Out-Null
        & $issueTool -IssueNumber 10 -CreateLinkedBranch codex/standalone | Out-Null
        $state.Refs['codex/follow-on'] | Should -BeExactly $epicHead
        $state.Refs['codex/standalone'] | Should -BeExactly $main
        ($state.Writes -join ',') | Should -Be 'Create,Create'
    }

    It 'refuses an existing linked branch at a different commit' {
        $state.Children += @{ref=@{name='codex/follow-on'; repository=@{nameWithOwner='RoyMatus/Swypent'}}}
        $state.Refs['codex/follow-on'] = $main
        { & $issueTool @creating -ProjectNumber 7 -Status Done } | Should -Throw '*different commit*'
        $state.Writes.Count | Should -Be 0
    }

    It 'refuses a stale expected tip before any write' {
        $creating.ExpectedBaseCommit = $epicBase
        { & $issueTool @creating -ProjectNumber 7 -Status Done } | Should -Throw '*changed from the expected commit*'
        $state.Writes.Count | Should -Be 0
    }

    It 'refuses a branch tip that changes during preflight' {
        $state.MoveEpicAfterRead = $epicBase
        { & $issueTool @creating -ProjectNumber 7 -Status Done } | Should -Throw '*changed during validation*'
        $state.Writes.Count | Should -Be 0
    }

    It 'recovers from a lost branch creation response without creating twice' {
        $state.InterruptAfter = 'Create'
        { & $issueTool @creating } | Should -Throw '*lost create response*'
        $state.InterruptAfter = $null
        & $issueTool @creating | Out-Null
        ($state.Writes -join ',') | Should -Be 'Create'
    }

    It 'leaves both creation and closure untouched in WhatIf' {
        & $issueTool @creating -WhatIf | Out-Null
        & $issueTool @closing -WhatIf | Out-Null
        $state.Writes.Count | Should -Be 0
        $state.Issue.state | Should -Be 'open'
    }

    It 'accepts a no-ff integration from an earlier main and a later epic head' {
        & $issueTool @closing | Out-Null
        ($state.Writes -join ',') | Should -Be 'Close,Project status,Comment'
        $state.Comments.Count | Should -Be 1
        $body = $state.Comments[0].body
        $body | Should -Match ([regex]::Escape("/commit/$source"))
        $body | Should -Match ([regex]::Escape("/commit/$integration"))
        $body | Should -Match 'Pester 6.2.0.*3 passed'
        $body | Should -Match 'Final combined verification is pending'
    }

    It 'shows the actual closure reason and trusted completion comment in inspection' {
        & $issueTool @closing | Out-Null
        $result = & $issueTool -IssueNumber 10 -Inspect -IncludeContent
        $result.StateReason | Should -Be 'completed'
        $result.CompletionCommentUrls | Should -Be 'https://github.com/RoyMatus/Swypent/issues/10#issuecomment-1'
    }

    It 'verifies a rebased multi-commit range using its preceding epic base' {
        $state.Refs['codex/epic'] = $rebased
        $state.Refs['codex/child'] = $source2
        $closing.SourceCommit = $source2
        $closing.IntegrationCommit = $rebased
        $closing.IntegrationBaseCommit = $epicBase
        $manifest = Get-Content -LiteralPath $bundle -Raw | ConvertFrom-Json
        $manifest.commit = $source2
        $manifest | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $bundle
        & $issueTool @closing | Out-Null
        $state.Comments[0].body | Should -Match ([regex]::Escape("/commit/$source2"))
        $state.Comments[0].body | Should -Match ([regex]::Escape("/commit/$rebased"))
    }

    It 'retains source-to-integration mapping when the topic is squashed' {
        $state.Refs['codex/epic'] = $squash
        $closing.IntegrationCommit = $squash
        & $issueTool @closing | Out-Null
        $state.Comments[0].body | Should -Match ([regex]::Escape("/commit/$source"))
        $state.Comments[0].body | Should -Match ([regex]::Escape("/commit/$squash"))
    }

    It 'rejects commits which fail to verify the child change (<Scenario>)' -ForEach @(
        @{ Scenario='shared ancestor'; Failure='one unambiguous common base|delta does not match|must have a parent'; Fixture='main' }
        @{ Scenario='topic is only a second parent'; Failure='first-parent history'; Fixture='source' }
        @{ Scenario='unreachable foreign commit'; Failure='first-parent history'; Fixture='foreign' }
        @{ Scenario='foreign commit on the epic branch'; Failure='integration delta'; Fixture='foreignOnEpic' }
        @{ Scenario='merge ignores the topic tree'; Failure='integration delta'; Fixture='ignored' }
    ) {
        $closing.IntegrationCommit = switch ($Fixture) {
            'main' { $main }
            'source' { $source }
            'foreign' { $foreign }
            'foreignOnEpic' { $state.Refs['codex/epic']=$foreign; $foreign }
            'ignored' { $state.Refs['codex/epic']=$ignored; $ignored }
        }
        $errorText = try { & $issueTool @closing | Out-Null; 'succeeded' } catch { $_.Exception.Message }
        $errorText | Should -Match $Failure
        $state.Writes.Count | Should -Be 0
    }

    It 'rejects evidence for a different source or a failed check' -ForEach @('wrong source', 'failed check') {
        $manifest = Get-Content -LiteralPath $bundle -Raw | ConvertFrom-Json
        if ($_ -eq 'wrong source') { $manifest.commit = $main } else { $manifest.checks[0].result = 'failed' }
        $manifest | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $bundle
        { & $issueTool @closing } | Should -Throw '*passing*'
        $state.Writes.Count | Should -Be 0
    }

    It 'requires identity of the <Target> before writing' -ForEach @(
        @{Target='repository'; Failure='*could not verify*'}
        @{Target='parent'; Failure='*must already be a child*'}
        @{Target='branch'; Failure='*must be linked*'}
        @{Target='source tip'; Failure='*does not point to the tested commit*'}
    ) {
        switch ($Target) {
            'repository' { $state.RepoName = 'Other/Swypent' }
            'parent' { $state.Parent.number = 2 }
            'branch' { $state.Children[0].ref.repository.nameWithOwner = 'Other/Swypent' }
            'source tip' { $state.Refs['codex/child'] = $main }
        }
        { & $issueTool @closing } | Should -Throw $Failure
        $state.Writes.Count | Should -Be 0
    }

    It 'preserves a cancelled issue' {
        $state.Issue.state = 'closed'
        $state.Issue.state_reason = 'not_planned'
        { & $issueTool @closing } | Should -Throw '*not_planned*'
        $state.Issue.state_reason | Should -Be 'not_planned'
        $state.Writes.Count | Should -Be 0
    }

    It 'preserves an explicitly paused issue when Done is requested' {
        $state.Status = 'On Hold'
        { & $issueTool @closing } | Should -Throw '*On Hold*'
        $state.Writes.Count | Should -Be 0
    }

    It 'offers only the missing actions after losing the <Action> response' -ForEach @(
        @{Action='Close'}
        @{Action='Project status'}
        @{Action='Comment'}
    ) {
        $state.InterruptAfter = $Action
        { & $issueTool @closing } | Should -Throw '*Fixture lost*'
        $state.InterruptAfter = $null
        & $issueTool @closing | Out-Null
        & $issueTool @closing | Out-Null
        ($state.Writes -join ',') | Should -Be 'Close,Project status,Comment'
        $state.Comments.Count | Should -Be 1
        $state.Status | Should -Be 'Done'
        $state.Issue.state_reason | Should -Be 'completed'
    }
}
