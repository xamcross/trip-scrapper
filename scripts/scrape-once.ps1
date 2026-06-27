#requires -Version 5
<# scrape-once.ps1 - run one ingestion pass locally. Run in PowerShell:
      $env:MONGODB_URI="mongodb+srv://..."
      powershell -ExecutionPolicy Bypass -File .\scripts\scrape-once.ps1 -Source fixture
   -Source: fixture (default) or bookingcom (needs Playwright Chromium installed). #>
param([string]$Source = $(if($env:SCRAPE_SOURCE){$env:SCRAPE_SOURCE}else{'fixture'}))
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
if (-not $env:MONGODB_URI) { throw "Set `$env:MONGODB_URI first (e.g. `$env:MONGODB_URI='mongodb+srv://...')" }
function Need($c){ if(-not (Get-Command $c -ErrorAction SilentlyContinue)){ throw "$c not found in PATH" } }
Need java
$jar = Get-ChildItem "$root\backend\target\*.jar" -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $jar) {
  Write-Host ">> No jar yet - building first" -ForegroundColor Yellow
  Need mvn; Push-Location "$root\backend"; try { mvn -B -DskipTests package } finally { Pop-Location }
  $jar = Get-ChildItem "$root\backend\target\*.jar" | Select-Object -First 1
}
$env:SCRAPE_SOURCE = $Source
Write-Host ">> Running scrape (source=$Source). This can take a while..." -ForegroundColor Cyan
java -jar $jar.FullName --spring.profiles.active=scrape
Write-Host "`nExit code: $LASTEXITCODE  (0 ok, 1 run failed, 2 lock not acquired)" -ForegroundColor Green
