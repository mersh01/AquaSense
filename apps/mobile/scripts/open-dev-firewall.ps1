# Run this script in an elevated (Administrator) PowerShell so phones on the same Wi‑Fi can reach the API and Keycloak.
$ErrorActionPreference = 'Stop'

$rules = @(
  @{ Name = 'AquaSense Dev API TCP 8080'; Port = 8080 },
  @{ Name = 'AquaSense Dev Keycloak TCP 8180'; Port = 8180 },
  @{ Name = 'AquaSense Dev Web TCP 3000'; Port = 3000 }
)

foreach ($r in $rules) {
  $existing = Get-NetFirewallRule -DisplayName $r.Name -ErrorAction SilentlyContinue
  if ($existing) {
    Write-Host "Already present: $($r.Name)"
    continue
  }
  New-NetFirewallRule -DisplayName $r.Name -Direction Inbound -Action Allow -Protocol TCP -LocalPort $r.Port -Profile Any | Out-Null
  Write-Host "Added: $($r.Name)"
}

Write-Host ''
Write-Host 'Also set your Wi-Fi network to Private (not Public) in Windows Settings if connections still fail.'
Write-Host 'On the phone, open http://<PC-IP>:8080/actuator/health — expect {"status":"UP"}.'