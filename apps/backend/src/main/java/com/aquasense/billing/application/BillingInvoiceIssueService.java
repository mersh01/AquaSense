package com.aquasense.billing.application;

import com.aquasense.billing.api.UnknownTariffPlanException;
import com.aquasense.billing.infrastructure.BillingPeriodEntity;
import com.aquasense.billing.infrastructure.InvoiceEntity;
import com.aquasense.billing.infrastructure.InvoiceItemEntity;
import com.aquasense.billing.infrastructure.InvoiceItemRepository;
import com.aquasense.billing.infrastructure.InvoiceRepository;
import com.aquasense.billing.infrastructure.TariffPlanEntity;
import com.aquasense.billing.infrastructure.TariffPlanRepository;
import com.aquasense.customer.api.CustomerQueryApi;
import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.device.api.UnknownServiceConnectionException;
import com.aquasense.platform.api.TenantQueryApi;
import com.aquasense.shared.events.InvoiceIssuedForLedgerEvent;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class BillingInvoiceIssueService {

    public static final String STATUS_ISSUED = "ISSUED";

    private final BillingPeriodManagementService billingPeriodManagementService;
    private final BillingChargeCalculationService chargeCalculationService;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;
    private final CustomerQueryApi customerQueryApi;
    private final TariffPlanRepository tariffPlanRepository;
    private final TenantQueryApi tenantQueryApi;
    private final BillingInvoiceNumberAllocator invoiceNumberAllocator;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final ApplicationEventPublisher eventPublisher;

    public BillingInvoiceIssueService(
            BillingPeriodManagementService billingPeriodManagementService,
            BillingChargeCalculationService chargeCalculationService,
            ServiceConnectionQueryApi serviceConnectionQueryApi,
            CustomerQueryApi customerQueryApi,
            TariffPlanRepository tariffPlanRepository,
            TenantQueryApi tenantQueryApi,
            BillingInvoiceNumberAllocator invoiceNumberAllocator,
            InvoiceRepository invoiceRepository,
            InvoiceItemRepository invoiceItemRepository,
            ApplicationEventPublisher eventPublisher) {
        this.billingPeriodManagementService = billingPeriodManagementService;
        this.chargeCalculationService = chargeCalculationService;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
        this.customerQueryApi = customerQueryApi;
        this.tariffPlanRepository = tariffPlanRepository;
        this.tenantQueryApi = tenantQueryApi;
        this.invoiceNumberAllocator = invoiceNumberAllocator;
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public IssuedInvoice issue(
            UUID tariffPlanId,
            UUID billingPeriodId,
            UUID serviceConnectionId,
            LocalDate issueDate,
            LocalDate dueDate,
            UUID replacesInvoiceId) {
        UUID tenantId = TenantContext.requireTenantId();
        BillingPeriodEntity period = billingPeriodManagementService.get(billingPeriodId);
        if (!BillingPeriodManagementService.STATUS_OPEN.equals(period.getStatus())) {
            throw new BillingPeriodNotOpenForInvoiceException(billingPeriodId);
        }
        if (invoiceRepository.existsByTenantIdAndBillingPeriodIdAndServiceConnectionIdAndStatus(
                tenantId, billingPeriodId, serviceConnectionId, STATUS_ISSUED)) {
            throw new DuplicateInvoiceForPeriodException(billingPeriodId, serviceConnectionId);
        }
        var connection = serviceConnectionQueryApi
                .findConnection(tenantId, serviceConnectionId)
                .orElseThrow(() -> new UnknownServiceConnectionException(serviceConnectionId));
        assertTariffCustomerClassMatchesAccount(tenantId, tariffPlanId, connection.customerAccountId());

        ZoneId zone = ZoneId.of(tenantQueryApi.getTimezone(tenantId));
        LocalDate resolvedIssueDate = issueDate != null ? issueDate : LocalDate.now(zone);
        LocalDate resolvedDueDate = dueDate != null ? dueDate : resolvedIssueDate.plusDays(30);
        if (resolvedDueDate.isBefore(resolvedIssueDate)) {
            throw new IllegalArgumentException("dueDate must not be before issueDate");
        }
        if (replacesInvoiceId != null) {
            validateRebillReference(
                    tenantId, replacesInvoiceId, billingPeriodId, serviceConnectionId);
        }

        BillingChargeCalculationService.ChargePreview charge =
                chargeCalculationService.calculate(tariffPlanId, billingPeriodId, null, serviceConnectionId);
        String currency = tenantQueryApi.getCurrencyCode(tenantId);
        String invoiceNumber = invoiceNumberAllocator.allocateInvoiceNumber(tenantId);

        InvoiceEntity invoice = new InvoiceEntity();
        invoice.setTenantId(tenantId);
        invoice.setCustomerId(connection.customerId());
        invoice.setCustomerAccountId(connection.customerAccountId());
        invoice.setServiceConnectionId(serviceConnectionId);
        invoice.setBillingPeriodId(billingPeriodId);
        invoice.setDeviceId(charge.deviceId());
        invoice.setTariffPlanId(tariffPlanId);
        invoice.setReplacesInvoiceId(replacesInvoiceId);
        invoice.setInvoiceNumber(invoiceNumber);
        invoice.setIssueDate(resolvedIssueDate);
        invoice.setDueDate(resolvedDueDate);
        invoice.setSubtotal(charge.subtotal());
        invoice.setVatRatePercent(charge.vatRatePercent());
        invoice.setTaxAmount(charge.taxAmount());
        invoice.setTotalAmount(charge.totalAmount());
        invoice.setCurrencyCode(currency);
        invoice.setStatus(STATUS_ISSUED);
        invoice.setTariffCode(charge.tariffCode());
        invoice.setTariffName(charge.tariffName());
        invoice.setConsumptionUnit(charge.consumptionUnit());
        invoice.setBillableConsumption(charge.billableConsumption());
        invoice.setUnitPrice(charge.unitPrice());
        invoice.setFixedCharge(charge.fixedCharge());
        invoice.setMeasuredFrom(charge.measuredFrom());
        invoice.setMeasuredTo(charge.measuredTo());
        invoiceRepository.save(invoice);

        InvoiceItemEntity fixedLine = lineItem(
                tenantId,
                invoice.getId(),
                1,
                "Fixed charge (" + charge.tariffName() + ")",
                BigDecimal.ONE,
                charge.fixedCharge(),
                charge.fixedChargeAmount(),
                InvoiceItemEntity.TYPE_FIXED_CHARGE);
        InvoiceItemEntity consumptionLine = lineItem(
                tenantId,
                invoice.getId(),
                2,
                "Water consumption "
                        + charge.billableConsumption()
                        + " "
                        + charge.consumptionUnit(),
                charge.billableConsumption(),
                charge.unitPrice(),
                charge.consumptionChargeAmount(),
                InvoiceItemEntity.TYPE_CONSUMPTION);
        List<InvoiceItemEntity> items = new ArrayList<>(List.of(fixedLine, consumptionLine));
        if (charge.taxAmount().compareTo(BigDecimal.ZERO) > 0) {
            InvoiceItemEntity taxLine = lineItem(
                    tenantId,
                    invoice.getId(),
                    3,
                    "VAT (" + charge.vatRatePercent() + "%)",
                    BigDecimal.ONE,
                    charge.taxAmount(),
                    charge.taxAmount(),
                    InvoiceItemEntity.TYPE_TAX);
            items.add(taxLine);
        }
        invoiceItemRepository.saveAll(items);

        Instant effectiveAt = resolvedIssueDate.atStartOfDay(zone).toInstant();
        eventPublisher.publishEvent(new InvoiceIssuedForLedgerEvent(
                tenantId,
                invoice.getCustomerId(),
                invoice.getId(),
                invoice.getInvoiceNumber(),
                invoice.getTotalAmount(),
                currency,
                effectiveAt));

        return new IssuedInvoice(invoice, items);
    }

    private void assertTariffCustomerClassMatchesAccount(UUID tenantId, UUID tariffPlanId, UUID accountId) {
        TariffPlanEntity plan = tariffPlanRepository
                .findByTenantIdAndId(tenantId, tariffPlanId)
                .orElseThrow(() -> new UnknownTariffPlanException(tariffPlanId));
        String planClass = TariffCustomerClassSupport.normalize(plan.getCustomerClass());
        if (planClass == null) {
            return;
        }
        String accountClass = customerQueryApi
                .findCustomerAccount(tenantId, accountId)
                .map(CustomerQueryApi.CustomerAccountBillingRef::billingCustomerClass)
                .map(TariffCustomerClassSupport::normalize)
                .orElse(null);
        if (accountClass == null || !planClass.equals(accountClass)) {
            throw new InvalidTariffException(
                    "Tariff plan customer class does not match account billing class");
        }
    }

    private void validateRebillReference(
            UUID tenantId,
            UUID replacesInvoiceId,
            UUID billingPeriodId,
            UUID serviceConnectionId) {
        if (invoiceRepository.existsByTenantIdAndReplacesInvoiceIdAndStatus(
                tenantId, replacesInvoiceId, STATUS_ISSUED)) {
            throw new RebillReferenceAlreadyUsedException(replacesInvoiceId);
        }
        InvoiceEntity replaced = invoiceRepository
                .findByTenantIdAndId(tenantId, replacesInvoiceId)
                .orElseThrow(() -> new InvalidRebillReferenceException(replacesInvoiceId, "invoice not found"));
        if (!BillingInvoiceCancellationService.STATUS_CANCELLED.equals(replaced.getStatus())) {
            throw new InvalidRebillReferenceException(replacesInvoiceId, "invoice is not cancelled");
        }
        if (!billingPeriodId.equals(replaced.getBillingPeriodId())) {
            throw new InvalidRebillReferenceException(replacesInvoiceId, "billing period mismatch");
        }
        if (!serviceConnectionId.equals(replaced.getServiceConnectionId())) {
            throw new InvalidRebillReferenceException(replacesInvoiceId, "service connection mismatch");
        }
    }

    private static InvoiceItemEntity lineItem(
            UUID tenantId,
            UUID invoiceId,
            int lineNumber,
            String description,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal amount,
            String itemType) {
        InvoiceItemEntity item = new InvoiceItemEntity();
        item.setTenantId(tenantId);
        item.setInvoiceId(invoiceId);
        item.setLineNumber(lineNumber);
        item.setDescription(description);
        item.setQuantity(quantity);
        item.setUnitPrice(unitPrice);
        item.setAmount(amount);
        item.setItemType(itemType);
        return item;
    }

    public record IssuedInvoice(InvoiceEntity invoice, List<InvoiceItemEntity> items) {}
}