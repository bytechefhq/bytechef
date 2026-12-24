/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.component.runner.azure.batch.exception.AzureServiceException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Checks what the Batch calls put on the wire, against a local server that answers as the service does.
 *
 * @author Ivica Cardic
 * @version ee
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class RestAzureBatchOperationsTest {

    private final Deque<Answer> answers = new ArrayDeque<>();
    private HttpServer httpServer;
    private RestAzureBatchOperations operations;
    private final List<Request> requests = new ArrayList<>();

    @BeforeEach
    void beforeEach() throws IOException {
        httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        httpServer.createContext("/", this::handle);
        httpServer.start();

        String endpoint = "http://localhost:" + httpServer.getAddress()
            .getPort();

        operations = new RestAzureBatchOperations(
            new AzureConnectionSettings(
                endpoint, AzureTestSupport.key("batch-key"), "acmestorage", AzureTestSupport.key("storage-key"),
                endpoint, "", "", "", ""),
            Clock.fixed(Instant.parse("2026-01-02T03:04:05Z"), ZoneOffset.UTC), Duration.ofMillis(1));
    }

    @AfterEach
    void afterEach() {
        operations.close();
        httpServer.stop(0);
    }

    @Test
    void testCreateJobIsSigned() throws Exception {
        answers.add(new Answer(201, ""));

        operations.createJob(Map.of("id", "job-1"));

        Request request = requests.getFirst();

        assertThat(request.line()).isEqualTo("POST /jobs?api-version=2025-06-01");
        assertThat(request.body()).isEqualTo("{\"id\":\"job-1\"}");
        assertThat(request.date()).isEqualTo("Fri, 02 Jan 2026 03:04:05 GMT");
        assertThat(request.contentType()).isEqualTo("application/json; odata=minimalmetadata");
        assertThat(request.authorization())
            .isEqualTo("SharedKey localhost:ypyCRvvNLRD9cpRjdS/+sTJEQJ/SdUeKoJlmaTEgqu4=");
    }

    @Test
    void testACreateIsNotRepeatedAndExplainsTheRefusal() {
        answers.add(
            new Answer(
                503, """
                    {"code": "ServerBusy", "message": {"value": "Try later.\\nRequestId: 1"},
                     "values": [{"key": "PoolId", "value": "p"}]}
                    """));

        assertThatThrownBy(() -> operations.createJob(Map.of("id", "job-1")))
            .isInstanceOf(AzureServiceException.class)
            .hasMessage("ServerBusy: Try later.; PoolId: p (HTTP 503)");

        assertThat(requests).hasSize(1);
    }

    @Test
    void testGetTaskIsRepeatedWhileTheServiceIsBusy() throws Exception {
        answers.add(new Answer(503, ""));
        answers.add(
            new Answer(
                200, """
                    {"state": "Completed", "executionInfo": {"exitCode": 2, "failureInfo": {
                     "category": "usererror", "code": "FailureExitCode", "message": "The task exited with 2",
                     "details": [{"name": "Message", "value": "x"}]}}}
                    """));
        answers.add(new Answer(404, ""));

        AzureBatchOperations.BatchTask task = operations.getTask("job-1", "main");

        assertThat(task).isEqualTo(
            new AzureBatchOperations.BatchTask(
                "completed", 2, "FailureExitCode: The task exited with 2; Message: x"));
        assertThat(operations.getTask("job-1", "main")).isNull();
    }

    @Test
    void testListJobs() throws Exception {
        answers.add(
            new Answer(200, "{\"value\": [{\"id\": \"b-1\", \"creationTime\": \"t\", \"state\": \"active\"}]}"));

        assertThat(operations.listJobs("b-")).containsExactly(new AzureBatchOperations.BatchJob("b-1", "t", "active"));

        Request request = requests.getFirst();

        assertThat(request.line()).isEqualTo(
            "GET /jobs?api-version=2025-06-01&$filter=startswith%28id%2C%27b-%27%29" +
                "&$select=id%2CcreationTime%2Cstate");
        assertThat(request.authorization())
            .isEqualTo("SharedKey localhost:eHkAo7ZjMAMA27mgSyuNoPfpeqnLPDNAiVm39UXQFI8=");
    }

    @Test
    void testReadTaskFileAsksForTheRestOfTheFile() throws Exception {
        answers.add(new Answer(206, "more"));
        answers.add(new Answer(416, ""));
        answers.add(new Answer(404, ""));
        answers.add(new Answer(409, ""));

        assertThat(operations.readTaskFile("job-1", "main", "stdout.txt", 5)).asString()
            .isEqualTo("more");
        assertThat(requests.getFirst()
            .range()).isEqualTo("bytes=5-1048580");
        assertThat(requests.getFirst()
            .authorization()).isEqualTo("SharedKey localhost:9xA44fvESIu+uMUo4YrRUNL4zlPjc1023FSeyXHw790=");

        for (int index = 0; index < 3; index++) {
            assertThat(operations.readTaskFile("job-1", "main", "stdout.txt", 9)).isEmpty();
        }
    }

    @Test
    void testEndAndDeleteJob() throws Exception {
        answers.add(new Answer(200, ""));
        answers.add(new Answer(202, ""));
        answers.add(new Answer(404, ""));

        operations.endJobWithItsTask("job-1");
        operations.deleteJob("job-1");
        operations.deleteJob("job-1");

        assertThat(requests).extracting(Request::line)
            .containsExactly(
                "PATCH /jobs/job-1?api-version=2025-06-01", "DELETE /jobs/job-1?api-version=2025-06-01",
                "DELETE /jobs/job-1?api-version=2025-06-01");
        assertThat(requests.getFirst()
            .body()).isEqualTo("{\"onAllTasksComplete\":\"terminatejob\"}");
    }

    private void handle(HttpExchange httpExchange) throws IOException {
        String body = new String(httpExchange.getRequestBody()
            .readAllBytes(), StandardCharsets.UTF_8);

        requests.add(
            new Request(
                httpExchange.getRequestMethod() + " " + httpExchange.getRequestURI(), body,
                httpExchange.getRequestHeaders()
                    .getFirst("Authorization"),
                httpExchange.getRequestHeaders()
                    .getFirst("Content-Type"),
                httpExchange.getRequestHeaders()
                    .getFirst("ocp-date"),
                httpExchange.getRequestHeaders()
                    .getFirst("ocp-range")));

        Answer answer = answers.remove();

        byte[] bytes = answer.body()
            .getBytes(StandardCharsets.UTF_8);

        httpExchange.sendResponseHeaders(answer.status(), bytes.length == 0 ? -1 : bytes.length);

        if (bytes.length > 0) {
            httpExchange.getResponseBody()
                .write(bytes);
        }

        httpExchange.close();
    }

    private record Answer(int status, String body) {
    }

    private record Request(
        String line, String body, String authorization, String contentType, String date, String range) {
    }
}
