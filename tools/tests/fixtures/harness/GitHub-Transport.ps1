# Injected inside the copied GitHub API module so every request is local.
function Invoke-RestMethod {
    param($Uri, $Method = 'Get', $Headers, $ContentType, $Body, $TimeoutSec, $ErrorAction)
    $state = $global:HarnessWorkflowFixture
    if ($Uri -ceq 'https://api.github.com/graphql') {
        $request = $Body | ConvertFrom-Json
        $operation = [regex]::Match($request.query, '^query(?: (\w+))?\(')
        if (!$operation.Success) {
            $state.Unexpected.Add('Non-query GraphQL request')
            throw 'Unexpected GraphQL write.'
        }
        $route = "GraphQL $($operation.Groups[1].Value) $($request.variables.number)"
    } else {
        $route = "$Method $($Uri -replace '^https://api.github.com/repos/RoyMatus/Swypent/', '')"
        if ($Method -ne 'Get') {
            $state.Unexpected.Add($route)
            throw 'Unexpected REST write.'
        }
    }
    $state.Calls.Add($route)
    if ($state.Routes.ContainsKey($route)) { return $state.Routes[$route] }
    if ($route -match '^Get issues/95/sub_issues\?') {
        foreach ($number in $state.Children) {
            @{ number = $number; html_url = "https://github.com/RoyMatus/Swypent/issues/$number" }
        }
        return
    }
    if ($route -match '^Get pulls\?state=open&head=') { return }
    $state.Unexpected.Add($route)
    throw "Unconfigured request: $route"
}
