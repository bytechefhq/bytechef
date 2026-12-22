/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws.lambda;

import static com.bytechef.ee.platform.component.runner.aws.AwsTestSupport.CONNECTION_SETTINGS;
import static com.bytechef.ee.platform.component.runner.aws.AwsTestSupport.KEY;
import static com.bytechef.ee.platform.component.runner.aws.AwsTestSupport.deadline;
import static com.bytechef.ee.platform.component.runner.aws.AwsTestSupport.parameters;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.component.runner.vm.VirtualMachine;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachine.State;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineNames;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineRequest;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Runs against a local server that answers as Lambda and S3 do.
 *
 * @author Ivica Cardic
 * @version ee
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class SdkAwsLambdaMicrovmOperationsTest {

    private static final String IMAGE_ARN = "arn:aws:lambda:us-east-1:123456789012:microvm-image:";
    private static final AwsLambdaMicrovmRunnerSettings RUNNER_SETTINGS = AwsLambdaMicrovmRunnerSettings.of(
        "python", parameters(
            Map.of("architecture", "X86_64", "buildRoleArn", "arn:aws:iam::123456789012:role/build")));
    private static final String IMAGE_NAME = MicrovmImageArtifact.of(RUNNER_SETTINGS.image())
        .imageName(RUNNER_SETTINGS);

    private HttpServer httpServer;
    private final List<String> imageStates = new ArrayList<>();
    private Instant imageUpdatedAt = Instant.now();
    private boolean machineExists;
    private final Map<String, String> objects = new TreeMap<>();
    private final List<String> requests = new ArrayList<>();
    private @Nullable String runRequest;

    @BeforeEach
    void beforeEach() throws Exception {
        httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        httpServer.createContext("/2025-09-09/", this::handleLambda);
        httpServer.createContext("/acme-staging", this::handleS3);

        httpServer.start();
    }

    @AfterEach
    void afterEach() {
        httpServer.stop(0);
    }

    @Test
    void testTheFirstRunBuildsTheImage() throws Exception {
        imageStates.addAll(List.of("missing", "CREATING", "CREATED"));

        try (SdkAwsLambdaMicrovmOperations operations = operations()) {
            assertThat(operations.createMachine(request(), deadline())).isEqualTo("mvm-1");
        }

        assertThat(requests).containsExactly("create", "run");
        assertThat(objects).containsKeys(
            "bytechef/microvm-images/" + IMAGE_NAME + ".zip", request().prefix() + "machine");
        assertThat(runRequest).contains(
            "\"imageIdentifier\":\"" + IMAGE_ARN + IMAGE_NAME + "\"", "\"maximumDurationInSeconds\":4200",
            "\"runHookPayload\":\"https://script\"", ":NO_INGRESS\"",
            "\"maxIdleDurationSeconds\":4200", "\"autoResumeEnabled\":false");
    }

    @Test
    void testALaterRunUsesTheImage() throws Exception {
        imageStates.add("CREATED");

        try (SdkAwsLambdaMicrovmOperations operations = operations()) {
            operations.createMachine(request(), deadline());
        }

        assertThat(requests).containsExactly("run");
    }

    @Test
    void testAnOldImageIsBuiltAgain() throws Exception {
        imageUpdatedAt = Instant.now()
            .minus(Duration.ofDays(31));

        imageStates.addAll(List.of("CREATED", "UPDATING", "UPDATED"));

        try (SdkAwsLambdaMicrovmOperations operations = operations()) {
            operations.createMachine(request(), deadline());
        }

        assertThat(requests).containsExactly("update", "run");
    }

    @Test
    void testAnImageThatFailedInAnEarlierRunIsBuiltAgain() throws Exception {
        imageStates.addAll(List.of("CREATE_FAILED", "DELETING", "missing", "CREATE_FAILED"));

        try (SdkAwsLambdaMicrovmOperations operations = operations()) {
            assertThatThrownBy(() -> operations.createMachine(request(), deadline()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("could not build the MicroVM image " + IMAGE_NAME)
                .hasMessageContaining("/aws/lambda-microvms/" + IMAGE_NAME);
        }

        assertThat(requests).containsExactly("delete image", "create");
    }

    @Test
    void testABuildThatOutlastsTheDeadline() {
        imageStates.add("CREATING");

        try (SdkAwsLambdaMicrovmOperations operations = operations()) {
            assertThatThrownBy(() -> operations.createMachine(request(), Deadline.after(Duration.ofMillis(1))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("The build goes on");
        }

        assertThat(requests).isEmpty();
    }

    @Test
    void testFindReadsTheMachinesFromTheBucket() throws Exception {
        String prefix = "bytechef/" + VirtualMachineNames.namePrefix(KEY) + "00000000/";

        objects.put(prefix + "machine", "mvm-1");
        objects.put(prefix + "exit", "0");
        objects.put("bytechef/bytechef-other-00000000/machine", "mvm-2");

        try (SdkAwsLambdaMicrovmOperations operations = operations()) {
            assertThat(operations.findMachines(KEY)).containsExactly(
                new VirtualMachine("mvm-1", prefix, null, State.ENDED, "forgotten"));

            machineExists = true;

            assertThat(operations.findMachines(KEY)).singleElement()
                .satisfies(virtualMachine -> {
                    assertThat(virtualMachine.state()).isEqualTo(State.RUNNING);
                    assertThat(virtualMachine.prefix()).isEqualTo(prefix);
                    assertThat(virtualMachine.reason()).isEqualTo(
                        "RUNNING, CloudWatch log group /aws/lambda-microvms/" + IMAGE_NAME);
                });

            operations.deleteMachine("mvm-1");

            assertThat(requests).containsExactly("terminate");
        }
    }

    private void handleLambda(HttpExchange httpExchange) throws IOException {
        String method = httpExchange.getRequestMethod();
        String path = URLDecoder.decode(
            httpExchange.getRequestURI()
                .getRawPath(),
            StandardCharsets.UTF_8);
        String body = new String(httpExchange.getRequestBody()
            .readAllBytes(), StandardCharsets.UTF_8);

        boolean image = path.contains("/microvm-images");
        String imageJson = "{\"imageArn\":\"%s\",\"name\":\"%s\",\"state\":\"%s\",\"updatedAt\":%d}";

        if (image && "GET".equals(method)) {
            String state = imageStates.getFirst();

            if (path.endsWith("/microvm-images")) {
                respond(
                    httpExchange, 200, "missing".equals(state)
                        ? "{\"items\":[]}"
                        : "{\"items\":[" + imageJson.formatted(
                            IMAGE_ARN + IMAGE_NAME, IMAGE_NAME, state, imageUpdatedAt.getEpochSecond()) + "]}");

                if ("missing".equals(state)) {
                    nextImageState();
                }
            } else {
                respond(
                    httpExchange, 200,
                    imageJson.formatted(
                        IMAGE_ARN + IMAGE_NAME, IMAGE_NAME, state, imageUpdatedAt.getEpochSecond()));

                nextImageState();
            }
        } else if (image) {
            requests.add(
                "DELETE".equals(method) ? "delete image" : path.endsWith("/microvm-images") ? "create" : "update");

            if (!"DELETE".equals(method)) {
                assertThat(body).contains("\"architecture\":\"X86_64\"", "s3://acme-staging/bytechef/microvm-images/");
            }

            respond(httpExchange, 200, "{}");
        } else if ("POST".equals(method)) {
            requests.add("run");

            runRequest = body;

            respond(httpExchange, 200, "{\"microvmId\":\"mvm-1\",\"state\":\"PENDING\"}");
        } else if ("DELETE".equals(method)) {
            requests.add("terminate");

            respond(httpExchange, 200, "{}");
        } else if (machineExists) {
            respond(
                httpExchange, 200,
                "{\"microvmId\":\"mvm-1\",\"state\":\"RUNNING\",\"imageArn\":\"%s\"}".formatted(
                    IMAGE_ARN + IMAGE_NAME));
        } else {
            httpExchange.getResponseHeaders()
                .add("x-amzn-errortype", "ResourceNotFoundException");

            respond(httpExchange, 404, "{\"message\":\"no such MicroVM\"}");
        }
    }

    private void handleS3(HttpExchange httpExchange) throws IOException {
        String path = httpExchange.getRequestURI()
            .getPath();

        String key = path.length() > "/acme-staging/".length() ? path.substring("/acme-staging/".length()) : "";

        if ("PUT".equals(httpExchange.getRequestMethod())) {
            objects.put(key, new String(httpExchange.getRequestBody()
                .readAllBytes(), StandardCharsets.ISO_8859_1));

            respond(httpExchange, 200, "");
        } else if (key.isEmpty()) {
            String prefix = Arrays.stream(
                httpExchange.getRequestURI()
                    .getQuery()
                    .split("&"))
                .filter(parameter -> parameter.startsWith("prefix="))
                .map(parameter -> parameter.substring("prefix=".length()))
                .findFirst()
                .orElseThrow();

            String contents = objects.keySet()
                .stream()
                .filter(object -> object.startsWith(prefix))
                .map("<Contents><Key>%s</Key></Contents>"::formatted)
                .collect(Collectors.joining());

            respond(
                httpExchange, 200,
                "<ListBucketResult><IsTruncated>false</IsTruncated>" + contents + "</ListBucketResult>");
        } else {
            respond(httpExchange, 200, objects.get(key));
        }
    }

    private void nextImageState() {
        if (imageStates.size() > 1) {
            imageStates.removeFirst();
        }
    }

    private SdkAwsLambdaMicrovmOperations operations() {
        return new SdkAwsLambdaMicrovmOperations(
            CONNECTION_SETTINGS, "acme-staging", RUNNER_SETTINGS, Duration.ofHours(1),
            URI.create("http://127.0.0.1:" + httpServer.getAddress()
                .getPort()));
    }

    private static VirtualMachineRequest request() {
        return new VirtualMachineRequest(
            "m-1", "bytechef/m-1/", KEY, "https://script", "#!/bin/sh\n", Duration.ofMinutes(70));
    }

    private static void respond(HttpExchange httpExchange, int statusCode, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);

        httpExchange.sendResponseHeaders(statusCode, bytes.length == 0 ? -1 : bytes.length);
        httpExchange.getResponseBody()
            .write(bytes);
        httpExchange.close();
    }
}
