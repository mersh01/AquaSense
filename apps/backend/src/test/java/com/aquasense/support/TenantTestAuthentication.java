package com.aquasense.support;

import com.aquasense.shared.security.Roles;
import com.aquasense.shared.tenant.TenantContextFilter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.UUID;

public final class TenantTestAuthentication {

    private TenantTestAuthentication() {
    }

    public static RequestPostProcessor memberOfTenant(UUID tenantId) {
        return memberOfTenantAs(tenantId, "tenant-user");
    }

    public static RequestPostProcessor memberOfTenantAs(UUID tenantId, String principalName) {
        return SecurityMockMvcRequestPostProcessors.authentication(new UsernamePasswordAuthenticationToken(
                principalName,
                "n/a",
                List.of(new SimpleGrantedAuthority(Roles.tenantAuthority(tenantId)))));
    }

    public static RequestPostProcessor withTenantHeader(UUID tenantId) {
        return request -> {
            request.addHeader(TenantContextFilter.TENANT_HEADER, tenantId.toString());
            return request;
        };
    }
}