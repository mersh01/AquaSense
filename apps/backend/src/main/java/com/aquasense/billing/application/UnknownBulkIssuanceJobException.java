package com.aquasense.billing.application;

import java.util.UUID;

public class UnknownBulkIssuanceJobException extends RuntimeException {

    public UnknownBulkIssuanceJobException(UUID jobId) {
        super("Bulk issuance job not found: " + jobId);
    }
}