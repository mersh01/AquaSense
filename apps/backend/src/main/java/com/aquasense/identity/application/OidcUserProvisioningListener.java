package com.aquasense.identity.application;

import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("oidc")
public class OidcUserProvisioningListener {

    private final UserIdentityService userIdentityService;

    public OidcUserProvisioningListener(UserIdentityService userIdentityService) {
        this.userIdentityService = userIdentityService;
    }

    @EventListener
    @Transactional
    public void onAuthenticationSuccess(AuthenticationSuccessEvent event) {
        Authentication authentication = event.getAuthentication();
        if (authentication.getPrincipal() instanceof Jwt jwt) {
            userIdentityService.syncFromJwt(jwt);
        }
    }
}