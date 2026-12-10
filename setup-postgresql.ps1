$ErrorActionPreference = "Stop"

Write-Host "Проверка локального PostgreSQL..." -ForegroundColor Cyan
$psqlCommand = Get-Command psql -ErrorAction SilentlyContinue
$psqlPath = if ($psqlCommand) { $psqlCommand.Source } else { $null }

if (-not $psqlPath) {
    $roots = @("$env:ProgramFiles\PostgreSQL", "${env:ProgramFiles(x86)}\PostgreSQL") | Where-Object { Test-Path $_ }
    foreach ($root in $roots) {
        $candidate = Get-ChildItem -Path $root -Filter psql.exe -Recurse -ErrorAction SilentlyContinue |
            Where-Object { $_.FullName -match '\\bin\\psql\.exe$' } |
            Sort-Object FullName -Descending | Select-Object -First 1
        if ($candidate) { $psqlPath = $candidate.FullName; break }
    }
}

if (-not $psqlPath) {
    throw "Не найден psql.exe. Убедитесь, что PostgreSQL установлен, либо укажите путь к папке bin в PATH."
}

Write-Host "Найден PostgreSQL client: $psqlPath" -ForegroundColor Green
Write-Host "Введите пароль пользователя postgres, заданный при установке PostgreSQL." -ForegroundColor Yellow
& $psqlPath -h localhost -p 5432 -U postgres -d postgres -f "$PSScriptRoot\database\create-database.sql"
if ($LASTEXITCODE -ne 0) { throw "Не удалось создать роль или базу данных. Проверьте пароль postgres и работу службы PostgreSQL." }

Write-Host "Базы dental_clinic и dental_clinic_test готовы. Существующие пароли не изменены." -ForegroundColor Green
Write-Host "Параметры приложения: localhost:5432 / dental_clinic / dental_user" -ForegroundColor Green
