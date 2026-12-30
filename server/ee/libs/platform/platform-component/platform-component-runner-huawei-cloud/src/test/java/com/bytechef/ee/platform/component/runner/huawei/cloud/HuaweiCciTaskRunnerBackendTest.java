/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.huawei.cloud;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.runner.TaskRunnerRequest;
import com.bytechef.platform.component.runner.remote.CleanupMode;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobContext;
import com.bytechef.platform.component.runner.remote.RemoteJobExit;
import com.bytechef.platform.component.runner.remote.RemoteJobHandle;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import com.bytechef.platform.component.runner.remote.RemoteLogSink;
import com.bytechef.platform.component.runner.remote.RemotePullPolicy;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Runs the backend against a local server in place of CCI and OBS.
 *
 * @author Ivica Cardic
 * @version ee
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class HuaweiCciTaskRunnerBackendTest {

    private static final RemoteJobKey KEY = new RemoteJobKey("public-100-7", 100L);
    private static final String PODS = "/apis/cci/v2/namespaces/tasks/pods";

    private final Map<String, Object> connection = new HashMap<>(
        Map.of("accessKeyId", "ak", "projectId", "p-1", "region", "eu-west-101", "secretAccessKey", "sk"));
    private final Map<String, Answer> failures = new HashMap<>();
    private final Map<String, byte[]> objects = new ConcurrentHashMap<>();
    private final Map<String, Object> parameters = new HashMap<>(
        Map.of("bucket", "acme-staging", "completionCheckInterval", "PT0.01S", "namespace", "tasks"));
    private final Map<String, Map<String, Object>> pods = new TreeMap<>();
    private final List<String> requests = new CopyOnWriteArrayList<>();

    private HuaweiCciTaskRunnerBackend backend;
    private HttpServer httpServer;

    @BeforeEach
    void beforeEach() throws IOException {
        httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        httpServer.createContext("/", this::handle);
        httpServer.start();

        URI endpoint = URI.create("http://localhost:" + httpServer.getAddress()
            .getPort());

        backend = new HuaweiCciTaskRunnerBackend(
            (connectionSettings, namespace, bucket, runnerSettings) -> new HuaweiCciOperations(
                connectionSettings, namespace, bucket, runnerSettings,
                new HuaweiCciOperations.Endpoints(endpoint, endpoint, true), Clock.systemUTC(), Duration.ofMillis(1)),
            Duration.ofMillis(1));
    }

    @AfterEach
    void afterEach() {
        httpServer.stop(0);
    }

    @Test
    void testAddresses() {
        HuaweiCloudConnectionSettings connectionSettings = HuaweiCloudConnectionSettings.of(
            new ComponentConnection("huaweiCloud", 1, 1L, connection, null));

        assertThat(connectionSettings.containerEndpoint()).hasToString("https://cci.eu-west-101.myhuaweicloud.com");
        assertThat(connectionSettings.storageEndpoint()).hasToString("https://obs.eu-west-101.myhuaweicloud.com");
        assertThat(connectionSettings.toString()).doesNotContain("=ak", "=sk");
    }

    @ParameterizedTest
    @CsvSource({
        "bucket,X", "namespace,A/b", "cpu,64", "cpu,0.1", "cpu,many", "memory,8", "imagePullSecret,A b"
    })
    void testValidateRefusesAnUnusableParameter(String name, String value) {
        validate();

        parameters.put(name, value);

        assertThatThrownBy(this::validate).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("huawei-cci");
    }

    @ParameterizedTest
    @CsvSource({
        "accessKeyId,''", "secretAccessKey,''", "region,a.b/c", "endpointSuffix,evil/com", "projectId,a b"
    })
    void testValidateRefusesAnUnusableConnection(String name, String value) {
        connection.put(name, value);

        assertThatThrownBy(this::validate).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("The huaweiCloud connection needs");
    }

    @ParameterizedTest
    @CsvSource({
        "0.5,1,1.00_2.0", "0.25,0.25,0.50_1.0", "1.75,3.5,2.00_4.0", "2,16,4.00_17.0", "4,1,8.00_8.0"
    })
    void testThePodSizeHoldsBothContainers(String cpu, String memory, String podSize) {
        parameters.putAll(Map.of("cpu", cpu, "memory", memory));

        assertThat(HuaweiCciRunnerSettings.of("python", ParametersFactory.create(parameters))
            .podSize()).isEqualTo(podSize);
    }

    @Test
    void testSubmitStartsAPodThatMovesItsOwnFiles() throws Exception {
        parameters.put("imagePullSecret", "registry");

        RemoteJobHandle handle = submit();

        String pod = JsonUtils.write(pods.get(handle.id()));

        assertThat(pod).contains(
            "\"activeDeadlineSeconds\":4200", "\"restartPolicy\":\"Never\"", "\"cpu\":\"500m\"",
            "\"memory\":\"1024Mi\"", "\"resource.cci.io/pod-size-specs\":\"1.00_2.0\"",
            "\"imagePullSecrets\":[{\"name\":\"registry\"}]", "/bytechef/stage/run.sh")
            .doesNotContain("hello", "output.tar", "\"sk\"");

        String script = new String(
            objects.get("/acme-staging/bytechef/" + handle.id() + "/run.sh"), StandardCharsets.UTF_8);

        assertThat(script).contains("'GREETING=hello' 'python3' '/bytechef/work/script.py'");
        assertThat(requests).contains("POST " + PODS + " p-1");
    }

    @Test
    void testARefusedPodIsReportedAndCleanedUp() {
        failures.put("POST " + PODS, new Answer(404, "{\"message\": \"namespaces \\\"tasks\\\" not found\"}"));

        assertThatThrownBy(this::submit).isInstanceOf(IllegalStateException.class)
            .hasMessage(
                "The huawei-cci runner failed while starting the machine: namespaces \"tasks\" not found (HTTP 404)");
        assertThat(objects).isEmpty();
    }

    @Test
    void testARefusalOfTheGatewayIsReported() {
        failures.put(
            "POST " + PODS, new Answer(401, "{\"error_code\": \"APIGW.0301\", \"error_msg\": \"Incorrect IAM\"}"));

        assertThatThrownBy(this::submit).hasMessageEndingWith("APIGW.0301 Incorrect IAM (HTTP 401)");
    }

    @Test
    void testARunIsFoundFollowedAndDeleted() throws Exception {
        RemoteJobHandle handle = submit();

        assertThat(backend.find(KEY, context())).contains(handle);
        assertThat(requests.stream()
            .filter(request -> request.contains("labelSelector"))
            .findFirst()
            .orElseThrow()).matches("GET .*\\?labelSelector=bytechef-key%3D[0-9a-f]{32} p-1");

        objects.put("/acme-staging/bytechef/" + handle.id() + "/exit", "0".getBytes(StandardCharsets.UTF_8));

        assertThat(await(handle)).isEqualTo(RemoteJobExit.of(0));

        backend.cleanup(handle, CleanupMode.DELETE, context());

        assertThat(pods).isEmpty();
        assertThat(objects).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = {
            "Running|terminated|137|OOMKilled||container main OOMKilled",
            "Pending|waiting||ImagePullBackOff|no such image|container main ImagePullBackOff: no such image",
            "Failed|terminated|1|Error|no space|container main Error: no space"
        })
    void testAPodWhoseCodeCannotFinishEndsTheTask(
        String phase, String containerState, Integer exitCode, String reason, String message, String expected)
        throws Exception {

        RemoteJobHandle handle = submit();

        Map<String, Object> state = new HashMap<>(Map.of("reason", reason));

        state.put("exitCode", exitCode);
        state.put("message", message);

        pods.get(handle.id())
            .put(
                "status",
                Map.of(
                    "containerStatuses", List.of(Map.of("name", "main", "state", Map.of(containerState, state))),
                    "phase", phase));

        assertThat(await(handle).reason()).endsWith("phase " + phase + ", " + expected);
    }

    @Test
    void testAPodThatFindsNoPlaceSaysSo() throws Exception {
        RemoteJobHandle handle = submit();

        pods.get(handle.id())
            .put(
                "status",
                Map.of(
                    "conditions",
                    List.of(
                        Map.of(
                            "message", "no IP address left", "reason", "Unschedulable", "status", "False", "type",
                            "PodScheduled")),
                    "phase", "Pending"));

        assertThatThrownBy(
            () -> backend.await(
                handle, Deadline.after(Duration.ofMillis(1)), deadline(), mock(RemoteLogSink.class), context()))
                    .hasMessageContaining("Unschedulable: no IP address left");
    }

    private RemoteJobExit await(RemoteJobHandle handle) throws InterruptedException {
        return backend.await(handle, deadline(), deadline(), mock(RemoteLogSink.class), context());
    }

    private RemoteJobContext context() {
        return new RemoteJobContext(
            new ComponentConnection("huaweiCloud", 1, 1L, connection, null), Map.of(), null,
            ParametersFactory.create(parameters), 1024 * 1024, Duration.ofHours(1));
    }

    private static Deadline deadline() {
        return Deadline.after(Duration.ofMinutes(1));
    }

    private void handle(HttpExchange httpExchange) throws IOException {
        URI uri = httpExchange.getRequestURI();
        String method = httpExchange.getRequestMethod();
        String path = uri.getPath();
        byte[] body = httpExchange.getRequestBody()
            .readAllBytes();

        String authorization = httpExchange.getRequestHeaders()
            .getFirst("Authorization");

        requests.add(
            method + " " + uri + " " + httpExchange.getRequestHeaders()
                .getFirst("x-project-id"));

        Answer answer = failures.get(method + " " + path);

        if (answer == null) {
            answer = path.startsWith(PODS) ? managePods(method, path, body) : manageObjects(method, path, body);
        }

        if (path.startsWith(PODS)
            && !authorization.startsWith("SDK-HMAC-SHA256 Access=ak, SignedHeaders=content-type;")) {
            answer = new Answer(401, "");
        }

        byte[] bytes = answer.body()
            .getBytes(StandardCharsets.UTF_8);

        httpExchange.sendResponseHeaders(answer.status(), bytes.length == 0 || "HEAD".equals(method)
            ? -1 : bytes.length);

        if (bytes.length > 0 && !"HEAD".equals(method)) {
            httpExchange.getResponseBody()
                .write(bytes);
        }

        httpExchange.close();
    }

    private Answer manageObjects(String method, String path, byte[] body) {
        switch (method) {
            case "PUT" -> objects.put(path, body);
            case "DELETE" -> objects.remove(path);
            default -> {
                byte[] bytes = objects.get(path);

                return bytes == null ? new Answer(404, "<Error><Code>NoSuchKey</Code></Error>")
                    : new Answer(200, new String(bytes, StandardCharsets.UTF_8));
            }
        }

        return new Answer("PUT".equals(method) ? 200 : 204, "");
    }

    private Answer managePods(String method, String path, byte[] body) {
        String name = path.length() == PODS.length() ? "" : path.substring(PODS.length() + 1);

        if ("POST".equals(method)) {
            Map<String, Object> pod = new HashMap<>(JsonUtils.readMap(new String(body, StandardCharsets.UTF_8)));

            pods.put(String.valueOf(((Map<?, ?>) pod.get("metadata")).get("name")), pod);

            return new Answer(201, "{}");
        }

        if (name.isEmpty()) {
            return new Answer(200, JsonUtils.write(Map.of("items", List.copyOf(pods.values()))));
        }

        Map<String, Object> pod = "DELETE".equals(method) ? pods.remove(name) : pods.get(name);

        return pod == null ? new Answer(404, "{\"message\": \"not found\"}") : new Answer(200, JsonUtils.write(pod));
    }

    private RemoteJobHandle submit() throws InterruptedException {
        RemoteJobSpec spec = new RemoteJobSpec(
            KEY, "python", "script.py", List.of("python3"), Map.of("GREETING", "hello"),
            backend.getRemoteWorkingDirectory(), RemotePullPolicy.IF_NOT_PRESENT,
            ParametersFactory.create(parameters));

        return backend.submit(spec, new ByteArrayInputStream(new byte[] {
            1
        }), deadline(), context());
    }

    private void validate() {
        TaskRunnerRequest request = new TaskRunnerRequest(
            "python", "print(1)", List.of(), Map.of(), Map.of(), Map.of(), List.of(),
            ParametersFactory.create(Map.of()), ParametersFactory.create(parameters), null, Map.of(),
            mock(ActionContext.class));

        backend.validate(request, context());
    }

    private record Answer(int status, String body) {
    }
}
