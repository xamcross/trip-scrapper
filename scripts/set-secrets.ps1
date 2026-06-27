#requires -Version 5
<# set-secrets.ps1 - set deploy secrets in fly.io and/or GitHub Actions.
   Reads values from env vars, prompts for any missing. Run in PowerShell:
      powershell -ExecutionPolicy Bypass -File .\scripts\set-secrets.ps1 -Repo xamcross/tripscrapper #>
param([string]$Repo, [switch]$Fly, [switch]$GitHub)
$ErrorActionPreference = 'Stop'
if (-not $Fly -and -not $GitHub) { $Fly = $true; $GitHub = $true }
$names = 'MONGODB_URI','FLY_API_TOKEN','CLOUDFLARE_API_TOKEN','CLOUDFLARE_ACCOUNT_ID'
$vals = @{}
foreach ($n in $names) {
  $v = [Environment]::GetEnvironmentVariable($n)
  if (-not $v) { $v = Read-Host "Enter $n (blank to skip)" }
  if ($v) { $vals[$n] = $v }
}
if ($Fly) {
  if (Get-Command fly -ErrorAction SilentlyContinue) {
    if ($vals.ContainsKey('MONGODB_URI')) {
      Write-Host ">> fly secrets set MONGODB_URI" -ForegroundColor Cyan
      fly secrets set "MONGODB_URI=$($vals['MONGODB_URI'])" --app tripscrapper-api
    }
  } else { Write-Host "fly CLI not found - skipping fly secrets" -ForegroundColor Yellow }
}
if ($GitHub) {
  if (-not $Repo) { $Repo = Read-Host "GitHub repo (owner/name)" }
  if (Get-Command gh -ErrorAction SilentlyContinue) {
    foreach ($n in $vals.Keys) { Write-Host ">> gh secret set $n" -ForegroundColor Cyan; gh secret set $n --repo $Repo --body $vals[$n] }
  } else { Write-Host "gh CLI not found - skipping GitHub secrets" -ForegroundColor Yellow }
}
Write-Host "`nDone." -ForegroundColor Green
