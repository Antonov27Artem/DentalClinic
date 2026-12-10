$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
Write-Host 'DentalClinic: очистка и проверка проекта...' -ForegroundColor Cyan
if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    throw 'Maven не найден. Установите Maven и повторите запуск: .\VERIFY_PROJECT.ps1'
}
mvn clean test
if ($LASTEXITCODE -ne 0) {
    throw 'Maven завершился с ошибкой. Смотрите сообщения выше.'
}
mvn -DskipTests package
if ($LASTEXITCODE -ne 0) { throw 'Сборка завершилась с ошибкой.' }
Write-Host 'Тесты и сборка завершены успешно.' -ForegroundColor Green
