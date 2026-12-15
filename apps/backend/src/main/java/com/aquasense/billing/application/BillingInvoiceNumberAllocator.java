package com.aquasense.billing.application;

import com.aquasense.billing.infrastructure.BillingInvoiceSequenceEntity;
import com.aquasense.billing.infrastructure.BillingInvoiceSequenceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class BillingInvoiceNumberAllocator {

    private final BillingInvoiceSequenceRepository sequenceRepository;

    public BillingInvoiceNumberAllocator(BillingInvoiceSequenceRepository sequenceRepository) {
        this.sequenceRepository = sequenceRepository;
    }

    @Transactional
    public String allocateInvoiceNumber(UUID tenantId) {
        BillingInvoiceSequenceEntity sequence = sequenceRepository
                .findByTenantIdForUpdate(tenantId)
                .orElseGet(() -> {
                    BillingInvoiceSequenceEntity created = new BillingInvoiceSequenceEntity();
                    created.setTenantId(tenantId);
                    created.setNextValue(1);
                    return sequenceRepository.save(created);
                });
        long assigned = sequence.getNextValue();
        sequence.setNextValue(assigned + 1);
        sequenceRepository.save(sequence);
        return "INV-" + String.format("%08d", assigned);
    }
}