# Start the backend JAR with OIDC aimed at the current Wi-Fi LAN IP (matches Keycloak KC_HOSTNAME).
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')

$wifi = Get-NetIPAddress -AddressFamily IPv4 | Where-Object {
  $_.InterfaceAlias -match 'Wi-?Fi' -and $_.IPAddress -notlike '169.254.*'
} | Select-Object -First 1
$ip = if ($wifi) { $wifi.IPAddress } else { 'localhost' }

$env:SPRING_PROFILES_ACTIVE = 'dev,oidc'
$env:AQUASENSE_OIDC_ISSUER_URI = "http://${ip}:8180/realms/aquasense"
$env:AQUASENSE_KEYCLOAK_ADMIN_BASE_URL = "http://${ip}:8180"
$env:AQUASENSE_KEYCLOAK_PROVISIONING_SECRET = 'change-me-provisioning-client-secret'
$env:AQUASENSE_DB_URL = 'jdbc:postgresql://localhost:5432/aquasense'
$env:AQUASENSE_DB_USER = 'aquasense_app'
$env:AQUASENSE_DB_PASSWORD = 'aquasense_dev_password'
$env:AQUASENSE_FLYWAY_USER = 'aquasense'
$env:AQUASENSE_FLYWAY_PASSWORD = 'aquasense_dev_superuser'
$env:AQUASENSE_CORS_ALLOWED_ORIGINS = "http://localhost:3000,http://${ip}:3000,http://${ip}:8080"

$jar = Join-Path (Get-Location) 'target\aquasense-backend-0.1.0-SNAPSHOT.jar'
if (-not (Test-Path $jar)) {
  Write-Error "Build the JAR first: .\mvnw.cmd package -DskipTests"
}

$existing = Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue
if ($existing) {
  $procId = $existing.OwningProcess | Select-Object -First 1
  Write-Host "Stopping existing backend (PID $procId)..."
  Stop-Process -Id $procId -Force
  Start-Sleep -Seconds 2
}

Write-Host "Starting backend (issuer http://${ip}:8180/realms/aquasense)..."
Start-Process -FilePath java -ArgumentList '-jar', $jar -WorkingDirectory (Get-Location)
Write-Host 'Wait for http://localhost:8080/actuator/health -> UP'