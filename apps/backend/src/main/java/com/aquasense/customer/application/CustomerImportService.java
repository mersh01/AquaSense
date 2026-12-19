package com.aquasense.customer.application;

import com.aquasense.customer.infrastructure.CustomerRepository;
import com.aquasense.customer.infrastructure.ServiceConnectionRepository;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class CustomerImportService {

    public static final int MAX_ROWS_PER_REQUEST = 200;

    private final CustomerRepository customerRepository;
    private final ServiceConnectionRepository connectionRepository;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final CustomerImportRowExecutor rowExecutor;

    public CustomerImportService(
            CustomerRepository customerRepository,
            ServiceConnectionRepository connectionRepository,
            OrganizationHierarchyApi organizationHierarchyApi,
            CustomerImportRowExecutor rowExecutor) {
        this.customerRepository = customerRepository;
        this.connectionRepository = connectionRepository;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.rowExecutor = rowExecutor;
    }

    // JSON and CSV share this check before any duplicate lookups or per-row transactions.
    @PreAuthorize("#rows.?[connection != null].isEmpty() or @permissionAuthorizer.hasTenantPermission('connection.create')")
    public CustomerImportResult importCustomers(List<CustomerImportRow> rows) {
        if (rows == null || rows.isEmpty()) {
            throw new InvalidCustomerImportException("At least one import row is required");
        }
        if (rows.size() > MAX_ROWS_PER_REQUEST) {
            throw new InvalidCustomerImportException(
                    "Import exceeds maximum of " + MAX_ROWS_PER_REQUEST + " rows per request");
        }

        UUID tenantId = TenantContext.requireTenantId();
        List<CustomerImportSuccess> successes = new ArrayList<>();
        List<CustomerImportError> errors = new ArrayList<>();
        Set<String> customerNumbersInBatch = new HashSet<>();
        Set<String> connectionNumbersInBatch = new HashSet<>();

        for (int index = 0; index < rows.size(); index++) {
            CustomerImportRow row = rows.get(index);
            List<String> validationErrors = validateRow(row, index, tenantId, customerNumbersInBatch, connectionNumbersInBatch);
            if (!validationErrors.isEmpty()) {
                for (String message : validationErrors) {
                    errors.add(new CustomerImportError(index, row.customerNumber(), "VALIDATION", message));
                }
                continue;
            }
            customerNumbersInBatch.add(row.customerNumber());
            if (row.connection() != null) {
                connectionNumbersInBatch.add(row.connection().connectionNumber());
            }

            try {
                CustomerImportRowExecutor.ImportRowOutcome outcome = rowExecutor.importRow(row);
                successes.add(new CustomerImportSuccess(
                        index,
                        row.customerNumber(),
                        outcome.customerId(),
                        outcome.serviceConnectionId()));
            } catch (DuplicateCustomerNumberException e) {
                errors.add(new CustomerImportError(index, row.customerNumber(), "DUPLICATE_CUSTOMER", e.getMessage()));
            } catch (DuplicateConnectionNumberException e) {
                errors.add(new CustomerImportError(
                        index, row.customerNumber(), "DUPLICATE_CONNECTION", e.getMessage()));
            } catch (DuplicateAccountNumberException e) {
                errors.add(new CustomerImportError(index, row.customerNumber(), "DUPLICATE_ACCOUNT", e.getMessage()));
            } catch (InvalidOrganizationUnitException e) {
                errors.add(new CustomerImportError(index, row.customerNumber(), "INVALID_ORG_UNIT", e.getMessage()));
            } catch (RuntimeException e) {
                errors.add(new CustomerImportError(
                        index, row.customerNumber(), "IMPORT_FAILED", safeMessage(e)));
            }
        }

        return new CustomerImportResult(
                rows.size(), successes.size(), rows.size() - successes.size(), errors.size(), successes, errors);
    }

    private List<String> validateRow(
            CustomerImportRow row,
            int index,
            UUID tenantId,
            Set<String> customerNumbersInBatch,
            Set<String> connectionNumbersInBatch) {
        List<String> messages = new ArrayList<>();
        if (row.customerNumber() == null || row.customerNumber().isBlank()) {
            messages.add("customerNumber is required");
        }
        if (row.customerType() == null || row.customerType().isBlank()) {
            messages.add("customerType is required");
        }
        if (row.fullName() == null || row.fullName().isBlank()) {
            messages.add("fullName is required");
        }
        if (!messages.isEmpty()) {
            return messages;
        }

        if (customerNumbersInBatch.contains(row.customerNumber())) {
            messages.add("Duplicate customerNumber in import batch at row " + index);
        } else if (customerRepository.existsByTenantIdAndCustomerNumber(tenantId, row.customerNumber())) {
            messages.add("Customer number already exists in tenant");
        }

        ConnectionImportRow connection = row.connection();
        if (connection != null) {
            if (connection.connectionNumber() == null || connection.connectionNumber().isBlank()) {
                messages.add("connection.connectionNumber is required when connection is provided");
            }
            if (connection.organizationUnitId() == null) {
                messages.add("connection.organizationUnitId is required when connection is provided");
            }
            if (connection.serviceType() == null || connection.serviceType().isBlank()) {
                messages.add("connection.serviceType is required when connection is provided");
            }
            if (!messages.isEmpty()) {
                return messages;
            }
            if (connectionNumbersInBatch.contains(connection.connectionNumber())) {
                messages.add("Duplicate connectionNumber in import batch at row " + index);
            } else if (connectionRepository.existsByTenantIdAndConnectionNumber(
                    tenantId, connection.connectionNumber())) {
                messages.add("Connection number already exists in tenant");
            }
            if ((connection.serviceLatitude() == null) != (connection.serviceLongitude() == null)) {
                messages.add(
                        "connection.serviceLatitude and connection.serviceLongitude must both be provided at row "
                                + index);
            }
            if (!organizationHierarchyApi.unitExistsInTenant(tenantId, connection.organizationUnitId())) {
                messages.add("Organization unit not found in tenant");
            }
        }
        return messages;
    }

    private static String safeMessage(RuntimeException e) {
        String message = e.getMessage();
        return message == null || message.isBlank() ? e.getClass().getSimpleName() : message;
    }

    public record CustomerImportRow(
            String customerNumber,
            String customerType,
            String fullName,
            String phone,
            String email,
            String address,
            ConnectionImportRow connection) {}

    public record ConnectionImportRow(
            String connectionNumber,
            UUID organizationUnitId,
            String serviceType,
            String serviceAddress,
            BigDecimal serviceLatitude,
            BigDecimal serviceLongitude,
            String serviceLocationSource,
            BigDecimal serviceLocationAccuracyMeters) {}

    public record CustomerImportSuccess(
            int rowIndex, String customerNumber, UUID customerId, UUID serviceConnectionId) {}

    public record CustomerImportError(int rowIndex, String customerNumber, String code, String message) {}

    public record CustomerImportResult(
            int submittedCount,
            int successCount,
            int failedRowCount,
            int errorCount,
            List<CustomerImportSuccess> successes,
            List<CustomerImportError> errors) {}
}