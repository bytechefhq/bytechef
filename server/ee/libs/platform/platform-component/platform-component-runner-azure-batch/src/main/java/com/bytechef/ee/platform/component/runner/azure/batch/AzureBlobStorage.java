/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import org.jspecify.annotations.Nullable;

/**
 * The blobs a run stages in the storage account of the connection.
 *
 * @author Ivica Cardic
 * @version ee
 */
public final class AzureBlobStorage {

    private static final Duration CALL_SAS_VALIDITY = Duration.ofHours(1);

    private static final Duration MAX_STALL = Duration.ofMinutes(2);
    private static final int MIN_BYTES_PER_SECOND = 256 * 1024;

    private final Clock clock;
    private final AzureConnectionSettings connectionSettings;
    private final AzureHttpClient httpClient;

    public AzureBlobStorage(AzureConnectionSettings connectionSettings, AzureHttpClient httpClient, Clock clock) {
        this.clock = clock;
        this.connectionSettings = connectionSettings;
        this.httpClient = httpClient;
    }

    public void putBlob(String container, String blob, Path file) throws IOException, InterruptedException {
        // The time a request may take includes the upload, so it depends on the size.
        Duration timeout = AzureHttpClient.REQUEST_TIMEOUT.plusSeconds(Files.size(file) / MIN_BYTES_PER_SECOND);

        HttpRequest httpRequest = blobRequest(container, blob, "cw")
            .timeout(timeout)
            .header("x-ms-blob-type", "BlockBlob")
            .PUT(BodyPublishers.ofFile(file))
            .build();

        httpClient.send(() -> httpRequest)
            .close();
    }

    public @Nullable InputStream getBlob(String container, String blob) throws IOException, InterruptedException {
        HttpRequest httpRequest = blobRequest(container, blob, "r")
            .GET()
            .build();

        InputStream inputStream = AzureHttpClient.orNull(() -> httpClient.send(() -> httpRequest));

        return inputStream == null ? null : new StallGuardInputStream(inputStream, MAX_STALL);
    }

    public boolean blobExists(String container, String blob) throws IOException, InterruptedException {
        HttpRequest httpRequest = blobRequest(container, blob, "r")
            .HEAD()
            .build();

        InputStream inputStream = AzureHttpClient.orNull(() -> httpClient.send(() -> httpRequest));

        if (inputStream == null) {
            return false;
        }

        inputStream.close();

        return true;
    }

    public void deleteBlob(String container, String blob) throws IOException, InterruptedException {
        HttpRequest httpRequest = blobRequest(container, blob, "d")
            .DELETE()
            .build();

        InputStream inputStream = AzureHttpClient.orNull(() -> httpClient.send(() -> httpRequest));

        if (inputStream != null) {
            inputStream.close();
        }
    }

    /**
     * @param permissions what the URL allows, such as {@code r} for reading or {@code cw} for writing
     */
    public String signedBlobUrl(String container, String blob, String permissions, Duration validity) {
        return blobUrl(container, blob) + "?" + AzureSignatures.blobSas(
            connectionSettings, container, blob, permissions, clock.instant()
                .plus(validity));
    }

    public String signedContainerUrl(String container, Duration validity) {
        return connectionSettings.storageEndpoint() + "/" + container + "?" + AzureSignatures.containerSas(
            connectionSettings, container, "cw", clock.instant()
                .plus(validity));
    }

    private HttpRequest.Builder blobRequest(String container, String blob, String permissions) {
        String sas = AzureSignatures.blobSas(
            connectionSettings, container, blob, permissions, clock.instant()
                .plus(CALL_SAS_VALIDITY));

        return HttpRequest.newBuilder(URI.create(blobUrl(container, blob) + "?" + sas))
            .timeout(AzureHttpClient.REQUEST_TIMEOUT)
            .header("x-ms-version", "2022-11-02");
    }

    private String blobUrl(String container, String blob) {
        return connectionSettings.storageEndpoint() + "/" + container + "/" + blob;
    }
}
