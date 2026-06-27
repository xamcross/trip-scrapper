#requires -Version 5
<# rollback.ps1 - roll the fly.io backend back to a previous release.
   Run in PowerShell:  powershell -ExecutionPolicy Bypass -File .\scripts\rollback.ps1 [-List] #>
param([switch]$List)
$ErrorActionPreference = 'Stop'
$app = 'tripscrapper-api'
if (-not (Get-Command fly -ErrorAction SilentlyContinue)) { throw "flyctl not found - https://fly.io/docs/flyctl/install/" }
Write-Host ">> Releases for $app:" -ForegroundColor Cyan
fly releases --app $app
if ($List) { return }
Write-Host ""
Write-Host "To roll the BACKEND back: copy the previous release's image ref above and run:" -ForegroundColor Yellow
Write-Host "    fly deploy --app $app --image <PREVIOUS_IMAGE_REF>"
Write-Host ""
Write-Host "To roll the FRONTEND back (Cloudflare Pages): dashboard -> your project ->" -ForegroundColor Yellow
Write-Host "    Deployments -> (previous one) -> ... -> Rollback to this deployment."
