package com.aquasense.shared.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;

import java.util.ArrayList;
import java.util.List;

@Configuration
@EnableConfigurationProperties(DevSecurityUsersProperties.class)
@ConditionalOnProperty(name = "aquasense.security.dev-users.enabled", havingValue = "true")
public class DevSecurityUsersConfiguration {

    @Bean
    InMemoryUserDetailsManager devUserDetailsManager(
            DevSecurityUsersProperties properties,
            PasswordEncoder passwordEncoder) {
        InMemoryUserDetailsManager manager = new InMemoryUserDetailsManager();
        for (DevSecurityUsersProperties.DevUser devUser : properties.users()) {
            List<SimpleGrantedAuthority> authorities = new ArrayList<>();
            devUser.roles().forEach(role -> authorities.add(new SimpleGrantedAuthority("ROLE_" + role)));
            devUser.tenantIds().forEach(tenantId ->
                    authorities.add(new SimpleGrantedAuthority(Roles.tenantAuthority(tenantId))));
            UserDetails user = User.builder()
                    .username(devUser.username())
                    .password(passwordEncoder.encode(devUser.password()))
                    .authorities(authorities)
                    .build();
            manager.createUser(user);
        }
        return manager;
    }
}