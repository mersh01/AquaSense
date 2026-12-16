package com.aquasense.portal.api;

import com.aquasense.billing.api.BillingInvoiceQueryApi;
import com.aquasense.maintenance.api.MaintenanceCustomerRequestApi;
import com.aquasense.portal.application.CustomerPortalService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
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

    @GetMapping("/service-requests")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"portal.request.self.read\")")
    PagedPortalServiceRequestsResponse listServiceRequests(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<MaintenanceCustomerRequestApi.CustomerServiceRequestRef> result = portalService.listServiceRequests(
                PageRequest.of(page, safeSize, Sort.by("createdAt").descending()));
        return new PagedPortalServiceRequestsResponse(
                result.getContent(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @GetMapping("/service-requests/{requestId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"portal.request.self.read\")")
    MaintenanceCustomerRequestApi.CustomerServiceRequestRef getServiceRequest(@PathVariable UUID requestId) {
        return portalService.getServiceRequest(requestId);
    }

    @PostMapping("/service-requests")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"portal.request.self.create\")")
    MaintenanceCustomerRequestApi.CustomerServiceRequestRef submitServiceRequest(
            @Valid @RequestBody SubmitServiceRequestBody request) {
        return portalService.submitServiceRequest(
                request.serviceConnectionId(),
                request.issueType(),
                request.description(),
                request.priority());
    }

    public record SubmitServiceRequestBody(
            @NotNull UUID serviceConnectionId,
            @NotBlank @Size(max = 100) String issueType,
            @NotBlank String description,
            @Pattern(regexp = "LOW|NORMAL|HIGH|URGENT") String priority) {}

    public record PagedPortalServiceRequestsResponse(
            List<MaintenanceCustomerRequestApi.CustomerServiceRequestRef> content,
            int page,
            int size,
            long totalElements,
            int totalPages) {}
}
