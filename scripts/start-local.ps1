<#
.SYNOPSIS
  Boots the Horizon local stack and opens http://localhost:3000.

.DESCRIPTION
  1. Starts Docker Desktop if it is not running.
  2. docker compose up --build -d (Postgres, backend, AI service, WireMock).
  3. Waits for the backend health check.
  4. Runs the Next.js dev server in this window and opens the browser.

  Close this window (or Ctrl+C) to stop the frontend. The Docker services keep
  running; stop them with `docker compose down` (add -v only to wipe the local DB).

  Run from anywhere:  powershell -File scripts\start-local.ps1
  (needs an execution policy that allows local scripts, e.g. RemoteSigned)
  Or double-click "Start Horizon.exe" in the repo root (built by scripts\launcher\build.cmd).
#>
param(
  # Skip rebuilding the backend and AI service images (faster when nothing changed)
  [switch]$NoBuild
)

$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $PSScriptRoot
$FrontendUrl = "http://localhost:3000"
$HealthUrl = "http://localhost:8080/api/v1/health"

function Step([string]$Message) {
  Write-Host ""
  Write-Host "==> $Message" -ForegroundColor Cyan
}

function Test-Port([int]$Port) {
  $client = New-Object Net.Sockets.TcpClient
  try { return $client.ConnectAsync("localhost", $Port).Wait(500) }
  catch { return $false }
  finally { $client.Dispose() }
}

function Test-BackendHealthy {
  try {
    $response = Invoke-WebRequest -Uri $HealthUrl -UseBasicParsing -TimeoutSec 3
    return $response.StatusCode -eq 200
  }
  catch { return $false }
}

function Test-DockerRunning {
  # Windows PowerShell turns redirected native stderr into errors; don't let them stop us
  $ErrorActionPreference = "Continue"
  & docker info *> $null
  return $LASTEXITCODE -eq 0
}

function Wait-Until([scriptblock]$Condition, [int]$TimeoutSeconds, [string]$What) {
  $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
  while (-not (& $Condition)) {
    if ((Get-Date) -gt $deadline) {
      throw "Timed out after $TimeoutSeconds s waiting for $What."
    }
    Write-Host "." -NoNewline
    Start-Sleep -Seconds 2
  }
  Write-Host " ready" -ForegroundColor Green
}

function Start-DockerDesktop {
  $candidates = @(
    "$env:LOCALAPPDATA\Programs\DockerDesktop\Docker Desktop.exe",
    "$env:ProgramFiles\Docker\Docker\Docker Desktop.exe"
  )
  $exe = $candidates | Where-Object { Test-Path $_ } | Select-Object -First 1
  if (-not $exe) {
    throw "Docker is not running and Docker Desktop was not found. Start it yourself, then run this again."
  }
  Start-Process -FilePath $exe
}

try {
  Set-Location $Root
  $Host.UI.RawUI.WindowTitle = "Horizon (local)"
  Write-Host "Horizon local stack  |  practice mode, no real money" -ForegroundColor Yellow

  Step "Checking prerequisites"
  foreach ($tool in "docker", "node", "npm.cmd") {
    if (-not (Get-Command $tool -ErrorAction SilentlyContinue)) {
      throw "'$tool' is not on PATH. See docs/setup for the dev machine setup."
    }
  }
  # Only checks that the file exists. Never read or print .env (CLAUDE.md).
  if (-not (Test-Path (Join-Path $Root ".env"))) {
    throw ".env is missing. Copy .env.example to .env and set JWT_SIGNING_KEY (the backend will not start without it)."
  }

  Step "Docker"
  if (Test-DockerRunning) {
    Write-Host "Docker is running."
  }
  else {
    Write-Host "Starting Docker Desktop" -NoNewline
    Start-DockerDesktop
    Wait-Until { Test-DockerRunning } 180 "Docker Desktop"
  }

  Step "Starting services (db, backend, ai-service, wiremock)"
  $composeArgs = @("compose", "up", "-d")
  if (-not $NoBuild) { $composeArgs += "--build" }
  & docker @composeArgs
  if ($LASTEXITCODE -ne 0) { throw "docker compose up failed (exit $LASTEXITCODE)." }

  Write-Host "Waiting for the backend" -NoNewline
  try {
    Wait-Until { Test-BackendHealthy } 180 "the backend at $HealthUrl"
  }
  catch {
    Write-Host ""
    Write-Host "Last backend log lines:" -ForegroundColor Yellow
    & docker compose logs --tail 30 backend
    throw
  }

  Step "Frontend"
  if (Test-Port 3000) {
    Write-Host "Something is already serving port 3000; using it."
    Start-Process $FrontendUrl
    Write-Host ""
    Write-Host "Horizon is up at $FrontendUrl" -ForegroundColor Green
    Read-Host "Press Enter to close this window"
    exit 0
  }

  Set-Location (Join-Path $Root "frontend")
  if (-not (Test-Path "node_modules")) {
    Write-Host "First run: installing frontend dependencies (npm ci)"
    & npm.cmd ci
    if ($LASTEXITCODE -ne 0) { throw "npm ci failed (exit $LASTEXITCODE)." }
  }

  # Opens the browser from a hidden helper once the dev server answers
  $openWhenReady = "for (`$i = 0; `$i -lt 90; `$i++) { " +
    "`$c = New-Object Net.Sockets.TcpClient; " +
    "try { if (`$c.ConnectAsync('localhost', 3000).Wait(500)) { Start-Process '$FrontendUrl'; break } } catch {} " +
    "finally { `$c.Dispose() }; Start-Sleep -Seconds 1 }"
  Start-Process powershell.exe -WindowStyle Hidden -ArgumentList "-NoProfile", "-Command", $openWhenReady

  Write-Host "Starting the dev server. The browser opens at $FrontendUrl when it is ready."
  Write-Host "Close this window or press Ctrl+C to stop the frontend." -ForegroundColor Yellow
  Write-Host "Docker services keep running: stop them with 'docker compose down'."
  Write-Host ""
  & npm.cmd run dev
}
catch {
  Write-Host ""
  Write-Host "ERROR: $($_.Exception.Message)" -ForegroundColor Red
  Read-Host "Press Enter to close this window"
  exit 1
}
