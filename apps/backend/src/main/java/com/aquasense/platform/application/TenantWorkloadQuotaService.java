package com.aquasense.platform.application;

import com.aquasense.platform.api.TenantQuotaExceededException;
import com.aquasense.platform.api.TenantWorkloadLimits;
import com.aquasense.platform.api.TenantWorkloadQuotaApi;
import com.aquasense.platform.api.TenantWorkloadSnapshot;
import com.aquasense.platform.api.TenantWorkloadUsage;
import com.aquasense.platform.infrastructure.TenantSettingsEntity;
import com.aquasense.platform.infrastructure.TenantSettingsRepository;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional
public class TenantWorkloadQuotaService implements TenantWorkloadQuotaApi {

    private final TenantSettingsRepository tenantSettingsRepository;
    private final TenantSettingsInitializationService initializationService;
    private final NamedParameterJdbcTemplate jdbc;

    public TenantWorkloadQuotaService(
            TenantSettingsRepository tenantSettingsRepository,
            TenantSettingsInitializationService initializationService,
            NamedParameterJdbcTemplate jdbc) {
        this.tenantSettingsRepository = tenantSettingsRepository;
        this.initializationService = initializationService;
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public void assertCanAdd(UUID tenantId, WorkloadResource resource) {
        TenantWorkloadSnapshot snapshot = getSnapshot(tenantId);
        TenantWorkloadLimits limits = snapshot.limits();
        TenantWorkloadUsage usage = snapshot.usage();
        switch (resource) {
            case CUSTOMERS -> check("customers", limits.maxCustomers(), usage.customers());
            case SERVICE_CONNECTIONS ->
                check("service connections", limits.maxServiceConnections(), usage.serviceConnections());
            case DEVICES -> check("devices", limits.maxDevices(), usage.devices());
            case TENANT_MEMBERSHIPS ->
                check("tenant memberships", limits.maxTenantMemberships(), usage.tenantMemberships());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public TenantWorkloadSnapshot getSnapshot(UUID tenantId) {
        ensureQuotasInitialized(tenantId);
        TenantWorkloadLimits limits = readLimits(tenantId);
        TenantWorkloadUsage usage = measureUsage(tenantId);
        return new TenantWorkloadSnapshot(tenantId, limits, usage);
    }

    @Override
    public TenantWorkloadLimits updateLimitsForTenant(UUID tenantId, TenantWorkloadLimits limits) {
        ensureQuotasInitialized(tenantId);
        validateLimits(limits);
        TenantSettingsEntity entity = tenantSettingsRepository
                .findByTenantIdAndSettingKey(tenantId, TenantSettingsDefaults.KEY_QUOTAS)
                .orElseThrow();
        entity.setSettingValue(toStorageMap(limits));
        tenantSettingsRepository.save(entity);
        return readLimits(tenantId);
    }

    private void ensureQuotasInitialized(UUID tenantId) {
        if (tenantSettingsRepository
                .findByTenantIdAndSettingKey(tenantId, TenantSettingsDefaults.KEY_QUOTAS)
                .isEmpty()) {
            initializationService.initializeForTenant(tenantId);
        }
    }

    private TenantWorkloadLimits readLimits(UUID tenantId) {
        Map<String, Object> raw = tenantSettingsRepository
                .findByTenantIdAndSettingKey(tenantId, TenantSettingsDefaults.KEY_QUOTAS)
                .map(TenantSettingsEntity::getSettingValue)
                .orElse(Map.of());
        return new TenantWorkloadLimits(
                readLimit(raw, "maxCustomers"),
                readLimit(raw, "maxServiceConnections"),
                readLimit(raw, "maxDevices"),
                readLimit(raw, "maxTenantMemberships"));
    }

    private TenantWorkloadUsage measureUsage(UUID tenantId) {
        MapSqlParameterSource params = new MapSqlParameterSource("tenantId", tenantId);
        long customers = count("customers", params);
        long connections = count("service_connections", params);
        long devices = count("devices", params);
        Long membershipCount = jdbc.queryForObject(
                """
                        SELECT count(*) FROM tenant_memberships
                        WHERE tenant_id = :tenantId AND status = 'ACTIVE'
                        """,
                params,
                Long.class);
        long memberships = membershipCount == null ? 0L : membershipCount;
        return new TenantWorkloadUsage(customers, connections, devices, memberships);
    }

    private long count(String table, MapSqlParameterSource params) {
        Long count = jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE tenant_id = :tenantId", params, Long.class);
        return count == null ? 0L : count;
    }

    private static void check(String label, Integer max, long current) {
        if (max == null) {
            return;
        }
        if (current >= max) {
            throw new TenantQuotaExceededException(
                    "Tenant quota exceeded for " + label + " (limit " + max + ", current " + current + ")");
        }
    }

    private static Integer readLimit(Map<String, Object> raw, String key) {
        Object value = raw.get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            int intValue = number.intValue();
            return intValue < 0 ? null : intValue;
        }
        throw new IllegalArgumentException("Invalid quota value for " + key);
    }

    private static void validateLimits(TenantWorkloadLimits limits) {
        validateLimit("maxCustomers", limits.maxCustomers());
        validateLimit("maxServiceConnections", limits.maxServiceConnections());
        validateLimit("maxDevices", limits.maxDevices());
        validateLimit("maxTenantMemberships", limits.maxTenantMemberships());
    }

    private static void validateLimit(String name, Integer value) {
        if (value == null) {
            return;
        }
        if (value < 0) {
            throw new IllegalArgumentException(name + " must be null (unlimited) or non-negative");
        }
    }

    private static Map<String, Object> toStorageMap(TenantWorkloadLimits limits) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("maxCustomers", limits.maxCustomers());
        map.put("maxServiceConnections", limits.maxServiceConnections());
        map.put("maxDevices", limits.maxDevices());
        map.put("maxTenantMemberships", limits.maxTenantMemberships());
        return map;
    }
}