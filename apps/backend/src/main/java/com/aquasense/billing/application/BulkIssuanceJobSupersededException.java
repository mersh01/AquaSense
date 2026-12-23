package com.aquasense.billing.application;

import java.util.UUID;

public class BulkIssuanceJobSupersededException extends RuntimeException {

    public BulkIssuanceJobSupersededException(UUID jobId) {
        super("Bulk issuance job " + jobId + " was resumed by another worker");
    }
}