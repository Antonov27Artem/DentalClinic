$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) { throw "Установите Maven и добавьте его в PATH." }

Write-Host "Проверка Java..." -ForegroundColor Cyan
java -version
if ($LASTEXITCODE -ne 0) { throw "Установите JDK 21 и настройте PATH." }

Write-Host "Проверка локального PostgreSQL..." -ForegroundColor Cyan
$pgIsReady = Get-Command pg_isready -ErrorAction SilentlyContinue
if ($pgIsReady) {
    $dbHost = if ($env:DB_HOST) { $env:DB_HOST } else { "localhost" }
    $dbPort = if ($env:DB_PORT) { $env:DB_PORT } else { "5432" }
    $dbUser = if ($env:DB_USER) { $env:DB_USER } else { "dental_user" }
    $dbName = if ($env:DB_NAME) { $env:DB_NAME } else { "dental_clinic" }
    pg_isready -h $dbHost -p $dbPort -U $dbUser -d $dbName
    if ($LASTEXITCODE -ne 0) { throw "PostgreSQL не запущен. Запустите службу PostgreSQL в Windows." }
} else {
    Write-Warning "pg_isready не найден в PATH. Подключение будет проверено приложением."
}

Write-Host "Запуск DentalClinic..." -ForegroundColor Green
mvn spring-boot:run

if ($LASTEXITCODE -ne 0) { throw "Не удалось запустить приложение. Проверьте журнал Maven." }
