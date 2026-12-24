/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.vm;

import static com.bytechef.ee.platform.component.runner.vm.VirtualMachineTestSupport.context;
import static com.bytechef.ee.platform.component.runner.vm.VirtualMachineTestSupport.deadline;
import static com.bytechef.ee.platform.component.runner.vm.VirtualMachineTestSupport.spec;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.bytechef.ee.platform.component.runner.vm.VirtualMachine.State;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineTestSupport.CollectingSink;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineTestSupport.TestBackend;
import com.bytechef.platform.component.runner.remote.CleanupMode;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobContext;
import com.bytechef.platform.component.runner.remote.RemoteJobExit;
import com.bytechef.platform.component.runner.remote.RemoteJobHandle;
import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.sun.net.httpserver.HttpServer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

/**
 * Runs whole tasks with a container in place of the machine and a local server in place of the bucket.
 *
 * @author Ivica Cardic
 * @version ee
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Timeout(value = 5, unit = TimeUnit.MINUTES)
@SuppressFBWarnings("COMMAND_INJECTION")
class VirtualMachineScriptIntTest {

    private static final RemoteJobContext CONTEXT = context(Duration.ofMinutes(5));
    private static final String IMAGE = "buildpack-deps:bookworm-curl";

    private HttpServer httpServer;
    private DockerOperations operations;
    private final CollectingSink sink = new CollectingSink();
    @TempDir
    private Path tempDir;

    @BeforeEach
    void beforeEach() throws Exception {
        assumeTrue(isDockerAvailable(), "no docker client or daemon");

        httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        operations = new DockerOperations("http://127.0.0.1:" + httpServer.getAddress()
            .getPort() + "/");

        httpServer.createContext("/", httpExchange -> {
            String key = httpExchange.getRequestURI()
                .getPath()
                .substring(1);

            if ("PUT".equals(httpExchange.getRequestMethod())) {
                boolean accepted = "yes".equals(httpExchange.getRequestHeaders()
                    .getFirst("X-Upload"));

                byte[] bytes = httpExchange.getRequestBody()
                    .readAllBytes();

                if (accepted) {
                    operations.objects.put(key, bytes);
                }

                httpExchange.sendResponseHeaders(accepted ? 200 : 400, -1);
            } else {
                byte[] bytes = operations.objects.get(key);

                httpExchange.sendResponseHeaders(bytes == null ? 404 : 200, bytes == null ? -1 : bytes.length);

                if (bytes != null) {
                    httpExchange.getResponseBody()
                        .write(bytes);
                }
            }

            httpExchange.close();
        });

        httpServer.start();
    }

    @AfterEach
    void afterEach() {
        if (httpServer != null) {
            httpServer.stop(0);

            if (operations.request != null) {
                operations.deleteMachine(operations.request.name());
            }
        }
    }

    @Test
    void testASucceedingTask() throws Exception {
        TestBackend backend = new TestBackend(operations, false);

        RemoteJobHandle handle = submit(
            backend,
            """
                echo "$GREETING"
                pwd >&2
                cat input.txt
                printf '{"total": 3}' > "$BYTECHEF_OUTPUT_DIR/output.json"
                """);

        assertThat(await(backend, handle)).isEqualTo(RemoteJobExit.of(0));

        Path directory = extract(backend, handle);

        assertThat(directory.resolve(RemoteJobSpec.STDOUT_FILE_NAME)).hasContent(
            "it's $HOME\nand `more`\nfrom the input\n");
        assertThat(directory.resolve(RemoteJobSpec.STDERR_FILE_NAME)).hasContent(
            VirtualMachineScript.WORK_DIRECTORY + "\n");
        assertThat(directory.resolve("output/output.json")).hasContent("{\"total\": 3}");

        backend.cleanup(handle, CleanupMode.DELETE, CONTEXT);

        assertThat(operations.objects).isEmpty();
        assertThat(operations.getMachine(handle.id())).isNull();
    }

    @Test
    void testAFailingTaskKeepsItsExitCodeAndItsOutput() throws Exception {
        TestBackend backend = new TestBackend(operations, false);

        RemoteJobHandle handle = submit(backend, "echo before; exit 3");

        assertThat(await(backend, handle)).isEqualTo(RemoteJobExit.of(3));
        assertThat(extract(backend, handle).resolve(RemoteJobSpec.STDOUT_FILE_NAME)).hasContent("before\n");
    }

    /** The image has no shutdown command, so the script has to survive the failure of every switch-off. */
    @Test
    void testATaskThatDeletesItsDirectoryAndCannotSwitchTheMachineOff() throws Exception {
        TestBackend backend = new TestBackend(operations, true);

        RemoteJobHandle handle = submit(backend, "rm -rf \"$PWD\"");

        RemoteJobExit exit = await(backend, handle);

        assertThat(exit.exitCode()).isNull();
        assertThat(exit.reason()).startsWith("the code deleted its working directory");
    }

    @Test
    void testAnUnreadableInputIsReported() throws Exception {
        operations.corruptInput = true;

        TestBackend backend = new TestBackend(operations, false);

        RemoteJobExit exit = await(backend, submit(backend, "echo never"));

        assertThat(exit.exitCode()).isNull();
        assertThat(exit.reason()).startsWith("the input could not be unpacked");
    }

    @Test
    void testAMachineThatStaysIsLeftCleanAndDoesNotRepeatTheTask() throws Exception {
        operations.reused = true;

        TestBackend backend = new TestBackend(operations, true);

        backend.reused = true;

        String workDirectory =
            backend.getRemoteWorkingDirectory(VirtualMachineTestSupport.KEY, CONTEXT.runnerParameters());

        RemoteJobHandle handle = submit(backend, spec(workDirectory), "pwd; exit 4");

        assertThat(await(backend, handle)).isEqualTo(RemoteJobExit.of(4));
        assertThat(extract(backend, handle).resolve(RemoteJobSpec.STDOUT_FILE_NAME)).hasContent(workDirectory + "\n");

        // What the machine would do when it restarts before the runner has taken the script away.
        assertThat(execute(
            List.of("docker", "exec", handle.id(), "/bin/sh", "-c", operations.request.startupScript()))).isEmpty();
        assertThat(execute(List.of("docker", "exec", handle.id(), "ls", "/var/lib/bytechef"))).isEqualTo("last-run");
    }

    @Test
    void testAGroupOfContainersRunsTheCodeAsAnotherUser() throws Exception {
        operations.containerGroup = true;

        TestBackend backend = new TestBackend(operations, false);

        backend.containerGroup = true;

        RemoteJobHandle handle = submit(
            backend, spec(ContainerScript.WORK_DIRECTORY),
            "id -u; cat input.txt; umask 077; echo x > output/x; exit 5");

        assertThat(await(backend, handle)).isEqualTo(RemoteJobExit.of(5));

        Path directory = extract(backend, handle);

        assertThat(directory.resolve(RemoteJobSpec.STDOUT_FILE_NAME)).hasContent("1000\nfrom the input\n");
        assertThat(directory.resolve("output/x")).hasContent("x\n");
    }

    @Test
    void testAGroupOfContainersReportsAnUnreadableInput() throws Exception {
        operations.containerGroup = true;
        operations.corruptInput = true;

        TestBackend backend = new TestBackend(operations, false);

        backend.containerGroup = true;

        RemoteJobExit exit = await(backend, submit(backend, spec(ContainerScript.WORK_DIRECTORY), "echo never"));

        assertThat(exit.reason()).startsWith("the input could not be unpacked");
    }

    private RemoteJobExit await(TestBackend backend, RemoteJobHandle handle) throws Exception {
        return backend.await(handle, deadline(), deadline(), sink, CONTEXT);
    }

    private Path extract(TestBackend backend, RemoteJobHandle handle) throws Exception {
        Path archive = tempDir.resolve("output.tar");
        Path directory = Files.createDirectory(tempDir.resolve("extracted"));

        try (InputStream inputStream = backend.collect(handle, deadline(), CONTEXT)) {
            Files.copy(inputStream, archive);
        }

        execute(List.of("tar", "-xf", archive.toString(), "-C", directory.toString()));

        return directory;
    }

    private RemoteJobHandle submit(TestBackend backend, String script) throws Exception {
        return submit(backend, spec(), script);
    }

    private RemoteJobHandle submit(TestBackend backend, RemoteJobSpec spec, String script) throws Exception {
        Path input = Files.createDirectory(tempDir.resolve("input"));

        Files.writeString(input.resolve("commands.sh"), script);
        Files.writeString(input.resolve("input.txt"), "from the input\n");

        Path archive = tempDir.resolve("input.tar");

        execute(List.of("tar", "-cf", archive.toString(), "-C", input.toString(), "."));

        try (InputStream inputStream = Files.newInputStream(archive)) {
            return backend.submit(spec, inputStream, deadline(), CONTEXT);
        }
    }

    private static String execute(List<String> command) throws IOException {
        Process process = new ProcessBuilder(command).redirectErrorStream(true)
            .start();

        String output = new String(process.getInputStream()
            .readAllBytes());

        try {
            if (process.waitFor() != 0) {
                throw new IOException(command + ": " + output);
            }
        } catch (InterruptedException exception) {
            throw new IOException(exception);
        }

        return output.trim();
    }

    private static boolean isDockerAvailable() {
        try {
            execute(List.of("docker", "info"));

            return true;
        } catch (IOException exception) {
            return false;
        }
    }

    private static final class DockerOperations extends FakeVirtualMachineOperations {

        private final String address;
        private boolean containerGroup;
        private boolean corruptInput;
        private boolean reused;

        private DockerOperations(String address) {
            this.address = address;
        }

        @Override
        public String signGetUrl(String key, Duration validity) {
            return address + key + "?a=1&b='2'";
        }

        @Override
        public String signPutUrl(String key, Duration validity) {
            return address + key + "?a=1&b='2'";
        }

        @Override
        public VirtualMachineScript.Transfer transfer() {
            return VirtualMachineScript.Transfer.curl(Map.of("X-Upload", "yes"));
        }

        @Override
        public String createMachine(VirtualMachineRequest request, Deadline deadline) throws IOException {
            this.request = request;

            if (corruptInput) {
                putText(request.prefix() + "input.tar", "not an archive");
            }

            if (reused) {
                execute(List.of("docker", "run", "--detach", "--network", "host", "--name", request.name(), IMAGE,
                    "sleep", "300"));
                execute(
                    List.of("docker", "exec", "--detach", request.name(), "/bin/sh", "-c", request.startupScript()));

                return request.name();
            }

            if (containerGroup) {
                createContainers(request);

                return request.name();
            }

            execute(
                List.of(
                    "docker", "run", "--detach", "--network", "host", "--name", request.name(), IMAGE, "/bin/sh",
                    "-c", request.startupScript()));

            return request.name();
        }

        private void createContainers(VirtualMachineRequest request) throws IOException {
            String script = ContainerScript.STAGE_DIRECTORY + "/run.sh";

            try {
                execute(
                    container(
                        request.name() + "-prepare", List.of("--rm"), "/bin/sh", "-c",
                        "curl -fsS -o %s \"%s\" && exec sh %s %s".formatted(
                            script, request.scriptUrl(), script, ContainerScript.PREPARE_STEP)));
            } catch (IOException exception) {
                // The code must not run without its input.
                return;
            }

            execute(
                container(
                    request.name() + "-main", List.of("--detach", "--user", "1000"), "sh", script,
                    ContainerScript.RUN_STEP));
            execute(
                container(request.name(), List.of("--detach"), "sh", script, ContainerScript.FINISH_STEP));
        }

        private List<String> container(String name, List<String> options, String... command) {
            List<String> arguments = new ArrayList<>(
                List.of("docker", "run", "--network", "host", "--name", name));

            arguments.addAll(options);
            arguments.addAll(
                List.of(
                    "--volume", request.name() + "-stage:" + ContainerScript.STAGE_DIRECTORY, "--volume",
                    request.name() + "-work:" + ContainerScript.WORK_DIRECTORY, IMAGE));
            arguments.addAll(List.of(command));

            return arguments;
        }

        @Override
        public @Nullable VirtualMachine getMachine(String id) {
            try {
                String status = execute(List.of("docker", "inspect", "--format", "{{.State.Status}}", id));

                return new VirtualMachine(
                    id, null, null, "running".equals(status) ? State.RUNNING : State.ENDED, status);
            } catch (IOException exception) {
                return null;
            }
        }

        @Override
        public void deleteMachine(String id) {
            try {
                execute(List.of("docker", "rm", "--force", id, id + "-main"));
                execute(List.of("docker", "volume", "rm", "--force", id + "-stage", id + "-work"));
            } catch (IOException exception) {
                throw new IllegalStateException(exception);
            }
        }
    }
}
