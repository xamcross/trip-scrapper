#requires -Version 5
<#
  github-setup.ps1 - push THIS project folder to a new GitHub repo + set secrets.
  RUN IN POWERSHELL from the project root (output stays in your window):
      cd C:\Users\xamcr\TripScrapper
      powershell -ExecutionPolicy Bypass -File .\scripts\github-setup.ps1 -Repo xamcross/tripscrapper
  Prereqs: GitHub CLI (https://cli.github.com/) installed and 'gh auth login' done.
  Optional secrets first (any subset):
      $env:MONGODB_URI="..."; $env:FLY_API_TOKEN="..."
      $env:CLOUDFLARE_API_TOKEN="..."; $env:CLOUDFLARE_ACCOUNT_ID="..."
  PUBLIC by default (the ~4h daily scrape would exhaust a private repo's free
  Actions minutes). Pass -Visibility --private only with a self-hosted runner.
#>
[CmdletBinding()]
param(
  [Parameter(Mandatory=$true)][string]$Repo,
  [ValidateSet('--public','--private')][string]$Visibility = '--public'
)
$ErrorActionPreference = 'Stop'
function Need($c){ if(-not (Get-Command $c -ErrorAction SilentlyContinue)){ throw "$c not found in PATH" } }
Need git; Need gh
gh auth status 2>$null; if ($LASTEXITCODE -ne 0) { throw "Run 'gh auth login' first" }

$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
if (-not (Test-Path ".git")) { git init | Out-Null; git branch -M main }

Write-Host ">> Committing current folder state" -ForegroundColor Cyan
git add -A
git diff --cached --quiet
if ($LASTEXITCODE -ne 0) { git commit -m "TripScrapper MVP" | Out-Null; Write-Host "   committed" } else { Write-Host "   (nothing new to commit)" }
git branch -M main

Write-Host ">> Creating GitHub repo $Repo ($Visibility) and pushing" -ForegroundColor Cyan
gh repo create $Repo $Visibility --source=. --remote=origin --push

function Set-Secret($name){ $v=[Environment]::GetEnvironmentVariable($name); if($v){ gh secret set $name --repo $Repo --body $v; Write-Host "   set $name" -ForegroundColor Green } else { Write-Host "   skipped $name (env not set)" -ForegroundColor Yellow } }
Write-Host ">> Registering Actions secrets (only those you've set)" -ForegroundColor Cyan
Set-Secret 'MONGODB_URI'; Set-Secret 'FLY_API_TOKEN'; Set-Secret 'CLOUDFLARE_API_TOKEN'; Set-Secret 'CLOUDFLARE_ACCOUNT_ID'

Write-Host "`nDone -> https://github.com/$Repo" -ForegroundColor Green
Write-Host "The push triggers CI (first real backend compile) - watch the Actions tab."
