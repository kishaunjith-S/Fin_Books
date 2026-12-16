# Stores the finbooks_app database password in backend/.env without echoing it.
# Usage (from anywhere):
#   powershell -ExecutionPolicy Bypass -File docs\setup\set-db-password.ps1

$backend = Join-Path $PSScriptRoot '..\..\backend'
$envFile = Join-Path $backend '.env'
$example = Join-Path $backend '.env.example'

if (-not (Test-Path $envFile)) {
    Copy-Item $example $envFile
}

$secure = Read-Host 'Password for finbooks_app' -AsSecureString
$bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try {
    $plain = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
}

if ([string]::IsNullOrEmpty($plain)) {
    Write-Host 'No password entered; .env was not changed.'
    exit 1
}

# .env is read as a Java properties file, where a backslash is an escape character.
$escaped = $plain.Replace('\', '\\')

$lines = [IO.File]::ReadAllLines($envFile)
$found = $false
for ($i = 0; $i -lt $lines.Length; $i++) {
    if ($lines[$i] -match '^\s*DB_PASSWORD\s*=') {
        $lines[$i] = "DB_PASSWORD=$escaped"
        $found = $true
    }
}
if (-not $found) {
    $lines += "DB_PASSWORD=$escaped"
}

[IO.File]::WriteAllLines((Resolve-Path $envFile), $lines, (New-Object Text.UTF8Encoding($false)))
Write-Host "Saved DB_PASSWORD to $((Resolve-Path $envFile).Path)"
