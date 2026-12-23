package com.aquasense.device.infrastructure;

import com.aquasense.shared.secrets.DeviceSecretStore;

/**
 * Production placeholder until a Vault or cloud secret manager adapter is wired (KI-08).
 * Startup allows this bean; revoke remains explicit failure instead of a silent log line.
 */
public class ProductionDeviceSecretStore implements DeviceSecretStore {

    @Override
    public void revokeSecret(String secretReference) {
        throw new UnsupportedOperationException(
                "Device secret revocation is not configured. Integrate a production DeviceSecretStore"
                        + " (Vault or cloud secret manager). reference="
                        + secretReference);
    }
}