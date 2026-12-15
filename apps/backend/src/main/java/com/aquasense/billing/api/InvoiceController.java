package com.aquasense.billing.api;

import com.aquasense.billing.application.BillingInvoiceIssueService;
import com.aquasense.billing.application.BillingInvoiceQueryService;
import com.aquasense.billing.infrastructure.InvoiceEntity;
import com.aquasense.billing.infrastructure.InvoiceItemEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/billing/invoices")
public class InvoiceController {

    private static final int MAX_PAGE_SIZE = 100;

    private final BillingInvoiceIssueService issueService;
    private final BillingInvoiceQueryService queryService;

    public InvoiceController(BillingInvoiceIssueService issueService, BillingInvoiceQueryService queryService) {
        this.issueService = issueService;
        this.queryService = queryService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.invoice.issue')")
    InvoiceDetailResponse issue(@Valid @RequestBody IssueInvoiceRequest request) {
        var issued = issueService.issue(
                request.tariffPlanId(),
                request.billingPeriodId(),
                request.serviceConnectionId(),
                request.issueDate(),
                request.dueDate());
        return InvoiceDetailResponse.from(issued.invoice(), issued.items());
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.invoice.read')")
    PagedInvoiceResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) UUID billingPeriodId) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<InvoiceEntity> result = queryService.list(
                billingPeriodId, PageRequest.of(page, safeSize, Sort.by("createdAt").descending()));
        return PagedInvoiceResponse.from(result);
    }

    @GetMapping("/{invoiceId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.invoice.read')")
    InvoiceDetailResponse get(@PathVariable UUID invoiceId) {
        var detail = queryService.get(invoiceId);
        return InvoiceDetailResponse.from(detail.invoice(), detail.items());
    }

    public record IssueInvoiceRequest(
            @NotNull UUID tariffPlanId,
            @NotNull UUID billingPeriodId,
            @NotNull UUID serviceConnectionId,
            LocalDate issueDate,
            LocalDate dueDate) {}

    public record PagedInvoiceResponse(
            List<InvoiceSummaryResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages) {

        static PagedInvoiceResponse from(Page<InvoiceEntity> page) {
            return new PagedInvoiceResponse(
                    page.getContent().stream().map(InvoiceSummaryResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }

    public record InvoiceSummaryResponse(
            UUID id,
            String invoiceNumber,
            UUID billingPeriodId,
            UUID serviceConnectionId,
            LocalDate issueDate,
            LocalDate dueDate,
            BigDecimal totalAmount,
            String currencyCode,
            String status,
            Instant createdAt) {

        static InvoiceSummaryResponse from(InvoiceEntity entity) {
            return new InvoiceSummaryResponse(
                    entity.getId(),
                    entity.getInvoiceNumber(),
                    entity.getBillingPeriodId(),
                    entity.getServiceConnectionId(),
                    entity.getIssueDate(),
                    entity.getDueDate(),
                    entity.getTotalAmount(),
                    entity.getCurrencyCode(),
                    entity.getStatus(),
                    entity.getCreatedAt());
        }
    }

    public record InvoiceDetailResponse(
            UUID id,
            String invoiceNumber,
            UUID customerId,
            UUID customerAccountId,
            UUID serviceConnectionId,
            UUID billingPeriodId,
            UUID deviceId,
            UUID tariffPlanId,
            LocalDate issueDate,
            LocalDate dueDate,
            BigDecimal subtotal,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            String currencyCode,
            String status,
            String tariffCode,
            String tariffName,
            String consumptionUnit,
            BigDecimal billableConsumption,
            BigDecimal unitPrice,
            BigDecimal fixedCharge,
            Instant measuredFrom,
            Instant measuredTo,
            Instant createdAt,
            List<InvoiceItemResponse> items) {

        static InvoiceDetailResponse from(InvoiceEntity invoice, List<InvoiceItemEntity> items) {
            return new InvoiceDetailResponse(
                    invoice.getId(),
                    invoice.getInvoiceNumber(),
                    invoice.getCustomerId(),
                    invoice.getCustomerAccountId(),
                    invoice.getServiceConnectionId(),
                    invoice.getBillingPeriodId(),
                    invoice.getDeviceId(),
                    invoice.getTariffPlanId(),
                    invoice.getIssueDate(),
                    invoice.getDueDate(),
                    invoice.getSubtotal(),
                    invoice.getTaxAmount(),
                    invoice.getTotalAmount(),
                    invoice.getPaidAmount(),
                    invoice.getCurrencyCode(),
                    invoice.getStatus(),
                    invoice.getTariffCode(),
                    invoice.getTariffName(),
                    invoice.getConsumptionUnit(),
                    invoice.getBillableConsumption(),
                    invoice.getUnitPrice(),
                    invoice.getFixedCharge(),
                    invoice.getMeasuredFrom(),
                    invoice.getMeasuredTo(),
                    invoice.getCreatedAt(),
                    items.stream().map(InvoiceItemResponse::from).toList());
        }
    }

    public record InvoiceItemResponse(
            UUID id,
            int lineNumber,
            String description,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal amount,
            String itemType) {

        static InvoiceItemResponse from(InvoiceItemEntity entity) {
            return new InvoiceItemResponse(
                    entity.getId(),
                    entity.getLineNumber(),
                    entity.getDescription(),
                    entity.getQuantity(),
                    entity.getUnitPrice(),
                    entity.getAmount(),
                    entity.getItemType());
        }
    }
}