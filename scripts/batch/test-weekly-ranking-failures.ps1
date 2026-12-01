[CmdletBinding()]
param([Parameter(Mandatory)][string]$Image,
      [Parameter(Mandatory)][string]$Network,
      [Parameter(Mandatory)][string]$Database)
Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"
$marker = "rankbatchprobe" + [guid]::NewGuid().ToString("N").Substring(0, 8)
$testUrl = "jdbc:postgresql://${Database}:5432/ranking"
$base = @("run", "--rm", "--network", $Network,
    "-e", "PLIMAP_EXECUTION_MODE=weekly-ranking", "-e", "PLIMAP_APP_CDS_ENABLED=false",
    "-e", "PLIMAP_SPRING_AOT_ENABLED=false", "-e", "SPRING_PROFILES_ACTIVE=prod")
$cases = @(
    @{ Name="invalid-url"; Args=@("-e", "DB_URL=jdbc:postgresql://bad-host.invalid:5432/$marker", "-e", "DB_USERNAME=$($marker)user", "-e", "DB_PASSWORD=$($marker)password"); Cause="HibernateException" },
    @{ Name="auth"; Args=@("-e", "DB_URL=$testUrl", "-e", "DB_USERNAME=$($marker)user", "-e", "DB_PASSWORD=$($marker)password"); Cause="HibernateException" },
    @{ Name="missing-env"; Args=@("-e", "DB_URL=$testUrl", "-e", "DB_USERNAME=$($marker)user"); Cause="HibernateException" },
    @{ Name="connection"; Args=@("-e", "DB_URL=jdbc:postgresql://${Database}:1/$marker", "-e", "DB_USERNAME=$($marker)user", "-e", "DB_PASSWORD=$($marker)password"); Cause="HibernateException" },
    @{ Name="schema"; Args=@("-e", "DB_URL=$testUrl", "-e", "DB_USERNAME=ranking", "-e", "DB_PASSWORD=ranking-test-only"); Cause="SchemaManagementException" }
)
foreach ($case in $cases) {
    $arguments = $base + $case.Args + @($Image, "--ranking.base-date=2026-01-01")
    $lines = @(& docker @arguments 2>&1)
    $code = $LASTEXITCODE
    $log = $lines -join "`n"
    $hasCause = $log -match 'status=FAILED' -and $log -match 'rootCause=([A-Za-z]+)'
    $cause = if ($hasCause) { $Matches[1] } else { "unknown" }
    $leaked = $log -match [regex]::Escape($marker) -or $log -match 'jdbc:postgresql://' -or
        $log -match 'ranking-test-only' -or $log -match "DB_(URL|USERNAME|PASSWORD)="
    $expectedCause = $case.Cause
    if ($cause -ne $expectedCause) { throw "$($case.Name) unexpected cause=$cause" }
    Write-Output "$($case.Name): exit=$code cause=$cause leaked=$leaked"
    if ($code -eq 0 -or -not $hasCause -or $leaked) {
        throw "$($case.Name) failed log check: exit=$code; log=$log"
    }
}
