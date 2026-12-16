package com.aquasense.file.application;

import com.aquasense.file.infrastructure.StoredFileEntity;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.InputStream;
import java.net.URI;

@Component
@ConditionalOnProperty(name = "aquasense.storage.type", havingValue = "s3")
public class S3ObjectStorageBackend implements ObjectStorageBackend {

    private final S3Client s3Client;
    private final String bucket;

    public S3ObjectStorageBackend(S3ObjectStorageProperties properties) {
        this.bucket = properties.getBucket();
        AwsBasicCredentials credentials =
                AwsBasicCredentials.create(properties.getAccessKey(), properties.getSecretKey());
        this.s3Client = S3Client.builder()
                .region(Region.of(properties.getRegion()))
                .endpointOverride(URI.create(properties.getEndpoint()))
                .forcePathStyle(true)
                .credentialsProvider(StaticCredentialsProvider.create(credentials))
                .build();
    }

    @Override
    public String backendCode() {
        return StoredFileEntity.BACKEND_S3;
    }

    @Override
    public void putObject(String storageKey, String contentType, byte[] content) {
        s3Client.putObject(
                PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(storageKey)
                        .contentType(contentType)
                        .build(),
                RequestBody.fromBytes(content));
    }

    @Override
    public InputStream openObject(String storageKey) {
        return s3Client.getObject(GetObjectRequest.builder().bucket(bucket).key(storageKey).build());
    }
}