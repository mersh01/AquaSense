package com.aquasense.inventory.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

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