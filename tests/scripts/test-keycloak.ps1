param(
    [switch]$SkipLogin,
    [switch]$PublicOnly,
    [switch]$SkipExpired,
    [switch]$ApiSmoke,
    [switch]$GatewayCustomer,
    [switch]$Ebank,
    [switch]$EbankCircuitBreaker,
    [switch]$ChatbotMcp,
    [switch]$ChatbotMcpRetry,
    [switch]$DeploymentBefore,
    [switch]$DeploymentAfter,
    [ValidateRange(30, 600)]
    [int]$LoginTimeoutSeconds = 180
)

$ErrorActionPreference = 'Stop'
$tests = Split-Path -Parent $PSScriptRoot
if (-not (Test-Path (Join-Path $tests 'node_modules/playwright-core'))) {
    throw 'Dependencies missing. Run npm.cmd ci --prefix tests from the repository root.'
}

$arguments = @((Join-Path $PSScriptRoot 'test-keycloak.cjs'), '--login-timeout', $LoginTimeoutSeconds)
if ($SkipLogin) { $arguments += '--skip-login' }
if ($PublicOnly) { $arguments += '--public-only' }
if ($SkipExpired) { $arguments += '--skip-expired' }
if ($ApiSmoke) { $arguments += '--api-smoke' }
if ($GatewayCustomer) { $arguments += '--gateway-customer' }
if ($Ebank) { $arguments += '--ebank' }
if ($EbankCircuitBreaker) { $arguments += '--ebank-circuit-breaker' }
if ($ChatbotMcp) { $arguments += '--chatbot-mcp' }
if ($ChatbotMcpRetry) { $arguments += '--chatbot-mcp-retry' }
if ($DeploymentBefore) { $arguments += '--deployment-before' }
if ($DeploymentAfter) { $arguments += '--deployment-after' }

& node @arguments
exit $LASTEXITCODE
