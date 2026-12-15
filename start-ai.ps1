. S:\AR\dev-env.ps1
Set-Location S:\AR\attendance-ai
& S:\AR\attendance-ai\venv\Scripts\python.exe -m uvicorn app.main:app --port 8000
