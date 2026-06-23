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

# Vue(Vite) 개발 서버: HMR 지원. /api, /ask 는 vite.config.js 의 proxy 로 8080 에 전달된다.
# 프론트엔드 개발은 http://localhost:5173 에서 한다(즉시 반영). 프로덕션과 동일한 통합 화면은
# Spring Boot 가 빌드된 SPA 를 서빙하는 http://localhost:8080 에서 확인할 수 있다.
$frontendDir = Join-Path $root "frontend"
$nodeModules = Join-Path $frontendDir "node_modules"
$installStep = if (Test-Path $nodeModules) { "" } else { "npm install; " }
$viteCmd = "Set-Location '$frontendDir'; Write-Host 'Vite (Vue) dev on http://localhost:5173' -ForegroundColor Cyan; $installStep" + "npm run dev"
Start-Process powershell -ArgumentList "-NoExit", "-Command", $viteCmd

Write-Host ""
Write-Host "Three windows launched:" -ForegroundColor Green
Write-Host "  Python (FastAPI)   http://localhost:8000" -ForegroundColor Green
Write-Host "  Spring Boot        http://localhost:8080" -ForegroundColor Green
Write-Host "  Vite (Vue) dev     http://localhost:5173" -ForegroundColor Green
Write-Host ""
Write-Host "Frontend dev (HMR):  http://localhost:5173/  (API is proxied to :8080)" -ForegroundColor Green
Write-Host "Integrated/prod-like: http://localhost:8080/" -ForegroundColor Green
