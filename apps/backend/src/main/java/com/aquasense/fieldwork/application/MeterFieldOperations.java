package com.aquasense.fieldwork.application;

import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.device.api.FieldInstallationApi;
import com.aquasense.fieldwork.api.FieldSubmission;
import com.aquasense.fieldwork.infrastructure.FieldReview;
import com.aquasense.inventory.api.FieldStockApi;
import com.aquasense.maintenance.api.AssignedWorkApi;
import com.aquasense.telemetry.api.FieldReadingApi;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

import static com.aquasense.fieldwork.application.FieldAccess.conflict;

@Component
class MeterFieldOperations {
    static final String INSTALL = "METER_INSTALLATION";
    static final String REPLACE = "METER_REPLACEMENT";
    static final String READ = "METER_READING";
    private final FieldStockApi stock;
    private final FieldInstallationApi installations;
    private final FieldReadingApi readings;
    private final DeviceQueryApi devices;
    private final FieldAccess access;

    MeterFieldOperations(FieldStockApi stock, FieldInstallationApi installations,
                         FieldReadingApi readings, DeviceQueryApi devices, FieldAccess access) {
        this.stock = stock;
        this.installations = installations;
        this.readings = readings;
        this.devices = devices;
        this.access = access;
    }

    List<FieldStockApi.Meter> available(AssignedWorkApi.Task task, String query) {
        if (!INSTALL.equals(task.issueType()) && !REPLACE.equals(task.issueType())) throw conflict();
        access.requirePermissions(task.organizationUnitId(), "inventory.serial.read", "device.read");
        return stock.available(task.assignedTo(), task.organizationUnitId(), query, 30);
    }

    FieldReview prepare(AssignedWorkApi.Task task, UUID owner, FieldSubmission body, String hash, UUID[] photos) {
        FieldStockApi.Meter meter = null;
        UUID previous = null;
        String activeSerial = null;
        String type = task.issueType();
        boolean replace = REPLACE.equals(type);
        boolean install = replace || INSTALL.equals(type);
        if (install || READ.equals(type)) {
            if (body.reading() == null) throw invalid();
            access.requirePermissions(task.organizationUnitId(), "device.read");
            previous = installations.activeDevice(task.serviceConnectionId());
            if ((previous == null) != INSTALL.equals(type)) throw conflict();
            if (previous != null) {
                activeSerial = devices.findSerialByDeviceId(access.tenant(), previous)
                        .orElseThrow(FieldAccess::conflict).serialNumber();
            }
            if (install) {
                if (body.serialNumber() == null || body.serialNumber().isBlank() || body.unitId() == null
                        || (replace && (body.oldReading() == null || body.replacementReason() == null
                        || body.replacementReason().isBlank()))) throw invalid();
                meter = available(task, body.serialNumber()).stream()
                        .filter(m -> body.unitId().equals(m.unitId()) && body.serialNumber().equals(m.serialNumber()))
                        .findFirst().orElseThrow(FieldAccess::conflict);
                installations.validateAvailable(meter.deviceId(), meter.serialNumber());
            } else if (body.serialNumber() != null && !body.serialNumber().equals(activeSerial)) {
                throw conflict();
            }
        } else if (body.reading() != null || body.serialNumber() != null) {
            throw invalid();
        }
        if ((!replace && (body.oldReading() != null || body.replacementReason() != null))
                || (!install && body.unitId() != null)) throw invalid();
        return new FieldReview(access.tenant(), task, owner, body, hash, photos, meter, previous, activeSerial);
    }

    void recordReading(FieldReview review) {
        access.requirePermissions(review.organizationUnitId(), "telemetry.manual.submit");
        review.processed(access.actor(), readings.submit(review.previousDeviceId(), review.reading(),
                review.measuredAt(), photo(review), review.notes(), review.latitude(), review.longitude()));
    }

    /** Customer consent is not an inventory issue, activation, or validated reading. */
    String processApproved(FieldReview review) {
        if (!"APPROVED".equals(review.status())) throw conflict();
        if (!INSTALL.equals(review.issueType()) && !REPLACE.equals(review.issueType())) return null;
        access.requirePermissions(review.organizationUnitId(), "device.install", "device.update",
                "inventory.material.use", "inventory.serial.read", "telemetry.manual.submit");
        var issued = stock.consumeHeldForWorkOrder(
                review.technicianId(),
                review.organizationUnitId(),
                review.unitId(),
                review.serialNumber(),
                review.workOrderId());
        if (!review.deviceId().equals(issued.deviceId()) || !review.serialNumber().equals(issued.serialNumber())) {
            throw conflict();
        }
        if (REPLACE.equals(review.issueType())) {
            readings.submit(review.previousDeviceId(), review.oldReading(), review.measuredAt(), photo(review),
                    review.replacementReason(), review.latitude(), review.longitude());
        }
        installations.install(review.serviceConnectionId(), review.deviceId(), review.serialNumber(),
                review.previousDeviceId(), review.notes(), review.latitude(), review.longitude(), review.accuracyMeters());
        return readings.submit(review.deviceId(), review.reading(), review.measuredAt(), photo(review),
                review.notes(), review.latitude(), review.longitude());
    }

    private static String photo(FieldReview review) {
        return "aquasense-file://" + review.photoIds()[0];
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid evidence for this type of field task");
    }
}
