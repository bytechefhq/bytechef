/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.aws.lambda;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.sun.net.httpserver.HttpServer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * Builds the image with {@code docker build} and calls its hooks as Lambda does. The task's image has no curl.
 *
 * @author Ivica Cardic
 * @version ee
 */
@Timeout(value = 10, unit = TimeUnit.MINUTES)
@SuppressFBWarnings("COMMAND_INJECTION")
class MicrovmImageArtifactIntTest {

    private static final String HOOKS = "http://127.0.0.1:" + MicrovmImageArtifact.HOOK_PORT +
        "/aws/lambda-microvms/runtime/v1/";

    private final HttpClient httpClient = HttpClient.newHttpClient();
    private HttpServer httpServer;
    private final String name = "bytechef-microvm-" + UUID.randomUUID();
    @TempDir
    private Path tempDir;
    private final CompletableFuture<String> uploaded = new CompletableFuture<>();

    @BeforeEach
    void beforeEach() throws Exception {
        assumeTrue(isDockerAvailable(), "no docker client or daemon");

        httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        httpServer.start();
    }

    @AfterEach
    void afterEach() throws Exception {
        httpClient.close();

        if (httpServer != null) {
            httpServer.stop(0);

            execute(List.of("docker", "rm", "--force", name));
            execute(List.of("docker", "rmi", "--force", name));
        }
    }

    @Test
    void testTheAgentRunsTheScriptItIsGiven() throws Exception {
        String address = "http://127.0.0.1:" + httpServer.getAddress()
            .getPort();

        String script = String.join(
            "\n", "/bytechef/agent get /tmp/input '" + address + "/input?a=1&b=2'",
            "/bytechef/agent get /tmp/missing '" + address + "/missing?signature=secret' 2>/tmp/error || " +
                "cat /tmp/error >>/tmp/input",
            "python3 --version >>/tmp/input", "/bytechef/agent put /tmp/input '" + address + "/output'");

        serve("/run.sh", script);
        serve("/input", "input\n");

        httpServer.createContext("/missing", httpExchange -> {
            httpExchange.sendResponseHeaders(403, -1);
            httpExchange.close();
        });
        httpServer.createContext("/output", httpExchange -> {
            String body = new String(httpExchange.getRequestBody()
                .readAllBytes(), StandardCharsets.UTF_8);

            httpExchange.sendResponseHeaders(200, -1);
            httpExchange.close();

            uploaded.complete(httpExchange.getRequestMethod() + " " + body);
        });

        MicrovmImageArtifact artifact = MicrovmImageArtifact.of("python:3.12-slim");

        Files.writeString(tempDir.resolve("Dockerfile"), artifact.dockerfile());
        Files.writeString(tempDir.resolve("agent.go"), artifact.agent());

        execute(List.of("docker", "build", "--tag", name, tempDir.toString()));
        execute(List.of("docker", "run", "--detach", "--network", "host", "--name", name, name));

        awaitReady();

        assertThat(post("run", "{\"microvmId\":\"mvm-1\"}")).isEqualTo(400);
        assertThat(post("run", "{\"microvmId\":\"mvm-1\",\"runHookPayload\":\"" + address + "/run.sh\"}"))
            .isEqualTo(200);

        assertThat(uploaded.get(1, TimeUnit.MINUTES))
            .matches("(?s)PUT input\nthe staging bucket answered 403 Forbidden\nPython 3\\.12\\..*");
    }

    private void awaitReady() throws Exception {
        for (int attempt = 0; attempt < 100; attempt++) {
            try {
                if (post("ready", "") == 200) {
                    return;
                }
            } catch (IOException exception) {
                Thread.sleep(100);
            }
        }

        throw new IllegalStateException("The agent did not answer");
    }

    private static void execute(List<String> command) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(command).redirectErrorStream(true)
            .start();

        String output = new String(process.getInputStream()
            .readAllBytes(), StandardCharsets.UTF_8);

        if (process.waitFor() != 0) {
            throw new IOException(command + ": " + output);
        }
    }

    private static boolean isDockerAvailable() throws InterruptedException {
        try {
            execute(List.of("docker", "info"));

            return true;
        } catch (IOException exception) {
            return false;
        }
    }

    private int post(String hook, String body) throws IOException, InterruptedException {
        return httpClient.send(
            HttpRequest.newBuilder(URI.create(HOOKS + hook))
                .timeout(Duration.ofSeconds(10))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build(),
            HttpResponse.BodyHandlers.discarding())
            .statusCode();
    }

    private void serve(String path, String content) {
        httpServer.createContext(path, httpExchange -> {
            byte[] bytes = content.getBytes(StandardCharsets.UTF_8);

            httpExchange.sendResponseHeaders(200, bytes.length);
            httpExchange.getResponseBody()
                .write(bytes);
            httpExchange.close();
        });
    }
}
