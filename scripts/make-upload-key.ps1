# Creates the Google Play upload key for LightLock, on your computer (Windows PowerShell).
# The key file never goes into the repository: keep a backup of it somewhere safe, and note its passwords.
#
# Usage:  powershell -ExecutionPolicy Bypass -File scripts\make-upload-key.ps1
#
# It needs `keytool` (part of a JDK). If it is missing:  winget install EclipseAdoptium.Temurin.17.JDK
$ErrorActionPreference = "Stop"
if (-not (Get-Command keytool -ErrorAction SilentlyContinue)) {
    Write-Host "keytool not found. Install a JDK first:  winget install EclipseAdoptium.Temurin.17.JDK" -ForegroundColor Yellow
    exit 1
}
$file = Join-Path (Get-Location) "lightlock-upload.jks"
if (Test-Path $file) { Write-Host "$file already exists, not overwriting." -ForegroundColor Yellow; exit 1 }

Write-Host "keytool will ask for a password (twice) and a few details (name, country...). Pick a long password and keep it."
keytool -genkeypair -v -keystore $file -alias lightlock-upload -keyalg RSA -keysize 4096 -validity 10000 -storetype PKCS12
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$b64 = [Convert]::ToBase64String([IO.File]::ReadAllBytes($file))
Set-Clipboard -Value $b64
Write-Host ""
Write-Host "Done: $file" -ForegroundColor Green
Write-Host "The key, in text form, is now in your clipboard. In GitHub: repository > Settings > Secrets and variables > Actions > New repository secret:"
Write-Host "  LIGHTLOCK_KEYSTORE_BASE64    = paste the clipboard"
Write-Host "  LIGHTLOCK_KEYSTORE_PASSWORD  = the password you typed"
Write-Host "  LIGHTLOCK_KEY_PASSWORD       = the same password"
Write-Host "  LIGHTLOCK_KEY_ALIAS          = lightlock-upload"
Write-Host "Then back up $file (it must never be committed), and keep the clipboard private."
