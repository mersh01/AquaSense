package com.aquasense.billing.application;

import com.aquasense.billing.api.BillingInvoiceQueryApi;
import com.aquasense.billing.infrastructure.InvoiceAdjustmentEntity;
import com.aquasense.billing.infrastructure.InvoiceAdjustmentRepository;
import com.aquasense.billing.infrastructure.InvoiceEntity;
import com.aquasense.billing.infrastructure.InvoiceItemRepository;
import com.aquasense.billing.infrastructure.InvoiceRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class BillingInvoiceQueryApiService implements BillingInvoiceQueryApi {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final InvoiceAdjustmentRepository adjustmentRepository;

    public BillingInvoiceQueryApiService(
            InvoiceRepository invoiceRepository,
            InvoiceItemRepository invoiceItemRepository,
            InvoiceAdjustmentRepository adjustmentRepository) {
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.adjustmentRepository = adjustmentRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<InvoiceLinkRef> findInvoice(UUID tenantId, UUID invoiceId) {
        return invoiceRepository
                .findByTenantIdAndId(tenantId, invoiceId)
                .map(BillingInvoiceQueryApiService::toRef);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CustomerInvoiceSummary> listIssuedInvoicesForCustomer(
            UUID tenantId, UUID customerId, Pageable pageable) {
        Page<InvoiceEntity> page = invoiceRepository.findByTenantIdAndCustomerIdAndStatusOrderByCreatedAtDesc(
                tenantId, customerId, "ISSUED", pageable);
        if (page.isEmpty()) {
            return page.map(invoice -> toCustomerSummary(invoice, BigDecimal.ZERO));
        }
        List<UUID> invoiceIds = page.getContent().stream().map(InvoiceEntity::getId).toList();
        Map<UUID, List<InvoiceAdjustmentEntity>> adjustmentsByInvoice = adjustmentRepository
                .findByTenantIdAndInvoiceIdIn(tenantId, invoiceIds)
                .stream()
                .collect(Collectors.groupingBy(InvoiceAdjustmentEntity::getInvoiceId));
        return page.map(invoice -> toCustomerSummary(
                invoice,
                BillingInvoiceAdjustmentService.computeBalanceDue(
                        invoice, adjustmentsByInvoice.getOrDefault(invoice.getId(), List.of()))));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CustomerInvoiceDetail> findIssuedInvoiceForCustomer(
            UUID tenantId, UUID customerId, UUID invoiceId) {
        return invoiceRepository
                .findByTenantIdAndId(tenantId, invoiceId)
                .filter(inv -> inv.getCustomerId().equals(customerId)
                        && "ISSUED".equals(inv.getStatus()))
                .map(invoice -> {
                    List<InvoiceAdjustmentEntity> adjustments =
                            adjustmentRepository.findByTenantIdAndInvoiceIdOrderByCreatedAtAsc(tenantId, invoiceId);
                    BigDecimal balanceDue = BillingInvoiceAdjustmentService.computeBalanceDue(invoice, adjustments);
                    List<CustomerInvoiceItem> items = invoiceItemRepository
                            .findByTenantIdAndInvoiceIdOrderByLineNumberAsc(tenantId, invoiceId)
                            .stream()
                            .map(item -> new CustomerInvoiceItem(
                                    item.getLineNumber(),
                                    item.getDescription(),
                                    item.getQuantity(),
                                    item.getUnitPrice(),
                                    item.getAmount(),
                                    item.getItemType()))
                            .toList();
                    return new CustomerInvoiceDetail(
                            invoice.getId(),
                            invoice.getServiceConnectionId(),
                            invoice.getBillingPeriodId(),
                            invoice.getInvoiceNumber(),
                            invoice.getIssueDate(),
                            invoice.getDueDate(),
                            invoice.getSubtotal(),
                            invoice.getTaxAmount(),
                            invoice.getVatRatePercent(),
                            invoice.getTotalAmount(),
                            invoice.getPaidAmount(),
                            balanceDue,
                            invoice.getCurrencyCode(),
                            invoice.getStatus(),
                            invoice.getTariffCode(),
                            invoice.getTariffName(),
                            invoice.getConsumptionUnit(),
                            invoice.getBillableConsumption(),
                            invoice.getMeasuredFrom(),
                            invoice.getMeasuredTo(),
                            invoice.getCreatedAt(),
                            items);
                });
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> invoiceNumbers(UUID tenantId, Collection<UUID> invoiceIds) {
        if (invoiceIds == null || invoiceIds.isEmpty()) {
            return Map.of();
        }
        return invoiceRepository.findByTenantIdAndIdIn(tenantId, invoiceIds).stream()
                .collect(Collectors.toMap(InvoiceEntity::getId, InvoiceEntity::getInvoiceNumber));
    }

    private static InvoiceLinkRef toRef(InvoiceEntity invoice) {
        return new InvoiceLinkRef(
                invoice.getId(),
                invoice.getCustomerId(),
                invoice.getServiceConnectionId(),
                invoice.getInvoiceNumber(),
                invoice.getStatus());
    }

    private static CustomerInvoiceSummary toCustomerSummary(InvoiceEntity invoice, BigDecimal balanceDue) {
        return new CustomerInvoiceSummary(
                invoice.getId(),
                invoice.getServiceConnectionId(),
                invoice.getInvoiceNumber(),
                invoice.getIssueDate(),
                invoice.getDueDate(),
                invoice.getSubtotal(),
                invoice.getTaxAmount(),
                invoice.getTotalAmount(),
                invoice.getPaidAmount(),
                balanceDue,
                invoice.getCurrencyCode(),
                invoice.getStatus(),
                invoice.getBillableConsumption(),
                invoice.getConsumptionUnit(),
                invoice.getMeasuredFrom(),
                invoice.getMeasuredTo(),
                invoice.getCreatedAt());
    }
}