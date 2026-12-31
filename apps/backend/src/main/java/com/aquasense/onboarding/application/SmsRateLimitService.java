package com.aquasense.onboarding.application;

import com.aquasense.onboarding.domain.OnboardingRejectedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;

@Service
public class SmsRateLimitService {

    private final JdbcTemplate jdbcTemplate;
    private final int perPhonePerDay;
    private final int perClientPerDay;

    public SmsRateLimitService(
            JdbcTemplate jdbcTemplate,
            @Value("${aquasense.onboarding.sms.limits.per-phone-per-day:8}") int perPhonePerDay,
            @Value("${aquasense.onboarding.sms.limits.per-client-per-day:40}") int perClientPerDay) {
        this.jdbcTemplate = jdbcTemplate;
        this.perPhonePerDay = perPhonePerDay;
        this.perClientPerDay = perClientPerDay;
    }

    @Transactional
    public void assertCanSend(String phoneE164, String clientKey) {
        LocalDate day = LocalDate.now(ZoneOffset.UTC);
        assertUnderLimit("phone:" + phoneE164, day, perPhonePerDay);
        if (clientKey != null && !clientKey.isBlank()) {
            assertUnderLimit("client:" + clientKey, day, perClientPerDay);
        }
    }

    private void assertUnderLimit(String bucketKey, LocalDate day, int limit) {
        String fullKey = bucketKey + ":" + day;
        Integer count = jdbcTemplate.query(
                """
                        INSERT INTO sms_send_counters (bucket_key, window_start, send_count)
                        VALUES (?, ?, 1)
                        ON CONFLICT (bucket_key) DO UPDATE SET
                            send_count = CASE
                                WHEN sms_send_counters.window_start = EXCLUDED.window_start
                                THEN sms_send_counters.send_count + 1
                                ELSE 1
                            END,
                            window_start = EXCLUDED.window_start,
                            updated_at = NOW()
                        RETURNING send_count
                        """,
                ps -> {
                    ps.setString(1, fullKey);
                    ps.setObject(2, day);
                },
                rs -> rs.next() ? rs.getInt(1) : 0);
        if (count != null && count > limit) {
            throw new OnboardingRejectedException();
        }
    }
}