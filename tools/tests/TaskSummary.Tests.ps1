BeforeAll {
    Import-Module (Join-Path $PSScriptRoot '../harness/TaskSummary.psm1') -Force
    Import-Module (Join-Path $PSScriptRoot '../Verification.psm1') -Force
    $commit = '0123456789abcdef0123456789abcdef01234567'
    $base = '123456789abcdef0123456789abcdef012345678'
    function Write-FixtureReport($Document) {
        $path = Join-Path $TestDrive 'report.json'
        ConvertTo-Json -InputObject $Document -Depth 10 | Set-Content -LiteralPath $path
        $path
    }
    function New-FixtureCheck($Result, $Count, $Seconds, $Reused) {
        @{
            name = 'pester'; reason = 'Exercise the transfer cases'; result = $Result
            count = $Count; durationSeconds = $Seconds; reused = $Reused
        }
    }
}

Describe 'Portable task summaries' {
    It 'rejects the native verification summary and projects only allowed fields' {
        $runner = New-VerificationSummary -Project (Join-Path $PSScriptRoot '../..') -Suite FocusedJvm -Serial 'emulator-5560' -Started (Get-Date)
        $runner.commit = $commit
        $runner.dirty = $true
        $runner.log = 'C:\Users\fixture\runner.log'
        $runner.reason = 'password=really-sensitive'
        $runner.error = 'Unexpected error in source function'
        $runner.tests = @{tests=9; classes=@('private.source.Example')}
        $runner.reusedTestResults = $true
        $runner.durationSeconds = 1.25
        $runner.result = 'passed'
        $path = Write-FixtureReport $runner
        { ConvertFrom-TaskSummaryJson -Json (Get-Content $path -Raw) } | Should -Throw '*fields*'

        $evidence = Read-TaskVerificationReport -Path $path -Reasons @{FocusedJvm='Focused behavior checks'}
        $summary = New-TaskSummary -Repository RoyMatus/Swypent -Issue 116 -ParentIssue 111 -BaseCommit $base `
            -TestedCommit $evidence.testedCommit -Dirty $evidence.dirty -Checks $evidence.checks
        $json = ConvertTo-TaskSummaryJson $summary
        $json | Should -Not -Match 'fixture|private.source|sensitive|serial|runner.log|Unexpected error|startedUtc'
        $returned = ConvertFrom-TaskSummaryJson $json
        $returned.baseCommit | Should -Be $base
        $returned.testedCommit | Should -Be $commit
        $returned.dirty | Should -BeTrue
        $returned.checks[0].reason | Should -BeExactly 'Focused behavior checks'
        $returned.checks[0].count | Should -Be 9
        $returned.checks[0].durationSeconds | Should -Be 1.25
        $returned.checks[0].reused | Should -BeTrue
    }

    It 'preserves <Result> and missing data independently' -TestCases @(
        @{Result='passed'; Count=3; Seconds=8.5; Reused=$false}
        @{Result='failed'; Count=4; Seconds=2; Reused=$false}
        @{Result='interrupted'; Count=$null; Seconds=$null; Reused=$false}
        @{Result='passed'; Count=9; Seconds=7; Reused=$true}
        @{Result='unexecuted'; Count=$null; Seconds=$null; Reused=$null}
        @{Result=$null; Count=$null; Seconds=$null; Reused=$null}
    ) {
        param($Result, $Count, $Seconds, $Reused)
        $summary = New-TaskSummary -Repository RoyMatus/Swypent -Issue 116 -Checks @((New-FixtureCheck $Result $Count $Seconds $Reused))
        $returned = ConvertFrom-TaskSummaryJson (ConvertTo-TaskSummaryJson $summary)
        $null -eq $returned.parentIssue | Should -BeTrue
        $null -eq $returned.testedCommit | Should -BeTrue
        $null -eq $returned.dirty | Should -BeTrue
        [object]::Equals($returned.checks[0].result, $Result) | Should -BeTrue
        $returned.checks[0].count | Should -Be $Count
        $returned.checks[0].durationSeconds | Should -Be $Seconds
        [object]::Equals($returned.checks[0].reused, $Reused) | Should -BeTrue
    }

    It 'reads H1 scoped evidence without copying its details' {
        $path = Write-FixtureReport @{commit=$commit;checks=@(
            @{name='pester';result='passed';count=6;durationSeconds=2.3;reused=$false;details='secret value belongs on source host'}
        )}
        $evidence = Read-TaskVerificationReport -Path $path -Reasons @{pester='Focused tooling tests'}
        $evidence.testedCommit | Should -Be $commit
        $evidence.checks[0].count | Should -Be 6
        $evidence.checks[0].reused | Should -BeFalse
        $evidence.checks[0].Keys | Should -Not -Contain 'details'
        { Read-TaskVerificationReport -Path $path -Reasons @{} } | Should -Throw '*reason*'
    }

    It 'retains a checkpoint reuse flag without its provenance or paths' {
        $path = Write-FixtureReport @{
            schema=1;head=$commit;base=$base;files=@{'credentials-local'='fixture'};checks=@(
                @{name='pester';result='passed';durationSeconds=5;log='pester.log';reuse=@{origin='C:\fixture';originalDurationSeconds=5}},
                @{name='python';result='failed';durationSeconds=2}
            )
        }
        $evidence = Read-TaskVerificationReport -Path $path -Reasons @{pester='Tool checks';python='Selector checks'}
        $evidence.baseCommit | Should -Be $base
        $evidence.dirty | Should -BeFalse
        $evidence.checks[0].reused | Should -BeTrue
        $evidence.checks[1].reused | Should -BeFalse
        ConvertTo-Json -InputObject $evidence -Depth 5 | Should -Not -Match 'origin|fixture|log|credentials'
    }

    It 'versions an epic summary independently from concurrent child snapshots without a journal' {
        $one = New-TaskSummary -Repository RoyMatus/Swypent -Issue 116 -ParentIssue 111 -OwnedFiles 'tools/harness/TaskSummary.psm1' `
            -IntegrationCommit $commit -StopReason 'Changes integrated' -NextStep 'Continue with issue #117'
        $two = New-TaskSummary -Repository RoyMatus/Swypent -Issue 117 -ParentIssue 111 -Dependencies 116 `
            -OwnedFiles 'tools/harness/HandoffStore.psm1' -Risks 'Second computer receipt pending'
        $first = New-EpicTaskSummary -Repository RoyMatus/Swypent -EpicIssue 111 -Tasks $one
        $second = New-EpicTaskSummary -Repository RoyMatus/Swypent -EpicIssue 111 -Tasks $one,$two -PredecessorId $first.snapshotId
        $returned = ConvertFrom-TaskSummaryJson (ConvertTo-TaskSummaryJson $second)
        $returned.predecessorId | Should -Be $first.snapshotId
        $returned.snapshotId | Should -Not -Be $first.snapshotId
        $returned.tasks.Count | Should -Be 2
        $returned.tasks[0].snapshotId | Should -Be $one.snapshotId
        $returned.tasks[0].integrationCommit | Should -Be $commit
        $returned.tasks[0].stopReason | Should -BeExactly 'Changes integrated'
        $returned.tasks[0].nextStep | Should -BeExactly 'Continue with issue #117'
        $returned.tasks[1].snapshotId | Should -Be $two.snapshotId
        $returned.tasks[1].dependencies[0] | Should -Be 116
        $returned.tasks[1].risks[0] | Should -BeExactly 'Second computer receipt pending'
        { New-EpicTaskSummary -Repository RoyMatus/Swypent -EpicIssue 112 -Tasks $one } | Should -Throw '*membership*'
    }

    It 'rejects sensitive content in reviewed notes without repeating it' -TestCases @(
        @{Note='See C:\Users\fixture\report.log'},
        @{Note='See /home/fixture/report.log'},
        @{Note='Use token=example'},
        @{Note='Use ghp_syntheticTokenExample now'},
        @{Note='Use bearer fixture now'},
        @{Note='Test on emulator-5560'},
        @{Note='Check serial 35071JECB00899 now'},
        @{Note='Review JAVA_HOME=C:\fixture'},
        @{Note="First line`nStack trace"}
    ) {
        param($Note)
        { New-TaskSummary -Repository RoyMatus/Swypent -Issue 116 -NextStep $Note } | Should -Throw 'Invalid portable next step.'
    }

    It 'rejects paths with local or sensitive identifiers' -TestCases @(
        @{Path='C:\fixture\check.ps1'}, @{Path='/tmp/check.ps1'}, @{Path='../check.ps1'},
        @{Path='tools/emulator-5560/check.ps1'}, @{Path='tools/ghp_syntheticTokenExample/check.ps1'},
        @{Path='tools/35071JECB00899/check.ps1'}
    ) {
        param($Path)
        { New-TaskSummary -Repository RoyMatus/Swypent -Issue 116 -OwnedFiles $Path } | Should -Throw '*owned file*'
    }

    It 'keeps divergent snapshots for the same issue separate' {
        $one = New-TaskSummary -Repository RoyMatus/Swypent -Issue 116 -ParentIssue 111
        $left = New-TaskSummary -Repository RoyMatus/Swypent -Issue 116 -ParentIssue 111 -PredecessorId $one.snapshotId
        $right = New-TaskSummary -Repository RoyMatus/Swypent -Issue 116 -ParentIssue 111 -PredecessorId $one.snapshotId
        $epic = New-EpicTaskSummary -Repository RoyMatus/Swypent -EpicIssue 111 -Tasks $left,$right
        $returned = ConvertFrom-TaskSummaryJson (ConvertTo-TaskSummaryJson $epic)
        $returned.tasks.Count | Should -Be 2
        $returned.tasks[0].snapshotId | Should -Not -Be $returned.tasks[1].snapshotId
        $returned.tasks[0].predecessorId | Should -Be $returned.tasks[1].predecessorId
    }

    It 'rejects duplicate JSON keys before reading portable fields' {
        $summary = New-TaskSummary -Repository RoyMatus/Swypent -Issue 116 -Checks @((New-FixtureCheck 'passed' 1 1 $false))
        $json = (ConvertTo-TaskSummaryJson $summary).Replace('"reason":', '"reason":"synthetic private data","reason":')
        { ConvertFrom-TaskSummaryJson $json } | Should -Throw 'Duplicate task summary field.'
    }

    It 'rejects unknown schemas, fields, invalid commits and fabricated execution data' {
        $summary = New-TaskSummary -Repository RoyMatus/Swypent -Issue 116
        $summary.schemaVersion = 2
        { ConvertFrom-TaskSummaryJson (ConvertTo-Json $summary) } | Should -Throw '*Unsupported*'
        $summary.schemaVersion = 1
        $summary['action'] = 'close'
        { ConvertTo-TaskSummaryJson $summary } | Should -Throw '*fields*'
        { New-TaskSummary -Repository RoyMatus/Swypent -Issue 116 -TestedCommit 'missing' } | Should -Throw '*commit*'
        { New-TaskSummary -Repository RoyMatus/Swypent -Issue 116 -Checks @((New-FixtureCheck 'unexecuted' 0 0 $false)) } | Should -Throw '*execution data*'
        $path = Write-FixtureReport @{schema=2;head=$commit;checks=@()}
        { Read-TaskVerificationReport -Path $path -Reasons @{} } | Should -Throw '*Unsupported*'
    }
}
