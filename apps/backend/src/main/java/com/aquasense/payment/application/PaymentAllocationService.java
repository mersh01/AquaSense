package com.aquasense.payment.application;

import com.aquasense.billing.api.BillingInvoicePaymentApi;
import com.aquasense.payment.infrastructure.PaymentAllocationEntity;
import com.aquasense.payment.infrastructure.PaymentAllocationRepository;
import com.aquasense.payment.infrastructure.PaymentTransactionEntity;
import com.aquasense.payment.infrastructure.PaymentTransactionRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class PaymentAllocationService {

    private final PaymentTransactionRepository paymentTransactionRepository;
    private final PaymentAllocationRepository paymentAllocationRepository;
    private final BillingInvoicePaymentApi billingInvoicePaymentApi;
    private final ManualPaymentRecordingService manualPaymentRecordingService;

    public PaymentAllocationService(
            PaymentTransactionRepository paymentTransactionRepository,
            PaymentAllocationRepository paymentAllocationRepository,
            BillingInvoicePaymentApi billingInvoicePaymentApi,
            ManualPaymentRecordingService manualPaymentRecordingService) {
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.paymentAllocationRepository = paymentAllocationRepository;
        this.billingInvoicePaymentApi = billingInvoicePaymentApi;
        this.manualPaymentRecordingService = manualPaymentRecordingService;
    }

    @Transactional
    public ManualPaymentRecordingService.RecordedPayment allocateUnapplied(
            UUID paymentId, UUID invoiceId, BigDecimal allocatedAmount) {
        UUID tenantId = TenantContext.requireTenantId();
        if (allocatedAmount == null || allocatedAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("allocatedAmount must be positive");
        }

        PaymentTransactionEntity payment = paymentTransactionRepository
                .findByTenantIdAndId(tenantId, paymentId)
                .orElseThrow(() -> new UnknownPaymentTransactionException(paymentId));
        if (!PaymentTransactionEntity.STATUS_VERIFIED.equals(payment.getStatus())) {
            throw new IllegalArgumentException("Only verified payments accept allocations");
        }

        ManualPaymentRecordingService.RecordedPayment current =
                manualPaymentRecordingService.get(paymentId);
        if (allocatedAmount.compareTo(current.unappliedAmount()) > 0) {
            throw new PaymentUnappliedBalanceException(paymentId, current.unappliedAmount());
        }

        BillingInvoicePaymentApi.InvoicePaymentView invoice = billingInvoicePaymentApi.requireAllocatableInvoice(
                tenantId, invoiceId);
        if (!payment.getCustomerId().equals(invoice.customerId())) {
            throw InvalidPaymentAllocationException.customerMismatch();
        }
        if (!payment.getCurrencyCode().equalsIgnoreCase(invoice.currencyCode())) {
            throw InvalidPaymentAllocationException.currencyMismatch();
        }

        billingInvoicePaymentApi.applyPaymentAllocation(tenantId, invoiceId, allocatedAmount);

        PaymentAllocationEntity row = new PaymentAllocationEntity();
        row.setTenantId(tenantId);
        row.setPaymentTransactionId(paymentId);
        row.setInvoiceId(invoiceId);
        row.setAllocatedAmount(allocatedAmount);
        paymentAllocationRepository.save(row);

        return manualPaymentRecordingService.get(paymentId);
    }
}