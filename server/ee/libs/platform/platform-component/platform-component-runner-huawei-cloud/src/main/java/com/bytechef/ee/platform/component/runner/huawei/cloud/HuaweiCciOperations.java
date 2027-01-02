/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.huawei.cloud;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.platform.component.runner.aws.batch.S3StagingStorage;
import com.bytechef.ee.platform.component.runner.huawei.cloud.exception.HuaweiCloudServiceException;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachine;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineNames;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineOperations;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineRequest;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import org.jspecify.annotations.Nullable;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.SdkHttpClient;
import software.amazon.awssdk.http.apache.ApacheHttpClient;
import software.amazon.awssdk.regions.Region;

/**
 * Cloud Container Instance 2.0, whose API is that of Kubernetes with Huawei Cloud's signature. What is a machine to the
 * runner is a pod here. Files are staged in OBS through its S3 interface.
 *
 * @author Ivica Cardic
 * @version ee
 */
final class HuaweiCciOperations implements VirtualMachineOperations {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(20);
    private static final String CONTENT_TYPE = "application/json";
    private static final int MAX_ATTEMPTS = 3;
    private static final int MAX_BODY_BYTES = 8 * 1024 * 1024;
    private static final int MAX_MESSAGE_LENGTH = 500;
    private static final String NO_REASON = "Huawei Cloud gave no reason";
    private static final Duration REQUEST_TIMEOUT = Duration.ofMinutes(2);
    private static final int TOO_MANY_REQUESTS = 429;

    private final String bucket;
    private final Clock clock;
    private final HuaweiCloudConnectionSettings connectionSettings;
    private final Endpoints endpoints;
    private final HttpClient httpClient;
    private final String namespace;
    private final Duration retryDelay;
    @Nullable
    private final HuaweiCciRunnerSettings runnerSettings;
    private final S3StagingStorage stagingStorage;
    private final SdkHttpClient storageHttpClient;

    /**
     * @param runnerSettings the pod to start, or {@code null} when none is started
     */
    HuaweiCciOperations(
        HuaweiCloudConnectionSettings connectionSettings, String namespace, String bucket,
        @Nullable HuaweiCciRunnerSettings runnerSettings) {

        this(
            connectionSettings, namespace, bucket, runnerSettings,
            new Endpoints(connectionSettings.containerEndpoint(), connectionSettings.storageEndpoint(), false),
            Clock.systemUTC(), Duration.ofSeconds(1));
    }

    HuaweiCciOperations(
        HuaweiCloudConnectionSettings connectionSettings, String namespace, String bucket,
        @Nullable HuaweiCciRunnerSettings runnerSettings, Endpoints endpoints, Clock clock, Duration retryDelay) {

        this.bucket = bucket;
        this.clock = clock;
        this.connectionSettings = connectionSettings;
        this.endpoints = endpoints;
        this.httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .build();
        this.namespace = namespace;
        this.retryDelay = retryDelay;
        this.runnerSettings = runnerSettings;
        this.storageHttpClient = ApacheHttpClient.create();
        this.stagingStorage = new S3StagingStorage(
            Region.of(connectionSettings.region()),
            StaticCredentialsProvider.create(
                AwsBasicCredentials.create(connectionSettings.accessKeyId(), connectionSettings.secretAccessKey())),
            storageHttpClient, endpoints.storage(), endpoints.pathStyleAccess());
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
    public String createMachine(VirtualMachineRequest request, Deadline deadline) throws IOException {
        if (runnerSettings == null) {
            throw new IllegalStateException("The pod to start is not described");
        }

        boolean created = false;

        try {
            send("POST", podsUri("", ""), HuaweiCciPodFactory.create(request, runnerSettings));

            created = true;

            return request.name();
        } finally {
            if (!created) {
                boolean interrupted = Thread.interrupted();

                try {
                    deleteMachine(request.name());
                } finally {
                    if (interrupted) {
                        Thread.currentThread()
                            .interrupt();
                    }
                }
            }
        }
    }

    @Override
    public @Nullable VirtualMachine getMachine(String id) throws IOException {
        String body = sendOrNull("GET", podsUri("/" + id, ""));

        return body == null ? null : HuaweiCciPods.virtualMachine(JsonUtils.readMap(body));
    }

    @Override
    public List<VirtualMachine> findMachines(RemoteJobKey key) throws IOException {
        String selector = HuaweiCciPodFactory.KEY_LABEL + "%3D" + VirtualMachineNames.keyHash(key);

        Map<String, ?> body = JsonUtils.readMap(send("GET", podsUri("", "?labelSelector=" + selector), null));

        return HuaweiCciPods.maps(body.get("items"))
            .stream()
            .map(HuaweiCciPods::virtualMachine)
            .toList();
    }

    @Override
    public void deleteMachine(String id) throws IOException {
        sendOrNull("DELETE", podsUri("/" + id, ""));
    }

    /**
     * What the pod's containers say is in the reason of its state already.
     */
    @Override
    public String readConsole(String id) {
        return "";
    }

    @Override
    public void close() {
        httpClient.shutdownNow();
        stagingStorage.close();
        storageHttpClient.close();
    }

    private HttpRequest httpRequest(String method, URI uri, byte[] body) {
        SortedMap<String, String> headers = HuaweiCloudSignature.headers(
            uri, HuaweiCloudSignature.date(clock.instant()), CONTENT_TYPE);

        String projectId = connectionSettings.projectId();

        if (!projectId.isEmpty()) {
            headers.put("x-project-id", projectId);
        }

        HttpRequest.Builder httpRequestBuilder = HttpRequest.newBuilder(uri)
            .timeout(REQUEST_TIMEOUT)
            .header(
                "Authorization",
                HuaweiCloudSignature.authorization(
                    connectionSettings.accessKeyId(), connectionSettings.secretAccessKey(), method, uri, headers,
                    body))
            .method(method, body.length == 0 ? BodyPublishers.noBody() : BodyPublishers.ofByteArray(body));

        headers.forEach((name, value) -> {
            // The client sets this one itself and accepts it from nobody else.
            if (!"host".equals(name)) {
                httpRequestBuilder.header(name, value);
            }
        });

        return httpRequestBuilder.build();
    }

    private URI podsUri(String path, String query) {
        return URI.create(endpoints.container() + "/apis/cci/v2/namespaces/" + namespace + "/pods" + path + query);
    }

    private String send(String method, URI uri, @Nullable Map<String, ?> body) throws IOException {
        byte[] bytes = body == null ? new byte[0] : JsonUtils.write(body)
            .getBytes(StandardCharsets.UTF_8);

        try {
            return sendRepeatedly(method, uri, bytes);
        } catch (InterruptedException exception) {
            Thread.currentThread()
                .interrupt();

            InterruptedIOException interruptedIOException = new InterruptedIOException("Interrupted");

            interruptedIOException.initCause(exception);

            throw interruptedIOException;
        }
    }

    /**
     * Repeats a request that is safe to repeat. A POST is sent once, since the first one may have started a pod.
     */
    private String sendRepeatedly(String method, URI uri, byte[] body) throws IOException, InterruptedException {
        for (int attempt = 1;; attempt++) {
            boolean repeatable = attempt < MAX_ATTEMPTS && !"POST".equals(method);

            try {
                return receive(
                    httpClient.send(httpRequest(method, uri, body), HttpResponse.BodyHandlers.ofInputStream()));
            } catch (HuaweiCloudServiceException exception) {
                int statusCode = exception.getStatusCode();

                if (!repeatable || (statusCode != TOO_MANY_REQUESTS && statusCode / 100 != 5)) {
                    throw exception;
                }
            } catch (IOException exception) {
                if (!repeatable) {
                    throw exception;
                }
            }

            Thread.sleep(retryDelay.multipliedBy(attempt));
        }
    }

    @Nullable
    private String sendOrNull(String method, URI uri) throws IOException {
        try {
            return send(method, uri, null);
        } catch (HuaweiCloudServiceException exception) {
            if (exception.getStatusCode() == HttpURLConnection.HTTP_NOT_FOUND) {
                return null;
            }

            throw exception;
        }
    }

    private static String receive(HttpResponse<InputStream> httpResponse) throws IOException {
        String body;

        try (InputStream inputStream = httpResponse.body()) {
            body = new String(inputStream.readNBytes(MAX_BODY_BYTES), StandardCharsets.UTF_8);
        }

        if (httpResponse.statusCode() / 100 != 2) {
            throw new HuaweiCloudServiceException(describe(body), httpResponse.statusCode());
        }

        return body;
    }

    /**
     * CCI itself answers with a Kubernetes status, and the gateway in front of it with an error code.
     */
    private static String describe(String body) {
        Map<String, ?> error;

        try {
            error = JsonUtils.readMap(body);
        } catch (RuntimeException exception) {
            return NO_REASON;
        }

        String message = HuaweiCciPods.text(error, "message");

        if (message.isEmpty()) {
            message = (HuaweiCciPods.text(error, "error_code") + " " + HuaweiCciPods.text(error, "error_msg")).trim();
        }

        if (message.isEmpty()) {
            return NO_REASON;
        }

        return message.length() > MAX_MESSAGE_LENGTH ? message.substring(0, MAX_MESSAGE_LENGTH) + "..." : message;
    }

    /**
     * @param pathStyleAccess whether the bucket is part of the storage address's path and not of its host name
     */
    record Endpoints(URI container, URI storage, boolean pathStyleAccess) {
    }
}
