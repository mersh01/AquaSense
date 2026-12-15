package com.aquasense.device.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DeviceModelRepository extends JpaRepository<DeviceModelEntity, UUID> {
}