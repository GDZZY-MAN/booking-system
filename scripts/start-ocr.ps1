param([string]$Python = '', [ValidateRange(1024,65535)][int]$Port = 8091, [string]$CacheDirectory = '')
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($Python)) {
    $Python = @((Join-Path $projectRoot '.local\ocr-env\Scripts\python.exe'), (Join-Path $projectRoot '.local\python311\python.exe')) | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
    if (-not $Python) { $Python = 'python' }
}
if ([string]::IsNullOrWhiteSpace($CacheDirectory)) { $CacheDirectory = Join-Path $env:TEMP 'youyue-ocr-models' }
if ($CacheDirectory -match '[^\x00-\x7f]') { throw 'Paddle on Windows requires an ASCII model cache path. Use -CacheDirectory with an English path.' }
$env:PADDLE_PDX_CACHE_HOME = $CacheDirectory
$env:PADDLE_PDX_DISABLE_MODEL_SOURCE_CHECK = 'True'
$env:PADDLE_PDX_MODEL_SOURCE = 'bos'
$env:PYTHONIOENCODING = 'utf-8'
if (Test-Path -LiteralPath $Python) { $Python = (Resolve-Path -LiteralPath $Python).Path }
Push-Location (Join-Path $projectRoot 'ocr')
try {
    Write-Host "Local OCR: http://127.0.0.1:$Port (first run prepares model weights)"
    & $Python -m uvicorn app:app --host 127.0.0.1 --port $Port --workers 1 --limit-concurrency 4 --no-access-log
    exit $LASTEXITCODE
} finally { Pop-Location }
