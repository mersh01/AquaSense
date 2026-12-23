package com.aquasense.billing.application;

import java.util.UUID;

public class BulkIssuanceJobNotResumableException extends RuntimeException {

    public BulkIssuanceJobNotResumableException(UUID jobId) {
        super("Bulk issuance job is not resumable: " + jobId);
    }
}