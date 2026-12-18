package com.aquasense.customer.api;

import com.aquasense.customer.application.CustomerAccountManagementService;
import com.aquasense.customer.application.CustomerAccountOwnershipService;
import com.aquasense.customer.infrastructure.CustomerAccountEntity;
import org.springframework.format.annotation.DateTimeFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customers/{customerId}/accounts")
public class CustomerAccountController {

    private final CustomerAccountManagementService accountManagementService;
    private final CustomerAccountOwnershipService ownershipService;

    public CustomerAccountController(
            CustomerAccountManagementService accountManagementService,
            CustomerAccountOwnershipService ownershipService) {
        this.accountManagementService = accountManagementService;
        this.ownershipService = ownershipService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('customer.read')")
    List<CustomerAccountResponse> list(@PathVariable UUID customerId) {
        return accountManagementService.listForCustomer(customerId).stream()
                .map(CustomerAccountResponse::from)
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('customer.create')")
    CustomerAccountResponse create(
            @PathVariable UUID customerId, @Valid @RequestBody CreateCustomerAccountRequest request) {
        CustomerAccountEntity created = accountManagementService.openAdditionalAccount(
                customerId, request.accountNumber(), request.accountType());
        return CustomerAccountResponse.from(created);
    }

    @PatchMapping("/{accountId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('customer.update')")
    CustomerAccountResponse updateBillingClass(
            @PathVariable UUID customerId,
            @PathVariable UUID accountId,
            @Valid @RequestBody UpdateCustomerAccountBillingClassRequest request) {
        CustomerAccountEntity updated = accountManagementService.updateBillingCustomerClass(
                customerId, accountId, request.billingCustomerClass());
        return CustomerAccountResponse.from(updated);
    }

    @PostMapping("/{accountId}/ownership-transfers")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('customer.account.transfer')")
    CustomerAccountResponse transferOwnership(
            @PathVariable UUID customerId,
            @PathVariable UUID accountId,
            @Valid @RequestBody TransferAccountOwnershipRequest request) {
        CustomerAccountEntity updated = ownershipService.transferOwnership(
                customerId,
                accountId,
                request.targetCustomerId(),
                request.effectiveFrom(),
                request.reason());
        return CustomerAccountResponse.from(updated);
    }

    public record TransferAccountOwnershipRequest(
            @NotNull UUID targetCustomerId,
            @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant effectiveFrom,
            @Size(max = 2000) String reason) {}

    public record UpdateCustomerAccountBillingClassRequest(@Size(max = 50) String billingCustomerClass) {}

    public record CreateCustomerAccountRequest(
            @NotBlank @Size(max = 100) String accountNumber,
            @NotBlank @Pattern(regexp = "WATER|SEWER|COMBINED") String accountType) {
    }

    public record CustomerAccountResponse(
            UUID id,
            UUID customerId,
            String accountNumber,
            String accountType,
            String status,
            String billingCustomerClass) {
        static CustomerAccountResponse from(CustomerAccountEntity entity) {
            return new CustomerAccountResponse(
                    entity.getId(),
                    entity.getCustomerId(),
                    entity.getAccountNumber(),
                    entity.getAccountType(),
                    entity.getStatus(),
                    entity.getBillingCustomerClass());
        }
    }
}