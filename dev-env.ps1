# Load with: . S:\AR\dev-env.ps1

$store = 'S:\AR\dev-secrets.json'

function New-Secret($n) {
    $b = New-Object byte[] $n
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
    [Convert]::ToBase64String($b)
}

if (-not (Test-Path $store)) {
    @{
        JWT_SECRET = (New-Secret 48)
        TEMPLATE_KEY = (New-Secret 32)
        AI_INTERNAL_KEY = (New-Secret 32)
    } | ConvertTo-Json | Set-Content $store
}

$s = Get-Content $store | ConvertFrom-Json

$env:JWT_SECRET      = $s.JWT_SECRET
$env:TEMPLATE_KEY    = $s.TEMPLATE_KEY
$env:AI_INTERNAL_KEY = $s.AI_INTERNAL_KEY

$env:DB_URL = "jdbc:postgresql://localhost:5432/attendance_dev"
$env:DB_USER = "postgres"
$env:DB_PASSWORD = "mohith@26"

$env:ADMIN_EMAIL = "admin@gmail.com"
$env:ADMIN_PASSWORD = "admin@1234"

Write-Host "Environment loaded. AI key length:" $env:AI_INTERNAL_KEY.Length
