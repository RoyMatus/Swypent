Set-StrictMode -Version Latest
Import-Module (Join-Path $PSScriptRoot 'TaskSummary.psm1') -ErrorAction Stop

function Resolve-HandoffPath([string]$Path) {
    $provider = $null
    $drive = $null
    $resolved = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Path, [ref]$provider, [ref]$drive)
    if ($provider.Name -ne 'FileSystem') { throw 'A handoff path must use the filesystem.' }
    $resolved
}

function Get-HandoffDirectory([string]$StoreRoot, [string]$Repository, [int]$Issue) {
    $owner, $name = $Repository.ToLowerInvariant().Split('/')
    # Prefix/suffix the GitHub names so they cannot be special filesystem names.
    Join-Path (Resolve-HandoffPath $StoreRoot) "owner-$owner" "repo-$name~" "$Issue"
}

function Assert-OutsideCheckout([string]$Directory) {
    $cursor = [System.IO.DirectoryInfo]::new($Directory)
    while ($null -ne $cursor) {
        $gitMarker = Join-Path $cursor.FullName '.git'
        if ([System.IO.File]::Exists($gitMarker) -or [System.IO.Directory]::Exists($gitMarker)) {
            throw 'Save handoffs outside the reviewed checkout.'
        }
        if ($cursor.Exists -and $cursor.LinkTarget) {
            $cursor = $cursor.ResolveLinkTarget($true)
            continue
        }
        $cursor = $cursor.Parent
    }
}

function Get-HandoffIssue($Summary) {
    if ($Summary.Contains('epicIssue')) { return $Summary.epicIssue }
    $Summary.issue
}

# Compare validated H5 data even when a transfer changes whitespace or object key order.
function ConvertTo-ComparableSummary($Value) {
    if ($Value -is [System.Collections.IDictionary]) {
        $ordered = [ordered]@{}
        foreach ($key in ($Value.Keys | Sort-Object -CaseSensitive)) {
            $ordered[$key] = ConvertTo-ComparableSummary $Value[$key]
        }
        return $ordered
    }
    if ($Value -is [array]) {
        return ,@($Value | ForEach-Object { ConvertTo-ComparableSummary $_ })
    }
    $Value
}

function Get-HandoffContentKey($Summary) {
    ConvertTo-Json -InputObject (ConvertTo-ComparableSummary $Summary) -Compress -Depth 12
}

function New-HandoffWarning($Code, $Path, $SnapshotId, $PredecessorId = $null) {
    [pscustomobject]@{
        Code = $Code
        Path = $Path
        SnapshotId = $SnapshotId
        PredecessorId = $PredecessorId
    }
}

function Save-TaskHandoff {
    <#
    .SYNOPSIS
    Explicitly saves validated H5 JSON as an immutable version outside a Git checkout.
    .DESCRIPTION
    Choose either a private local folder for manual transfer or a private folder
    managed by your sync provider. The returned Path is the transferable JSON file.
    ReceiptStatus remains Unconfirmed until independently observed on the receiver.
    #>
    [CmdletBinding(SupportsShouldProcess)]
    param(
        [Parameter(Mandatory)][string]$SourcePath,
        [Parameter(Mandatory)][string]$StoreRoot
    )

    $encoding = [System.Text.UTF8Encoding]::new($false, $true)
    $summary = ConvertFrom-TaskSummaryJson ([System.IO.File]::ReadAllText((Resolve-HandoffPath $SourcePath), $encoding))
    $directory = Get-HandoffDirectory $StoreRoot $summary.repository (Get-HandoffIssue $summary)
    Assert-OutsideCheckout $directory
    $destination = Join-Path $directory ($summary.snapshotId + '.json')
    if (!$PSCmdlet.ShouldProcess($destination, 'Save local task handoff')) { return }

    $status = 'AlreadyPresent'
    if (![System.IO.File]::Exists($destination)) {
        $null = [System.IO.Directory]::CreateDirectory($directory)
        $temporary = Join-Path $directory ([guid]::NewGuid().ToString() + '.partial')
        try {
            [System.IO.File]::WriteAllText($temporary, (ConvertTo-TaskSummaryJson $summary), $encoding)
            try {
                # Non-overwriting rename on the same filesystem exposes only closed files.
                [System.IO.File]::Move($temporary, $destination)
                $status = 'SavedLocally'
            } catch [System.IO.IOException] {
                if (![System.IO.File]::Exists($destination)) { throw }
            }
        } finally {
            [System.IO.File]::Delete($temporary)
        }
    }

    if ($status -eq 'AlreadyPresent') {
        $stored = ConvertFrom-TaskSummaryJson ([System.IO.File]::ReadAllText($destination, $encoding))
        if ((Get-HandoffContentKey $stored) -cne (Get-HandoffContentKey $summary)) {
            throw 'A handoff with this snapshot identity has different content. Both inputs were preserved.'
        }
    }
    [pscustomobject]@{
        Status = $status
        ReceiptStatus = 'Unconfirmed'
        Path = $destination
        SnapshotId = $summary.snapshotId
    }
}

function Get-HandoffLineage($ById, $Groups, $Warnings) {
    $lineage = @{}
    foreach ($id in ($ById.Keys | Sort-Object)) {
        $visited = [System.Collections.Generic.HashSet[string]]::new()
        $current = $id
        $status = 'Invalid'
        while ($true) {
            if ($lineage.ContainsKey($current)) {
                $status = $lineage[$current]
                break
            }
            if (!$visited.Add($current)) {
                $Warnings.Add((New-HandoffWarning 'CyclicLineage' $ById[$current].Path $current))
                break
            }
            $version = $ById[$current]
            $predecessor = $version.Summary.predecessorId
            if ($null -eq $predecessor) {
                $status = 'Complete'
                break
            }
            if (!$ById.ContainsKey($predecessor)) {
                $code = 'AmbiguousPredecessor'
                if (!$Groups.ContainsKey($predecessor)) {
                    $status = 'MissingPredecessor'
                    $code = $status
                }
                $Warnings.Add((New-HandoffWarning $code $version.Path $current $predecessor))
                break
            }
            if ($version.Summary.Contains('epicIssue') -ne $ById[$predecessor].Summary.Contains('epicIssue')) {
                $Warnings.Add((New-HandoffWarning 'KindMismatch' $version.Path $current $predecessor))
                break
            }
            $current = $predecessor
        }
        foreach ($seen in $visited) { $lineage[$seen] = $status }
    }
    $lineage
}

function Get-AffectedHandoffIssues($ConflictingSummaries, [int]$Issue) {
    if ($ConflictingSummaries.Count -lt 2) { return }
    $tasksByVersion = @(foreach ($summary in $ConflictingSummaries) {
        $tasks = @{}
        if ($summary.Contains('epicIssue')) {
            foreach ($group in ($summary.tasks | Group-Object -Property { $_.issue })) {
                $keys = @($group.Group | ForEach-Object { Get-HandoffContentKey $_ } | Sort-Object -CaseSensitive)
                $tasks[[int]$group.Name] = ConvertTo-Json -InputObject $keys -Compress
            }
        } else {
            $tasks[$Issue] = Get-HandoffContentKey $summary
        }
        $tasks
    })
    $issueNumbers = @($tasksByVersion | ForEach-Object { $_.Keys } | Sort-Object -Unique)
    foreach ($number in $issueNumbers) {
        $first = $tasksByVersion[0][$number]
        foreach ($tasks in $tasksByVersion) {
            if ($tasks[$number] -cne $first) { $number; break }
        }
    }
}

function Get-TaskHandoff {
    <#
    .SYNOPSIS
    Reads portable task or epic summaries without importing files or running their contents.
    .DESCRIPTION
    Use StoreRoot for folder lookup, Path for a directly transferred file, or both
    to compare a manual copy with local folder contents. Preferred favors a lone
    complete head. A lone head with missing history is still readable as advisory
    context, with PreferredLineage and Warnings identifying the gap. Inspect
    HasConflict and Heads before using any candidate. Every summary is advisory.
    Reading verifies only the files locally visible to this process.
    #>
    [CmdletBinding()]
    param(
        [Parameter(Mandatory)][string]$Repository,
        [Parameter(Mandatory)][ValidateRange(1, [int]::MaxValue)][int]$Issue,
        [string]$StoreRoot,
        [string]$Path
    )

    if (!$StoreRoot -and !$Path) { throw 'Supply a handoff store root or a manual file path.' }
    # Reuse H5 validation before treating the repository identifier as path components.
    $null = New-TaskSummary -Repository $Repository -Issue $Issue
    $warnings = [System.Collections.Generic.List[object]]::new()
    $encoding = [System.Text.UTF8Encoding]::new($false, $true)
    $files = @(if ($StoreRoot) {
        $directory = Get-HandoffDirectory $StoreRoot $Repository $Issue
        if (!(Test-Path -LiteralPath (Resolve-HandoffPath $StoreRoot) -PathType Container)) {
            $warnings.Add((New-HandoffWarning 'StoreUnavailable' $directory $null))
        } elseif (Test-Path -LiteralPath $directory -PathType Container) {
            try {
                Get-ChildItem -LiteralPath $directory -File -Filter '*.json' -ErrorAction Stop |
                    Sort-Object Name -CaseSensitive | ForEach-Object FullName
            } catch {
                $warnings.Add((New-HandoffWarning 'StoreUnavailable' $directory $null))
            }
        }
    }
    if ($Path) { Resolve-HandoffPath $Path })

    $versions = [System.Collections.Generic.List[object]]::new()
    $groups = @{}
    foreach ($file in $files) {
        try {
            $summary = ConvertFrom-TaskSummaryJson ([System.IO.File]::ReadAllText($file, $encoding))
        } catch {
            $code = switch -Wildcard ($_.Exception.Message) {
                'Unsupported task summary schema.*' { 'UnsupportedSchema'; break }
                default { 'CorruptFile' }
            }
            if (![System.IO.File]::Exists($file)) { $code = 'FileUnavailable' }
            $warnings.Add((New-HandoffWarning $code $file $null))
            continue
        }
        if ($summary.repository -ne $Repository) {
            $warnings.Add((New-HandoffWarning 'RepositoryMismatch' $file $summary.snapshotId))
            continue
        }
        if ((Get-HandoffIssue $summary) -ne $Issue) {
            $warnings.Add((New-HandoffWarning 'IssueMismatch' $file $summary.snapshotId))
            continue
        }
        $id = $summary.snapshotId
        if (!$groups.ContainsKey($id)) {
            $groups[$id] = [System.Collections.Generic.Dictionary[string, object]]::new([StringComparer]::Ordinal)
        }
        $key = Get-HandoffContentKey $summary
        if ($groups[$id].ContainsKey($key)) { continue }
        $version = [pscustomobject]@{ Summary = $summary; Path = $file }
        $groups[$id].Add($key, $version)
        $versions.Add($summary)
    }

    $byId = @{}
    $collisions = [System.Collections.Generic.List[object]]::new()
    foreach ($id in ($groups.Keys | Sort-Object)) {
        $group = $groups[$id]
        if ($group.Count -eq 1) {
            $byId[$id] = @($group.Values)[0]
            continue
        }
        foreach ($version in $group.Values) {
            $warnings.Add((New-HandoffWarning 'IdentityCollision' $version.Path $id))
            $collisions.Add($version.Summary)
        }
    }

    $lineage = Get-HandoffLineage $byId $groups $warnings
    $eligibleIds = @($byId.Keys | Where-Object { $lineage[$_] -ne 'Invalid' } | Sort-Object)
    $children = @{}
    foreach ($id in $eligibleIds) {
        $previous = $byId[$id].Summary.predecessorId
        if ($null -eq $previous) { continue }
        $children[$previous] = 1 + $children[$previous]
    }

    $heads = @(foreach ($id in $eligibleIds) {
        if (!$children.ContainsKey($id)) { $byId[$id].Summary }
    })
    $completeHeads = @($heads | Where-Object { $lineage[$_.snapshotId] -eq 'Complete' })
    $divergent = $completeHeads.Count -gt 1 -or @($children.Values | Where-Object { $_ -gt 1 }).Count -gt 0
    $preferred = $null
    if ($completeHeads.Count -eq 1) {
        $preferred = $completeHeads[0]
    } elseif (!$divergent -and $heads.Count -eq 1) {
        $preferred = $heads[0]
    }
    if ($divergent) {
        $warnings.Add((New-HandoffWarning 'DivergentVersions' $null $null))
    }
    $affected = @(
        if ($divergent) { Get-AffectedHandoffIssues $heads $Issue }
        foreach ($collision in ($collisions | Group-Object -Property { $_.snapshotId })) {
            Get-AffectedHandoffIssues $collision.Group $Issue
        }
    )
    [pscustomobject]@{
        Repository = $Repository
        Issue = $Issue
        Preferred = $preferred
        PreferredLineage = if ($null -ne $preferred) { $lineage[$preferred.snapshotId] }
        Heads = $heads
        Versions = $versions.ToArray()
        HasConflict = $divergent -or $collisions.Count -gt 0
        AffectedIssues = @($affected | Sort-Object -Unique)
        Warnings = $warnings.ToArray()
    }
}

Export-ModuleMember -Function Save-TaskHandoff, Get-TaskHandoff
