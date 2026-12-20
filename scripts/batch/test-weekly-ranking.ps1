[CmdletBinding()]
param([Parameter(Mandatory)][string]$Image)
Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"
$taskId = "plimap-ranking-" + [guid]::NewGuid().ToString("N").Substring(0, 12)
$created = [Collections.Generic.List[string]]::new()
function Invoke-TestDocker([string[]]$Arguments) {
    $result = @(& docker @Arguments 2>&1)
    if ($LASTEXITCODE -ne 0) { throw ("Docker command failed: " + $Arguments[0] + " exit=" + $LASTEXITCODE + "`n" + ($result -join "`n")) }
    return ($result -join "`n")
}
function Run-Case([string]$Name, [string[]]$BatchArgs, [int]$Expected, [string]$Status, [string]$Mode = "weekly-ranking") {
    $container = "$taskId-$Name"
    $created.Add($container)
    Invoke-TestDocker (@("run", "-d", "--name", $container, "--network", $taskId,
        "-e", "PLIMAP_EXECUTION_MODE=$Mode", "-e", "PLIMAP_APP_CDS_ENABLED=false",
        "-e", "PLIMAP_SPRING_AOT_ENABLED=false", "-e", "SPRING_PROFILES_ACTIVE=prod",
        "-e", "DB_URL=jdbc:postgresql://$taskId-db:5432/ranking",
        "-e", "DB_USERNAME=ranking", "-e", "DB_PASSWORD=ranking-test-only", $Image) + $BatchArgs) | Out-Null
    $deadline = [DateTime]::UtcNow.AddMinutes(2)
    do {
        $running = Invoke-TestDocker @("inspect", $container, "--format", "{{.State.Running}}")
        if ($running -eq "false") { break }
        if ([DateTime]::UtcNow -gt $deadline) { throw "Batch did not exit: $Name" }
        Start-Sleep -Seconds 1
    } while ($true)
    $code = Invoke-TestDocker @("inspect", $container, "--format", "{{.State.ExitCode}}")
    $logs = Invoke-TestDocker @("logs", $container)
    if ($code -ne [string]$Expected -or $logs -notmatch $Status) { throw "$Name failed: exit=$code`n$logs" }
    if ($logs -match "ranking-test-only") { throw "Credential leaked" }
    Write-Output "PASS $Name exit=$code"
}
try {
    Invoke-TestDocker @("network", "create", "--internal", $taskId) | Out-Null
    $created.Add("$taskId-db")
    Invoke-TestDocker @("run", "-d", "--name", "$taskId-db", "--network", $taskId,
        "-e", "POSTGRES_DB=ranking", "-e", "POSTGRES_USER=ranking", "-e", "POSTGRES_PASSWORD=ranking-test-only",
        "--tmpfs", "/var/lib/postgresql/data", "postgis/postgis:17-3.5") | Out-Null
    $ready = $false
    for ($i = 0; $i -lt 60; $i++) {
        & docker exec "$taskId-db" pg_isready -h 127.0.0.1 -U ranking -d ranking *> $null
        if ($LASTEXITCODE -eq 0) { $ready = $true; break }
        Start-Sleep -Seconds 1
    }
    if (-not $ready) { throw "Test DB not ready" }
    $migrationPath = (Resolve-Path (Join-Path $PSScriptRoot "../../src/main/resources/db/migration")).Path
    Invoke-TestDocker @("cp", $migrationPath, "${taskId}-db:/migrations") | Out-Null
    # Apply unchanged SQL only to this ephemeral test database. Batch itself never runs migrations.
    foreach ($file in (Get-ChildItem -LiteralPath $migrationPath -Filter 'V*.sql' | Sort-Object Name)) {
        Invoke-TestDocker @("exec", "$taskId-db", "psql", "-U", "ranking", "-d", "ranking", "-v", "ON_ERROR_STOP=1", "-f", "/migrations/$($file.Name)") | Out-Null
    }
    Run-Case "first" @("--ranking.base-date=2026-01-01") 0 "SUCCEEDED"
    Run-Case "duplicate" @("--ranking.base-date=2026-01-01") 0 "SKIPPED_ALREADY_COMPLETED"
    Run-Case "rebuild" @("--ranking.base-date=2026-01-01", "--ranking.rebuild=true") 0 "SUCCEEDED"
    Run-Case "invalid" @("--ranking.rebuild=true") 2 "INVALID_CONFIGURATION"
    Run-Case "mode" @() 2 "Invalid PLIMAP_EXECUTION_MODE" "invalid"
    Invoke-TestDocker @("exec", "$taskId-db", "psql", "-U", "ranking", "-d", "ranking", "-c", "ALTER TABLE weekly_track_ranking_snapshot RENAME TO missing_snapshot") | Out-Null
    Run-Case "schema" @("--ranking.base-date=2026-01-01") 1 "FAILED"
    & (Join-Path $PSScriptRoot "test-weekly-ranking-failures.ps1") -Image $Image -Network $taskId -Database "$taskId-db"
} finally {
    foreach ($container in $created) { & docker rm -f $container *> $null }
    & docker network rm $taskId *> $null
}
