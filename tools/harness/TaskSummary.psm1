Set-StrictMode -Version Latest

$taskFields = 'schemaVersion','snapshotId','predecessorId','repository','issue','parentIssue','dependencies','ownedFiles',
    'baseCommit','testedCommit','dirty','integrationCommit','checks','risks','stopReason','nextStep'
$epicFields = 'schemaVersion','snapshotId','predecessorId','repository','epicIssue','tasks'
$checkFields = 'name','reason','result','count','durationSeconds','reused'
$sensitiveMarker = '(?i)gh[pousr]_[a-z0-9_]+|github_pat_[a-z0-9_]+|sk-[a-z0-9_-]{8,}|(?:AKIA|ASIA)[A-Z0-9]{16}|eyJ[a-z0-9_-]{8,}|\b(?:token|secret|password|passwd|authorization|serial|api[_ -]?key)\s*[:=]|\bbearer\s+|\bemulator-\d+\b|\b[\da-f]{12,}\b|\b(?:adb|device|serial)[_-][a-z0-9_-]*\d[a-z0-9_-]*|\b(?=[a-z0-9]{10,}\b)(?=[a-z0-9]*\d)(?=[a-z0-9]*[a-z])[a-z0-9]+\b'

function Assert-Fields($Record, [string[]]$Fields, [string]$Label) {
    if ($Record -isnot [System.Collections.IDictionary] -or $Record.Keys.Count -ne $Fields.Count -or
        @($Record.Keys | Where-Object { $_ -cnotin $Fields }).Count -gt 0) {
        throw "Invalid $Label fields."
    }
}

function Test-Integer($Value) {
    $Value -is [int] -or $Value -is [long]
}

function Assert-Issue($Value) {
    if (!(Test-Integer $Value) -or $Value -lt 1 -or $Value -gt [int]::MaxValue) {
        throw 'Invalid issue number.'
    }
}

function Assert-Commit($Value) {
    if ($null -ne $Value -and ($Value -isnot [string] -or $Value -cnotmatch '^[0-9a-f]{40}(?:[0-9a-f]{24})?\z')) {
        throw 'Invalid commit identifier.'
    }
}

function Assert-Note($Value, [string]$Label) {
    # Notes are supplied by the author for sharing. These checks catch recognizable
    # machine data; they cannot identify every possible secret in ordinary prose.
    if ($null -ne $Value -and ($Value -isnot [string] -or $Value.Length -gt 240 -or !$Value.Trim() -or
        $Value -notmatch '^[\p{L}\p{M}\p{Nd} .,;!?()#_+–—-]+\z' -or $Value -match $sensitiveMarker)) {
        throw "Invalid portable $Label."
    }
}

function Assert-Check($Check) {
    Assert-Fields $Check $checkFields 'check'
    Assert-Note $Check.reason 'check reason'
    if ($Check.name -isnot [string] -or $Check.name -cnotmatch '^[A-Za-z][A-Za-z0-9_.-]{0,63}\z' -or
        $Check.name -match $sensitiveMarker) { throw 'Invalid check name.' }
    if ($null -eq $Check.reason) { throw 'A portable check reason is required.' }
    if ($null -ne $Check.result -and ($Check.result -isnot [string] -or
        $Check.result -cnotin 'passed','failed','interrupted','unexecuted')) { throw 'Invalid check result.' }
    if ($null -ne $Check.count -and (!(Test-Integer $Check.count) -or $Check.count -lt 0)) { throw 'Invalid check count.' }
    $seconds = $Check.durationSeconds
    if ($null -ne $seconds -and (!((Test-Integer $seconds) -or $seconds -is [double] -or $seconds -is [decimal]) -or
        ![double]::IsFinite($seconds) -or $seconds -lt 0)) { throw 'Invalid check duration.' }
    if ($null -ne $Check.reused -and $Check.reused -isnot [bool]) { throw 'Invalid check reuse status.' }
    if ($Check.result -ceq 'unexecuted' -and ($null -ne $Check.count -or $null -ne $seconds -or $Check.reused -eq $true)) {
        throw 'An unexecuted check cannot claim execution data.'
    }
}

function Assert-Snapshot($Summary) {
    if (!(Test-Integer $Summary.schemaVersion) -or $Summary.schemaVersion -ne 1) {
        throw 'Unsupported task summary schema.'
    }
    foreach ($id in @($Summary.snapshotId, $Summary.predecessorId)) {
        if ($null -ne $id -and ($id -isnot [string] -or $id -cnotmatch '^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\z' -or
            $id -eq [guid]::Empty.ToString())) { throw 'Invalid snapshot identifier.' }
    }
    if (!$Summary.snapshotId -or $Summary.snapshotId -eq $Summary.predecessorId) { throw 'Invalid snapshot lineage.' }
    if ($Summary.repository -isnot [string] -or $Summary.repository -cnotmatch '^[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9_.-]{1,100}\z' -or
        $Summary.repository -match '/\.{1,2}$' -or $Summary.repository -match $sensitiveMarker) { throw 'Invalid repository identifier.' }
}

function Assert-TaskSummary($Summary) {
    Assert-Fields $Summary $taskFields 'task summary'
    Assert-Snapshot $Summary
    Assert-Issue $Summary.issue
    if ($null -ne $Summary.parentIssue) {
        Assert-Issue $Summary.parentIssue
        if ($Summary.issue -eq $Summary.parentIssue) { throw 'A task cannot be its own parent.' }
    }
    foreach ($commit in @($Summary.baseCommit, $Summary.testedCommit, $Summary.integrationCommit)) { Assert-Commit $commit }
    if ($null -ne $Summary.dirty -and $Summary.dirty -isnot [bool]) { throw 'Invalid dirty state.' }
    foreach ($field in 'dependencies','ownedFiles','checks','risks') {
        if ($Summary[$field] -isnot [array]) { throw "Invalid task $field list." }
    }
    foreach ($dependency in $Summary.dependencies) {
        Assert-Issue $dependency
        if ($dependency -eq $Summary.issue) { throw 'A task cannot depend on itself.' }
    }
    foreach ($path in $Summary.ownedFiles) {
        if ($path -isnot [string] -or $path.Length -gt 260 -or $path -cnotmatch '^[-A-Za-z0-9_.]+(?:/[-A-Za-z0-9_.]+)*\z' -or
            $path -match '(^|/)\.{1,2}(/|$)' -or $path -match $sensitiveMarker) { throw 'Invalid repository-relative owned file.' }
    }
    foreach ($check in $Summary.checks) { Assert-Check $check }
    foreach ($risk in $Summary.risks) {
        if ($null -eq $risk) { throw 'Invalid portable risk.' }
        Assert-Note $risk 'risk'
    }
    Assert-Note $Summary.stopReason 'stop reason'
    Assert-Note $Summary.nextStep 'next step'
}

function Assert-PortableSummary($Summary) {
    if ($Summary -is [System.Collections.IDictionary] -and 'epicIssue' -cin $Summary.Keys) {
        if ($Summary.Contains('coordinator')) {
            Assert-Fields $Summary ($epicFields + 'coordinator') 'epic summary'
            $owner = $Summary.coordinator
            Assert-TaskSummary $owner
            if ($owner.repository -cne $Summary.repository -or $owner.issue -ne $Summary.epicIssue -or
                $null -ne $owner.parentIssue) { throw 'Invalid epic coordinator.' }
        } else { Assert-Fields $Summary $epicFields 'epic summary' }
        Assert-Snapshot $Summary
        Assert-Issue $Summary.epicIssue
        if ($Summary.tasks -isnot [array]) { throw 'Invalid epic task list.' }
        $ids = [System.Collections.Generic.HashSet[string]]::new()
        foreach ($task in $Summary.tasks) {
            Assert-TaskSummary $task
            if ($task.repository -ne $Summary.repository -or $task.parentIssue -ne $Summary.epicIssue -or !$ids.Add($task.snapshotId)) {
                throw 'Invalid epic task membership or duplicate snapshot.'
            }
        }
        return
    }
    Assert-TaskSummary $Summary
}

function New-TaskSummary {
    <#
    .SYNOPSIS
    Creates one advisory worker record. Null represents unknown metadata.
    .DESCRIPTION
    Supply short, reviewed notes separately from raw reports. Record check reasons
    in the check rows. Keep original evidence on the source host for verification.
    #>
    [CmdletBinding()]
    param(
        [Parameter(Mandatory)][string]$Repository,
        [Parameter(Mandatory)][int]$Issue,
        [Nullable[int]]$ParentIssue,
        [int[]]$Dependencies = @(),
        [string[]]$OwnedFiles = @(),
        $BaseCommit, $TestedCommit, [Nullable[bool]]$Dirty, $IntegrationCommit,
        [System.Collections.IDictionary[]]$Checks = @(),
        [string[]]$Risks = @(),
        $StopReason, $NextStep,
        $PredecessorId
    )
    $summary = [ordered]@{
        schemaVersion = 1; snapshotId = [guid]::NewGuid().ToString(); predecessorId = $PredecessorId
        repository = $Repository; issue = $Issue; parentIssue = $ParentIssue
        dependencies = $Dependencies; ownedFiles = $OwnedFiles; baseCommit = $BaseCommit
        testedCommit = $TestedCommit; dirty = $Dirty; integrationCommit = $IntegrationCommit
        checks = $Checks; risks = $Risks; stopReason = $StopReason; nextStep = $NextStep
    }
    Assert-TaskSummary $summary
    $summary
}

function New-EpicTaskSummary {
    <#
    .SYNOPSIS
    Collects child snapshots for one epic without combining their evidence.
    #>
    [CmdletBinding()]
    param(
        [Parameter(Mandatory)][string]$Repository,
        [Parameter(Mandatory)][int]$EpicIssue,
        [System.Collections.IDictionary[]]$Tasks = @(),
        [System.Collections.IDictionary]$Coordinator,
        $PredecessorId
    )
    $summary = [ordered]@{
        schemaVersion = 1; snapshotId = [guid]::NewGuid().ToString(); predecessorId = $PredecessorId
        repository = $Repository; epicIssue = $EpicIssue; tasks = $Tasks
    }
    if ($Coordinator) { $summary.coordinator = $Coordinator }
    Assert-PortableSummary $summary
    $summary
}

function ConvertTo-TaskSummaryJson {
    [CmdletBinding()]
    param([Parameter(Mandatory)][System.Collections.IDictionary]$Summary)
    Assert-PortableSummary $Summary
    ConvertTo-Json -InputObject $Summary -Depth 10
}

function Assert-UniqueJsonKeys([System.Text.Json.JsonElement]$Element) {
    switch ($Element.ValueKind) {
        Object {
            $keys = [System.Collections.Generic.HashSet[string]]::new([StringComparer]::OrdinalIgnoreCase)
            foreach ($property in $Element.EnumerateObject()) {
                if (!$keys.Add($property.Name)) { throw 'Duplicate task summary field.' }
                Assert-UniqueJsonKeys $property.Value
            }
        }
        Array {
            foreach ($item in $Element.EnumerateArray()) { Assert-UniqueJsonKeys $item }
        }
    }
}

function ConvertFrom-TaskSummaryJson {
    [CmdletBinding()]
    param([Parameter(Mandatory)][string]$Json)
    try { $document = [System.Text.Json.JsonDocument]::Parse($Json) }
    catch { throw 'Invalid task summary JSON.' }
    try {
        Assert-UniqueJsonKeys $document.RootElement
        try { $summary = ConvertFrom-Json -InputObject $Json -AsHashtable -NoEnumerate -ErrorAction Stop }
        catch { throw 'Invalid task summary JSON.' }
    } finally { $document.Dispose() }
    Assert-PortableSummary $summary
    $summary
}

function Read-TaskVerificationReport {
    <#
    .SYNOPSIS
    Projects an existing Verify-Tests, local-verification or scoped-check JSON report.
    .DESCRIPTION
    Reasons is a map keyed by suite or check name. Never copy free text from a
    source report into a reason. The return value describes recorded inputs and
    outcomes; it does not verify claims or their applicability to another commit.
    #>
    [CmdletBinding()]
    param(
        [Parameter(Mandatory)][string]$Path,
        [Parameter(Mandatory)][System.Collections.IDictionary]$Reasons
    )
    try { $raw = Get-Content -LiteralPath $Path -Raw -ErrorAction Stop | ConvertFrom-Json -AsHashtable -NoEnumerate -ErrorAction Stop }
    catch { throw 'Cannot read verification report JSON.' }
    if ($raw -isnot [System.Collections.IDictionary]) { throw 'Unsupported verification report format.' }

    $base = $null
    $dirty = $null
    $localEvidence = 'schema' -in $raw.Keys
    if ($localEvidence -and (!(Test-Integer $raw['schema']) -or $raw['schema'] -ne 1)) {
        throw 'Unsupported verification report format.'
    }
    if (!$localEvidence -and $raw['suite'] -cin 'Fast','Android','FocusedJvm','FocusedAndroid') {
        $rows = @(@{
            name = $raw['suite']; result = $raw['result']; durationSeconds = $raw['durationSeconds']
            count = $(if ($raw['tests'] -is [System.Collections.IDictionary]) { $raw['tests']['tests'] })
            reused = $raw['reusedTestResults']
        })
        $commit = $raw['commit']
        $dirty = $raw['dirty']
    } elseif ($raw['checks'] -is [array] -and ($localEvidence -or 'commit' -in $raw.Keys)) {
        $rows = $raw['checks']
        $commit = if ($localEvidence) { $raw['head'] } else { $raw['commit'] }
        $base = $raw['base']
        $dirty = $raw['dirty']
        # Invoke-LocalChecks writes its schema-one document only after a clean start.
        if ($localEvidence -and $null -eq $dirty) { $dirty = $false }
    } else {
        throw 'Unsupported verification report format.'
    }
    Assert-Commit $base
    Assert-Commit $commit
    if ($null -ne $dirty -and $dirty -isnot [bool]) { throw 'Invalid dirty state.' }
    $checks = @(foreach ($row in $rows) {
        if ($row -isnot [System.Collections.IDictionary] -or $row['name'] -isnot [string]) {
            throw 'Invalid source check.'
        }
        $reused = $row['reused']
        if ($localEvidence) { $reused = $row['reuse'] -is [System.Collections.IDictionary] }
        $check = [ordered]@{
            name = $row['name']; reason = $Reasons[$row['name']]; result = $row['result']
            count = $row['count']; durationSeconds = $row['durationSeconds']; reused = $reused
        }
        Assert-Check $check
        $check
    })
    [ordered]@{ baseCommit = $base; testedCommit = $commit; dirty = $dirty; checks = $checks }
}

Export-ModuleMember -Function New-TaskSummary, New-EpicTaskSummary, ConvertTo-TaskSummaryJson, ConvertFrom-TaskSummaryJson, Read-TaskVerificationReport
