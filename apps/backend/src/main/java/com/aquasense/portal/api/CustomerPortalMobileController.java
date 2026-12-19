package com.aquasense.portal.api;

import com.aquasense.payment.api.CustomerPaymentHistoryApi;
import com.aquasense.portal.application.CustomerPortalMobileService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/me/portal")
public class CustomerPortalMobileController {

    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_PAGE = Integer.MAX_VALUE / MAX_PAGE_SIZE;

    private final CustomerPortalMobileService service;

    public CustomerPortalMobileController(CustomerPortalMobileService service) {
        this.service = service;
    }

    @GetMapping("/meters")
    @Operation(summary = "List my service connections and the current meter, if installed, on each")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('portal.account.self.read')")
    public PortalPage<CustomerPortalMobileService.MeterSlot> meters(
            @RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) int page,
            @RequestParam(defaultValue = "20") int size) {
        return PortalPage.of(service.meters(
                PageRequest.of(page, Math.clamp(size, 1, MAX_PAGE_SIZE), Sort.by("connectionNumber", "id"))));
    }

    @GetMapping("/meters/{connectionId}/usage")
    @Operation(summary = "Read my latest eligible register and consumption since installation and ownership")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('portal.account.self.read')"
            + " and @permissionAuthorizer.hasTenantPermission('portal.consumption.self.read')")
    public CustomerPortalMobileService.MeterUsage usage(
            @PathVariable UUID connectionId, @RequestParam(defaultValue = "30") @Min(1) @Max(365) int days) {
        return service.usage(connectionId, days);
    }

    @GetMapping("/payments")
    @Operation(summary = "List my payment transactions, newest recorded first")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('portal.invoice.self.read')")
    public PortalPage<CustomerPaymentHistoryApi.Payment> payments(
            @RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) int page,
            @RequestParam(defaultValue = "20") int size) {
        return PortalPage.of(service.payments(
                PageRequest.of(page, Math.clamp(size, 1, MAX_PAGE_SIZE), Sort.by("id").descending())));
    }

    @PatchMapping("/account/contact")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Change only my linked customer contact fields")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('portal.account.self.read')"
            + " and @permissionAuthorizer.hasTenantPermission('portal.account.self.contact')")
    public void updateContact(@Valid @RequestBody ContactPatch request) {
        service.updateContact(request.phone(), request.email(), request.address());
    }

    public record ContactPatch(
            @Size(max = 30) @Pattern(regexp = "\\+?[0-9](?:[ .()\\-]*[0-9]){5,14}") String phone,
            @Email @Size(min = 3, max = 255) String email,
            @Size(max = 2000) @Pattern(regexp = "(?s)(?=.*\\S)[^\\p{Cntrl}]+") String address) {

        @AssertTrue(message = "Provide a phone, email or address")
        public boolean isContactProvided() {
            return phone != null || email != null || address != null;
        }
    }

    public record PortalPage<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
        static <T> PortalPage<T> of(Page<T> page) {
            return new PortalPage<>(page.getContent(), page.getNumber(), page.getSize(),
                    page.getTotalElements(), page.getTotalPages());
        }
    }
}
