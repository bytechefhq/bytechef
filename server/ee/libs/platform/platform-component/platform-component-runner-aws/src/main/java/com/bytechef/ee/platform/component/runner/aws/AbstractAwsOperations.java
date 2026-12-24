/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws;

import com.bytechef.ee.platform.component.runner.aws.batch.AwsConnectionSettings;
import com.bytechef.ee.platform.component.runner.aws.batch.S3StagingStorage;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineOperations;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import org.jspecify.annotations.Nullable;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.awscore.client.builder.AwsClientBuilder;
import software.amazon.awssdk.awscore.client.builder.AwsSyncClientBuilder;
import software.amazon.awssdk.http.SdkHttpClient;
import software.amazon.awssdk.http.apache.ApacheHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.utils.SdkAutoCloseable;

/**
 * The part of the operations that S3 and the connection are responsible for.
 *
 * @author Ivica Cardic
 * @version ee
 */
public abstract class AbstractAwsOperations implements VirtualMachineOperations {

    protected final String bucket;
    protected final Region region;
    protected final S3StagingStorage stagingStorage;

    private final AwsCredentialsProvider credentialsProvider;
    @Nullable
    private final URI endpointOverride;
    private final SdkHttpClient httpClient;

    protected AbstractAwsOperations(
        AwsConnectionSettings connectionSettings, String bucket, Duration sessionDuration,
        @Nullable URI endpointOverride) {

        this.bucket = bucket;
        this.credentialsProvider = connectionSettings.credentialsProvider(sessionDuration);
        this.endpointOverride = endpointOverride;
        this.httpClient = ApacheHttpClient.builder()
            .build();
        this.region = connectionSettings.awsRegion();
        this.stagingStorage = new S3StagingStorage(
            region, credentialsProvider, httpClient, endpointOverride, endpointOverride != null);
    }

    protected <B extends AwsClientBuilder<B, C> & AwsSyncClientBuilder<B, C>, C> C client(B clientBuilder) {
        clientBuilder.region(region)
            .credentialsProvider(credentialsProvider)
            .httpClient(httpClient);

        if (endpointOverride != null) {
            clientBuilder.endpointOverride(endpointOverride);
        }

        return clientBuilder.build();
    }

    @Override
    public void putObject(String key, Path file) {
        stagingStorage.putObject(bucket, key, file);
    }

    @Override
    public @Nullable InputStream getObject(String key) {
        return stagingStorage.getObject(bucket, key);
    }

    @Override
    public boolean objectExists(String key) {
        return stagingStorage.objectExists(bucket, key);
    }

    @Override
    public void deleteObject(String key) {
        stagingStorage.deleteObject(bucket, key);
    }

    @Override
    public String signGetUrl(String key, Duration validity) {
        return stagingStorage.presignGet(bucket, key, validity)
            .toString();
    }

    @Override
    public String signPutUrl(String key, Duration validity) {
        return stagingStorage.presignPut(bucket, key, validity)
            .toString();
    }

    @Override
    public void close() {
        stagingStorage.close();
        httpClient.close();

        if (credentialsProvider instanceof SdkAutoCloseable sdkAutoCloseable) {
            sdkAutoCloseable.close();
        }
    }
}
