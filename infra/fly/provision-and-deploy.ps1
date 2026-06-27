#requires -Version 5
<# provision-and-deploy.ps1 - provision + deploy the backend to fly.io (cheapest config).
   Run in PowerShell from anywhere:
      $env:MONGODB_URI="mongodb+srv://...&maxPoolSize=5&minPoolSize=0&maxIdleTimeMS=60000"
      powershell -ExecutionPolicy Bypass -File .\infra\fly\provision-and-deploy.ps1
   Prereqs: flyctl installed + 'fly auth login'; backend\Dockerfile present. #>
$ErrorActionPreference = 'Stop'
$app = 'tripscrapper-api'
$repoRoot = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)   # infra\fly -> repo root
if (-not (Get-Command fly -ErrorAction SilentlyContinue)) { throw "flyctl not found - https://fly.io/docs/flyctl/install/" }
if (-not $env:MONGODB_URI) { throw "Set `$env:MONGODB_URI first" }
Set-Location $repoRoot
fly status --app $app 2>$null
if ($LASTEXITCODE -ne 0) { Write-Host ">> Creating app $app" -ForegroundColor Cyan; fly apps create $app }
Write-Host ">> Ensuring free shared IPv4 + IPv6 (a dedicated v4 costs ~`$2/mo)" -ForegroundColor Cyan
fly ips allocate-v6 --app $app 2>$null
fly ips allocate-v4 --shared --app $app 2>$null
Write-Host ">> Staging MONGODB_URI secret" -ForegroundColor Cyan
fly secrets set "MONGODB_URI=$env:MONGODB_URI" --app $app --stage
Write-Host ">> Deploying (single machine, scale-to-zero)" -ForegroundColor Cyan
fly deploy --app $app --config infra/fly/fly.toml --dockerfile backend/Dockerfile --ha=false
Write-Host "`nDone. Verify it suspends when idle:  fly status --app $app" -ForegroundColor Green
