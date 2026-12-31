# Builds a signed release APK with LAN API/Keycloak URLs for physical devices.
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')

$addrs = Get-NetIPAddress -AddressFamily IPv4 | Where-Object {
  $_.IPAddress -notlike '127.*' -and
  $_.PrefixOrigin -ne 'WellKnown' -and
  $_.IPAddress -notlike '169.254.*'
}
# Phone hotspot: PC joins the phone network (Wi‑Fi DHCP, e.g. 10.x).
$wifi = $addrs | Where-Object { $_.InterfaceAlias -match 'Wi-?Fi' } | Select-Object -First 1
# PC mobile hotspot: phone joins the PC (often 192.168.137.1 on "Mobile Hotspot" / similar).
$pcHotspot = $addrs | Where-Object {
  $_.InterfaceAlias -match 'Hotspot|Mobile Hotspot|Local Area Connection' -or $_.IPAddress -like '192.168.137.*'
} | Select-Object -First 1
$ip = if ($wifi) { $wifi.IPAddress } elseif ($pcHotspot) { $pcHotspot.IPAddress } else {
  ($addrs | Where-Object { $_.InterfaceAlias -notmatch 'vEthernet|Virtual|Tailscale|Bluetooth' } | Select-Object -First 1).IPAddress
}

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

$repoRoot = Resolve-Path (Join-Path $PSScriptRoot '../../..')
Write-Host "Recreating Keycloak with KC_HOSTNAME=$ip (phone must reach ports 8080 + 8180 on this PC)..."
$env:AQUASENSE_KEYCLOAK_HOSTNAME = $ip
Push-Location $repoRoot
$prevErr = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
try {
  docker compose up -d keycloak --force-recreate | Write-Host
  $deadline = (Get-Date).AddMinutes(2)
  do {
    Start-Sleep -Seconds 3
    $healthy = docker inspect aquasense-keycloak --format '{{.State.Health.Status}}' 2>$null
  } while ($healthy -ne 'healthy' -and (Get-Date) -lt $deadline)
  if ($healthy -ne 'healthy') { Write-Warning 'Keycloak not healthy yet; sign-in may fail until it is.' }
  $issuer = (Invoke-RestMethod -Uri "http://${ip}:8180/realms/aquasense/.well-known/openid-configuration" -ErrorAction SilentlyContinue).issuer
  Write-Host "OIDC issuer advertised: $issuer"
} finally {
  $ErrorActionPreference = $prevErr
  Pop-Location
}

Write-Host 'Enabling customer self-registration on all tenants (local dev)...'
$sql = @'
UPDATE tenant_settings
SET setting_value = setting_value || jsonb_build_object('customerSelfRegistrationEnabled', true)
WHERE setting_key = 'general'
  AND COALESCE((setting_value ->> 'customerSelfRegistrationEnabled')::boolean, false) = false;
'@
docker exec aquasense-postgres psql -U aquasense -d aquasense -c $sql | Write-Host

$firewallScript = Join-Path $PSScriptRoot 'open-dev-firewall.ps1'
Write-Host @"

Backend must listen on all interfaces and match this issuer, e.g. in repo root .env or your shell:
  AQUASENSE_OIDC_ISSUER_URI=http://${ip}:8180/realms/aquasense
  AQUASENSE_KEYCLOAK_ADMIN_BASE_URL=http://${ip}:8180
  AQUASENSE_KEYCLOAK_PROVISIONING_SECRET=change-me-provisioning-client-secret
  AQUASENSE_CORS_ALLOWED_ORIGINS=http://localhost:3000,http://${ip}:3000
  SPRING_PROFILES_ACTIVE=dev
Restart the Spring Boot app after changing.

Phones on the same Wi-Fi must reach this PC. Run as Administrator:
  $firewallScript
Or set Wi-Fi network profile to Private in Windows Settings.

"@

flutter pub get
flutter build apk --dart-define-from-file=config/local.env.json
Write-Host 'APK: build/app/outputs/flutter-apk/app-release.apk'