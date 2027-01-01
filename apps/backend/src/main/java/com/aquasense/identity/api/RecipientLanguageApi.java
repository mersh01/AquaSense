package com.aquasense.identity.api;

import java.util.UUID;

public interface RecipientLanguageApi {

    String forSms(String phoneE164, UUID tenantId, boolean preferRequestLanguage);

    String forCurrentUser(UUID tenantId);
}
