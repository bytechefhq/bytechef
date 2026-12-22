/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud.run;

import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.KEY;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.parameters;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.spec;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudJobNames;
import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.google.api.services.run.v2.model.GoogleCloudRunV2Container;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

/**
 * Runs the job's container with {@code docker run}, with a directory in place of the mounted bucket.
 *
 * @author Ivica Cardic
 * @version ee
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Timeout(value = 5, unit = TimeUnit.MINUTES)
@SuppressFBWarnings({
    "COMMAND_INJECTION", "OVERLY_PERMISSIVE_FILE_PERMISSION"
})
class GoogleCloudRunJobFactoryIntTest {

    @TempDir
    private Path tempDir;

    @BeforeEach
    void beforeEach() {
        assumeTrue(isDockerAvailable(), "no docker client or daemon");
    }

    @Test
    void testASucceedingScriptAsAnotherUserThanRoot() throws Exception {
        ProcessResult processResult = run(
            "echo \"$GREETING\"; echo warning >&2; printf 3 > \"$BYTECHEF_OUTPUT_DIR/total\"", true, "1234:1234");

        assertThat(processResult.exitCode()).isZero();
        assertThat(processResult.stdout()).isEqualTo("hello world\n");
        assertThat(processResult.stderr()).isEqualTo("warning\n");

        Path directory = extract();

        assertThat(directory.resolve(RemoteJobSpec.STDOUT_FILE_NAME)).hasContent("hello world\n");
        assertThat(directory.resolve(RemoteJobSpec.STDERR_FILE_NAME)).hasContent("warning\n");
        assertThat(directory.resolve("output/total")).hasContent("3");
    }

    @Test
    void testAFailingScriptKeepsItsExitCodeAndItsOutput() throws Exception {
        assertThat(run("echo before; exit 3", true, "0").exitCode()).isEqualTo(3);
        assertThat(extract().resolve(RemoteJobSpec.STDOUT_FILE_NAME)).hasContent("before\n");
    }

    @Test
    void testAMissingInputLeavesNoOutput() throws Exception {
        assertThat(run("echo never", false, "0").exitCode()).isEqualTo(1);
        assertThat(tempDir.resolve("stage/output.tar")).doesNotExist();
    }

    private Path extract() throws Exception {
        Path directory = Files.createDirectory(tempDir.resolve("extracted"));

        Process process = new ProcessBuilder(
            "tar", "-xf", tempDir.resolve("stage/output.tar")
                .toString(),
            "-C", directory.toString()).start();

        assertThat(process.waitFor()).isZero();

        return directory;
    }

    private ProcessResult run(String script, boolean withInput, String user) throws Exception {
        Path input = Files.createDirectory(tempDir.resolve("input"));
        Path stage = Files.createDirectory(tempDir.resolve("stage"));

        Files.setPosixFilePermissions(stage, PosixFilePermissions.fromString("rwxrwxrwx"));
        Files.writeString(input.resolve("script.sh"), script);

        if (withInput) {
            Process process = new ProcessBuilder(
                "tar", "-cf", stage.resolve("input.tar")
                    .toString(),
                "-C", input.toString(), "script.sh").start();

            assertThat(process.waitFor()).isZero();
        }

        Map<String, Object> parameters = parameters();

        parameters.put("image", "ubuntu:24.04");

        GoogleCloudRunV2Container container = GoogleCloudRunJobFactory
            .job(
                spec(parameters, List.of("bash"), "script.sh", "/tmp/bytechef"),
                GoogleCloudRunRunnerSettings.of("bash", parameters(parameters)), GoogleCloudJobNames.labels(KEY),
                "bytechef/j/", Duration.ofMinutes(5))
            .getTemplate()
            .getTemplate()
            .getContainers()
            .getFirst();

        List<String> arguments = new ArrayList<>(List.of("run", "--rm", "--user", user));

        container.getEnv()
            .forEach(
                environmentVariable -> arguments.addAll(
                    List.of("-e", environmentVariable.getName() + "=" + environmentVariable.getValue())));

        arguments.addAll(
            List.of(
                "-v", stage + ":" + container.getVolumeMounts()
                    .getFirst()
                    .getMountPath(),
                "--entrypoint", container.getCommand()
                    .getFirst(),
                container.getImage()));
        arguments.addAll(container.getArgs());

        return docker(arguments);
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
