package com.aquasense.identity.api;

import org.springframework.security.core.Authentication;

import java.util.Optional;
import java.util.UUID;

public interface UserIdentityApi {

  Optional<UUID> resolveUserIdFromAuthenticationPrincipal(String principalName);

  /** Resolves the AquaSense user id from OIDC JWT (preferred) or legacy principal name. */
  Optional<UUID> resolveUserIdFromAuthentication(Authentication authentication);
}