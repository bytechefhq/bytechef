/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud.batch;

import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.KEY;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.parameters;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.spec;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudJobNames;
import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.google.api.services.batch.v1.model.Container;
import com.google.api.services.batch.v1.model.Job;
import com.google.api.services.batch.v1.model.Runnable;
import com.sun.net.httpserver.HttpServer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

/**
 * Runs the job's containers one after the other with {@code docker run}, as Batch does on its virtual machine, with a
 * local server in place of Cloud Storage.
 *
 * @author Ivica Cardic
 * @version ee
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Timeout(value = 5, unit = TimeUnit.MINUTES)
@SuppressFBWarnings("COMMAND_INJECTION")
class GoogleBatchJobFactoryIntTest {

    @TempDir
    private Path tempDir;
    private HttpServer httpServer;
    private final AtomicReference<byte[]> uploaded = new AtomicReference<>();

    @BeforeEach
    void beforeEach() throws Exception {
        assumeTrue(isDockerAvailable(), "no docker client or daemon");

        httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        httpServer.createContext("/input.tar", httpExchange -> {
            byte[] bytes = Files.readAllBytes(tempDir.resolve("input.tar"));

            httpExchange.sendResponseHeaders(200, bytes.length);
            httpExchange.getResponseBody()
                .write(bytes);
            httpExchange.close();
        });
        httpServer.createContext("/output.tar", httpExchange -> {
            uploaded.set(httpExchange.getRequestBody()
                .readAllBytes());

            httpExchange.sendResponseHeaders(200, -1);
            httpExchange.close();
        });

        httpServer.start();
    }

    @AfterEach
    void afterEach() throws Exception {
        if (httpServer != null) {
            httpServer.stop(0);

            docker(List.of("volume", "rm", "-f", "bytechef-work"));
        }
    }

    @Test
    void testASucceedingScript() throws Exception {
        List<Integer> exitCodes = run(
            """
                echo "$GREETING"
                echo '{"severity": "INFO"}'
                echo warning >&2
                cp /bin/true ./program && ./program && echo built
                printf '{"total": 3}' > "$BYTECHEF_OUTPUT_DIR/output.json"
                """,
            "input.tar");

        assertThat(exitCodes).containsExactly(0, 0, 0);

        Path directory = extract();

        assertThat(directory.resolve(RemoteJobSpec.STDOUT_FILE_NAME)).hasContent(
            "hello world\n{\"severity\": \"INFO\"}\nbuilt\n");
        assertThat(directory.resolve(RemoteJobSpec.STDERR_FILE_NAME)).hasContent("warning\n");
        assertThat(directory.resolve("output/output.json")).hasContent("{\"total\": 3}");
    }

    @Test
    void testAFailingScriptKeepsItsExitCodeAndItsOutput() throws Exception {
        assertThat(run("echo before; exit 3", "input.tar")).containsExactly(0, 3, 0);
        assertThat(extract().resolve(RemoteJobSpec.STDOUT_FILE_NAME)).hasContent("before\n");
    }

    @Test
    void testAFailedDownloadUploadsNothing() throws Exception {
        assertThat(run("echo never", "missing.tar")).doesNotContain(0);
        assertThat(uploaded.get()).isNull();
    }

    private Path extract() throws Exception {
        Path archive = Files.write(tempDir.resolve("output.tar"), uploaded.get());
        Path directory = Files.createDirectory(tempDir.resolve("extracted"));

        Process process = new ProcessBuilder("tar", "-xf", archive.toString(), "-C", directory.toString()).start();

        assertThat(process.waitFor()).isZero();

        return directory;
    }

    private List<Integer> run(String script, String inputName) throws Exception {
        Path input = Files.createDirectory(tempDir.resolve("input"));

        Files.writeString(input.resolve("script.sh"), script);

        Process process = new ProcessBuilder(
            "tar", "-cf", tempDir.resolve("input.tar")
                .toString(),
            "-C", input.toString(), ".").start();

        assertThat(process.waitFor()).isZero();

        String address = "http://127.0.0.1:" + httpServer.getAddress()
            .getPort();

        Map<String, Object> parameters = parameters();

        parameters.put("image", "ubuntu:24.04");

        Job job = GoogleBatchJobFactory.job(
            spec(parameters, List.of("bash"), "script.sh", "/bytechef/work"),
            GoogleBatchRunnerSettings.of("bash", parameters(parameters)), GoogleCloudJobNames.labels(KEY),
            address + "/" + inputName, address + "/output.tar", Duration.ofMinutes(5));

        List<Integer> exitCodes = new ArrayList<>();

        boolean failed = false;

        for (Runnable runnable : job.getTaskGroups()
            .getFirst()
            .getTaskSpec()
            .getRunnables()) {

            if (failed && !Boolean.TRUE.equals(runnable.getAlwaysRun())) {
                continue;
            }

            int exitCode = docker(arguments(runnable)).exitCode();

            failed = failed || exitCode != 0;

            exitCodes.add(exitCode);
        }

        return exitCodes;
    }

    private static List<String> arguments(Runnable runnable) {
        Container container = runnable.getContainer();

        List<String> arguments = new ArrayList<>(List.of("run", "--rm", "--network", "host"));

        runnable.getEnvironment()
            .getVariables()
            .forEach((name, value) -> arguments.addAll(List.of("-e", name + "=" + value)));

        arguments.addAll(List.of(container.getOptions()
            .split(" ")));
        arguments.addAll(List.of("--entrypoint", container.getEntrypoint(), container.getImageUri()));
        arguments.addAll(container.getCommands());

        return arguments;
    }

    private static ProcessResult docker(List<String> arguments) throws Exception {
        List<String> command = new ArrayList<>(List.of("docker"));

        command.addAll(arguments);

        Path stdout = Files.createTempFile("bytechef-docker-", ".out");
        Path stderr = Files.createTempFile("bytechef-docker-", ".err");

        try {
            Process process = new ProcessBuilder(command)
                .redirectOutput(stdout.toFile())
                .redirectError(stderr.toFile())
                .start();

            assertThat(process.waitFor(4, TimeUnit.MINUTES)).isTrue();

            return new ProcessResult(process.exitValue(), Files.readString(stdout), Files.readString(stderr));
        } finally {
            Files.delete(stdout);
            Files.delete(stderr);
        }
    }

    private static boolean isDockerAvailable() {
        try {
            return docker(List.of("version")).exitCode() == 0;
        } catch (Exception | AssertionError exception) {
            return false;
        }
    }

    private record ProcessResult(int exitCode, String stdout, String stderr) {
    }
}
