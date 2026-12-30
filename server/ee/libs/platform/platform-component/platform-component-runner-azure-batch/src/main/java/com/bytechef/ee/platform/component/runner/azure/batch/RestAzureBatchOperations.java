/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.platform.component.runner.azure.batch.exception.AzureServiceException;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 * @version ee
 */
final class RestAzureBatchOperations implements AzureBatchOperations {

    private static final String API_VERSION = "api-version=2025-06-01";
    private static final String CONTENT_TYPE = "application/json; odata=minimalmetadata";
    // RFC 1123 dates have two-digit days, which DateTimeFormatter.RFC_1123_DATE_TIME does not write.
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter
        .ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.ENGLISH)
        .withZone(ZoneOffset.UTC);
    private static final int FILE_PART_BYTES = 1024 * 1024;
    private static final int INVALID_RANGE = 416;

    private final AzureBlobStorage blobStorage;
    private final Clock clock;
    private final AzureConnectionSettings connectionSettings;
    private final AzureHttpClient httpClient;

    RestAzureBatchOperations(AzureConnectionSettings connectionSettings) {
        this(connectionSettings, Clock.systemUTC(), Duration.ofSeconds(1));
    }

    RestAzureBatchOperations(AzureConnectionSettings connectionSettings, Clock clock, Duration retryDelay) {
        this.connectionSettings = connectionSettings;
        this.clock = clock;
        this.httpClient = new AzureHttpClient(retryDelay);
        this.blobStorage = new AzureBlobStorage(connectionSettings, httpClient, clock);
    }

    @Override
    public void putBlob(String container, String blob, Path file) throws IOException, InterruptedException {
        blobStorage.putBlob(container, blob, file);
    }

    @Override
    public @Nullable InputStream getBlob(String container, String blob) throws IOException, InterruptedException {
        return blobStorage.getBlob(container, blob);
    }

    @Override
    public boolean blobExists(String container, String blob) throws IOException, InterruptedException {
        return blobStorage.blobExists(container, blob);
    }

    @Override
    public void deleteBlob(String container, String blob) throws IOException, InterruptedException {
        blobStorage.deleteBlob(container, blob);
    }

    @Override
    public String signedBlobUrl(String container, String blob, Duration validity) {
        return blobStorage.signedBlobUrl(container, blob, "r", validity);
    }

    @Override
    public String signedContainerUrl(String container, Duration validity) {
        return blobStorage.signedContainerUrl(container, validity);
    }

    @Override
    public void createJob(Map<String, ?> job) throws IOException, InterruptedException {
        call("POST", "/jobs", "", job);
    }

    @Override
    public void createTask(String jobId, Map<String, ?> task) throws IOException, InterruptedException {
        call("POST", "/jobs/" + jobId + "/tasks", "", task);
    }

    @Override
    public void endJobWithItsTask(String jobId) throws IOException, InterruptedException {
        call("PATCH", "/jobs/" + jobId, "", Map.of("onAllTasksComplete", "terminatejob"));
    }

    @Override
    public List<BatchJob> listJobs(String jobIdPrefix) throws IOException, InterruptedException {
        List<BatchJob> jobs = new ArrayList<>();

        String query = "&$filter=" + encode("startswith(id,'" + jobIdPrefix + "')") +
            "&$select=" + encode("id,creationTime,state");

        Map<String, ?> page = JsonUtils.readMap(call("GET", "/jobs", query, null));

        if (page.get("value") instanceof List<?> values) {
            for (Object value : values) {
                if (value instanceof Map<?, ?> job) {
                    jobs.add(new BatchJob(text(job, "id"), text(job, "creationTime"), text(job, "state")));
                }
            }
        }

        return jobs;
    }

    @Override
    public @Nullable BatchTask getTask(String jobId, String taskId) throws IOException, InterruptedException {
        String body = AzureHttpClient.orNull(() -> call("GET", "/jobs/" + jobId + "/tasks/" + taskId, "", null));

        if (body == null) {
            return null;
        }

        Map<String, ?> task = JsonUtils.readMap(body);

        Integer exitCode = null;
        String failure = null;

        if (task.get("executionInfo") instanceof Map<?, ?> executionInfo) {
            if (executionInfo.get("exitCode") instanceof Number number) {
                exitCode = number.intValue();
            }

            if (executionInfo.get("failureInfo") instanceof Map<?, ?> failureInfo) {
                failure = failure(failureInfo);
            }
        }

        return new BatchTask(text(task, "state").toLowerCase(Locale.ROOT), exitCode, failure);
    }

    @Override
    public byte[] readTaskFile(String jobId, String taskId, String fileName, long offset)
        throws IOException, InterruptedException {

        String path = "/jobs/" + jobId + "/tasks/" + taskId + "/files/" + fileName;
        String range = "bytes=%d-%d".formatted(offset, offset + FILE_PART_BYTES - 1);

        try {
            try (InputStream inputStream = httpClient.send(
                () -> batchRequest("GET", path, "", null, Map.of("ocp-range", range)))) {

                return inputStream.readAllBytes();
            }
        } catch (AzureServiceException exception) {
            int statusCode = exception.getStatusCode();

            // The file is not there before the task starts, nor once its node is gone.
            if (statusCode == HttpURLConnection.HTTP_NOT_FOUND || statusCode == HttpURLConnection.HTTP_CONFLICT ||
                statusCode == INVALID_RANGE) {

                return new byte[0];
            }

            throw exception;
        }
    }

    @Override
    public void deleteJob(String jobId) throws IOException, InterruptedException {
        AzureHttpClient.orNull(() -> call("DELETE", "/jobs/" + jobId, "", null));
    }

    @Override
    public void close() {
        httpClient.close();
    }

    private HttpRequest batchRequest(
        String method, String path, String query, @Nullable Map<String, ?> body, Map<String, String> headers) {

        URI uri = URI.create(connectionSettings.batchAccountEndpoint() + path + "?" + API_VERSION + query);

        SortedMap<String, String> ocpHeaders = new TreeMap<>(headers);

        ocpHeaders.put("ocp-date", DATE_FORMATTER.format(clock.instant()));

        HttpRequest.Builder httpRequestBuilder = HttpRequest.newBuilder(uri)
            .timeout(AzureHttpClient.REQUEST_TIMEOUT)
            .header("Accept", "application/json");

        ocpHeaders.forEach(httpRequestBuilder::header);

        BodyPublisher bodyPublisher = BodyPublishers.noBody();
        String contentLength = "";
        String contentType = "";

        if (body != null) {
            byte[] bytes = JsonUtils.write(body)
                .getBytes(StandardCharsets.UTF_8);

            bodyPublisher = BodyPublishers.ofByteArray(bytes);
            contentLength = String.valueOf(bytes.length);
            contentType = CONTENT_TYPE;

            httpRequestBuilder.header("Content-Type", contentType);
        }

        return httpRequestBuilder
            .header(
                "Authorization",
                AzureSignatures.batchAuthorization(
                    connectionSettings.batchAccountName(), connectionSettings.batchAccountKey(), method, uri,
                    contentLength, contentType, ocpHeaders))
            .method(method, bodyPublisher)
            .build();
    }

    private String call(String method, String path, String query, @Nullable Map<String, ?> body)
        throws IOException, InterruptedException {

        try (InputStream inputStream = httpClient.send(() -> batchRequest(method, path, query, body, Map.of()))) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String details(@Nullable Object values, String nameKey) {
        StringBuilder details = new StringBuilder();

        if (values instanceof List<?> items) {
            for (Object item : items) {
                if (item instanceof Map<?, ?> detail) {
                    details.append("; ")
                        .append(text(detail, nameKey))
                        .append(": ")
                        .append(text(detail, "value"));
                }
            }
        }

        return details.toString();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8)
            .replace("+", "%20");
    }

    private static String failure(Map<?, ?> failureInfo) {
        return text(failureInfo, "code") + ": " + text(failureInfo, "message") +
            details(failureInfo.get("details"), "name");
    }

    private static String text(Map<?, ?> map, String name) {
        Object value = map.get(name);

        return value == null ? "" : value.toString();
    }
}
