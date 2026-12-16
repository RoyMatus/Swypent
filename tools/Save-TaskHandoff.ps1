#requires -Version 7.4
<#
.SYNOPSIS
Saves one H5 task or epic summary to a private folder outside the checkout.
.DESCRIPTION
SourcePath is an existing portable task-summary JSON file. StoreRoot is the
local path to either a private shared folder or a folder for manual transfer.
Copy the returned Path for manual transfer. A successful save confirms a local
write only. Read the file on the receiving computer to verify receipt.
#>
[CmdletBinding(SupportsShouldProcess)]
param(
    [Parameter(Mandatory)][string]$SourcePath,
    [Parameter(Mandatory)][string]$StoreRoot
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
Import-Module (Join-Path $PSScriptRoot 'harness/HandoffStore.psm1')
Save-TaskHandoff @PSBoundParameters
