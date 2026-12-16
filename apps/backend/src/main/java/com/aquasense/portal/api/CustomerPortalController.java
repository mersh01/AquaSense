package com.aquasense.portal.api;

import com.aquasense.billing.api.BillingInvoiceQueryApi;
import com.aquasense.portal.application.CustomerPortalService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/me/portal")
public class CustomerPortalController {

    private static final int MAX_PAGE_SIZE = 50;

    private final CustomerPortalService portalService;

    public CustomerPortalController(CustomerPortalService portalService) {
        this.portalService = portalService;
    }

    @GetMapping("/account")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"portal.account.self.read\")")
    CustomerPortalService.CustomerAccountOverview getAccount() {
        return portalService.getAccountOverview();
    }

    @GetMapping("/consumption")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"portal.consumption.self.read\")")
    CustomerPortalService.CustomerConsumptionView getConsumption(
            @RequestParam UUID serviceConnectionId,
            @RequestParam(required = false) Instant measuredFrom,
            @RequestParam(required = false) Instant measuredTo) {
        return portalService.getConsumption(serviceConnectionId, measuredFrom, measuredTo);
    }

    @GetMapping("/invoices")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"portal.invoice.self.read\")")
    PagedPortalInvoicesResponse listInvoices(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<BillingInvoiceQueryApi.CustomerInvoiceSummary> result = portalService.listIssuedInvoices(
                PageRequest.of(page, safeSize, Sort.by("createdAt").descending()));
        return new PagedPortalInvoicesResponse(
                result.getContent(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @GetMapping("/invoices/{invoiceId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"portal.invoice.self.read\")")
    BillingInvoiceQueryApi.CustomerInvoiceDetail getInvoice(@PathVariable UUID invoiceId) {
        return portalService.getIssuedInvoice(invoiceId);
    }

    public record PagedPortalInvoicesResponse(
            List<BillingInvoiceQueryApi.CustomerInvoiceSummary> content,
            int page,
            int size,
            long totalElements,
            int totalPages) {}
}
