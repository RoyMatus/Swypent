<#
.SYNOPSIS
Inspects an issue or epic and suggests the next action without executing it.
.EXAMPLE
./tools/Get-TaskGuidance.ps1 -IssueNumber 111 -StoreRoot X:/Handoffs -ReportPath ./child-a.json,./child-b.json
.EXAMPLE
./tools/Get-TaskGuidance.ps1 -IssueNumber 97 -HandoffPath ./task.json -Offline -HostChanged -Format Json
.EXAMPLE
./tools/Get-TaskGuidance.ps1 -IssueNumber 130 -GitHubHandoff -HostChanged
.DESCRIPTION
Use SkipProject after a Project access failure until credentials change. HostChanged
requests a new host assessment; portable handoffs deliberately omit host identity.
PullRequestEvidencePath points to the original local PR gate report for inspection.
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidateRange(1, 1000000)][int]$IssueNumber,
    [ValidatePattern('^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$')][string]$Repository = 'RoyMatus/Swypent',
    [ValidateRange(1, 1000000)][int]$ProjectNumber = 9,
    [string]$StoreRoot,
    [string]$HandoffPath,
    [switch]$GitHubHandoff,
    [string[]]$ReportPath,
    [ValidateRange(1, 1000000)][int]$PullRequestNumber,
    [string]$PullRequestEvidencePath,
    [string]$Python = 'python',
    [switch]$HostChanged,
    [switch]$Offline,
    [switch]$SkipProject,
    [ValidateSet('Text', 'Object', 'Json')][string]$Format = 'Text'
)

$ErrorActionPreference = 'Stop'
Import-Module (Join-Path $PSScriptRoot 'harness/TaskGuidance.psm1') -Force
$arguments = @{} + $PSBoundParameters
$arguments.Remove('Format')
$result = Get-TaskGuidance -Root (Join-Path $PSScriptRoot '..') @arguments
switch ($Format) {
    Object { $result }
    Json { $result | ConvertTo-Json -Depth 30 }
    Text { Format-TaskGuidance $result }
}
