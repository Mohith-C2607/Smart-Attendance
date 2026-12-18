. "$PSScriptRoot\dev-env.ps1"
Set-Location "$PSScriptRoot\attendance-ai"
$py = "$PSScriptRoot\attendance-ai\venv\Scripts\python.exe"
if (-not (Test-Path $py)) {
  Write-Host "Creating the Python 3.11 environment (first time only, takes a few minutes)..."
  py -3.11 -m venv venv
  & $py -m pip install --upgrade pip
  & $py -m pip install -r requirements.txt
}
& $py -m uvicorn app.main:app --port 8000
