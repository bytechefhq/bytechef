/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.api.client.http.HttpResponseException;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.services.batch.v1.model.Job;
import com.google.api.services.compute.model.Instance;
import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Checks what the operations put on the wire, against a local server that answers as the APIs do.
 *
 * @author Ivica Cardic
 * @version ee
 */
class ApiGoogleCloudOperationsTest {

    private final Deque<Answer> answers = new ArrayDeque<>();
    private HttpServer httpServer;
    private ApiGoogleCloudOperations operations;
    private final List<String> requests = new ArrayList<>();

    @BeforeEach
    void beforeEach() throws IOException {
        httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        httpServer.createContext("/", httpExchange -> {
            String body = readBody(httpExchange);

            assertThat(httpExchange.getRequestHeaders()
                .getFirst("Authorization")).isEqualTo("Bearer token-1");

            requests.add(httpExchange.getRequestMethod() + " " + httpExchange.getRequestURI() + " " + body);

            Answer answer = answers.remove();

            byte[] bytes = answer.body()
                .getBytes(StandardCharsets.UTF_8);

            httpExchange.getResponseHeaders()
                .add("Content-Type", "application/json");
            httpExchange.sendResponseHeaders(answer.status(), bytes.length == 0 ? -1 : bytes.length);
            httpExchange.getResponseBody()
                .write(bytes);
            httpExchange.close();
        });

        httpServer.start();

        operations = new ApiGoogleCloudOperations(
            new NetHttpTransport(),
            GoogleCredentials.create(
                new AccessToken(
                    "token-1", Date.from(Instant.now()
                        .plusSeconds(3600)))),
            new GoogleCloudConnectionSettings(GoogleCloudTestSupport.serviceAccountKey(), null).credentials(),
            "europe-west1",
            "http://127.0.0.1:" + httpServer.getAddress()
                .getPort() + "/");
    }

    @AfterEach
    void afterEach() {
        operations.close();
        httpServer.stop(0);
    }

    @Test
    void testABusyReadIsRepeatedAndAMissingOneIsNull() throws IOException {
        answers.add(new Answer(503, "{}"));
        answers.add(new Answer(200, "{\"name\": \"j\", \"uid\": \"u-1\"}"));
        answers.add(new Answer(404, "{}"));

        String name = GoogleCloudTestSupport.PARENT + "/jobs/j";

        assertThat(operations.getBatchJob(name)
            .getUid()).isEqualTo("u-1");
        assertThat(operations.getBatchJob(name)).isNull();
        assertThat(requests).hasSize(3)
            .allMatch(request -> request.startsWith("GET /v1/" + name));
    }

    @Test
    void testACreateIsNeverRepeated() {
        answers.add(new Answer(503, "{\"error\": {\"code\": 503, \"message\": \"busy\"}}"));

        assertThatThrownBy(
            () -> operations.createBatchJob(GoogleCloudTestSupport.PARENT, "job-1", new Job()))
                .isInstanceOfSatisfying(
                    HttpResponseException.class,
                    exception -> assertThat(GoogleCloudErrors.describe(exception)).isEqualTo("busy (HTTP 503)"));

        assertThat(requests).containsExactly(
            "POST /v1/" + GoogleCloudTestSupport.PARENT + "/jobs?jobId=job-1 {}");
    }

    @Test
    void testListingFollowsThePages() throws IOException {
        answers.add(new Answer(200, "{\"jobs\": [{\"name\": \"a\"}], \"nextPageToken\": \"p2\"}"));
        answers.add(new Answer(200, "{\"jobs\": [{\"name\": \"b\"}]}"));

        assertThat(operations.listBatchJobs(GoogleCloudTestSupport.PARENT, "labels.bytechef-key=k"))
            .extracting(Job::getName)
            .containsExactly("a", "b");
        assertThat(requests.getFirst()).contains("filter=labels.bytechef-key%3Dk");
        assertThat(requests.getLast()).contains("pageToken=p2");
    }

    @Test
    void testALogIsReadNewestFirstAndReturnedOldestFirst() throws IOException {
        answers.add(
            new Answer(
                200, "{\"entries\": [{\"jsonPayload\": {\"total\": 2}}, {\"textPayload\": \"first\\n\"}]}"));

        assertThat(operations.readLog("acme-project", "labels.job_uid=\"u\"", 50)).containsExactly(
            "first", "{\"total\":2}");
        assertThat(requests.getFirst()).startsWith("POST /v2/entries:list")
            .contains("projects/acme-project")
            .contains("timestamp desc");
    }

    @Test
    void testCloudRunCalls() throws IOException {
        String name = GoogleCloudTestSupport.PARENT + "/jobs/j";

        answers.add(new Answer(200, "{\"name\": \"o\", \"metadata\": {\"name\": \"e\"}}"));
        answers.add(new Answer(200, "{\"tasks\": [{\"lastAttemptResult\": {\"exitCode\": 3}}]}"));
        answers.add(new Answer(404, "{}"));

        assertThat(operations.runJob(name)
            .getMetadata()).containsEntry("name", "e");
        assertThat(operations.listRunTasks(name + "/executions/e")
            .getFirst()
            .getLastAttemptResult()
            .getExitCode()).isEqualTo(3);

        operations.deleteRunJob(name);

        assertThat(requests).satisfiesExactly(
            request -> assertThat(request).startsWith("POST /v2/" + name + ":run"),
            request -> assertThat(request).startsWith("GET /v2/" + name + "/executions/e/tasks"),
            request -> assertThat(request).startsWith("DELETE /v2/" + name));
    }

    @Test
    void testComputeEngineCalls() throws IOException {
        answers.add(new Answer(200, "{\"name\": \"o\", \"status\": \"RUNNING\"}"));
        answers.add(new Answer(200, "{\"name\": \"o\", \"status\": \"DONE\"}"));
        answers.add(new Answer(200, "{\"items\": [{\"name\": \"m-1\"}]}"));
        answers.add(new Answer(404, "{}"));
        answers.add(new Answer(200, "{\"contents\": \"booting\"}"));
        answers.add(new Answer(404, "{}"));

        String zone = "europe-west1-b";

        assertThat(operations.insertInstance("acme-project", zone, new Instance().setName("m-1"))
            .getStatus()).isEqualTo("RUNNING");
        assertThat(operations.getZoneOperation("acme-project", zone, "o")
            .getStatus()).isEqualTo("DONE");
        assertThat(operations.listInstances("acme-project", zone, "labels.bytechef-key=k"))
            .extracting(Instance::getName)
            .containsExactly("m-1");
        assertThat(operations.getInstance("acme-project", zone, "m-2")).isNull();
        assertThat(operations.readSerialPort("acme-project", zone, "m-1")).isEqualTo("booting");

        operations.deleteInstance("acme-project", zone, "m-1");

        String path = "/compute/v1/projects/acme-project/zones/europe-west1-b/";

        assertThat(requests).satisfiesExactly(
            request -> assertThat(request).isEqualTo("POST " + path + "instances {\"name\":\"m-1\"}"),
            request -> assertThat(request).startsWith("GET " + path + "operations/o"),
            request -> assertThat(request).startsWith("GET " + path + "instances?filter=labels.bytechef-key%3Dk"),
            request -> assertThat(request).startsWith("GET " + path + "instances/m-2"),
            request -> assertThat(request).startsWith("GET " + path + "instances/m-1/serialPort"),
            request -> assertThat(request).startsWith("DELETE " + path + "instances/m-1"));
    }

    @Test
    void testAnUploadFailureIsReported(@TempDir Path tempDir) throws IOException {
        Path file = Files.writeString(tempDir.resolve("input.tar"), "tar");

        answers.add(new Answer(403, "{\"error\": {\"code\": 403, \"message\": \"no access\"}}"));

        assertThatThrownBy(() -> operations.putObject("acme-staging", "bytechef/j/input.tar", file))
            .isInstanceOfSatisfying(
                HttpResponseException.class,
                exception -> assertThat(GoogleCloudErrors.describe(exception)).isEqualTo("no access (HTTP 403)"));
    }

    private static String readBody(HttpExchange httpExchange) throws IOException {
        byte[] bytes = httpExchange.getRequestBody()
            .readAllBytes();

        if (!"gzip".equals(httpExchange.getRequestHeaders()
            .getFirst("Content-Encoding"))) {

            return new String(bytes, StandardCharsets.UTF_8);
        }

        try (GZIPInputStream inputStream = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private record Answer(int status, String body) {
    }
}
