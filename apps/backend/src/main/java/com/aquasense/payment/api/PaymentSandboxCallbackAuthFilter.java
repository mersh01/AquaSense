package com.aquasense.payment.api;

import com.aquasense.payment.application.PaymentAccessContext;
import com.aquasense.payment.application.PaymentSandboxCallbackSignatureService;
import com.aquasense.platform.api.TenantSettingsQueryApi;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.shared.tenant.TenantContextFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

@Component
public class PaymentSandboxCallbackAuthFilter extends OncePerRequestFilter {

    public static final String SANDBOX_CALLBACK_PATH = "/api/v1/payments/callbacks/sandbox";

    private final TenantSettingsQueryApi tenantSettingsQueryApi;
    private final boolean sandboxCallbacksEnabled;

    public PaymentSandboxCallbackAuthFilter(
            TenantSettingsQueryApi tenantSettingsQueryApi,
            @Value("${aquasense.payments.sandbox-callbacks.enabled:true}") boolean sandboxCallbacksEnabled) {
        this.tenantSettingsQueryApi = tenantSettingsQueryApi;
        this.sandboxCallbacksEnabled = sandboxCallbacksEnabled;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return !SANDBOX_CALLBACK_PATH.equals(request.getRequestURI())
                || !HttpMethod.POST.matches(request.getMethod());
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {
        try {
            if (!sandboxCallbacksEnabled) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND, "Sandbox payment callback is not enabled");
                return;
            }
            String rawTenant = request.getHeader(TenantContextFilter.TENANT_HEADER);
            if (rawTenant == null || rawTenant.isBlank()) {
                response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Missing " + TenantContextFilter.TENANT_HEADER);
                return;
            }
            UUID tenantId;
            try {
                tenantId = UUID.fromString(rawTenant.trim());
            } catch (IllegalArgumentException ex) {
                response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid " + TenantContextFilter.TENANT_HEADER);
                return;
            }

            byte[] body = request.getInputStream().readAllBytes();
            TenantContext.setTenantId(tenantId);
            String secret;
            try {
                secret = tenantSettingsQueryApi.findPaymentSandboxCallbackSecretConfigured(tenantId);
            } finally {
                TenantContext.clear();
            }
            if (secret.isBlank()) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND, "Sandbox payment callback is not enabled");
                return;
            }
            String signature = request.getHeader(PaymentSandboxCallbackSignatureService.SIGNATURE_HEADER);
            if (!PaymentSandboxCallbackSignatureService.verify(secret, body, signature)) {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Invalid payment callback signature");
                return;
            }

            TenantContext.setTenantId(tenantId);
            SecurityContextHolder.getContext()
                    .setAuthentication(new UsernamePasswordAuthenticationToken(
                            PaymentAccessContext.PAYMENT_CALLBACK_INTEGRATION_PRINCIPAL,
                            "n/a",
                            List.of()));

            filterChain.doFilter(new CachedBodyHttpServletRequest(request, body), response);
        } finally {
            TenantContext.clear();
            SecurityContextHolder.clearContext();
        }
    }

    private static final class CachedBodyHttpServletRequest extends HttpServletRequestWrapper {

        private final byte[] body;

        private CachedBodyHttpServletRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream input = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return input.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener readListener) {}

                @Override
                public int read() {
                    return input.read();
                }
            };
        }
    }
}