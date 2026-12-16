package com.aquasense.file.application;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({LocalObjectStorageProperties.class, S3ObjectStorageProperties.class})
public class ObjectStorageConfiguration {}