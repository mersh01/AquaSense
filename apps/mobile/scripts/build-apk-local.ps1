# Builds a signed release APK with LAN API/Keycloak URLs for physical devices.
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')

$ip = (
  Get-NetIPAddress -AddressFamily IPv4 |
    Where-Object {
      $_.IPAddress -notlike '127.*' -and $_.PrefixOrigin -ne 'WellKnown'
    } |
    Select-Object -First 1
).IPAddress

if (-not $ip) {
  Write-Error 'Could not detect a LAN IPv4 address. Edit config/local.env.json manually.'
}

$configPath = Join-Path (Get-Location) 'config/local.env.json'
$examplePath = Join-Path (Get-Location) 'config/local.env.example.json'

if (-not (Test-Path $configPath)) {
  Copy-Item $examplePath $configPath
}

$json = Get-Content $configPath -Raw | ConvertFrom-Json
$json.AQUASENSE_API = "http://${ip}:8080"
$json.AQUASENSE_ISSUER = "http://${ip}:8180/realms/aquasense"
$json.AQUASENSE_ALLOW_HTTP = 'true'
$json | ConvertTo-Json | Set-Content $configPath -Encoding utf8

Write-Host "Using API $($json.AQUASENSE_API) and issuer $($json.AQUASENSE_ISSUER)"

flutter pub get
flutter build apk --dart-define-from-file=config/local.env.json
Write-Host 'APK: build/app/outputs/flutter-apk/app-release.apk'