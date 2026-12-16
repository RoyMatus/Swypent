[CmdletBinding()]
param($IssueNumber, $Repository, [switch]$Inspect, [switch]$IncludeContent, $ProjectNumber)
$state = $global:HarnessWorkflowFixture
if (!$Inspect -or !$IncludeContent -or $Repository -ne 'RoyMatus/Swypent') {
    $state.Unexpected.Add("Issue $IssueNumber")
    throw 'Unsafe issue invocation.'
}
if ($state.Unavailable) { throw 'Synthetic GitHub outage.' }
[pscustomobject]$state.Issues[[int]$IssueNumber]
