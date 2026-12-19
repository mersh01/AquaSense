package com.aquasense.telemetry.application;

import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.telemetry.api.CustomerMeterReadingApi;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class CustomerMeterReadingService implements CustomerMeterReadingApi {

    private final EntityManager em;

    public CustomerMeterReadingService(EntityManager em) {
        this.em = em;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Reading> latest(UUID deviceId, UUID installationId, Instant from, Instant to) {
        return em.createQuery("""
                        select r.measuredAt, r.readingValue, r.readingUnit
                        from MeterReadingEntity r
                        where r.tenantId = :tenant and r.deviceId = :device and r.installationId = :installation
                          and r.validationStatus in ('ACCEPTED', 'VALIDATED', 'CORRECTED')
                          and r.measuredAt between :fromTime and :toTime
                        order by r.measuredAt desc, r.receivedAt desc, r.id desc
                        """, Reading.class)
                .setParameter("tenant", TenantContext.requireTenantId())
                .setParameter("device", deviceId)
                .setParameter("installation", installationId)
                .setParameter("fromTime", from)
                .setParameter("toTime", to)
                .setMaxResults(1)
                .getResultList().stream().findFirst();
    }
}
