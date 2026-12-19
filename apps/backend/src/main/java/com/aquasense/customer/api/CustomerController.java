package com.aquasense.customer.api;

import com.aquasense.customer.application.CustomerCsvImportParser;
import com.aquasense.customer.application.CustomerImportService;
import com.aquasense.customer.application.CustomerManagementService;
import com.aquasense.customer.infrastructure.CustomerEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customers")
public class CustomerController {

    private static final int MAX_PAGE_SIZE = 100;

    private final CustomerManagementService customerManagementService;
    private final CustomerImportService customerImportService;

    public CustomerController(
            CustomerManagementService customerManagementService, CustomerImportService customerImportService) {
        this.customerManagementService = customerManagementService;
        this.customerImportService = customerImportService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('customer.read')")
    PagedCustomerResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String customerType,
            @RequestParam(required = false) UUID organizationUnitId) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<CustomerEntity> result = customerManagementService.search(
                q,
                status,
                customerType,
                organizationUnitId,
                PageRequest.of(page, safeSize, Sort.by("fullName").ascending()));
        return PagedCustomerResponse.from(result);
    }

    @GetMapping("/{customerId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('customer.read')")
    CustomerResponse get(@PathVariable UUID customerId) {
        return CustomerResponse.from(customerManagementService.get(customerId));
    }

    @PostMapping("/import")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('customer.create')")
    CustomerImportService.CustomerImportResult importCustomers(
            @Valid @RequestBody CustomerImportRequest request) {
        List<CustomerImportService.CustomerImportRow> rows = request.rows().stream()
                .map(CustomerController::toImportRow)
                .toList();
        return customerImportService.importCustomers(rows);
    }

    @PostMapping(value = "/import/csv", consumes = {"text/csv", "text/plain"})
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('customer.create')")
    CustomerImportService.CustomerImportResult importCustomersCsv(@RequestBody String csvBody) {
        return customerImportService.importCustomers(CustomerCsvImportParser.parse(csvBody));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('customer.create')")
    CustomerResponse create(@Valid @RequestBody CreateCustomerRequest request) {
        CustomerEntity created = customerManagementService.create(
                request.customerNumber(),
                request.customerType(),
                request.fullName(),
                request.phone(),
                request.email(),
                request.address());
        return CustomerResponse.from(created);
    }

    @PatchMapping("/{customerId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('customer.update')")
    CustomerResponse update(@PathVariable UUID customerId, @Valid @RequestBody UpdateCustomerRequest request) {
        CustomerEntity updated = customerManagementService.update(
                customerId,
                request.fullName(),
                request.phone(),
                request.email(),
                request.address(),
                request.status());
        return CustomerResponse.from(updated);
    }

    private static CustomerImportService.CustomerImportRow toImportRow(CustomerImportRowRequest row) {
        CustomerImportService.ConnectionImportRow connection = null;
        if (row.connection() != null) {
            CustomerImportConnectionRequest c = row.connection();
            connection = new CustomerImportService.ConnectionImportRow(
                    c.connectionNumber(),
                    c.organizationUnitId(),
                    c.serviceType(),
                    c.serviceAddress(),
                    c.serviceLatitude(),
                    c.serviceLongitude(),
                    c.serviceLocationSource(),
                    c.serviceLocationAccuracyMeters());
        }
        return new CustomerImportService.CustomerImportRow(
                row.customerNumber(),
                row.customerType(),
                row.fullName(),
                row.phone(),
                row.email(),
                row.address(),
                connection);
    }

    public record CustomerImportRequest(
            @NotEmpty @Size(max = CustomerImportService.MAX_ROWS_PER_REQUEST) List<@NotNull @Valid CustomerImportRowRequest>
                    rows) {}

    public record CustomerImportRowRequest(
            @NotBlank @Size(max = 100) String customerNumber,
            @NotBlank
                    @Pattern(regexp = "INDIVIDUAL|BUSINESS|INSTITUTION|GOVERNMENT")
                    String customerType,
            @NotBlank @Size(max = 200) String fullName,
            @Size(max = 30) String phone,
            @Email @Size(max = 255) String email,
            @Size(max = 2000) String address,
            @Valid CustomerImportConnectionRequest connection) {}

    public record CustomerImportConnectionRequest(
            @NotBlank @Size(max = 100) String connectionNumber,
            @NotNull UUID organizationUnitId,
            @NotBlank
                    @Pattern(regexp = "POTABLE_WATER|SEWER|COMBINED")
                    String serviceType,
            @Size(max = 2000) String serviceAddress,
            java.math.BigDecimal serviceLatitude,
            java.math.BigDecimal serviceLongitude,
            @Size(max = 50) String serviceLocationSource,
            java.math.BigDecimal serviceLocationAccuracyMeters) {}

    public record CreateCustomerRequest(
            @NotBlank @Size(max = 100) String customerNumber,
            @NotBlank
                    @Pattern(regexp = "INDIVIDUAL|BUSINESS|INSTITUTION|GOVERNMENT")
                    String customerType,
            @NotBlank @Size(max = 200) String fullName,
            @Size(max = 30) String phone,
            @Email @Size(max = 255) String email,
            @Size(max = 2000) String address) {
    }

    public record UpdateCustomerRequest(
            @Size(max = 200) String fullName,
            @Size(max = 30) String phone,
            @Email @Size(max = 255) String email,
            @Size(max = 2000) String address,
            @Pattern(regexp = "ACTIVE|INACTIVE|SUSPENDED") String status) {
    }

    public record CustomerResponse(
            UUID id,
            String customerNumber,
            String customerType,
            String fullName,
            String phone,
            String email,
            String address,
            String status) {
        static CustomerResponse from(CustomerEntity entity) {
            return new CustomerResponse(
                    entity.getId(),
                    entity.getCustomerNumber(),
                    entity.getCustomerType(),
                    entity.getFullName(),
                    entity.getPhone(),
                    entity.getEmail(),
                    entity.getAddress(),
                    entity.getStatus());
        }
    }

    public record PagedCustomerResponse(
            java.util.List<CustomerResponse> content, int page, int size, long totalElements, int totalPages) {
        static PagedCustomerResponse from(Page<CustomerEntity> page) {
            return new PagedCustomerResponse(
                    page.getContent().stream().map(CustomerResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}