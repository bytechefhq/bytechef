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
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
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
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 * @version ee
 */
final class RestAzureBatchOperations implements AzureBatchOperations {

    private static final String API_VERSION = "api-version=2025-06-01";
    private static final Duration CALL_SAS_VALIDITY = Duration.ofHours(1);
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(20);
    private static final String CONTENT_TYPE = "application/json; odata=minimalmetadata";
    // RFC 1123 dates have two-digit days, which DateTimeFormatter.RFC_1123_DATE_TIME does not write.
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter
        .ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.ENGLISH)
        .withZone(ZoneOffset.UTC);
    private static final int FILE_PART_BYTES = 1024 * 1024;
    private static final Set<String> IDEMPOTENT_METHODS = Set.of("GET", "HEAD", "PUT", "DELETE");
    private static final int INVALID_RANGE = 416;
    private static final int MAX_ATTEMPTS = 3;
    private static final int MAX_ERROR_BYTES = 64 * 1024;
    private static final int MAX_MESSAGE_LENGTH = 500;
    private static final Duration REQUEST_TIMEOUT = Duration.ofMinutes(5);
    private static final int TOO_MANY_REQUESTS = 429;

    private final Clock clock;
    private final AzureConnectionSettings connectionSettings;
    private final HttpClient httpClient;
    private final Duration retryDelay;

    RestAzureBatchOperations(AzureConnectionSettings connectionSettings) {
        this(connectionSettings, Clock.systemUTC(), Duration.ofSeconds(1));
    }

    RestAzureBatchOperations(AzureConnectionSettings connectionSettings, Clock clock, Duration retryDelay) {
        this.connectionSettings = connectionSettings;
        this.clock = clock;
        this.retryDelay = retryDelay;
        this.httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .build();
    }

    @Override
    public void putBlob(String container, String blob, Path file) throws IOException, InterruptedException {
        HttpRequest httpRequest = blobRequest(container, blob, "cw")
            .header("x-ms-blob-type", "BlockBlob")
            .PUT(BodyPublishers.ofFile(file))
            .build();

        send(() -> httpRequest).close();
    }

    @Override
    public @Nullable InputStream getBlob(String container, String blob) throws IOException, InterruptedException {
        HttpRequest httpRequest = blobRequest(container, blob, "r")
            .GET()
            .build();

        return orNull(() -> send(() -> httpRequest));
    }

    @Override
    public boolean blobExists(String container, String blob) throws IOException, InterruptedException {
        HttpRequest httpRequest = blobRequest(container, blob, "r")
            .HEAD()
            .build();

        InputStream inputStream = orNull(() -> send(() -> httpRequest));

        if (inputStream == null) {
            return false;
        }

        inputStream.close();

        return true;
    }

    @Override
    public void deleteBlob(String container, String blob) throws IOException, InterruptedException {
        HttpRequest httpRequest = blobRequest(container, blob, "d")
            .DELETE()
            .build();

        InputStream inputStream = orNull(() -> send(() -> httpRequest));

        if (inputStream != null) {
            inputStream.close();
        }
    }

    @Override
    public String signedBlobUrl(String container, String blob, Duration validity) {
        return blobUrl(container, blob) + "?" + AzureSignatures.blobSas(
            connectionSettings, container, blob, "r", clock.instant()
                .plus(validity));
    }

    @Override
    public String signedContainerUrl(String container, Duration validity) {
        return connectionSettings.storageEndpoint() + "/" + container + "?" + AzureSignatures.containerSas(
            connectionSettings, container, "cw", clock.instant()
                .plus(validity));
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
        String body = orNull(() -> call("GET", "/jobs/" + jobId + "/tasks/" + taskId, "", null));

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
            try (InputStream inputStream = send(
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
        orNull(() -> call("DELETE", "/jobs/" + jobId, "", null));
    }

    @Override
    public void close() {
        // An answer that is still being read would hold up an orderly close.
        httpClient.shutdownNow();
    }

    private HttpRequest batchRequest(
        String method, String path, String query, @Nullable Map<String, ?> body, Map<String, String> headers) {

        URI uri = URI.create(connectionSettings.batchAccountEndpoint() + path + "?" + API_VERSION + query);

        SortedMap<String, String> ocpHeaders = new TreeMap<>(headers);

        ocpHeaders.put("ocp-date", DATE_FORMATTER.format(clock.instant()));

        HttpRequest.Builder httpRequestBuilder = HttpRequest.newBuilder(uri)
            .timeout(REQUEST_TIMEOUT)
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

    private HttpRequest.Builder blobRequest(String container, String blob, String permissions) {
        String sas = AzureSignatures.blobSas(
            connectionSettings, container, blob, permissions, clock.instant()
                .plus(CALL_SAS_VALIDITY));

        return HttpRequest.newBuilder(URI.create(blobUrl(container, blob) + "?" + sas))
            .timeout(REQUEST_TIMEOUT)
            .header("x-ms-version", "2022-11-02");
    }

    private String blobUrl(String container, String blob) {
        return connectionSettings.storageEndpoint() + "/" + container + "/" + blob;
    }

    private String call(String method, String path, String query, @Nullable Map<String, ?> body)
        throws IOException, InterruptedException {

        try (InputStream inputStream = send(() -> batchRequest(method, path, query, body, Map.of()))) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /**
     * Sends the request, and repeats one that is safe to repeat when Azure is busy or the connection drops. A POST is
     * sent once, since the first one may have started a job.
     *
     * @param requestSupplier called for every attempt, because a signature holds the time it was made
     */
    private InputStream send(Supplier<HttpRequest> requestSupplier) throws IOException, InterruptedException {
        for (int attempt = 1;; attempt++) {
            HttpRequest httpRequest = requestSupplier.get();

            boolean repeatable = attempt < MAX_ATTEMPTS && IDEMPOTENT_METHODS.contains(httpRequest.method());

            HttpResponse<InputStream> httpResponse;

            try {
                httpResponse = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofInputStream());
            } catch (IOException exception) {
                if (!repeatable) {
                    throw exception;
                }

                Thread.sleep(retryDelay.multipliedBy(attempt));

                continue;
            }

            int statusCode = httpResponse.statusCode();

            if (statusCode / 100 == 2) {
                return httpResponse.body();
            }

            String body;

            try (InputStream inputStream = httpResponse.body()) {
                body = new String(inputStream.readNBytes(MAX_ERROR_BYTES), StandardCharsets.UTF_8);
            }

            if (!repeatable || (statusCode != TOO_MANY_REQUESTS && statusCode / 100 != 5)) {
                throw new AzureServiceException(describe(body, httpResponse), statusCode);
            }

            Thread.sleep(retryDelay.multipliedBy(attempt));
        }
    }

    /**
     * Azure's own message, which says what is wrong: a pool that does not exist or a quota. Batch answers in JSON;
     * storage answers in XML and repeats its error code in a header.
     */
    private static String describe(String body, HttpResponse<?> httpResponse) {
        String storageErrorCode = httpResponse.headers()
            .firstValue("x-ms-error-code")
            .orElse(null);

        if (storageErrorCode != null) {
            return storageErrorCode;
        }

        try {
            Map<String, ?> error = JsonUtils.readMap(body);

            String description = text(error, "code");

            if (error.get("message") instanceof Map<?, ?> message) {
                description = description + ": " + text(message, "value")
                    .lines()
                    .findFirst()
                    .orElse("");
            }

            description = description + details(error.get("values"), "key");

            return description.length() > MAX_MESSAGE_LENGTH
                ? description.substring(0, MAX_MESSAGE_LENGTH) + "..." : description;
        } catch (RuntimeException exception) {
            return "Azure gave no reason";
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

    @Nullable
    private static <T> T orNull(AzureCall<T> azureCall) throws IOException, InterruptedException {
        try {
            return azureCall.execute();
        } catch (AzureServiceException exception) {
            if (exception.getStatusCode() == HttpURLConnection.HTTP_NOT_FOUND) {
                return null;
            }

            throw exception;
        }
    }

    private static String text(Map<?, ?> map, String name) {
        Object value = map.get(name);

        return value == null ? "" : value.toString();
    }

    @FunctionalInterface
    private interface AzureCall<T> {

        T execute() throws IOException, InterruptedException;
    }
}
