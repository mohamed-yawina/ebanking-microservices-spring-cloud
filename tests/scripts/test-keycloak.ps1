param(
    [switch]$SkipLogin,
    [switch]$SkipExpired,
    [ValidateRange(30, 600)]
    [int]$LoginTimeoutSeconds = 180
)

$ErrorActionPreference = 'Stop'
$tests = Split-Path -Parent $PSScriptRoot
if (-not (Test-Path (Join-Path $tests 'node_modules/newman'))) {
    throw 'Dependencies missing. Run npm.cmd ci --prefix tests from the repository root.'
}

$arguments = @((Join-Path $PSScriptRoot 'test-keycloak.cjs'), '--login-timeout', $LoginTimeoutSeconds)
if ($SkipLogin) { $arguments += '--skip-login' }
if ($SkipExpired) { $arguments += '--skip-expired' }

& node @arguments
exit $LASTEXITCODE
