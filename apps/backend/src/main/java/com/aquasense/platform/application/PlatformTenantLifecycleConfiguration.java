package com.aquasense.platform.application;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(PlatformTenantLifecycleProperties.class)
public class PlatformTenantLifecycleConfiguration {}