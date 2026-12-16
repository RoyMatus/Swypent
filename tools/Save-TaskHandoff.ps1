#requires -Version 7.4
<#
.SYNOPSIS
Saves a local portable file or checkpoints one epic or child to private GitHub.
.EXAMPLE
./tools/Save-TaskHandoff.ps1 -EpicNumber 130 -ExpectedSnapshotId new -NextStep 'Start the first ready child'
.EXAMPLE
./tools/Save-TaskHandoff.ps1 -EpicNumber 130 -IssueNumber 131 -ExpectedSnapshotId $snapshot -NextStep 'Review the checks' -WhatIf
.DESCRIPTION
The coordinator serializes writes. Use the snapshot seen when work started.
Push reviewed work first. This command never stages, commits or pushes game files.
#>
[CmdletBinding(SupportsShouldProcess, DefaultParameterSetName='Local')]
param(
    [Parameter(Mandatory, ParameterSetName='Local')][string]$SourcePath,
    [Parameter(Mandatory, ParameterSetName='Local')][string]$StoreRoot,
    [Parameter(Mandatory, ParameterSetName='GitHub')][ValidateRange(1,1000000)][int]$EpicNumber,
    [Parameter(Mandatory, ParameterSetName='GitHub')][string]$ExpectedSnapshotId,
    [Parameter(Mandatory, ParameterSetName='GitHub')][string]$NextStep,
    [Parameter(ParameterSetName='GitHub')][ValidateRange(1,1000000)][int]$IssueNumber,
    [Parameter(ParameterSetName='GitHub')][string]$StopReason,
    [Parameter(ParameterSetName='GitHub')][string[]]$Risks,
    [Parameter(ParameterSetName='GitHub')][string[]]$OwnedFiles,
    [Parameter(ParameterSetName='GitHub')][string]$ReportPath,
    [Parameter(ParameterSetName='GitHub')][hashtable]$Reasons,
    [Parameter(ParameterSetName='GitHub')][string]$Python = 'python',
    [Parameter(ParameterSetName='GitHub')][switch]$SkipProject
)

$ErrorActionPreference = 'Stop'
Import-Module (Join-Path $PSScriptRoot 'harness/HandoffStore.psm1')
if ($PSCmdlet.ParameterSetName -eq 'Local') {
    Save-TaskHandoff @PSBoundParameters
    return
}

Import-Module (Join-Path $PSScriptRoot 'harness/TaskSummary.psm1')
$view = & (Join-Path $PSScriptRoot 'Get-TaskGuidance.ps1') -IssueNumber $EpicNumber -GitHubHandoff `
    -Python $Python -Format Object -SkipProject:$SkipProject
if (!$view.GitHubAvailable -or !$view.EpicScopeVerified -or $view.Unknown.Count -or
    @($view.Children | Where-Object { !$_.State -or $_.ParentIssue -ne $EpicNumber }).Count) {
    throw 'Resolve incomplete live epic or child relationships before saving.'
}
$prior = $view.Handoff.SnapshotId
if (($prior ?? 'new') -cne $ExpectedSnapshotId) { throw 'Stale handoff. Reconcile with the latest snapshot.' }
if (!$IssueNumber) { $IssueNumber = $EpicNumber }
$task = @(@($view.Task) + @($view.Children) | Where-Object IssueNumber -eq $IssueNumber)
if ($task.Count -ne 1) { throw 'Expected an epic or its current child.' }
$task = $task[0]
$branch = $task.Git.SourceBranch
if ($view.Checkout.Dirty -ne $false -or ($branch -and
    (!$branch.GitHubTip -or $branch.GitHubTip -cne $view.Checkout.Head -or $branch.LocalTip -cne $branch.GitHubTip))) {
    throw 'Use the clean linked worktree after pushing the reviewed commit.'
}
if ($task.State -eq 'open' -and !$branch -and ($task.LinkedBranches.Count -or $task.Handoff.testedCommit)) {
    throw 'Missing or ambiguous source branch. Reconcile before saving.'
}
$old = $task.Handoff
$head = $branch.GitHubTip ?? $old.testedCommit
$fields = @{
    Repository = $view.Repository; Issue = $IssueNumber; ParentIssue = $task.ParentIssue
    PredecessorId = $old.snapshotId; NextStep = $NextStep
    Dependencies = @($task.TechnicalDependencies | ForEach-Object IssueNumber)
    OwnedFiles = $OwnedFiles ?? $task.Ownership; Risks = $Risks ?? $old.risks ?? @()
    BaseCommit = $task.Git.ActualBase ?? $old.baseCommit; TestedCommit = $head
    IntegrationCommit = $(if ($task.Git.Integration.Status -eq 'Verified') { $task.Git.Integration.Commit })
    Dirty = $(if ($branch) { $false } else { $old.dirty })
}
if ($StopReason) { $fields.StopReason = $StopReason }
if ($ReportPath) {
    if (!$Reasons) { throw 'Supply a reviewed reason for each check.' }
    $report = Read-TaskVerificationReport -Path $ReportPath -Reasons $Reasons
    if (!$head -or $report.testedCommit -cne $head -or $report.dirty -or
        ($report.baseCommit -and $report.baseCommit -cne $fields.BaseCommit)) {
        throw 'Report does not describe the clean published candidate.'
    }
    $fields.Checks = $report.checks
} elseif ($old -and $old.testedCommit -ceq $head -and $old.baseCommit -ceq $fields.BaseCommit) {
    $fields.Checks = $old.checks
}
$updated = New-TaskSummary @fields
$children = @(foreach ($child in $view.Children) {
    if ($child.IssueNumber -eq $IssueNumber) { $updated }
    elseif ($child.Handoff) { $child.Handoff }
})
$coordinator = if ($IssueNumber -eq $EpicNumber) { $updated } else { $view.Task.Handoff }
$summary = New-EpicTaskSummary -Repository $view.Repository -EpicIssue $EpicNumber -Tasks $children `
    -PredecessorId $prior -Coordinator $coordinator
$saved = Publish-GitHubEpicHandoff -Summary $summary -WhatIf:$WhatIfPreference
if ($saved) {
    [pscustomobject]@{ Epic = $EpicNumber; Issue = $IssueNumber; SnapshotId = $saved.Preferred.snapshotId
        Blob = $saved.Blob; Status = 'VerifiedOnGitHub' }
}
