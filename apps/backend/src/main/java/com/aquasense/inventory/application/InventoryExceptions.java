package com.aquasense.inventory.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.math.BigDecimal;
import java.util.UUID;

@ResponseStatus(HttpStatus.NOT_FOUND)
class InventoryItemNotFoundException extends RuntimeException {
    InventoryItemNotFoundException(UUID itemId) {
        super("Inventory item not found: " + itemId);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class StockLocationNotFoundException extends RuntimeException {
    StockLocationNotFoundException(UUID locationId) {
        super("Stock location not found: " + locationId);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class DuplicateInventoryItemCodeException extends RuntimeException {
    DuplicateInventoryItemCodeException(String itemCode) {
        super("Inventory item code already exists: " + itemCode);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class DuplicateStockLocationCodeException extends RuntimeException {
    DuplicateStockLocationCodeException(String code) {
        super("Stock location code already exists: " + code);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidOrganizationUnitException extends RuntimeException {
    InvalidOrganizationUnitException(UUID organizationUnitId) {
        super("Organization unit not found in tenant: " + organizationUnitId);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class InsufficientStockException extends RuntimeException {
    InsufficientStockException(UUID itemId, UUID locationId, BigDecimal requested, BigDecimal available) {
        super("Insufficient stock for item "
                + itemId
                + " at location "
                + locationId
                + ": requested "
                + requested
                + ", available "
                + available);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class SerializedItemQuantityMovementException extends RuntimeException {
    SerializedItemQuantityMovementException(UUID itemId) {
        super("Quantity movements are not supported for serial-tracked item: " + itemId);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InactiveInventoryResourceException extends RuntimeException {
    InactiveInventoryResourceException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class InventorySerialUnitNotFoundException extends RuntimeException {
    InventorySerialUnitNotFoundException(UUID unitId) {
        super("Serialized inventory unit not found: " + unitId);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class DuplicateSerialNumberException extends RuntimeException {
    DuplicateSerialNumberException(String serialNumber) {
        super("Serial number already exists in tenant: " + serialNumber);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class StockCountSessionNotFoundException extends RuntimeException {
    StockCountSessionNotFoundException(UUID sessionId) {
        super("Stock count session not found: " + sessionId);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class StockCountLineNotFoundException extends RuntimeException {
    StockCountLineNotFoundException(UUID lineId) {
        super("Stock count line not found: " + lineId);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidStockCountStateException extends RuntimeException {
    InvalidStockCountStateException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class StockCountApprovalConflictException extends RuntimeException {
    StockCountApprovalConflictException() {
        super("Stock count variance cannot be approved by the session creator");
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class SerialDeviceMismatchException extends RuntimeException {
    SerialDeviceMismatchException(String serialNumber, String deviceSerial) {
        super("Device serial "
                + deviceSerial
                + " does not match inventory unit serial "
                + serialNumber);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class NonSerialInventoryItemException extends RuntimeException {
    NonSerialInventoryItemException(UUID itemId) {
        super("Inventory item does not track serial numbers: " + itemId);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class UnknownDeviceForSerialLinkException extends RuntimeException {
    UnknownDeviceForSerialLinkException(UUID deviceId) {
        super("Device not found for serial link: " + deviceId);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class MaterialRequestNotFoundException extends RuntimeException {
    MaterialRequestNotFoundException(UUID requestId) {
        super("Material request not found: " + requestId);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class MaterialCustodyTransferNotFoundException extends RuntimeException {
    MaterialCustodyTransferNotFoundException(UUID transferId) {
        super("Material custody transfer not found: " + transferId);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidMaterialRequestStateException extends RuntimeException {
    InvalidMaterialRequestStateException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class MaterialRequestSelfApprovalException extends RuntimeException {
    MaterialRequestSelfApprovalException() {
        super("Material request cannot be approved by the requester");
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidMaterialRequestLineException extends RuntimeException {
    InvalidMaterialRequestLineException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidMaterialRequestWorkOrderException extends RuntimeException {
    InvalidMaterialRequestWorkOrderException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class MaterialRequestSeparationOfDutiesException extends RuntimeException {
    MaterialRequestSeparationOfDutiesException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class DirectWarehouseIssueForbiddenException extends RuntimeException {
    DirectWarehouseIssueForbiddenException() {
        super("Warehouse stock must be issued through an approved material request handover");
    }
}