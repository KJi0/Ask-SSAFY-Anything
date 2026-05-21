$ErrorActionPreference = "Stop"
$root = $PSScriptRoot

Write-Host "=== One-time dev environment setup ===" -ForegroundColor Cyan
Write-Host ""

# --- 1. Maven Wrapper (mvnw) ---
$mvnwPath = Join-Path $root "mvnw.cmd"
if (-not (Test-Path $mvnwPath)) {
    if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
        Write-Host "Maven not found on PATH. Install Maven first, then re-run." -ForegroundColor Red
        exit 1
    }
    Write-Host "[1/2] Generating Maven Wrapper..." -ForegroundColor Cyan
    Push-Location $root
    try {
        mvn -N wrapper:wrapper -Dmaven=3.9.9
    } finally {
        Pop-Location
    }
} else {
    Write-Host "[1/2] mvnw.cmd already exists, skipping." -ForegroundColor Green
}

# --- Python venv ---
$serversDir = Join-Path $root "chatbot_mvp\servers"
$venvActivate = Join-Path $serversDir "ssafybot\Scripts\Activate.ps1"
if (-not (Test-Path $venvActivate)) {
    Write-Host "[2/2] Creating Python venv and installing requirements..." -ForegroundColor Cyan
    Push-Location $serversDir
    try {
        python -m venv ssafybot
        if ($LASTEXITCODE -ne 0) { throw "Failed to create venv" }
        & $venvActivate
        python -m pip install --upgrade pip
        pip install -r requirements.txt
    } finally {
        Pop-Location
    }
} else {
    Write-Host "[2/2] Python venv already exists, skipping." -ForegroundColor Green
}

Write-Host ""
Write-Host "=== Setup complete ===" -ForegroundColor Green
Write-Host "Next: ensure .env has GEMINI_API_KEY, then run .\start-dev.ps1" -ForegroundColor Yellow
