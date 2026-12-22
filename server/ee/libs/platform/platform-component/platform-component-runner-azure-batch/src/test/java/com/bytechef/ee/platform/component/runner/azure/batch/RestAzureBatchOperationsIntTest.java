/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.concurrent.TimeUnit;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Runs the storage operations against Microsoft's emulator, which checks every signature.
 *
 * @author Ivica Cardic
 * @version ee
 */
@Timeout(value = 5, unit = TimeUnit.MINUTES)
class RestAzureBatchOperationsIntTest {

    private static final String ACCOUNT_KEY = AzureTestSupport.key("an account key for the emulator");
    private static final String CONTAINER = "staging";

    private static GenericContainer<?> azurite;
    private static AzureConnectionSettings connectionSettings;

    @BeforeAll
    @Timeout(value = 5, unit = TimeUnit.MINUTES)
    @SuppressWarnings("PMD.AvoidUsingHardCodedIP")
    static void beforeAll() throws Exception {
        assumeTrue(
            DockerClientFactory.instance()
                .isDockerAvailable(),
            "no docker daemon, so the emulator cannot start");

        azurite = new GenericContainer<>(DockerImageName.parse("mcr.microsoft.com/azure-storage/azurite:3.35.0"))
            .withCommand("azurite-blob", "--blobHost", "0.0.0.0", "--skipApiVersionCheck")
            .withEnv("AZURITE_ACCOUNTS", "acmestorage:" + ACCOUNT_KEY)
            .withExposedPorts(10000);

        azurite.start();

        String endpoint = "http://%s:%d/acmestorage".formatted(azurite.getHost(), azurite.getMappedPort(10000));

        connectionSettings = new AzureConnectionSettings(
            "http://localhost", ACCOUNT_KEY, "acmestorage", ACCOUNT_KEY, endpoint, "", "", "", "");

        createContainer(endpoint);
    }

    @AfterAll
    static void afterAll() {
        if (azurite != null) {
            azurite.stop();
        }
    }

    @Test
    void testABlobIsStoredReadAndDeleted(@TempDir Path tempDir) throws Exception {
        Path file = Files.write(tempDir.resolve("input.tar"), new byte[3 * 1024 * 1024]);

        try (RestAzureBatchOperations operations = new RestAzureBatchOperations(connectionSettings)) {
            String blob = "bytechef/job-1/input.tar";

            assertThat(operations.blobExists(CONTAINER, blob)).isFalse();
            assertThat(operations.getBlob(CONTAINER, blob)).isNull();

            operations.putBlob(CONTAINER, blob, file);

            assertThat(operations.blobExists(CONTAINER, blob)).isTrue();

            try (InputStream inputStream = operations.getBlob(CONTAINER, blob);
                InputStream expectedInputStream = Files.newInputStream(file)) {

                assertThat(inputStream).hasSameContentAs(expectedInputStream);
            }

            operations.deleteBlob(CONTAINER, blob);
            operations.deleteBlob(CONTAINER, blob);

            assertThat(operations.blobExists(CONTAINER, blob)).isFalse();
        }
    }

    @Test
    void testTheUrlsBatchReceivesAllowOnlyWhatItNeeds() throws Exception {
        try (RestAzureBatchOperations operations = new RestAzureBatchOperations(
            connectionSettings, Clock.systemUTC(), Duration.ofMillis(10))) {

            String[] containerUrl = operations.signedContainerUrl(CONTAINER, Duration.ofMinutes(5))
                .split("\\?");

            String uploadUrl = containerUrl[0] + "/bytechef/job-2/output.tar?" + containerUrl[1];

            assertThat(status("PUT", uploadUrl)).isEqualTo(201);
            assertThat(status("GET", uploadUrl)).isEqualTo(403);

            String downloadUrl = operations.signedBlobUrl(
                CONTAINER, "bytechef/job-2/output.tar", Duration.ofMinutes(5));

            assertThat(status("GET", downloadUrl)).isEqualTo(200);
            assertThat(status("PUT", downloadUrl)).isEqualTo(403);
            assertThat(
                status(
                    "GET", operations.signedBlobUrl(
                        CONTAINER, "bytechef/job-2/output.tar", Duration.ofMinutes(-5)))).isEqualTo(403);
        }
    }

    /**
     * A service signature cannot create a container, so this one is made with an account signature.
     */
    private static void createContainer(String endpoint) throws Exception {
        String signature = accountSignature();

        assertThat(status("PUT", endpoint + "/" + CONTAINER + "?restype=container&" + signature)).isEqualTo(201);
    }

    private static String accountSignature() throws Exception {
        String expiry = Instant.now()
            .plusSeconds(600)
            .truncatedTo(ChronoUnit.SECONDS)
            .toString();

        String stringToSign = String.join(
            "\n", "acmestorage", "c", "b", "c", "", expiry, "", "", "2022-11-02", "", "");

        Mac mac = Mac.getInstance("HmacSHA256");

        mac.init(
            new SecretKeySpec(
                Base64.getDecoder()
                    .decode(ACCOUNT_KEY),
                "HmacSHA256"));

        String signature = Base64.getEncoder()
            .encodeToString(mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8)));

        return "sv=2022-11-02&ss=b&srt=c&sp=c&se=" + URLEncoder.encode(expiry, StandardCharsets.UTF_8) + "&sig=" +
            URLEncoder.encode(signature, StandardCharsets.UTF_8);
    }

    private static int status(String method, String url) throws Exception {
        try (HttpClient httpClient = HttpClient.newHttpClient()) {
            HttpRequest.Builder httpRequestBuilder = HttpRequest.newBuilder(URI.create(url))
                .method(
                    method, "PUT".equals(method)
                        ? HttpRequest.BodyPublishers.ofString(url.contains("restype") ? "" : "tar")
                        : HttpRequest.BodyPublishers.noBody());

            if (!url.contains("restype")) {
                httpRequestBuilder.header("x-ms-blob-type", "BlockBlob");
            }

            return httpClient.send(httpRequestBuilder.build(), HttpResponse.BodyHandlers.discarding())
                .statusCode();
        }
    }
}
