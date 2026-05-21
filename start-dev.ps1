$ErrorActionPreference = "Stop"
$root = $PSScriptRoot

$envFile = Join-Path $root ".env"
if (-not (Test-Path $envFile)) {
    Write-Host ".env not found at $envFile" -ForegroundColor Red
    Write-Host "Create .env with: GEMINI_API_KEY=your-key" -ForegroundColor Yellow
    exit 1
}

Get-Content $envFile | ForEach-Object {
    if ($_ -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*?)\s*$') {
        $name = $matches[1]
        $value = $matches[2] -replace '^["'']|["'']$', ''
        Set-Item -Path "env:$name" -Value $value
    }
}

if (-not $env:GEMINI_API_KEY) {
    Write-Host "GEMINI_API_KEY missing from .env" -ForegroundColor Red
    exit 1
}

$serversDir = Join-Path $root "chatbot_mvp\servers"
$venvActivate = Join-Path $serversDir "ssafybot\Scripts\Activate.ps1"
$mvnw = Join-Path $root "mvnw.cmd"

if (-not (Test-Path $venvActivate)) {
    Write-Host "Python venv not found. Run .\setup.ps1 first." -ForegroundColor Red
    exit 1
}
if (-not (Test-Path $mvnw)) {
    Write-Host "mvnw.cmd not found. Run .\setup.ps1 first." -ForegroundColor Red
    exit 1
}

$pythonCmd = "Set-Location '$serversDir'; & '$venvActivate'; Write-Host 'Python FastAPI on http://localhost:8000' -ForegroundColor Cyan; python main.py"
Start-Process powershell -ArgumentList "-NoExit", "-Command", $pythonCmd

$springCmd = "Set-Location '$root'; Write-Host 'Spring Boot on http://localhost:8080' -ForegroundColor Cyan; .\mvnw.cmd spring-boot:run"
Start-Process powershell -ArgumentList "-NoExit", "-Command", $springCmd

Write-Host ""
Write-Host "Two windows launched:" -ForegroundColor Green
Write-Host "  Python (FastAPI)   http://localhost:8000" -ForegroundColor Green
Write-Host "  Spring Boot         http://localhost:8080" -ForegroundColor Green
Write-Host ""
Write-Host "Open the app at: http://localhost:8080/" -ForegroundColor Green
