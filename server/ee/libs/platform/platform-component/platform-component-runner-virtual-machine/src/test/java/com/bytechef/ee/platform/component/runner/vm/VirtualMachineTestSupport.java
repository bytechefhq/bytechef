/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.vm;

import static org.mockito.Mockito.mock;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.runner.TaskRunnerConnection;
import com.bytechef.platform.component.runner.TaskRunnerRequest;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobContext;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import com.bytechef.platform.component.runner.remote.RemoteLogSink;
import com.bytechef.platform.component.runner.remote.RemotePullPolicy;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * @author Ivica Cardic
 * @version ee
 */
final class VirtualMachineTestSupport {

    static final RemoteJobKey KEY = new RemoteJobKey("public-100-7", 100L);

    private VirtualMachineTestSupport() {
    }

    static RemoteJobContext context(Duration completionBudget) {
        return new RemoteJobContext(
            new ComponentConnection("aws", 1, 1L, Map.of(), null), Map.of(), null, parameters(), 1024 * 1024,
            completionBudget);
    }

    static Deadline deadline() {
        return Deadline.after(Duration.ofMinutes(2));
    }

    static Parameters parameters() {
        return ParametersFactory.create(Map.of("completionCheckInterval", "PT0.05S"));
    }

    static TaskRunnerRequest request() {
        return new TaskRunnerRequest(
            "shell", "true", List.of(), Map.of(), Map.of(), Map.of(), List.of(), ParametersFactory.create(Map.of()),
            parameters(), null, Map.of(), mock(ActionContext.class));
    }

    static RemoteJobSpec spec() {
        return spec(VirtualMachineScript.WORK_DIRECTORY);
    }

    static RemoteJobSpec spec(String workDirectory) {
        return new RemoteJobSpec(
            KEY, "shell", "commands.sh", List.of("/bin/sh"),
            Map.of(
                "BYTECHEF_OUTPUT_DIR", workDirectory + "/output", "GREETING",
                "it's $HOME\nand `more`"),
            workDirectory, RemotePullPolicy.IF_NOT_PRESENT, parameters());
    }

    static class TestBackend extends AbstractVirtualMachineTaskRunnerBackend {

        boolean containerGroup;
        MachineCleanup machineCleanup = MachineCleanup.DELETE;
        boolean reused;

        private final boolean poweredOffByScript;
        private final VirtualMachineOperations operations;

        TestBackend(VirtualMachineOperations operations, boolean poweredOffByScript) {
            super(Duration.ofMillis(10));

            this.operations = operations;
            this.poweredOffByScript = poweredOffByScript;
        }

        @Override
        protected String describe(Exception exception) {
            return "described " + exception.getMessage();
        }

        @Override
        protected String getImageRequirements() {
            return "The image needs curl.";
        }

        @Override
        protected VirtualMachineOperations operations(RemoteJobContext context) {
            return operations;
        }

        @Override
        protected boolean isContainerGroup() {
            return containerGroup;
        }

        @Override
        protected boolean isMachineReused(Parameters runnerParameters) {
            return reused;
        }

        @Override
        protected MachineCleanup machineCleanup(Parameters runnerParameters) {
            return machineCleanup;
        }

        @Override
        protected boolean isPoweredOffByScript() {
            return poweredOffByScript;
        }

        @Override
        public String getType() {
            return "test-vm";
        }

        @Override
        public String getTitle() {
            return "Test VM";
        }

        @Override
        public List<? extends ModifiableValueProperty<?, ?>> getProperties(Map<String, String> operatorProperties) {
            return List.of();
        }

        @Override
        public Optional<TaskRunnerConnection> getConnection() {
            return Optional.empty();
        }

        @Override
        public void validate(TaskRunnerRequest request, RemoteJobContext context) {
            validateCommon(context);
        }
    }

    static final class CollectingSink implements RemoteLogSink {

        final StringBuilder stderr = new StringBuilder();
        final StringBuilder stdout = new StringBuilder();

        @Override
        public void appendStdout(byte[] buffer, int length) {
            stdout.append(new String(buffer, 0, length, StandardCharsets.UTF_8));
        }

        @Override
        public void appendStderr(byte[] buffer, int length) {
            stderr.append(new String(buffer, 0, length, StandardCharsets.UTF_8));
        }
    }
}
