package com.aquasense.identity.api;

import java.util.Optional;
import java.util.UUID;

public interface UserIdentityApi {

  Optional<UUID> resolveUserIdFromAuthenticationPrincipal(String principalName);
}