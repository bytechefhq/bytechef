/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.platform.component.runner.azure.batch.exception.AzureServiceException;
import com.bytechef.platform.component.runner.remote.RemoteCallRetry;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Sends requests to Azure's REST APIs.
 *
 * @author Ivica Cardic
 * @version ee
 */
public final class AzureHttpClient implements AutoCloseable {

    public static final Duration REQUEST_TIMEOUT = Duration.ofMinutes(5);

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(20);
    private static final Set<String> IDEMPOTENT_METHODS = Set.of("GET", "HEAD", "PUT", "DELETE");
    private static final int MAX_ATTEMPTS = 3;
    private static final int MAX_ERROR_BYTES = 64 * 1024;
    private static final int MAX_MESSAGE_LENGTH = 500;
    private static final int TOO_MANY_REQUESTS = 429;

    private final HttpClient httpClient;
    private final Duration retryDelay;

    public AzureHttpClient(Duration retryDelay) {
        this.retryDelay = retryDelay;
        this.httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .build();
    }

    /**
     * Sends the request, and repeats one that is safe to repeat when Azure is busy or the connection drops. A POST is
     * sent once, since the first one may have started a job.
     *
     * @param requestSupplier called for every attempt, because a signature holds the time it was made
     */
    public InputStream send(Supplier<HttpRequest> requestSupplier) throws IOException, InterruptedException {
        return send(requestSupplier, false);
    }

    /**
     * @param safeToRepeat whether a POST may be sent again too
     */
    public InputStream send(Supplier<HttpRequest> requestSupplier, boolean safeToRepeat)
        throws IOException, InterruptedException {

        for (int attempt = 1;; attempt++) {
            HttpRequest httpRequest = requestSupplier.get();

            boolean repeatable = attempt < MAX_ATTEMPTS &&
                (safeToRepeat || IDEMPOTENT_METHODS.contains(httpRequest.method()));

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
     * Whether the same call may succeed later: Azure is busy, has a problem of its own or did not answer.
     */
    public static boolean isTransient(Exception exception) {
        return exception instanceof AzureServiceException azureServiceException
            ? RemoteCallRetry.isTransient(azureServiceException.getStatusCode()) : exception instanceof IOException;
    }

    /**
     * The result of the call, or {@code null} when Azure answers that the resource does not exist.
     */
    @Nullable
    public static <T> T orNull(AzureCall<T> azureCall) throws IOException, InterruptedException {
        try {
            return azureCall.execute();
        } catch (AzureServiceException exception) {
            if (exception.getStatusCode() == HttpURLConnection.HTTP_NOT_FOUND) {
                return null;
            }

            throw exception;
        }
    }

    @Override
    public void close() {
        // An answer that is still being read would hold up an orderly close.
        httpClient.shutdownNow();
    }

    /**
     * Azure's own message, which says what is wrong: a pool that does not exist or a quota. The other services answer
     * in JSON, each in its own form; storage answers in XML and repeats its error code in a header.
     */
    private static String describe(String body, HttpResponse<?> httpResponse) {
        String storageErrorCode = httpResponse.headers()
            .firstValue("x-ms-error-code")
            .orElse(null);

        if (storageErrorCode != null) {
            return storageErrorCode;
        }

        try {
            Map<?, ?> error = JsonUtils.readMap(body);

            if (error.get("error") instanceof Map<?, ?> nestedError) {
                error = nestedError;
            }

            String description = error.get("error") instanceof String code ? code : text(error, "code");

            Object message = error.get("message") == null ? error.get("error_description") : error.get("message");

            String messageText = message instanceof Map<?, ?> localizedMessage
                ? text(localizedMessage, "value") : message == null ? "" : message.toString();

            if (!messageText.isEmpty()) {
                description = description + ": " + messageText.lines()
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

    private static String text(Map<?, ?> map, String name) {
        Object value = map.get(name);

        return value == null ? "" : value.toString();
    }

    @FunctionalInterface
    public interface AzureCall<T> {

        T execute() throws IOException, InterruptedException;
    }
}
