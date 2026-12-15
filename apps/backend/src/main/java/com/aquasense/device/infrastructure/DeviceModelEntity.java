package com.aquasense.device.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "device_models")
public class DeviceModelEntity {

    @Id
    private UUID id;

    @Column(nullable = false, length = 150)
    private String manufacturer;

    @Column(name = "model_name", nullable = false, length = 150)
    private String modelName;

    @Column(name = "hardware_version", length = 100)
    private String hardwareVersion;

    @Column(nullable = false, length = 50)
    private String protocol;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private Map<String, Object> capabilities;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public UUID getId() {
        return id;
    }

    public String getManufacturer() {
        return manufacturer;
    }

    public String getModelName() {
        return modelName;
    }

    public String getHardwareVersion() {
        return hardwareVersion;
    }

    public String getProtocol() {
        return protocol;
    }

    public Map<String, Object> getCapabilities() {
        return capabilities;
    }
}