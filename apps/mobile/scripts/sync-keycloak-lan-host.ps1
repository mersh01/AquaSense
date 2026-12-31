# Updates Keycloak KC_HOSTNAME to this PC's current Wi-Fi IPv4 so phone sign-in matches
# "Save server address" on the device. Run after you join a new Wi-Fi (no full APK rebuild).
$ErrorActionPreference = 'Stop'

$addrs = Get-NetIPAddress -AddressFamily IPv4 | Where-Object {
  $_.IPAddress -notlike '127.*' -and
  $_.PrefixOrigin -ne 'WellKnown' -and
  $_.IPAddress -notlike '169.254.*'
}
$wifi = $addrs | Where-Object { $_.InterfaceAlias -match 'Wi-?Fi' } | Select-Object -First 1
$ip = if ($wifi) { $wifi.IPAddress } else {
  ($addrs | Where-Object { $_.InterfaceAlias -notmatch 'vEthernet|Virtual|Tailscale|Bluetooth' } | Select-Object -First 1).IPAddress
}
if (-not $ip) {
  Write-Error 'Could not detect Wi-Fi IPv4. Set AQUASENSE_KEYCLOAK_HOSTNAME manually.'
}

$repoRoot = Resolve-Path (Join-Path $PSScriptRoot '../../..')
Write-Host "Using LAN IP: $ip"
Write-Host "Recreating Keycloak (OIDC URLs will advertise http://${ip}:8180)..."
$env:AQUASENSE_KEYCLOAK_HOSTNAME = $ip
Push-Location $repoRoot
try {
  docker compose up -d keycloak --force-recreate | Write-Host
} finally {
  Pop-Location
}

Write-Host @"

On the phone: Save server address -> $ip

Restart the Spring Boot backend with:
  AQUASENSE_OIDC_ISSUER_URI=http://${ip}:8180/realms/aquasense
  AQUASENSE_KEYCLOAK_ADMIN_BASE_URL=http://${ip}:8180

Update apps/web/.env.local AUTH_KEYCLOAK_ISSUER to the same if you use the web app.

"@