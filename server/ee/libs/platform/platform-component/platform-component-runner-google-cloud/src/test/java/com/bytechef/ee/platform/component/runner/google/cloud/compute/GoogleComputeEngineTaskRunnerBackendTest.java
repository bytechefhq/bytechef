/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud.compute;

import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.KEY;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.context;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.deadline;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.request;
import static com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.spec;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.component.runner.google.cloud.FakeGoogleCloudOperations;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudTestSupport.CollectingSink;
import com.bytechef.platform.component.runner.remote.CleanupMode;
import com.bytechef.platform.component.runner.remote.RemoteJobExit;
import com.bytechef.platform.component.runner.remote.RemoteJobHandle;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.google.api.services.compute.model.Instance;
import com.google.api.services.compute.model.Metadata;
import com.google.api.services.compute.model.NetworkInterface;
import com.google.api.services.compute.model.Operation;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 * @version ee
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class GoogleComputeEngineTaskRunnerBackendTest {

    private final FakeGoogleCloudOperations operations = new FakeGoogleCloudOperations();
    private final GoogleComputeEngineTaskRunnerBackend backend = new GoogleComputeEngineTaskRunnerBackend(
        operations.factory(), Duration.ofMillis(1));
    private final Map<String, Object> parameters = new HashMap<>(
        Map.of("bucket", "acme-staging", "completionCheckInterval", "PT0.01S", "zone", "europe-west1-b"));

    @AfterEach
    void afterEach() {
        assertThat(operations.openCount()).isZero();
    }

    @Test
    void testValidateAcceptsTheDefaults() {
        backend.validate(request(parameters), context(parameters));
    }

    @ParameterizedTest
    @CsvSource({
        "zone,europe-west1", "machineType,E2", "sourceImage,debian-12", "bucket,x", "diskSize,0", "instanceName,Tools",
        "machineCleanup,BURN"
    })
    void testValidateRefusesAnUnusableParameter(String name, String value) {
        parameters.put(name, value);

        assertThatThrownBy(() -> backend.validate(request(parameters), context(parameters)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("google-compute-engine");
    }

    @Test
    void testSubmitStartsADisposableMachine() throws Exception {
        operations.instanceOperations.add(new Operation().setName("o")
            .setStatus("RUNNING"));
        operations.instanceOperations.add(new Operation().setName("o")
            .setStatus("DONE"));

        RemoteJobHandle handle = submit();

        Instance instance = operations.instances.get(handle.id());

        assertThat(instance.getLabels()).containsEntry("bytechef-job-id", "100");
        assertThat(instance.getMachineType()).isEqualTo("zones/europe-west1-b/machineTypes/e2-medium");
        assertThat(instance.getMetadata()
            .getItems()
            .getFirst()
            .getValue()).contains("/run.sh");

        NetworkInterface networkInterface = instance.getNetworkInterfaces()
            .getFirst();

        assertThat(networkInterface.getNetwork()).isEqualTo("global/networks/default");
        assertThat(networkInterface.getAccessConfigs()).hasSize(1);
        assertThat(instance.getScheduling()
            .getMaxRunDuration()
            .getSeconds()).isEqualTo(4200);
        assertThat(instance.getServiceAccounts()).isNull();
        assertThat(operations.regions).containsExactly("europe-west1");
    }

    @Test
    void testSubmitUsesTheNetworkAndTheServiceAccountItIsGiven() throws Exception {
        parameters.putAll(
            Map.of(
                "assignPublicIp", false, "diskSize", 50, "serviceAccount", "run@acme.iam.gserviceaccount.com",
                "subnetwork", "projects/acme/regions/europe-west1/subnetworks/tasks"));

        Instance instance = operations.instances.get(submit().id());

        assertThat(instance.getDisks()
            .getFirst()
            .getInitializeParams()
            .getDiskSizeGb()).isEqualTo(50);

        NetworkInterface networkInterface = instance.getNetworkInterfaces()
            .getFirst();

        assertThat(networkInterface.getAccessConfigs()).isNull();
        assertThat(networkInterface.getNetwork()).isNull();
        assertThat(networkInterface.getSubnetwork()).endsWith("subnetworks/tasks");
        assertThat(instance.getServiceAccounts()
            .getFirst()
            .getEmail()).isEqualTo("run@acme.iam.gserviceaccount.com");
    }

    @Test
    void testAMachineGoogleCannotStartIsReportedAndDeleted() {
        operations.instanceOperations.add(
            new Operation().setStatus("DONE")
                .setError(
                    new Operation.Error().setErrors(
                        List.of(new Operation.Error.Errors().setCode("QUOTA_EXCEEDED")
                            .setMessage("CPUS")))));

        assertThatThrownBy(this::submit).isInstanceOf(IllegalStateException.class)
            .hasMessage(
                "The google-compute-engine runner failed while starting the machine: QUOTA_EXCEEDED: CPUS");
        assertThat(operations.instances).isEmpty();
        assertThat(operations.objects).isEmpty();
    }

    @Test
    void testARefusedRequestIsReportedWithGooglesMessage() {
        operations.failCreate = GoogleCloudTestSupport.responseException(403);

        assertThatThrownBy(this::submit).hasMessageEndingWith("while starting the machine: HTTP 403");
    }

    @Test
    void testARunIsFoundFollowedAndDeleted() throws Exception {
        RemoteJobHandle handle = submit();

        operations.instances.get(handle.id())
            .setCreationTimestamp("2026-01-01T00:00:00.000-08:00")
            .setStatus("RUNNING");

        assertThat(backend.find(KEY, context(parameters))).contains(handle);
        assertThat(operations.calls.getLast()).matches("listInstances labels\\.bytechef-key=[0-9a-f]{32}");

        operations.objects.put(
            "acme-staging/" + handle.attributes()
                .get("prefix") + "exit",
            "0".getBytes(StandardCharsets.UTF_8));

        assertThat(await(handle, new CollectingSink())).isEqualTo(RemoteJobExit.of(0));

        backend.cleanup(handle, CleanupMode.DELETE, context(parameters));

        assertThat(operations.instances).isEmpty();
        assertThat(operations.objects).isEmpty();
    }

    @Test
    void testAStoppedMachineShowsItsSerialPort() throws Exception {
        RemoteJobHandle handle = submit();
        CollectingSink sink = new CollectingSink();

        operations.instances.get(handle.id())
            .setStatus("TERMINATED")
            .setStatusMessage("preempted");

        assertThat(await(handle, sink).reason()).endsWith("TERMINATED, preempted");
        assertThat(sink.stderr).contains("the console of " + handle.id());
    }

    @Test
    void testAMachineMayBeStoppedOrKept() throws Exception {
        parameters.put("machineCleanup", "STOP");

        RemoteJobHandle handle = submit();

        assertThat(operations.instances.get(handle.id())
            .getScheduling()
            .getInstanceTerminationAction()).isEqualTo("STOP");

        backend.cleanup(handle, CleanupMode.DELETE, context(parameters));

        assertThat(operations.calls).contains("stopInstance " + handle.id());

        parameters.put("machineCleanup", "KEEP");

        assertThat(operations.instances.get(submit().id())
            .getScheduling()
            .getMaxRunDuration()).isNull();
    }

    @ParameterizedTest
    @CsvSource({
        "RUNNING,resetInstance tools", "TERMINATED,startInstance tools"
    })
    void testAnExistingInstanceIsRestartedAndGetsItsOwnScriptBack(String status, String call) throws Exception {
        Instance instance = existingInstance(status);

        RemoteJobHandle handle = submit();

        assertThat(operations.calls).contains("setInstanceMetadata tools", call);
        assertThat(items(instance)).containsEntry("bytechef-run", handle.id())
            .containsEntry("bytechef-original-startup-script", "echo mine")
            .containsEntry("other", "kept");
        assertThat(items(instance).get("startup-script")).contains("/run.sh");
        assertThat(instance.getMetadata()
            .getFingerprint()).isEqualTo("f1");

        instance.setStatus("RUNNING");

        assertThat(backend.find(KEY, context(parameters))).contains(handle);
        assertThatThrownBy(this::submit).hasMessageContaining("is running another task");

        operations.calls.clear();

        backend.cleanup(handle, CleanupMode.KILL_AND_DELETE, context(parameters));

        // Nothing but a restart ends the code on it.
        assertThat(operations.calls).startsWith("setInstanceMetadata tools", "resetInstance tools");
        assertThat(items(instance)).isEqualTo(Map.of("other", "kept", "startup-script", "echo mine"));
        assertThat(operations.instances).containsKey("tools");
        assertThat(backend.find(KEY, context(parameters))).isEmpty();
    }

    @Test
    void testAnExistingInstanceIsNotRestartedAfterATaskThatEnded() throws Exception {
        Instance instance = existingInstance("RUNNING");

        RemoteJobHandle handle = submit();

        operations.calls.clear();

        backend.cleanup(handle, CleanupMode.DELETE, context(parameters));

        assertThat(operations.calls).contains("setInstanceMetadata tools")
            .doesNotContain("resetInstance tools");
        assertThat(items(instance)).isEqualTo(Map.of("other", "kept", "startup-script", "echo mine"));
    }

    @Test
    void testAnExistingInstanceIsGivenBackWhenItCannotBeRestarted() {
        Instance instance = existingInstance("RUNNING");

        operations.instanceOperations.add(new Operation().setStatus("DONE"));
        operations.instanceOperations.add(
            new Operation().setStatus("DONE")
                .setError(
                    new Operation.Error().setErrors(
                        List.of(new Operation.Error.Errors().setCode("STOCKOUT")
                            .setMessage("none left")))));

        assertThatThrownBy(this::submit).hasMessageEndingWith("STOCKOUT: none left");
        assertThat(items(instance)).isEqualTo(Map.of("other", "kept", "startup-script", "echo mine"));
    }

    @Test
    void testAnExistingInstanceHasToBeThereAndStartable() {
        parameters.put("instanceName", "tools");

        assertThatThrownBy(this::submit).hasMessageContaining("there is no instance tools in europe-west1-b");

        existingInstance("SUSPENDED");

        assertThatThrownBy(this::submit).hasMessageContaining("it is SUSPENDED");
    }

    private Instance existingInstance(String status) {
        parameters.put("instanceName", "tools");

        Instance instance = new Instance().setName("tools")
            .setMetadata(
                new Metadata().setFingerprint("f1")
                    .setItems(
                        List.of(
                            new Metadata.Items().setKey("startup-script")
                                .setValue("echo mine"),
                            new Metadata.Items().setKey("other")
                                .setValue("kept"))))
            .setStatus(status);

        operations.instances.put("tools", instance);

        return instance;
    }

    private static Map<String, String> items(Instance instance) {
        return instance.getMetadata()
            .getItems()
            .stream()
            .collect(Collectors.toMap(Metadata.Items::getKey, Metadata.Items::getValue));
    }

    private RemoteJobExit await(RemoteJobHandle handle, CollectingSink sink) throws InterruptedException {
        return backend.await(handle, deadline(), deadline(), sink, context(parameters));
    }

    private RemoteJobHandle submit() throws InterruptedException {
        return backend.submit(
            spec(parameters, List.of("python3"), "script.py", backend.getRemoteWorkingDirectory()),
            new ByteArrayInputStream(new byte[] {
                1
            }), deadline(), context(parameters));
    }
}
