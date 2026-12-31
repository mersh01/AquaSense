package com.aquasense.audit.application;

import com.aquasense.audit.infrastructure.AuditLogEntity;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class AuditLogQueryService {

    private static final List<String> LABEL_KEYS = List.of(
            "inviteeName", "fullName", "name", "customerNumber", "connectionNumber",
            "accountNumber", "invoiceNumber", "code", "phoneE164", "phone");

    public String resourceLabel(AuditLogEntity row) {
        String fromNew = labelFrom(row.getNewValues());
        if (fromNew != null) {
            return fromNew;
        }
        return labelFrom(row.getOldValues());
    }

    private static String labelFrom(Map<String, Object> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        for (String key : LABEL_KEYS) {
            Object value = values.get(key);
            if (value instanceof String text && !text.isBlank()) {
                return text;
            }
        }
        return null;
    }
}
