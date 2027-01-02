/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud.compute;

import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudOperations;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachine;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineNames;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineRequest;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import com.google.api.services.compute.model.Instance;
import com.google.api.services.compute.model.Metadata;
import com.google.api.services.compute.model.Operation;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Runs a task on an instance the user already has. Google runs a script only when an instance boots, so the instance
 * gets the script in its metadata and is restarted. The metadata also says which run the instance belongs to.
 *
 * @author Ivica Cardic
 * @version ee
 */
final class GoogleExistingInstanceOperations extends GoogleComputeEngineOperations {

    static final String EXPIRES_ITEM = "bytechef-run-expires";
    static final String ORIGINAL_SCRIPT_ITEM = "bytechef-original-startup-script";
    static final String RUN_ITEM = "bytechef-run";
    static final String SCRIPT_ITEM = "startup-script";

    private static final Duration RESTORE_TIMEOUT = Duration.ofMinutes(1);

    private final String instanceName;

    GoogleExistingInstanceOperations(
        GoogleCloudOperations operations, String projectId, GoogleComputeEngineRunnerSettings runnerSettings,
        Duration pollInterval) {

        super(operations, projectId, runnerSettings, pollInterval);

        String name = runnerSettings.instanceName();

        if (name == null) {
            throw new IllegalArgumentException("No instance is named");
        }

        this.instanceName = name;
    }

    @Override
    public String createMachine(VirtualMachineRequest request, Deadline deadline)
        throws IOException, InterruptedException {

        String zone = runnerSettings.zone();

        Instance instance = operations.getInstance(projectId, zone, instanceName);

        if (instance == null) {
            throw new IllegalStateException("there is no instance %s in %s".formatted(instanceName, zone));
        }

        String status = String.valueOf(instance.getStatus());

        boolean running = "RUNNING".equals(status);

        if (!running && !"TERMINATED".equals(status) && !"STOPPED".equals(status)) {
            throw new IllegalStateException(
                "the instance %s can be started only when it is stopped, and it is %s".formatted(
                    instanceName, status));
        }

        Map<String, String> items = items(instance);

        Instant now = Instant.now();

        if (items.containsKey(RUN_ITEM) && now.isBefore(expiry(items))) {
            throw new IllegalStateException(
                "the instance %s is running another task, and it takes one at a time".formatted(instanceName));
        }

        String originalScript = items.get(SCRIPT_ITEM);

        // The script of a run that was never cleaned up is not the user's own.
        if (originalScript != null && !items.containsKey(RUN_ITEM)) {
            items.put(ORIGINAL_SCRIPT_ITEM, originalScript);
        }

        items.put(
            EXPIRES_ITEM, String.valueOf(
                now.plus(request.maxLifetime())
                    .getEpochSecond()));
        items.put(RUN_ITEM, request.name());
        items.put(SCRIPT_ITEM, request.startupScript());

        boolean started = false;

        try {
            // The fingerprint of the metadata makes Google refuse the change when another run was faster.
            waitFor(
                operations.setInstanceMetadata(projectId, zone, instanceName, metadata(instance, items)), deadline,
                "preparing the machine");
            waitFor(
                running
                    ? operations.resetInstance(projectId, zone, instanceName)
                    : operations.startInstance(projectId, zone, instanceName),
                deadline, "starting the machine");

            started = true;

            return request.name();
        } finally {
            if (!started) {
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
        Instance instance = operations.getInstance(projectId, runnerSettings.zone(), instanceName);

        if (instance == null || !id.equals(items(instance).get(RUN_ITEM))) {
            return null;
        }

        return new VirtualMachine(
            id, VirtualMachineNames.stagingPrefix(id), null, state(instance.getStatus()), reason(instance));
    }

    @Override
    public List<VirtualMachine> findMachines(RemoteJobKey key) throws IOException {
        Instance instance = operations.getInstance(projectId, runnerSettings.zone(), instanceName);

        String name = instance == null ? null : items(instance).get(RUN_ITEM);

        if (name == null || !name.startsWith(VirtualMachineNames.namePrefix(key))) {
            return List.of();
        }

        VirtualMachine virtualMachine = getMachine(name);

        return virtualMachine == null ? List.of() : List.of(virtualMachine);
    }

    /**
     * Gives the instance its own metadata back and leaves it running.
     */
    @Override
    public void deleteMachine(String id) throws IOException {
        restoreMetadata(id);
    }

    /**
     * Restarts the instance, since nothing else ends the code there from outside. The user's own startup script runs
     * again, as after any restart.
     */
    @Override
    public void killMachine(String id) throws IOException {
        Operation operation = restoreMetadata(id);

        if (operation == null) {
            return;
        }

        try {
            waitFor(operation, Deadline.after(RESTORE_TIMEOUT), "giving the machine back");
        } catch (InterruptedException exception) {
            Thread.currentThread()
                .interrupt();
        }

        Instance instance = operations.getInstance(projectId, runnerSettings.zone(), instanceName);

        if (instance != null && "RUNNING".equals(instance.getStatus())) {
            operations.resetInstance(projectId, runnerSettings.zone(), instanceName);
        }
    }

    /**
     * @return {@code null} when the instance does not belong to the run
     */
    private @Nullable Operation restoreMetadata(String id) throws IOException {
        Instance instance = operations.getInstance(projectId, runnerSettings.zone(), instanceName);

        if (instance == null) {
            return null;
        }

        Map<String, String> items = items(instance);

        if (!id.equals(items.get(RUN_ITEM))) {
            return null;
        }

        String originalScript = items.remove(ORIGINAL_SCRIPT_ITEM);

        items.remove(EXPIRES_ITEM);
        items.remove(RUN_ITEM);
        items.remove(SCRIPT_ITEM);

        if (originalScript != null) {
            items.put(SCRIPT_ITEM, originalScript);
        }

        return operations.setInstanceMetadata(
            projectId, runnerSettings.zone(), instanceName, metadata(instance, items));
    }

    @Override
    public String readConsole(String id) throws IOException {
        return super.readConsole(instanceName);
    }

    private static Instant expiry(Map<String, String> items) {
        try {
            return Instant.ofEpochSecond(Long.parseLong(items.getOrDefault(EXPIRES_ITEM, "0")));
        } catch (NumberFormatException exception) {
            return Instant.EPOCH;
        }
    }

    private static Map<String, String> items(Instance instance) {
        Map<String, String> items = new LinkedHashMap<>();
        Metadata metadata = instance.getMetadata();

        if (metadata != null && metadata.getItems() != null) {
            for (Metadata.Items item : metadata.getItems()) {
                items.put(item.getKey(), item.getValue());
            }
        }

        return items;
    }

    private static Metadata metadata(Instance instance, Map<String, String> items) {
        List<Metadata.Items> metadataItems = new ArrayList<>();

        items.forEach(
            (key, value) -> metadataItems.add(
                new Metadata.Items().setKey(key)
                    .setValue(value)));

        Metadata metadata = instance.getMetadata();

        return new Metadata().setFingerprint(metadata == null ? null : metadata.getFingerprint())
            .setItems(metadataItems);
    }
}
