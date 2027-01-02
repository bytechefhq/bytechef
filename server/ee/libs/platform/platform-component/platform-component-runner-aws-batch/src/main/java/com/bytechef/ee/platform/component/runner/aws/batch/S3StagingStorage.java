/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws.batch;

import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.jspecify.annotations.Nullable;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.SdkHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * The objects a run stages in an S3 bucket, or in a bucket of a service that speaks the S3 protocol.
 *
 * @author Ivica Cardic
 * @version ee
 */
public final class S3StagingStorage implements AutoCloseable {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;

    /**
     * @param endpointOverride the address of another service than Amazon S3
     * @param pathStyleAccess  whether the bucket is part of the path and not of the host name
     */
    public S3StagingStorage(
        Region region, AwsCredentialsProvider credentialsProvider, SdkHttpClient httpClient,
        @Nullable URI endpointOverride, boolean pathStyleAccess) {

        S3ClientBuilder s3ClientBuilder = S3Client.builder()
            .region(region)
            .credentialsProvider(credentialsProvider)
            .httpClient(httpClient);
        S3Presigner.Builder s3PresignerBuilder = S3Presigner.builder()
            .region(region)
            .credentialsProvider(credentialsProvider);

        if (endpointOverride != null) {
            // Only Amazon S3 knows the checksums and the chunked signature the client adds by default.
            s3ClientBuilder.endpointOverride(endpointOverride)
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .serviceConfiguration(S3Configuration.builder()
                    .chunkedEncodingEnabled(false)
                    .pathStyleAccessEnabled(pathStyleAccess)
                    .build());
            s3PresignerBuilder.endpointOverride(endpointOverride)
                .serviceConfiguration(S3Configuration.builder()
                    .pathStyleAccessEnabled(pathStyleAccess)
                    .build());
        }

        this.s3Client = s3ClientBuilder.build();
        this.s3Presigner = s3PresignerBuilder.build();
    }

    public void putObject(String bucket, String key, Path file) {
        s3Client.putObject(builder -> builder.bucket(bucket)
            .key(key), RequestBody.fromFile(file));
    }

    public void putObject(String bucket, String key, byte[] content) {
        s3Client.putObject(builder -> builder.bucket(bucket)
            .key(key), RequestBody.fromBytes(content));
    }

    public URL presignGet(String bucket, String key, Duration validity) {
        return s3Presigner.presignGetObject(builder -> builder.signatureDuration(validity)
            .getObjectRequest(request -> request.bucket(bucket)
                .key(key)))
            .url();
    }

    public URL presignPut(String bucket, String key, Duration validity) {
        return s3Presigner.presignPutObject(builder -> builder.signatureDuration(validity)
            .putObjectRequest(request -> request.bucket(bucket)
                .key(key)))
            .url();
    }

    public @Nullable InputStream getObject(String bucket, String key) {
        try {
            return s3Client.getObject(builder -> builder.bucket(bucket)
                .key(key));
        } catch (NoSuchKeyException exception) {
            return null;
        }
    }

    public boolean objectExists(String bucket, String key) {
        try {
            s3Client.headObject(builder -> builder.bucket(bucket)
                .key(key));

            return true;
        } catch (NoSuchKeyException exception) {
            return false;
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404) {
                return false;
            }

            throw exception;
        }
    }

    public List<String> listKeys(String bucket, String prefix) {
        return s3Client.listObjectsV2Paginator(builder -> builder.bucket(bucket)
            .prefix(prefix))
            .contents()
            .stream()
            .map(S3Object::key)
            .toList();
    }

    public void deleteObject(String bucket, String key) {
        s3Client.deleteObject(builder -> builder.bucket(bucket)
            .key(key));
    }

    @Override
    public void close() {
        s3Presigner.close();
        s3Client.close();
    }

    S3Client s3Client() {
        return s3Client;
    }
}
