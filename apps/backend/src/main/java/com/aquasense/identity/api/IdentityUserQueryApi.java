package com.aquasense.identity.api;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface IdentityUserQueryApi {

    record UserSummary(UUID id, String fullName, String email) {}

    List<UserSummary> summarizeUsers(Collection<UUID> userIds);
}