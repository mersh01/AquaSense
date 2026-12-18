package com.aquasense.customer.api;

import com.aquasense.customer.application.CustomerAccountManagementService;
import com.aquasense.customer.infrastructure.CustomerAccountEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customers/{customerId}/accounts")
public class CustomerAccountController {

    private final CustomerAccountManagementService accountManagementService;

    public CustomerAccountController(CustomerAccountManagementService accountManagementService) {
        this.accountManagementService = accountManagementService;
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