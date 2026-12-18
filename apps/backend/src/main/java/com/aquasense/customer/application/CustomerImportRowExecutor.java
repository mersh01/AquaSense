package com.aquasense.customer.application;

import com.aquasense.customer.infrastructure.CustomerAccountEntity;
import com.aquasense.customer.infrastructure.CustomerEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
class CustomerImportRowExecutor {

    private final CustomerManagementService customerManagementService;
    private final CustomerAccountManagementService accountManagementService;
    private final ServiceConnectionManagementService connectionManagementService;

    CustomerImportRowExecutor(
            CustomerManagementService customerManagementService,
            CustomerAccountManagementService accountManagementService,
            ServiceConnectionManagementService connectionManagementService) {
        this.customerManagementService = customerManagementService;
        this.accountManagementService = accountManagementService;
        this.connectionManagementService = connectionManagementService;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    ImportRowOutcome importRow(CustomerImportService.CustomerImportRow row) {
        CustomerEntity customer = customerManagementService.create(
                row.customerNumber(),
                row.customerType(),
                row.fullName(),
                row.phone(),
                row.email(),
                row.address());
        UUID connectionId = null;
        if (row.connection() != null) {
            CustomerImportService.ConnectionImportRow conn = row.connection();
            List<CustomerAccountEntity> accounts =
                    accountManagementService.listForCustomer(customer.getId());
            CustomerAccountEntity account = accounts.getFirst();
            ServiceConnectionEntity connection = connectionManagementService.create(
                    customer.getId(),
                    account.getId(),
                    conn.organizationUnitId(),
                    conn.connectionNumber(),
                    conn.serviceType(),
                    conn.serviceAddress(),
                    conn.serviceLatitude(),
                    conn.serviceLongitude(),
                    conn.serviceLocationSource(),
                    conn.serviceLocationAccuracyMeters());
            connectionId = connection.getId();
        }
        return new ImportRowOutcome(customer.getId(), connectionId);
    }

    record ImportRowOutcome(UUID customerId, UUID serviceConnectionId) {}
}