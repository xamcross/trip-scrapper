#requires -Version 5
<# build-all.ps1 - build backend (Maven) and/or frontend (npm). Run in PowerShell:
      powershell -ExecutionPolicy Bypass -File .\scripts\build-all.ps1
   Flags: -Backend  -Frontend  (default: both). Prereqs: JDK 25+Maven / Node 22. #>
param([switch]$Backend, [switch]$Frontend)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
if (-not $Backend -and -not $Frontend) { $Backend = $true; $Frontend = $true }
function Need($c){ if(-not (Get-Command $c -ErrorAction SilentlyContinue)){ throw "$c not found in PATH" } }
if ($Backend) {
  Need mvn; Need java
  Write-Host ">> Backend: mvn -DskipTests package" -ForegroundColor Cyan
  Push-Location "$root\backend"; try { mvn -B -DskipTests package } finally { Pop-Location }
  Write-Host "   -> backend\target\*.jar" -ForegroundColor Green
}
if ($Frontend) {
  Need npm
  Write-Host ">> Frontend: npm ci + npm run build" -ForegroundColor Cyan
  Push-Location "$root\frontend"; try { npm ci; npm run build } finally { Pop-Location }
  Write-Host "   -> frontend\dist\frontend\browser" -ForegroundColor Green
}
Write-Host "`nDone." -ForegroundColor Green
