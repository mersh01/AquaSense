package com.aquasense.inventory.application;

import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.inventory.api.CustomerMaterialRegistrationApi;
import com.aquasense.inventory.infrastructure.CustomerMaterialEntity;
import com.aquasense.inventory.infrastructure.CustomerMaterialRepository;
import com.aquasense.inventory.infrastructure.InventorySerialUnitRepository;
import com.aquasense.maintenance.api.MaintenanceWorkOrderQueryApi;
import com.aquasense.maintenance.infrastructure.WorkOrderPartUsedEntity;
import com.aquasense.maintenance.infrastructure.WorkOrderPartUsedRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class CustomerMaterialRegistrationService implements CustomerMaterialRegistrationApi {

    private final CustomerMaterialRepository customerMaterialRepository;
    private final MaintenanceWorkOrderQueryApi maintenanceWorkOrderQueryApi;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;
    private final WorkOrderPartUsedRepository workOrderPartUsedRepository;
    private final InventorySerialUnitRepository inventorySerialUnitRepository;

    public CustomerMaterialRegistrationService(
            CustomerMaterialRepository customerMaterialRepository,
            MaintenanceWorkOrderQueryApi maintenanceWorkOrderQueryApi,
            ServiceConnectionQueryApi serviceConnectionQueryApi,
            WorkOrderPartUsedRepository workOrderPartUsedRepository,
            InventorySerialUnitRepository inventorySerialUnitRepository) {
        this.customerMaterialRepository = customerMaterialRepository;
        this.maintenanceWorkOrderQueryApi = maintenanceWorkOrderQueryApi;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
        this.workOrderPartUsedRepository = workOrderPartUsedRepository;
        this.inventorySerialUnitRepository = inventorySerialUnitRepository;
    }

    @Override
    @Transactional
    public void registerProcessedFieldMeter(
            UUID tenantId,
            UUID fieldReviewId,
            UUID workOrderId,
            UUID customerId,
            UUID serviceConnectionId,
            UUID serialUnitId,
            UUID deviceId,
            UUID registeredByUserId) {
        if (customerMaterialRepository.findByTenantIdAndFieldReviewId(tenantId, fieldReviewId).isPresent()) {
            return;
        }
        var unit = inventorySerialUnitRepository
                .findByTenantIdAndId(tenantId, serialUnitId)
                .orElseThrow(() -> new InventorySerialUnitNotFoundException(serialUnitId));
        CustomerMaterialEntity entity = baseRecord(
                tenantId,
                customerId,
                serviceConnectionId,
                unit.getInventoryItemId(),
                workOrderId,
                registeredByUserId,
                CustomerMaterialEntity.SOURCE_FIELD_METER);
        entity.setSerialUnitId(serialUnitId);
        entity.setDeviceId(deviceId);
        entity.setFieldReviewId(fieldReviewId);
        entity.setQuantity(BigDecimal.ONE);
        customerMaterialRepository.save(entity);
    }

    @Override
    @Transactional
    public void registerPartsForCompletedWorkOrder(UUID tenantId, UUID workOrderId, UUID registeredByUserId) {
        var workOrder = maintenanceWorkOrderQueryApi.findWorkOrder(tenantId, workOrderId).orElse(null);
        if (workOrder == null || workOrder.serviceConnectionId() == null) {
            return;
        }
        var connection = serviceConnectionQueryApi
                .findConnection(tenantId, workOrder.serviceConnectionId())
                .orElse(null);
        if (connection == null) {
            return;
        }
        for (WorkOrderPartUsedEntity part :
                workOrderPartUsedRepository.findByTenantIdAndWorkOrderIdOrderByIdAsc(tenantId, workOrderId)) {
            if (part.getStockMovementId() != null
                    && customerMaterialRepository
                            .findByTenantIdAndStockMovementId(tenantId, part.getStockMovementId())
                            .isPresent()) {
                continue;
            }
            CustomerMaterialEntity entity = baseRecord(
                    tenantId,
                    connection.customerId(),
                    workOrder.serviceConnectionId(),
                    part.getInventoryItemId(),
                    workOrderId,
                    registeredByUserId,
                    CustomerMaterialEntity.SOURCE_WORK_ORDER_PART);
            entity.setQuantity(part.getQuantity());
            entity.setStockMovementId(part.getStockMovementId());
            customerMaterialRepository.save(entity);
        }
    }

    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<CustomerMaterialEntity> list(
            UUID serviceConnectionId, UUID customerId, org.springframework.data.domain.Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return customerMaterialRepository.search(tenantId, serviceConnectionId, customerId, pageable);
    }

    private static CustomerMaterialEntity baseRecord(
            UUID tenantId,
            UUID customerId,
            UUID serviceConnectionId,
            UUID inventoryItemId,
            UUID workOrderId,
            UUID registeredByUserId,
            String source) {
        CustomerMaterialEntity entity = new CustomerMaterialEntity();
        entity.setTenantId(tenantId);
        entity.setCustomerId(customerId);
        entity.setServiceConnectionId(serviceConnectionId);
        entity.setInventoryItemId(inventoryItemId);
        entity.setWorkOrderId(workOrderId);
        entity.setRegisteredByUserId(registeredByUserId);
        entity.setRegistrationSource(source);
        return entity;
    }
}