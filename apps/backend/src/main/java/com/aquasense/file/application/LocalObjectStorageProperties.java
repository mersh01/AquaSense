package com.aquasense.file.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;

@ConfigurationProperties(prefix = "aquasense.storage.local")
public class LocalObjectStorageProperties {

    private String basePath = System.getProperty("java.io.tmpdir") + "/aquasense-files";

    public String getBasePath() {
        return basePath;
    }

    public void setBasePath(String basePath) {
        this.basePath = basePath;
    }

    Path resolveBaseDirectory() {
        return Path.of(basePath).toAbsolutePath().normalize();
    }
}