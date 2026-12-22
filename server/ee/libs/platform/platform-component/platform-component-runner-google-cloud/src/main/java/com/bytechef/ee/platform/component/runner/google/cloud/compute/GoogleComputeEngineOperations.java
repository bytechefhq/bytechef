/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud.compute;

import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudJobNames;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudOperations;
import com.bytechef.ee.platform.component.runner.vm.MachineCleanup;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachine;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachine.State;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineNames;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineOperations;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineRequest;
import com.bytechef.platform.component.runner.remote.Deadline;
import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import com.google.api.services.compute.model.AccessConfig;
import com.google.api.services.compute.model.AttachedDisk;
import com.google.api.services.compute.model.AttachedDiskInitializeParams;
import com.google.api.services.compute.model.Instance;
import com.google.api.services.compute.model.Metadata;
import com.google.api.services.compute.model.NetworkInterface;
import com.google.api.services.compute.model.Operation;
import com.google.api.services.compute.model.Scheduling;
import com.google.api.services.compute.model.ServiceAccount;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 * @version ee
 */
class GoogleComputeEngineOperations implements VirtualMachineOperations {

    private static final String DEFAULT_NETWORK = "global/networks/default";

    protected final GoogleCloudOperations operations;
    protected final Duration pollInterval;
    protected final String projectId;
    protected final GoogleComputeEngineRunnerSettings runnerSettings;

    GoogleComputeEngineOperations(
        GoogleCloudOperations operations, String projectId, GoogleComputeEngineRunnerSettings runnerSettings,
        Duration pollInterval) {

        this.operations = operations;
        this.pollInterval = pollInterval;
        this.projectId = projectId;
        this.runnerSettings = runnerSettings;
    }

    @Override
    public void putObject(String key, Path file) throws IOException {
        operations.putObject(runnerSettings.bucket(), key, file);
    }

    @Override
    public @Nullable InputStream getObject(String key) throws IOException {
        return operations.getObject(runnerSettings.bucket(), key);
    }

    @Override
    public boolean objectExists(String key) throws IOException {
        return operations.objectExists(runnerSettings.bucket(), key);
    }

    @Override
    public void deleteObject(String key) throws IOException {
        operations.deleteObject(runnerSettings.bucket(), key);
    }

    @Override
    public String signGetUrl(String key, Duration validity) {
        return operations.signUrl("GET", runnerSettings.bucket(), key, validity);
    }

    @Override
    public String signPutUrl(String key, Duration validity) {
        return operations.signUrl("PUT", runnerSettings.bucket(), key, validity);
    }

    /**
     * Google accepts a request it cannot fulfill, such as one above the quota, and reports that in its operation only.
     */
    @Override
    public String createMachine(VirtualMachineRequest request, Deadline deadline)
        throws IOException, InterruptedException {

        String zone = runnerSettings.zone();
        boolean created = false;

        try {
            Operation operation = operations.insertInstance(projectId, zone, instance(request, runnerSettings));

            waitFor(operation, deadline, "creating the machine");

            created = true;

            return request.name();
        } finally {
            if (!created) {
                boolean interrupted = Thread.interrupted();

                try {
                    operations.deleteInstance(projectId, zone, request.name());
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
        Instance instance = operations.getInstance(projectId, runnerSettings.zone(), id);

        return instance == null ? null : virtualMachine(instance);
    }

    @Override
    public List<VirtualMachine> findMachines(RemoteJobKey key) throws IOException {
        return operations.listInstances(
            projectId, runnerSettings.zone(),
            "labels.%s=%s".formatted(GoogleCloudJobNames.LABEL_KEY, GoogleCloudJobNames.keyHash(key)))
            .stream()
            .map(GoogleComputeEngineOperations::virtualMachine)
            .toList();
    }

    @Override
    public void deleteMachine(String id) throws IOException {
        operations.deleteInstance(projectId, runnerSettings.zone(), id);
    }

    @Override
    public String readConsole(String id) throws IOException {
        return operations.readSerialPort(projectId, runnerSettings.zone(), id);
    }

    @Override
    public void close() {
        operations.close();
    }

    @Override
    public void stopMachine(String id) throws IOException {
        operations.stopInstance(projectId, runnerSettings.zone(), id);
    }

    protected void waitFor(Operation operation, Deadline deadline, String phase)
        throws IOException, InterruptedException {

        Operation currentOperation = operation;

        while (!"DONE".equals(currentOperation.getStatus())) {
            deadline.check(GoogleComputeEngineTaskRunnerBackend.TYPE, phase);

            Thread.sleep(pollInterval.toMillis());

            currentOperation = operations.getZoneOperation(
                projectId, runnerSettings.zone(), currentOperation.getName());
        }

        Operation.Error error = currentOperation.getError();

        if (error != null) {
            throw new IllegalStateException(
                error.getErrors()
                    .stream()
                    .map(errors -> errors.getCode() + ": " + errors.getMessage())
                    .collect(Collectors.joining("; ")));
        }
    }

    static Instance instance(VirtualMachineRequest request, GoogleComputeEngineRunnerSettings runnerSettings) {
        AttachedDiskInitializeParams initializeParams = new AttachedDiskInitializeParams()
            .setSourceImage(runnerSettings.sourceImage());

        Integer diskSize = runnerSettings.diskSize();

        if (diskSize != null) {
            initializeParams.setDiskSizeGb(diskSize.longValue());
        }

        NetworkInterface networkInterface = new NetworkInterface();

        String network = runnerSettings.network();
        String subnetwork = runnerSettings.subnetwork();

        if (network == null && subnetwork == null) {
            networkInterface.setNetwork(DEFAULT_NETWORK);
        } else {
            networkInterface.setNetwork(network)
                .setSubnetwork(subnetwork);
        }

        if (runnerSettings.assignPublicIp()) {
            networkInterface.setAccessConfigs(
                List.of(new AccessConfig().setName("External NAT")
                    .setType("ONE_TO_ONE_NAT")));
        }

        Instance instance = new Instance()
            .setName(request.name())
            .setDisks(
                List.of(new AttachedDisk().setAutoDelete(true)
                    .setBoot(true)
                    .setInitializeParams(initializeParams)))
            .setLabels(GoogleCloudJobNames.labels(request.key()))
            .setMachineType("zones/%s/machineTypes/%s".formatted(runnerSettings.zone(), runnerSettings.machineType()))
            .setMetadata(
                new Metadata().setItems(
                    List.of(new Metadata.Items().setKey("startup-script")
                        .setValue(request.startupScript()))))
            .setNetworkInterfaces(List.of(networkInterface))
            .setScheduling(scheduling(request, runnerSettings.machineCleanup()));

        String serviceAccount = runnerSettings.serviceAccount();

        if (serviceAccount != null) {
            instance.setServiceAccounts(
                List.of(new ServiceAccount().setEmail(serviceAccount)
                    .setScopes(List.of("https://www.googleapis.com/auth/cloud-platform"))));
        }

        return instance;
    }

    @Nullable
    private static Instant createdAt(Instance instance) {
        String creationTimestamp = instance.getCreationTimestamp();

        return creationTimestamp == null ? null : OffsetDateTime.parse(creationTimestamp)
            .toInstant();
    }

    /**
     * Google deletes or stops the machine itself, should nobody else do it.
     */
    private static Scheduling scheduling(VirtualMachineRequest request, MachineCleanup machineCleanup) {
        Scheduling scheduling = new Scheduling().setAutomaticRestart(false);

        if (machineCleanup == MachineCleanup.KEEP) {
            return scheduling;
        }

        com.google.api.services.compute.model.Duration maxRunDuration =
            new com.google.api.services.compute.model.Duration().setSeconds(
                request.maxLifetime()
                    .toSeconds());

        return scheduling.setInstanceTerminationAction(machineCleanup.name())
            .setMaxRunDuration(maxRunDuration);
    }

    protected static String reason(Instance instance) {
        String statusMessage = instance.getStatusMessage();

        return instance.getStatus() +
            (statusMessage == null || statusMessage.isBlank() ? "" : ", " + statusMessage);
    }

    protected static State state(@Nullable String status) {
        if (status == null) {
            return State.STARTING;
        }

        return switch (status) {
            case "PENDING", "PROVISIONING", "STAGING" -> State.STARTING;
            case "RUNNING" -> State.RUNNING;
            default -> State.ENDED;
        };
    }

    private static VirtualMachine virtualMachine(Instance instance) {
        return new VirtualMachine(
            instance.getName(), VirtualMachineNames.stagingPrefix(instance.getName()), createdAt(instance),
            state(instance.getStatus()),
            reason(instance));
    }
}
