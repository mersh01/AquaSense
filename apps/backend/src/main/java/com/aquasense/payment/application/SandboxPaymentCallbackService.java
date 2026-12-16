package com.aquasense.payment.application;

import com.aquasense.payment.infrastructure.PaymentTransactionEntity;
import com.aquasense.payment.infrastructure.PaymentTransactionRepository;
import com.aquasense.platform.api.TenantSettingsQueryApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class SandboxPaymentCallbackService {

    private final TenantSettingsQueryApi tenantSettingsQueryApi;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final ManualPaymentRecordingService manualPaymentRecordingService;

    public SandboxPaymentCallbackService(
            TenantSettingsQueryApi tenantSettingsQueryApi,
            PaymentTransactionRepository paymentTransactionRepository,
            ManualPaymentRecordingService manualPaymentRecordingService) {
        this.tenantSettingsQueryApi = tenantSettingsQueryApi;
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.manualPaymentRecordingService = manualPaymentRecordingService;
    }

    public void ensureEnabled(UUID tenantId) {
        if (tenantSettingsQueryApi.resolvePaymentSandboxCallbackSecret(tenantId).isBlank()) {
            throw new PaymentSandboxCallbackDisabledException();
        }
    }

    @Transactional
    public CallbackResult process(SandboxCallbackCommand command) {
        UUID tenantId = TenantContext.requireTenantId();
        ensureEnabled(tenantId);

        var existing = paymentTransactionRepository.findByTenantIdAndProviderAndProviderReference(
                tenantId, PaymentTransactionEntity.PROVIDER_SANDBOX, command.providerReference());
        if (existing.isPresent()) {
            return new CallbackResult(
                    false,
                    manualPaymentRecordingService.get(existing.get().getId()));
        }

        List<ManualPaymentRecordingService.AllocationCommand> allocations = command.allocations().stream()
                .map(row -> new ManualPaymentRecordingService.AllocationCommand(
                        row.invoiceId(), row.allocatedAmount()))
                .toList();

        ManualPaymentRecordingService.RecordedPayment recorded = manualPaymentRecordingService.recordManualPayment(
                new ManualPaymentRecordingService.RecordManualPaymentCommand(
                        command.customerId(),
                        command.amount(),
                        command.currencyCode(),
                        command.providerReference(),
                        command.providerTransactionId(),
                        command.receivedAt() != null ? command.receivedAt() : Instant.now(),
                        allocations,
                        PaymentTransactionEntity.PROVIDER_SANDBOX));
        return new CallbackResult(true, recorded);
    }

    public record AllocationCommand(UUID invoiceId, java.math.BigDecimal allocatedAmount) {}

    public record SandboxCallbackCommand(
            UUID customerId,
            java.math.BigDecimal amount,
            String currencyCode,
            String providerReference,
            String providerTransactionId,
            Instant receivedAt,
            List<AllocationCommand> allocations) {}

    public record CallbackResult(
            boolean created, ManualPaymentRecordingService.RecordedPayment recorded) {}
}