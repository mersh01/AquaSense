package com.aquasense.shared.secrets;

/**
 * Abstraction for external secret storage. Implementations must never persist plaintext secrets in the ERP database.
 */
public interface DeviceSecretStore {

    void revokeSecret(String secretReference);
}