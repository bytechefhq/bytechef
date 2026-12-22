/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.vm;

import static com.bytechef.ee.platform.component.runner.vm.VirtualMachineTestSupport.KEY;
import static com.bytechef.ee.platform.component.runner.vm.VirtualMachineTestSupport.context;
import static com.bytechef.ee.platform.component.runner.vm.VirtualMachineTestSupport.deadline;
import static com.bytechef.ee.platform.component.runner.vm.VirtualMachineTestSupport.parameters;
import static com.bytechef.ee.platform.component.runner.vm.VirtualMachineTestSupport.request;
import static com.bytechef.ee.platform.component.runner.vm.VirtualMachineTestSupport.spec;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.component.runner.vm.VirtualMachine.State;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineTestSupport.CollectingSink;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineTestSupport.TestBackend;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.runner.remote.CleanupMode;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobContext;
import com.bytechef.platform.component.runner.remote.RemoteJobExit;
import com.bytechef.platform.component.runner.remote.RemoteJobHandle;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 * @version ee
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AbstractVirtualMachineTaskRunnerBackendTest {

    private static final RemoteJobContext CONTEXT = context(Duration.ofHours(1));
    private static final String PREFIX = "bytechef/m-1/";
    private static final RemoteJobHandle HANDLE = new RemoteJobHandle("m-1", Map.of("prefix", PREFIX));

    private final FakeVirtualMachineOperations operations = new FakeVirtualMachineOperations();
    private final TestBackend backend = new TestBackend(operations, true);
    private final CollectingSink sink = new CollectingSink();

    @Test
    void testSubmitKeepsTheEnvironmentOutOfTheStartupScript() throws Exception {
        RemoteJobHandle handle = submit();

        VirtualMachineRequest request = operations.request;

        assertThat(handle.id()).isEqualTo(request.name())
            .matches("bytechef-[0-9a-f]{32}-[0-9a-f]{8}");
        assertThat(handle.attributes()).containsEntry("prefix", "bytechef/" + request.name() + "/");
        assertThat(request.startupScript()).contains("shutdown -h +71", "/run.sh?method=GET&validity=PT1H10M")
            .doesNotContain("GREETING", "output.tar", "method=PUT");
        assertThat(operations.text(request.prefix() + "input.tar")).isEqualTo("input");
        assertThat(operations.text(request.prefix() + "run.sh"))
            .contains(
                "'GREETING=it'\\''s $HOME\nand `more`'", "input.tar?method=GET", "started?method=PUT",
                "output.tar?method=PUT", "exit?method=PUT");
    }

    @Test
    void testSubmitThatFailsDeletesTheStagedObjects() {
        operations.createFailure = new IOException("quota");

        assertThatThrownBy(this::submit).isInstanceOf(IllegalStateException.class)
            .hasMessage("The test-vm runner failed while starting the machine: described quota");
        assertThat(operations.objects).isEmpty();
        assertThat(operations.calls).contains("close");
    }

    @Test
    void testAnInterruptedCallIsReportedAsAnInterrupt() {
        operations.createFailure = new InterruptedIOException("closed");

        assertThatThrownBy(this::submit).isInstanceOf(InterruptedException.class);
        assertThat(operations.objects).isEmpty();
    }

    @Test
    void testAwaitReturnsTheReportedExitCode() throws Exception {
        machine(State.RUNNING);

        operations.onGetMachine = () -> operations.putText(PREFIX + "exit", "3\n");

        assertThat(await(deadline(), deadline())).isEqualTo(RemoteJobExit.of(3));
    }

    @Test
    void testAwaitReturnsWhyTheCodeCouldNotRun() throws Exception {
        operations.putText(PREFIX + "exit", "failed: the input could not be downloaded: 403\n");

        assertThat(await(deadline(), deadline()))
            .isEqualTo(new RemoteJobExit(true, null, "the input could not be downloaded: 403"));
    }

    @Test
    void testAwaitToleratesAnUnreadableReport() throws Exception {
        operations.putText(PREFIX + "exit", "");

        assertThat(await(deadline(), deadline()).reason()).contains("instead of an exit code");
    }

    @Test
    void testAMachineThatEndsRightAfterItsReportStillCounts() throws Exception {
        machine(State.ENDED);

        operations.onGetMachine = () -> operations.putText(PREFIX + "exit", "0");

        assertThat(await(deadline(), deadline())).isEqualTo(RemoteJobExit.of(0));
    }

    @Test
    void testAMachineThatEndsWithoutAReportShowsItsConsole() throws Exception {
        machine(State.ENDED);

        operations.console = "sh: curl: not found";

        RemoteJobExit exit = await(deadline(), deadline());

        assertThat(exit.exitCode()).isNull();
        assertThat(exit.reason()).isEqualTo("the machine m-1 ended before it reported a result: why");
        assertThat(sink.stderr).contains("curl: not found");
    }

    @Test
    void testANewMachineMayNotBeVisibleYet() throws Exception {
        operations.onGetMachine = new Runnable() {

            private int count;

            @Override
            public void run() {
                if (++count == 3) {
                    operations.putText(PREFIX + "exit", "0");
                }
            }
        };

        assertThat(await(deadline(), deadline())).isEqualTo(RemoteJobExit.of(0));
    }

    @Test
    void testAMachineThatDisappearsEndsTheWait() throws Exception {
        machine(State.RUNNING);

        operations.onGetMachine = new Runnable() {

            private int count;

            @Override
            public void run() {
                if (++count == 2) {
                    operations.virtualMachines.clear();
                }
            }
        };

        assertThat(await(deadline(), deadline()).reason()).isEqualTo("the machine m-1 disappeared");
    }

    @Test
    void testAMachineThatNeverStartsTheCodeNamesWhatTheImageNeeds() {
        machine(State.RUNNING);

        operations.console = "no network";

        assertThatThrownBy(() -> await(Deadline.after(Duration.ofMillis(1)), deadline()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage(
                "The test-vm machine m-1 did not start the code within PT0.001S (why). The image needs curl.");
        assertThat(sink.stderr).contains("no network");
    }

    @Test
    void testAStartedTaskRunsUntilTheCompletionDeadline() throws Exception {
        machine(State.RUNNING);

        operations.putText(PREFIX + "started", "started");

        assertThat(await(Deadline.after(Duration.ofMillis(1)), Deadline.after(Duration.ofMillis(100))))
            .isEqualTo(RemoteJobExit.timedOut());
    }

    @Test
    void testFindPrefersTheNewestMachineThatIsWorthResuming() {
        machine("ended", State.ENDED, "bytechef/ended/", "2026-01-03T00:00:00Z");
        machine("foreign", State.RUNNING, null, "2026-01-04T00:00:00Z");
        machine("old", State.RUNNING, "bytechef/old/", "2026-01-01T00:00:00Z");
        machine("new", State.STARTING, "bytechef/new/", "2026-01-02T00:00:00Z");
        machine("kept", State.RUNNING, "bytechef/kept/", "2026-01-05T00:00:00Z");

        operations.putText("bytechef/old/run.sh", "script");
        operations.putText("bytechef/new/run.sh", "script");

        assertThat(backend.find(KEY, CONTEXT)).contains(
            new RemoteJobHandle("new", Map.of("prefix", "bytechef/new/")));

        operations.putText("bytechef/ended/exit", "0");

        assertThat(backend.find(KEY, CONTEXT)
            .orElseThrow()
            .id()).isEqualTo("ended");
    }

    @Test
    void testFindWithoutMachines() {
        assertThat(backend.find(KEY, CONTEXT)).isEmpty();
    }

    @Test
    void testCollect() throws Exception {
        assertThat(backend.collect(HANDLE, deadline(), CONTEXT)).isNull();

        operations.putText(PREFIX + "output.tar", "archive");
        operations.calls.clear();

        try (InputStream inputStream = backend.collect(HANDLE, deadline(), CONTEXT)) {
            assertThat(inputStream.readAllBytes()).isEqualTo("archive".getBytes());
            assertThat(operations.calls).isEmpty();
        }

        assertThat(operations.calls).containsExactly("close");
    }

    @Test
    void testCleanupDeletesTheMachineAndItsObjects() {
        operations.putText(PREFIX + "output.tar", "archive");
        operations.putText(PREFIX + "exit", "0");

        // The machine of an ended task has switched itself off.
        backend.cleanup(HANDLE, CleanupMode.DETACH, CONTEXT);

        assertThat(operations.calls).isEmpty();
        assertThat(operations.objects).hasSize(2);

        backend.cleanup(HANDLE, CleanupMode.DELETE, CONTEXT);

        assertThat(operations.calls).containsExactly("delete m-1", "close");
        assertThat(operations.objects).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
        "STOP,DELETE,stop m-1", "KEEP,DELETE,", "STOP,KILL_AND_DELETE,delete m-1", "KEEP,KILL_AND_DELETE,delete m-1"
    })
    void testCleanupLeavesTheMachineOfAnEndedTaskOnRequest(
        MachineCleanup machineCleanup, CleanupMode cleanupMode, @Nullable String call) {

        operations.putText(PREFIX + "exit", "0");

        backend.machineCleanup = machineCleanup;

        backend.cleanup(HANDLE, cleanupMode, CONTEXT);

        assertThat(operations.calls).isEqualTo(call == null ? List.of("close") : List.of(call, "close"));
        assertThat(operations.objects).isEmpty();
    }

    @Test
    void testAReusedMachineIsGivenBackWhenItsEndedTaskIsKept() {
        backend.reused = true;

        operations.putText(PREFIX + "output.tar", "archive");

        backend.cleanup(HANDLE, CleanupMode.DETACH, keepingContext());

        // The task still runs, or a server that takes over still needs the machine to find the results.
        assertThat(operations.calls).containsExactly("close");

        operations.putText(PREFIX + "exit", "0");
        operations.calls.clear();

        backend.cleanup(HANDLE, CleanupMode.DETACH, CONTEXT);

        assertThat(operations.calls).isEmpty();

        backend.cleanup(HANDLE, CleanupMode.DETACH, keepingContext());

        assertThat(operations.calls).containsExactly("delete m-1", "close");
        assertThat(operations.objects).hasSize(2);
    }

    @Test
    void testAwaitOutlivesAnOutage() throws Exception {
        machine(State.RUNNING);

        operations.outages = 3;
        operations.onGetMachine = () -> operations.putText(PREFIX + "exit", "0");

        assertThat(await(deadline(), deadline())).isEqualTo(RemoteJobExit.of(0));
        assertThat(operations.outages).isZero();
    }

    @Test
    void testAKeptMachineDoesNotSwitchItselfOff() throws Exception {
        backend.machineCleanup = MachineCleanup.KEEP;

        submit();

        assertThat(operations.request.startupScript()).doesNotContain("shutdown");
        assertThat(operations.text(operations.request.prefix() + "run.sh")).doesNotContain("shutdown");
    }

    @Test
    void testAReusedMachineGetsDirectoriesOfTheRunAndIsNeverSwitchedOff() throws Exception {
        backend.machineCleanup = MachineCleanup.STOP;
        backend.reused = true;

        assertThat(backend.getRemoteWorkingDirectory(KEY, parameters())).matches("/var/lib/bytechef/[0-9a-f]{32}");

        RemoteJobHandle handle = submit();

        String script = operations.text(operations.request.prefix() + "run.sh");

        assertThat(operations.request.startupScript()).doesNotContain("shutdown")
            .contains("/var/lib/bytechef/" + handle.id() + "/run.sh", "-mtime +7 -exec rm -rf");
        assertThat(script).doesNotContain("shutdown")
            .contains("timeout -k 10 4200 env ", "rm -rf \"$work\" \"$stage\"", "trap ");

        operations.calls.clear();

        backend.cleanup(HANDLE, CleanupMode.DELETE, CONTEXT);

        assertThat(operations.calls).containsExactly("delete m-1", "close");
    }

    @Test
    void testValidateRefusesATaskThatOutlivesItsSignedAddresses() {
        backend.validate(request(), CONTEXT);

        assertThatThrownBy(() -> backend.validate(request(), context(Duration.ofDays(7))))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("expire after 7 days");
    }

    private RemoteJobExit await(Deadline runningDeadline, Deadline completionDeadline) throws InterruptedException {
        return backend.await(HANDLE, runningDeadline, completionDeadline, sink, CONTEXT);
    }

    private static RemoteJobContext keepingContext() {
        return new RemoteJobContext(
            CONTEXT.connection(), CONTEXT.operatorProperties(), CONTEXT.taskHost(),
            ParametersFactory.create(Map.of("delete", false)), CONTEXT.maxTransferBytes(), CONTEXT.completionBudget());
    }

    private void machine(State state) {
        machine("m-1", state, PREFIX, "2026-01-01T00:00:00Z");
    }

    private void machine(String id, State state, @Nullable String prefix, String createdAt) {
        operations.virtualMachines.add(new VirtualMachine(id, prefix, Instant.parse(createdAt), state, "why"));
    }

    private RemoteJobHandle submit() throws InterruptedException {
        return backend.submit(spec(), new ByteArrayInputStream("input".getBytes()), deadline(), CONTEXT);
    }
}
