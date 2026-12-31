package com.aquasense.billing.application;

import com.aquasense.billing.infrastructure.BillingPeriodEntity;
import com.aquasense.billing.infrastructure.InvoiceRepository;
import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class BillingIssuanceExceptionReportService {

    public static final String CODE_MISSING_INVOICE = "MISSING_INVOICE";
    public static final String CODE_NO_ACTIVE_METER = "NO_ACTIVE_METER";

    private final BillingPeriodManagementService billingPeriodManagementService;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;
    private final DeviceQueryApi deviceQueryApi;
    private final InvoiceRepository invoiceRepository;

    public BillingIssuanceExceptionReportService(
            BillingPeriodManagementService billingPeriodManagementService,
            ServiceConnectionQueryApi serviceConnectionQueryApi,
            DeviceQueryApi deviceQueryApi,
            InvoiceRepository invoiceRepository) {
        this.billingPeriodManagementService = billingPeriodManagementService;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
        this.deviceQueryApi = deviceQueryApi;
        this.invoiceRepository = invoiceRepository;
    }

    @Transactional(readOnly = true)
    public IssuanceExceptionReport report(UUID billingPeriodId, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        BillingPeriodEntity period = billingPeriodManagementService.get(billingPeriodId);
        if (!BillingPeriodManagementService.STATUS_OPEN.equals(period.getStatus())) {
            throw new BillingPeriodNotOpenForInvoiceException(billingPeriodId);
        }

        Set<UUID> invoicedConnections =
                invoiceRepository.findServiceConnectionIdsByTenantIdAndBillingPeriodId(tenantId, billingPeriodId);
        Page<ServiceConnectionQueryApi.ServiceConnectionRef> connections = serviceConnectionQueryApi.listConnections(
                tenantId, pageable, ServiceConnectionQueryApi.STATUS_ACTIVE);

        List<IssuanceException> exceptions = new ArrayList<>();
        for (ServiceConnectionQueryApi.ServiceConnectionRef connection : connections.getContent()) {
            if (invoicedConnections.contains(connection.id())) {
                continue;
            }
            List<String> codes = new ArrayList<>();
            codes.add(CODE_MISSING_INVOICE);
            if (deviceQueryApi
                    .findActiveDeviceForServiceConnection(tenantId, connection.id())
                    .isEmpty()) {
                codes.add(CODE_NO_ACTIVE_METER);
            }
            exceptions.add(new IssuanceException(
                    connection.id(),
                    connection.customerId(),
                    connection.customerAccountId(),
                    connection.organizationUnitId(),
                    connection.status(),
                    codes,
                    null));
        }
        var numbers = serviceConnectionQueryApi.connectionNumbers(
                tenantId, exceptions.stream().map(IssuanceException::serviceConnectionId).toList());
        exceptions.replaceAll(row -> new IssuanceException(
                row.serviceConnectionId(),
                row.customerId(),
                row.customerAccountId(),
                row.organizationUnitId(),
                row.connectionStatus(),
                row.exceptionCodes(),
                numbers.get(row.serviceConnectionId())));

        return new IssuanceExceptionReport(
                billingPeriodId,
                period.getName(),
                connections.getNumber(),
                connections.getSize(),
                connections.getTotalElements(),
                connections.getTotalPages(),
                exceptions);
    }

    public record IssuanceException(
            UUID serviceConnectionId,
            UUID customerId,
            UUID customerAccountId,
            UUID organizationUnitId,
            String connectionStatus,
            List<String> exceptionCodes,
            String connectionNumber) {}

    public record IssuanceExceptionReport(
            UUID billingPeriodId,
            String billingPeriodName,
            int page,
            int size,
            long scannedConnections,
            int totalPages,
            List<IssuanceException> exceptions) {}
}