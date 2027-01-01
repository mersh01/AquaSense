package com.aquasense.shared.security;

import com.aquasense.shared.tenant.TenantContextFilter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import com.aquasense.payment.api.PaymentSandboxCallbackAuthFilter;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@Profile("oidc")
public class OidcSecurityConfig {

    @Bean
    CorsConfigurationSource oidcCorsConfigurationSource(
            @Value("${aquasense.cors.allowed-origins:http://localhost:3000}") String allowedOrigins) {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins =
                Arrays.stream(allowedOrigins.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PATCH", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of(
                "Authorization",
                "Content-Type",
                TenantContextFilter.TENANT_HEADER,
                com.aquasense.payment.application.PaymentSandboxCallbackSignatureService.SIGNATURE_HEADER));
        configuration.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }

    @Bean
    JwtAuthenticationConverter keycloakJwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakJwtGrantedAuthoritiesConverter());
        return converter;
    }

    @Bean
    SecurityFilterChain oidcSecurityFilterChain(
            HttpSecurity http,
            TenantContextFilter tenantContextFilter,
            PaymentSandboxCallbackAuthFilter paymentSandboxCallbackAuthFilter,
            CorsConfigurationSource oidcCorsConfigurationSource,
            ObjectProvider<DevTenantMembershipAugmentationFilter> devTenantMembershipAugmentationFilter,
            JwtAuthenticationConverter keycloakJwtAuthenticationConverter)
            throws Exception {
        http.cors(cors -> cors.configurationSource(oidcCorsConfigurationSource))
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers(
                                "/api/v1/platform/info",
                                "/api/v1/public/onboarding/**",
                                "/api/v1/public/translations",
                                "/api/v1/public/languages",
                                "/api/v1/openapi/**",
                                "/api/v1/swagger-ui.html",
                                "/api/v1/swagger-ui/**",
                                "/v3/api-docs/**")
                        .permitAll()
                        .requestMatchers(PaymentSandboxCallbackAuthFilter.SANDBOX_CALLBACK_PATH)
                        .permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(
                        jwt -> jwt.jwtAuthenticationConverter(keycloakJwtAuthenticationConverter)));

        http.addFilterBefore(paymentSandboxCallbackAuthFilter, BasicAuthenticationFilter.class);

        DevTenantMembershipAugmentationFilter devFilter =
                devTenantMembershipAugmentationFilter.getIfAvailable();
        if (devFilter != null) {
            http.addFilterAfter(devFilter, BasicAuthenticationFilter.class)
                    .addFilterAfter(tenantContextFilter, DevTenantMembershipAugmentationFilter.class);
        } else {
            http.addFilterAfter(tenantContextFilter, BasicAuthenticationFilter.class);
        }
        return http.build();
    }
}