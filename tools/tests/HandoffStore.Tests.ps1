BeforeAll {
    $module = Join-Path $PSScriptRoot '../harness/HandoffStore.psm1'
    Import-Module (Join-Path $PSScriptRoot '../harness/TaskSummary.psm1') -Force
    function Read-FixtureHandoff($StoreRoot, $Path, [int]$Issue = 117) {
        Get-TaskHandoff -Repository RoyMatus/Swypent -Issue $Issue -StoreRoot $StoreRoot -Path $Path
    }
    function Write-FixtureVersion($Summary, $Root, $Name = 'source.json') {
        $path = Join-Path $Root $Name
        ConvertTo-TaskSummaryJson $Summary | Set-Content -LiteralPath $path
        $path
    }
}

Describe 'Portable handoff transfer' {
    BeforeEach {
        $sender = (New-Item -ItemType Directory -Path (Join-Path $TestDrive ([guid]::NewGuid()))).FullName
        $receiver = (New-Item -ItemType Directory -Path (Join-Path $TestDrive ([guid]::NewGuid()))).FullName
        $initial = New-TaskSummary -Repository RoyMatus/Swypent -Issue 117 -ParentIssue 111 -NextStep 'Review the checks'
        $next = New-TaskSummary -Repository RoyMatus/Swypent -Issue 117 -ParentIssue 111 -PredecessorId $initial.snapshotId -NextStep 'Review the handoff'
        $initialFile = Write-FixtureVersion $initial $sender 'initial.json'
        $nextFile = Write-FixtureVersion $next $sender 'next.json'
        $store = Join-Path $receiver 'shared'
    }

    It 'opens a manual file, then sees the same version once after shared delivery' {
        Import-Module $module
        $manualFile = Join-Path $receiver 'manual.json'
        Copy-Item $initialFile $manualFile
        (Read-FixtureHandoff $null $manualFile).Preferred.snapshotId | Should -Be $initial.snapshotId
        Test-Path $store | Should -BeFalse
        $saved = Save-TaskHandoff -SourcePath $initialFile -StoreRoot $store
        $saved.Status | Should -Be 'SavedLocally'
        $saved.ReceiptStatus | Should -Be 'Unconfirmed'
        (Save-TaskHandoff -SourcePath $manualFile -StoreRoot $store).Status | Should -Be 'AlreadyPresent'
        $combined = Read-FixtureHandoff $store $manualFile
        $combined.Preferred.snapshotId | Should -Be $initial.snapshotId
        $combined.Versions.Count | Should -Be 1
        $combined.Warnings.Count | Should -Be 0
    }

    It 'reads a standalone continuation without treating the absent parent as verified' {
        Import-Module $module
        $read = Read-FixtureHandoff $null $nextFile
        $read.Heads[0].snapshotId | Should -Be $next.snapshotId
        $read.Warnings[0].PredecessorId | Should -Be $initial.snapshotId
        $read.Preferred.snapshotId | Should -Be $next.snapshotId
        $read.PreferredLineage | Should -Be MissingPredecessor
    }

    It 'deduplicates equivalent JSON delivered with different key order and formatting' {
        Import-Module $module
        $null = Save-TaskHandoff -SourcePath $initialFile -StoreRoot $store
        $reordered = [ordered]@{}
        foreach ($name in ($initial.Keys | Sort-Object -Descending)) { $reordered[$name] = $initial[$name] }
        $manual = Join-Path $receiver 'reordered.json'
        ConvertTo-Json -InputObject $reordered -Compress | Set-Content -LiteralPath $manual
        (Read-FixtureHandoff $store $manual).Versions.Count | Should -Be 1
        (Save-TaskHandoff -SourcePath $manual -StoreRoot $store).Status | Should -Be 'AlreadyPresent'
    }

    It 'reports a lineage cycle without hiding a separate usable version' {
        Import-Module $module
        $null = Save-TaskHandoff -SourcePath $initialFile -StoreRoot $store
        $cycle = New-TaskSummary -Repository RoyMatus/Swypent -Issue 117 -PredecessorId $next.snapshotId
        $next.predecessorId = $cycle.snapshotId
        $null = Save-TaskHandoff -SourcePath (Write-FixtureVersion $cycle $sender) -StoreRoot $store
        $null = Save-TaskHandoff -SourcePath (Write-FixtureVersion $next $sender) -StoreRoot $store
        $read = Read-FixtureHandoff $store
        $read.Warnings.Code | Should -Contain 'CyclicLineage'
        $read.Preferred.snapshotId | Should -Be $initial.snapshotId
    }

    It 'reads command-like guidance as text through the CLI and module' {
        Import-Module $module
        $cli = Join-Path $PSScriptRoot '../Save-TaskHandoff.ps1'
        $initial.nextStep = 'New-Item Sentinel'
        $source = Write-FixtureVersion $initial $sender
        Push-Location $receiver
        try {
            $result = & $cli -SourcePath $source -StoreRoot $store
            (Read-FixtureHandoff $store).Preferred.nextStep | Should -BeExactly 'New-Item Sentinel'
            $result.ReceiptStatus | Should -Be 'Unconfirmed'
            Test-Path -LiteralPath 'Sentinel' | Should -BeFalse
        } finally {
            Pop-Location
        }
    }

    It 'recovers from out-of-order delivery and selects by ancestry after changing timestamps' {
        Import-Module $module
        $child = Save-TaskHandoff -SourcePath $nextFile -StoreRoot $store
        $gap = Read-FixtureHandoff $store
        $gap.Warnings.Code | Should -Contain 'MissingPredecessor'
        $gap.Preferred.snapshotId | Should -Be $next.snapshotId
        $parent = Save-TaskHandoff -SourcePath $initialFile -StoreRoot $store
        (Get-Item $parent.Path).LastWriteTimeUtc = [datetime]::UtcNow.AddDays(1)
        (Get-Item $child.Path).LastWriteTimeUtc = [datetime]::UtcNow.AddDays(-1)
        $resolved = Read-FixtureHandoff $store
        $resolved.Preferred.snapshotId | Should -Be $next.snapshotId
        $resolved.Warnings.Count | Should -Be 0
    }

    It 'ignores staged writes and flags truncated delivered JSON while retaining the last usable version' {
        Import-Module $module
        $parent = Save-TaskHandoff -SourcePath $initialFile -StoreRoot $store
        $partial = Join-Path (Split-Path $parent.Path) ($next.snapshotId + '.partial')
        '{"schemaVersion":1,' | Set-Content -LiteralPath $partial
        (Read-FixtureHandoff $store).Warnings.Count | Should -Be 0
        Rename-Item -LiteralPath $partial -NewName ($next.snapshotId + '.json')
        $read = Read-FixtureHandoff $store
        $read.Warnings.Code | Should -Contain 'CorruptFile'
        $read.Preferred.snapshotId | Should -Be $initial.snapshotId
    }

    It 'retains a complete candidate when a newer version is missing an intermediate snapshot' {
        Import-Module $module
        $null = Save-TaskHandoff -SourcePath $initialFile -StoreRoot $store
        $third = New-TaskSummary -Repository RoyMatus/Swypent -Issue 117 -PredecessorId $next.snapshotId
        $null = Save-TaskHandoff -SourcePath (Write-FixtureVersion $third $sender) -StoreRoot $store
        $read = Read-FixtureHandoff $store
        $read.Preferred.snapshotId | Should -Be $initial.snapshotId
        $read.Warnings.Code | Should -Contain 'MissingPredecessor'
        $read.Versions.Count | Should -Be 2
    }

    It 'detects divergent heads even when their common predecessor is missing' {
        Import-Module $module
        $right = New-TaskSummary -Repository RoyMatus/Swypent -Issue 117 -PredecessorId $initial.snapshotId -NextStep 'Investigate the warning'
        $null = Save-TaskHandoff -SourcePath $nextFile -StoreRoot $store
        $null = Save-TaskHandoff -SourcePath (Write-FixtureVersion $right $sender) -StoreRoot $store
        $read = Read-FixtureHandoff $store
        $read.HasConflict | Should -BeTrue
        $read.Preferred | Should -BeNullOrEmpty
        $read.Warnings.Code | Should -Contain 'DivergentVersions'
        $read.AffectedIssues | Should -Be 117
    }

    It 'retains both independent epic branches and reports the affected child issues' {
        Import-Module $module
        $stable = New-TaskSummary -Repository RoyMatus/Swypent -Issue 116 -ParentIssue 111
        $base = New-EpicTaskSummary -Repository RoyMatus/Swypent -EpicIssue 111 -Tasks $stable,$initial
        $left = New-EpicTaskSummary -Repository RoyMatus/Swypent -EpicIssue 111 -PredecessorId $base.snapshotId -Tasks $stable,$next
        $rightTask = New-TaskSummary -Repository RoyMatus/Swypent -Issue 117 -ParentIssue 111 -NextStep 'Investigate the warning'
        $right = New-EpicTaskSummary -Repository RoyMatus/Swypent -EpicIssue 111 -PredecessorId $base.snapshotId -Tasks $stable,$rightTask
        foreach ($version in $base,$left,$right) {
            $null = Save-TaskHandoff -SourcePath (Write-FixtureVersion $version $sender) -StoreRoot $store
        }
        $read = Read-FixtureHandoff $store $null 111
        $read.HasConflict | Should -BeTrue
        $read.Preferred | Should -BeNullOrEmpty
        $read.Heads.snapshotId | Should -Contain $left.snapshotId
        $read.Heads.snapshotId | Should -Contain $right.snapshotId
        $read.AffectedIssues.Count | Should -Be 1
        $read.AffectedIssues[0] | Should -Be 117
    }

    It 'flags <Kind> input and keeps the stored version' -TestCases @(
        @{ Kind = 'UnsupportedSchema'; From = '"schemaVersion": 1'; To = '"schemaVersion": 99' }
        @{ Kind = 'RepositoryMismatch'; From = 'RoyMatus/Swypent'; To = 'OtherOwner/Swypent' }
        @{ Kind = 'IssueMismatch'; From = '"issue": 117'; To = '"issue": 118' }
        @{ Kind = 'CorruptFile'; From = '"issue": 117'; To = '"issue": 117,' }
        @{ Kind = 'CorruptFile'; From = 'Review the checks'; To = 'Invoke-Expression; New-Item C:\fixture' }
    ) {
        param($Kind, $From, $To)
        Import-Module $module
        $null = Save-TaskHandoff -SourcePath $initialFile -StoreRoot $store
        $manual = Join-Path $receiver 'manual.json'
        (Get-Content $initialFile -Raw).Replace($From, $To) | Set-Content -LiteralPath $manual
        $read = Read-FixtureHandoff $store $manual
        $read.Warnings.Code | Should -Contain $Kind
        $read.Preferred.snapshotId | Should -Be $initial.snapshotId
    }

    It 'preserves both copies of a colliding identity without selecting it' {
        Import-Module $module
        $null = Save-TaskHandoff -SourcePath $initialFile -StoreRoot $store
        $saved = Save-TaskHandoff -SourcePath $nextFile -StoreRoot $store
        $manual = Join-Path $receiver 'changed.json'
        (Get-Content $nextFile -Raw).Replace('Review the handoff', 'Inspect the handoff') | Set-Content -LiteralPath $manual
        { Save-TaskHandoff -SourcePath $manual -StoreRoot $store } | Should -Throw '*different content*'
        (Get-Content -LiteralPath $saved.Path -Raw) | Should -Match 'Review the handoff'
        $read = Read-FixtureHandoff $store $manual
        $read.Warnings.Code | Should -Contain 'IdentityCollision'
        $read.Versions.Count | Should -Be 3
        $read.Preferred.snapshotId | Should -Be $initial.snapshotId
    }

    It 'performs no save through the CLI during WhatIf and rejects a destination within the checkout' {
        Import-Module $module
        $cli = Join-Path $PSScriptRoot '../Save-TaskHandoff.ps1'
        & $cli -SourcePath $initialFile -StoreRoot $store -WhatIf
        Test-Path $store | Should -BeFalse
        { Save-TaskHandoff -SourcePath $initialFile -StoreRoot (Join-Path $PSScriptRoot 'handoff-test') } |
            Should -Throw '*outside*checkout*'
        Test-Path (Join-Path $PSScriptRoot 'handoff-test') | Should -BeFalse
    }
}
Describe 'GitHub epic checkpoints' {
    BeforeAll {
        Import-Module $module -Force
        $epic = New-EpicTaskSummary -Repository RoyMatus/Swypent -EpicIssue 130 -Tasks @(
            New-TaskSummary -Repository RoyMatus/Swypent -Issue 131 -ParentIssue 130 -NextStep 'Check gestures'
        )
        $coordinator = New-TaskSummary -Repository RoyMatus/Swypent -Issue 130 -NextStep 'Resume integration'
    }

    It 'round trips both the coordinator and child without confusing their identities' {
        $summary = New-EpicTaskSummary -Repository RoyMatus/Swypent -EpicIssue 130 -Tasks $epic.tasks -Coordinator $coordinator
        $read = ConvertFrom-TaskSummaryJson (ConvertTo-TaskSummaryJson $summary)
        $read.coordinator.nextStep | Should -Be 'Resume integration'
        $read.tasks[0].issue | Should -Be 131
        $read.coordinator.issue = 131
        { ConvertTo-TaskSummaryJson $read } | Should -Throw '*coordinator*'
    }

    BeforeEach {
        $state = @{ Writes = 0; Private = $true; File = $null; Conflict = $false; Corrupt = $false }
        Mock Invoke-HandoffRequest -ModuleName HandoffStore {
            if (!$Path) {
                return @{ id = 1499444651; full_name = 'RoyMatus/Swypent-Handoffs'; private = $state.Private
                    visibility = 'private'; default_branch = 'main'; archived = $false; disabled = $false }
            }
            if ($Body) {
                $Path | Should -BeExactly '/contents/epics/130.json'
                $Body.branch | Should -BeExactly 'main'
                if ($state.File) { $Body.sha | Should -BeExactly $state.File.sha }
                else { $Body.ContainsKey('sha') | Should -BeFalse }
                if ($state.Conflict) { throw 'Concurrent write' }
                $state.Writes++
                $bytes = [Convert]::FromBase64String($Body.content)
                $prefix = [Text.Encoding]::ASCII.GetBytes("blob $($bytes.Length)`0")
                $hash = [Convert]::ToHexString([Security.Cryptography.SHA1]::HashData([byte[]]($prefix + $bytes)))
                $state.File = @{ path = 'epics/130.json'; type = 'file'; size = $bytes.Length
                    encoding = 'base64'; content = $Body.content; sha = $hash.ToLowerInvariant() }
                if ($state.Corrupt) { $state.File.sha = '0' * 40 }
                return
            }
            $Path | Should -BeExactly '/contents/epics/130.json?ref=main'
            $state.File
        }
    }

    It 'creates, reads, repeats and advances one epic with the observed blob SHA' {
        Publish-GitHubEpicHandoff $epic -WhatIf
        $state.Writes | Should -Be 0
        $saved = Publish-GitHubEpicHandoff $epic
        (Get-GitHubEpicHandoff 130).Preferred.tasks[0].nextStep | Should -Be 'Check gestures'
        (Publish-GitHubEpicHandoff $epic).Blob | Should -Be $saved.Blob
        $next = New-EpicTaskSummary RoyMatus/Swypent 130 -Tasks $epic.tasks -PredecessorId $epic.snapshotId
        (Publish-GitHubEpicHandoff $next).Preferred.snapshotId | Should -Be $next.snapshotId
        { Publish-GitHubEpicHandoff $epic } | Should -Throw '*Stale*'
        $state.Writes | Should -Be 2
    }

    It 'refuses a public target, unrelated data, invalid fields and duplicate children' {
        $state.Private = $false
        { Publish-GitHubEpicHandoff $epic } | Should -Throw '*visibility*'
        $state.Private = $true
        $other = New-EpicTaskSummary RoyMatus/Other 130
        { Publish-GitHubEpicHandoff $other } | Should -Throw '*project*'
        $twin = New-TaskSummary RoyMatus/Swypent 131 -ParentIssue 130
        $duplicate = New-EpicTaskSummary RoyMatus/Swypent 130 -Tasks @($epic.tasks[0],$twin)
        { Publish-GitHubEpicHandoff $duplicate } | Should -Throw '*duplicate child*'
        $bad = New-EpicTaskSummary RoyMatus/Swypent 130
        $bad.logs = 'unreviewed output'
        { Publish-GitHubEpicHandoff $bad } | Should -Throw '*fields*'
        $state.Writes | Should -Be 0
    }

    It 'does not retry a racing writer or report success for a corrupted readback' {
        $state.Conflict = $true
        { Publish-GitHubEpicHandoff $epic } | Should -Throw '*Concurrent*'
        $state.Conflict = $false
        $state.Corrupt = $true
        { Publish-GitHubEpicHandoff $epic } | Should -Throw '*mismatch*'
        $state.Writes | Should -Be 1
    }

    It 'keeps offline inspection separate from the network path' {
        $cli = Join-Path $PSScriptRoot '../Get-TaskGuidance.ps1'
        { & $cli -IssueNumber 130 -GitHubHandoff -Offline } | Should -Throw '*online*'
    }
}
