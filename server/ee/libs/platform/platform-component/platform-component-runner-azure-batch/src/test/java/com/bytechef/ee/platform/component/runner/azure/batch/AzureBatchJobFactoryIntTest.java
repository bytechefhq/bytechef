/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import static com.bytechef.ee.platform.component.runner.azure.batch.AzureTestSupport.spec;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.file.Files;
import java.nio.file.Path;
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
 * Runs the task's container with {@code docker run}, with a directory in place of the task's directory on the node.
 *
 * @author Ivica Cardic
 * @version ee
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Timeout(value = 5, unit = TimeUnit.MINUTES)
@SuppressFBWarnings("COMMAND_INJECTION")
class AzureBatchJobFactoryIntTest {

    @TempDir
    private Path tempDir;

    @BeforeEach
    void beforeEach() {
        assumeTrue(isDockerAvailable(), "no docker client or daemon");
    }

    @Test
    void testASucceedingScript() throws Exception {
        ProcessResult processResult = run(
            "echo \"$GREETING\"; echo warning >&2; printf 3 > \"$BYTECHEF_OUTPUT_DIR/total\"", true);

        assertThat(processResult.exitCode()).isZero();
        assertThat(processResult.stdout()).isEqualTo("hello world\n");
        assertThat(processResult.stderr()).isEqualTo("warning\n");

        Path directory = Files.createDirectory(tempDir.resolve("extracted"));

        Process process = new ProcessBuilder(
            "tar", "-xf", tempDir.resolve("wd/output.tar")
                .toString(),
            "-C", directory.toString()).start();

        assertThat(process.waitFor()).isZero();
        assertThat(directory.resolve("output/total")).hasContent("3");
    }

    @Test
    void testAFailingScriptKeepsItsExitCodeAndItsOutput() throws Exception {
        assertThat(run("exit 3", true).exitCode()).isEqualTo(3);
        assertThat(tempDir.resolve("wd/output.tar")).exists();
    }

    @Test
    void testAMissingInputLeavesNoOutput() throws Exception {
        assertThat(run("echo never", false).exitCode()).isEqualTo(1);
        assertThat(tempDir.resolve("wd/output.tar")).doesNotExist();
    }

    private ProcessResult run(String script, boolean withInput) throws Exception {
        Path input = Files.createDirectory(tempDir.resolve("input"));
        Path workDirectory = Files.createDirectory(tempDir.resolve("wd"));

        Files.writeString(input.resolve("it's a script.sh"), script);

        if (withInput) {
            Process process = new ProcessBuilder(
                "tar", "-cf", workDirectory.resolve("input.tar")
                    .toString(),
                "-C", input.toString(), ".").start();

            assertThat(process.waitFor()).isZero();
        }

        RemoteJobSpec spec = spec("bash", "it's a script.sh", List.of("bash"));

        Files.writeString(workDirectory.resolve("bytechef-run.sh"), AzureBatchJobFactory.script(spec));

        Map<String, ?> task = AzureBatchJobFactory.task(
            spec, AzureBatchRunnerSettings.of("bash", ParametersFactory.create(AzureTestSupport.parameters())),
            "bytechef/j/", "https://input", "https://script", "https://output", Duration.ofMinutes(5));

        List<String> arguments = new ArrayList<>(
            List.of("run", "--rm", "-v", workDirectory + ":" + workDirectory, "-w", workDirectory.toString()));

        for (Object environmentSetting : (List<?>) task.get("environmentSettings")) {
            Map<?, ?> item = (Map<?, ?>) environmentSetting;

            arguments.addAll(List.of("-e", item.get("name") + "=" + item.get("value")));
        }

        Map<?, ?> containerSettings = (Map<?, ?>) task.get("containerSettings");

        arguments.addAll(
            List.of(((String) containerSettings.get("containerRunOptions")).split(" ")));
        arguments.add((String) containerSettings.get("imageName"));
        arguments.addAll(List.of(((String) task.get("commandLine")).split(" ")));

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
