$ErrorActionPreference = "Stop"

function Find-PostgresTool([string]$name) {
    $cmd = Get-Command $name -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $roots = @("$env:ProgramFiles\PostgreSQL", "${env:ProgramFiles(x86)}\PostgreSQL") | Where-Object { Test-Path $_ }
    foreach ($root in $roots) {
        $found = Get-ChildItem -Path $root -Filter "$name.exe" -Recurse -ErrorAction SilentlyContinue |
            Where-Object { $_.FullName -match '\\bin\\' } | Sort-Object FullName -Descending | Select-Object -First 1
        if ($found) { return $found.FullName }
    }
    return $null
}

$psql = Find-PostgresTool "psql"
if (-not $psql) { throw "Не найден psql.exe. Убедитесь, что PostgreSQL установлен." }
$pgIsReady = Find-PostgresTool "pg_isready"
Write-Host "Используется клиент: $psql" -ForegroundColor Green
Write-Host "Проверка доступности PostgreSQL..." -ForegroundColor Cyan
if ($pgIsReady) {
    & $pgIsReady -h localhost -p 5432 -U dental_user -d dental_clinic
    if ($LASTEXITCODE -ne 0) { throw "PostgreSQL не отвечает на localhost:5432." }
}
Write-Host "Проверка подключения и таблиц..." -ForegroundColor Cyan
& $psql -h localhost -p 5432 -U dental_user -d dental_clinic -c "SELECT current_database(), current_user;"
if ($LASTEXITCODE -ne 0) { throw "Не удалось подключиться. Проверьте DB_PASSWORD и параметры application.properties." }
& $psql -h localhost -p 5432 -U dental_user -d dental_clinic -c "SELECT u.username, u.display_name, u.enabled, a.authority FROM users u LEFT JOIN authorities a ON a.username=u.username ORDER BY u.username;"
if ($LASTEXITCODE -ne 0) { throw "Не удалось прочитать список пользователей. Запустите приложение, чтобы применить схему." }
