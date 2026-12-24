/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.vm;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.platform.component.runner.azure.batch.AzureConnectionSettings;
import com.bytechef.ee.platform.component.runner.azure.batch.AzureHttpClient;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachine;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachine.State;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineNames;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineRequest;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import java.io.IOException;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Runs a task on a machine the user already has. Each run is a
 * <a href="https://learn.microsoft.com/azure/virtual-machines/linux/run-command-managed">run command</a> of the
 * machine, so what is a machine to the runner is a run command here.
 *
 * @author Ivica Cardic
 * @version ee
 */
final class RestAzureRunCommandOperations extends RestAzureVirtualMachineOperations {

    private final String machineName;
    private final Duration pollInterval;

    RestAzureRunCommandOperations(
        AzureConnectionSettings connectionSettings, AzureVirtualMachineRunnerSettings runnerSettings) {

        this(
            connectionSettings, runnerSettings, PUBLIC_CLOUD, Clock.systemUTC(), Duration.ofSeconds(1),
            Duration.ofSeconds(5));
    }

    RestAzureRunCommandOperations(
        AzureConnectionSettings connectionSettings, AzureVirtualMachineRunnerSettings runnerSettings,
        Endpoints endpoints, Clock clock, Duration retryDelay, Duration pollInterval) {

        super(connectionSettings, runnerSettings, endpoints, clock, retryDelay);

        String name = runnerSettings.machineName();

        if (name == null) {
            throw new IllegalArgumentException("No machine is named");
        }

        this.machineName = name;
        this.pollInterval = pollInterval;
    }

    @Override
    public String createMachine(VirtualMachineRequest request, Deadline deadline)
        throws IOException, InterruptedException {

        String location = startExistingMachine(deadline);
        boolean created = false;

        Map<String, Object> body = Map.of(
            "location", location, "properties",
            Map.of(
                "asyncExecution", true, "source", Map.of("script", request.startupScript()), "timeoutInSeconds",
                request.maxLifetime()
                    .toSeconds()),
            "tags", AzureVirtualMachineFactory.tags(request));

        try {
            send("PUT", runCommandUri(request.name(), ""), body);

            created = true;

            return request.name();
        } finally {
            if (!created) {
                boolean interrupted = Thread.interrupted();

                try {
                    deleteMachine(request.name());
                } finally {
                    if (interrupted) {
                        Thread.currentThread()
                            .interrupt();
                    }
                }
            }
        }
    }

    @Override
    public @Nullable VirtualMachine getMachine(String id) throws IOException {
        Map<?, ?> properties = runCommandProperties(id);

        if (properties == null) {
            return null;
        }

        Map<?, ?> instanceView = instanceView(properties);
        String provisioningState = text(properties, "provisioningState");
        String executionState = text(instanceView, "executionState");

        State state = switch (executionState) {
            case "Running" -> State.RUNNING;
            case "Failed", "Succeeded", "TimedOut", "Canceled" -> State.ENDED;
            default -> "Failed".equals(provisioningState) ? State.ENDED : State.STARTING;
        };

        String message = text(instanceView, "executionMessage");

        String reason = "provisioning %s, execution %s".formatted(provisioningState, executionState) +
            (message.isEmpty() ? "" : ", " + message);

        return new VirtualMachine(id, VirtualMachineNames.stagingPrefix(id), null, state, reason);
    }

    @Override
    public List<VirtualMachine> findMachines(RemoteJobKey key) throws IOException {
        List<VirtualMachine> virtualMachines = new ArrayList<>();

        for (String name : findNames(runCommandUri("", ""), VirtualMachineNames.keyHash(key))) {
            VirtualMachine virtualMachine = getMachine(name);

            if (virtualMachine != null) {
                virtualMachines.add(virtualMachine);
            }
        }

        return virtualMachines;
    }

    /**
     * Deletes the run command, which also ends its script, and leaves the machine running.
     */
    @Override
    public void deleteMachine(String id) throws IOException {
        call(() -> AzureHttpClient.orNull(() -> send("DELETE", runCommandUri(id, ""), null)));
    }

    @Override
    public String readConsole(String id) throws IOException {
        Map<?, ?> properties = runCommandProperties(id);

        if (properties == null) {
            return "";
        }

        Map<?, ?> instanceView = instanceView(properties);

        return text(instanceView, "output") + text(instanceView, "error");
    }

    @Nullable
    private Map<?, ?> runCommandProperties(String id) throws IOException {
        String body = call(
            () -> AzureHttpClient.orNull(() -> send("GET", runCommandUri(id, "&$expand=instanceView"), null)));

        if (body == null) {
            return null;
        }

        return JsonUtils.readMap(body)
            .get("properties") instanceof Map<?, ?> properties ? properties : Map.of();
    }

    private URI runCommandUri(String name, String query) {
        return machineUri(machineName, "/runCommands" + (name.isEmpty() ? "" : "/" + name), query);
    }

    /**
     * @return where the machine is, which the run command has to repeat
     */
    private String startExistingMachine(Deadline deadline) throws IOException, InterruptedException {
        boolean startRequested = false;

        while (true) {
            String body = AzureHttpClient.orNull(
                () -> send("GET", machineUri(machineName, "", "&$expand=instanceView"), null));

            if (body == null) {
                throw new IllegalStateException(
                    "there is no virtual machine %s in the resource group %s".formatted(
                        machineName, runnerSettings.resourceGroup()));
            }

            Map<String, ?> machine = JsonUtils.readMap(body);

            VirtualMachine virtualMachine = virtualMachine(machineName, machine);

            if (virtualMachine.state() == State.RUNNING) {
                return text(machine, "location");
            }

            if (virtualMachine.state() == State.ENDED && !startRequested) {
                send("POST", machineUri(machineName, "/start", ""), null);

                startRequested = true;
            }

            deadline.check(AzureVirtualMachineTaskRunnerBackend.TYPE, "starting the machine");

            Thread.sleep(pollInterval.toMillis());
        }
    }

    private static Map<?, ?> instanceView(Map<?, ?> properties) {
        return properties.get("instanceView") instanceof Map<?, ?> instanceView ? instanceView : Map.of();
    }
}
