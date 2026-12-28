/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.component.http.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.component.test.ComponentJobTestExecutor;
import com.bytechef.platform.component.test.annotation.ComponentIntTest;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/**
 * @author Ivica Cardic
 */
@ComponentIntTest
@TestPropertySource(properties = "bytechef.component.http.allowed-private-hosts=127.0.0.1")
@Timeout(60)
class HttpClientIntTest {

    private static final Base64.Encoder ENCODER = Base64.getEncoder();

    @Autowired
    private ComponentJobTestExecutor componentJobTestExecutor;

    private RecordApi recordApi;

    @BeforeEach
    void beforeEach() throws IOException {
        recordApi = new RecordApi();
    }

    @AfterEach
    void afterEach() {
        recordApi.stop();
    }

    @Test
    void testDroppedResponseFailsStepAfterOneRequest() {
        assertThatThrownBy(
            () -> componentJobTestExecutor.execute(
                getWorkflowId("http-client_v2_idempotency_key"), getInputs(true)))
                    .isInstanceOf(ExecutionException.class);

        assertThat(recordApi.requestKeys).hasSize(1);
        assertThat(recordApi.records).hasSize(1);
    }

    @Test
    void testRetryDoesNotCreateSecondRecord() {
        Job job = componentJobTestExecutor.execute(
            getWorkflowId("http-client_v2_idempotency_key_retry"), getInputs(true));

        assertOneRecordAfterTwoRequests(job);
    }

    @Test
    void testRestartDoesNotCreateSecondRecord() {
        Job job = componentJobTestExecutor.executeAndRestart(
            getWorkflowId("http-client_v2_idempotency_key"), getInputs(true));

        assertOneRecordAfterTwoRequests(job);
    }

    @Test
    void testRetryCreatesSecondRecordWithoutIdempotencyKey() {
        Job job = componentJobTestExecutor.execute(
            getWorkflowId("http-client_v2_idempotency_key_retry"), getInputs(false));

        assertTwoRecordsAfterTwoRequests(job);
    }

    @Test
    void testRestartCreatesSecondRecordWithoutIdempotencyKey() {
        Job job = componentJobTestExecutor.executeAndRestart(
            getWorkflowId("http-client_v2_idempotency_key"), getInputs(false));

        assertTwoRecordsAfterTwoRequests(job);
    }

    private void assertOneRecordAfterTwoRequests(Job job) {
        assertThat(job.getStatus()).isEqualTo(Job.Status.COMPLETED);
        assertThat(recordApi.requestKeys).hasSize(2)
            .doesNotContain(RecordApi.NO_KEY);
        assertThat(recordApi.records).containsExactly(recordApi.requestKeys.getFirst());
    }

    private void assertTwoRecordsAfterTwoRequests(Job job) {
        assertThat(job.getStatus()).isEqualTo(Job.Status.COMPLETED);
        assertThat(recordApi.requestKeys).containsExactly(RecordApi.NO_KEY, RecordApi.NO_KEY);
        assertThat(recordApi.records).hasSize(2);
    }

    private Map<String, Object> getInputs(boolean sendIdempotencyKey) {
        return Map.of("sendIdempotencyKey", sendIdempotencyKey, "uri", recordApi.getUri());
    }

    private static String getWorkflowId(String workflowName) {
        return ENCODER.encodeToString(workflowName.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Stores a record for each new key, and for each request without a key. It stores the first record but closes the
     * connection without an answer.
     */
    private static final class RecordApi {

        private static final String NO_KEY = "";

        private final HttpServer httpServer;
        private final List<String> records = new CopyOnWriteArrayList<>();
        private final List<String> requestKeys = new CopyOnWriteArrayList<>();

        private RecordApi() throws IOException {
            httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

            httpServer.createContext("/records", this::handle);
            httpServer.start();
        }

        private String getUri() {
            InetSocketAddress socketAddress = httpServer.getAddress();

            InetAddress address = socketAddress.getAddress();

            return "http://" + address.getHostAddress() + ":" + socketAddress.getPort() + "/records";
        }

        private void handle(HttpExchange httpExchange) throws IOException {
            try (httpExchange; InputStream inputStream = httpExchange.getRequestBody()) {
                inputStream.readAllBytes();

                Headers headers = httpExchange.getRequestHeaders();

                String key = headers.getFirst("Idempotency-Key");

                requestKeys.add(key == null ? NO_KEY : key);

                if (key == null) {
                    records.add(UUID.randomUUID()
                        .toString());
                } else if (!records.contains(key)) {
                    records.add(key);
                }

                if (requestKeys.size() == 1) {
                    return;
                }

                byte[] response = "{\"created\": true}".getBytes(StandardCharsets.UTF_8);

                httpExchange.sendResponseHeaders(200, response.length);

                OutputStream outputStream = httpExchange.getResponseBody();

                outputStream.write(response);
            }
        }

        private void stop() {
            httpServer.stop(0);
        }
    }
}
