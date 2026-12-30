/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

/**
 * Runs the Cloud Storage operations against an emulator. It does not check signed URLs, which
 * {@link GoogleCloudStorageUrlSignerTest} covers.
 *
 * @author Ivica Cardic
 * @version ee
 */
@Timeout(value = 5, unit = TimeUnit.MINUTES)
class ApiGoogleCloudOperationsIntTest {

    private static final String BUCKET = "acme-staging";

    @Test
    void testAnObjectIsStoredReadAndDeleted(@TempDir Path tempDir) throws Exception {
        assumeTrue(
            DockerClientFactory.instance()
                .isDockerAvailable(),
            "no docker daemon, so the emulator cannot start");

        try (GenericContainer<?> container = new GenericContainer<>(
            DockerImageName.parse("fsouza/fake-gcs-server:1.52.2"))) {

            container.withCommand("-scheme", "http", "-backend", "memory")
                .withExposedPorts(4443)
                .waitingFor(Wait.forHttp("/storage/v1/b"))
                .start();

            String rootUrl = "http://%s:%d/".formatted(container.getHost(), container.getMappedPort(4443));

            // The emulator puts its own address into the upload session unless it is told the public one.
            put(rootUrl + "_internal/config", "{\"externalUrl\": \"%s\"}".formatted(
                rootUrl.substring(0, rootUrl.length() - 1)), "PUT");
            put(rootUrl + "storage/v1/b?project=acme", "{\"name\": \"%s\"}".formatted(BUCKET), "POST");

            Path file = Files.write(tempDir.resolve("input.tar"), new byte[3 * 1024 * 1024]);

            try (ApiGoogleCloudOperations operations = operations(rootUrl)) {
                String object = "bytechef/job-1/input.tar";

                assertThat(operations.objectExists(BUCKET, object)).isFalse();
                assertThat(operations.getObject(BUCKET, object)).isNull();

                operations.putObject(BUCKET, object, file);

                assertThat(operations.objectExists(BUCKET, object)).isTrue();

                try (InputStream inputStream = operations.getObject(BUCKET, object)) {
                    assertThat(inputStream).hasSameContentAs(Files.newInputStream(file));
                }

                operations.deleteObject(BUCKET, object);
                operations.deleteObject(BUCKET, object);

                assertThat(operations.objectExists(BUCKET, object)).isFalse();
            }
        }
    }

    private static ApiGoogleCloudOperations operations(String rootUrl) {
        AccessToken accessToken = new AccessToken(
            "token", Date.from(Instant.now()
                .plusSeconds(3600)));

        return new ApiGoogleCloudOperations(
            new NetHttpTransport(), GoogleCredentials.create(accessToken),
            new GoogleCloudConnectionSettings(GoogleCloudTestSupport.serviceAccountKey(), null).credentials(),
            "europe-west1", rootUrl);
    }

    private static void put(String url, String body, String method) throws Exception {
        try (HttpClient httpClient = HttpClient.newHttpClient()) {
            HttpResponse<String> httpResponse = httpClient.send(
                HttpRequest.newBuilder(URI.create(url))
                    .header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body))
                    .build(),
                HttpResponse.BodyHandlers.ofString());

            assertThat(httpResponse.statusCode()).isEqualTo(200);
        }
    }
}
