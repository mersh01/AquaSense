package com.aquasense.inventory.application;

import com.aquasense.inventory.api.CustomerMaterialRegistrationApi;
import com.aquasense.inventory.infrastructure.CustomerMaterialEntity;
import com.aquasense.inventory.infrastructure.CustomerMaterialRepository;
import com.aquasense.inventory.infrastructure.InventorySerialUnitRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class CustomerMaterialRegistrationService implements CustomerMaterialRegistrationApi {

    private final CustomerMaterialRepository customerMaterialRepository;
    private final InventorySerialUnitRepository inventorySerialUnitRepository;

    public CustomerMaterialRegistrationService(
            CustomerMaterialRepository customerMaterialRepository,
            InventorySerialUnitRepository inventorySerialUnitRepository) {
        this.customerMaterialRepository = customerMaterialRepository;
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
    public void registerPartsForProcessedFieldReview(
            UUID tenantId,
            UUID fieldReviewId,
            UUID workOrderId,
            UUID customerId,
            UUID serviceConnectionId,
            UUID registeredByUserId,
            List<PartRegistrationLine> parts) {
        if (parts == null || parts.isEmpty()) {
            return;
        }
        for (PartRegistrationLine part : parts) {
            if (part.stockMovementId() != null
                    && customerMaterialRepository
                            .findByTenantIdAndStockMovementId(tenantId, part.stockMovementId())
                            .isPresent()) {
                continue;
            }
            CustomerMaterialEntity entity = baseRecord(
                    tenantId,
                    customerId,
                    serviceConnectionId,
                    part.inventoryItemId(),
                    workOrderId,
                    registeredByUserId,
                    CustomerMaterialEntity.SOURCE_WORK_ORDER_PART);
            entity.setQuantity(part.quantity());
            entity.setStockMovementId(part.stockMovementId());
            entity.setFieldReviewId(fieldReviewId);
            customerMaterialRepository.save(entity);
        }
    }

    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<CustomerMaterialEntity> list(
            UUID serviceConnectionId, UUID customerId, org.springframework.data.domain.Pageable pageable) {
        UUID tenantId = com.aquasense.shared.tenant.TenantContext.requireTenantId();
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