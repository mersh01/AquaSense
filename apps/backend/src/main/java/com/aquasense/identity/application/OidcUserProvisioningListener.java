package com.aquasense.identity.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.aquasense.identity.api.DuplicateEmailException;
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

    private static final Logger log = LoggerFactory.getLogger(OidcUserProvisioningListener.class);

    private final UserIdentityService userIdentityService;

    public OidcUserProvisioningListener(UserIdentityService userIdentityService) {
        this.userIdentityService = userIdentityService;
    }

    @EventListener
    @Transactional
    public void onAuthenticationSuccess(AuthenticationSuccessEvent event) {
        Authentication authentication = event.getAuthentication();
        if (authentication.getPrincipal() instanceof Jwt jwt) {
            try {
                userIdentityService.syncFromJwt(jwt);
            } catch (DuplicateEmailException ex) {
                log.warn("OIDC user sync rejected for subject {}: {}", jwt.getSubject(), ex.getMessage());
            }
        }
    }
}