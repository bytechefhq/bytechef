/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud.batch;

import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import com.google.api.services.batch.v1.model.AllocationPolicy;
import com.google.api.services.batch.v1.model.ComputeResource;
import com.google.api.services.batch.v1.model.Container;
import com.google.api.services.batch.v1.model.Disk;
import com.google.api.services.batch.v1.model.Environment;
import com.google.api.services.batch.v1.model.InstancePolicy;
import com.google.api.services.batch.v1.model.InstancePolicyOrTemplate;
import com.google.api.services.batch.v1.model.Job;
import com.google.api.services.batch.v1.model.LogsPolicy;
import com.google.api.services.batch.v1.model.NetworkInterface;
import com.google.api.services.batch.v1.model.NetworkPolicy;
import com.google.api.services.batch.v1.model.Runnable;
import com.google.api.services.batch.v1.model.ServiceAccount;
import com.google.api.services.batch.v1.model.TaskGroup;
import com.google.api.services.batch.v1.model.TaskSpec;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Builds a job of three containers that run one after the other and share a working directory: the first downloads the
 * input, the second runs the code, and the third uploads the output, whether the code succeeded or not.
 *
 * <p>
 * The working directory is a Docker volume and not a directory of the virtual machine, because Batch runs
 * container-only jobs on Container-Optimized OS, where the writable directories do not let programs run. A compiler
 * that builds into its cache under the working directory would fail there.
 *
 * @author Ivica Cardic
 * @version ee
 */
final class GoogleBatchJobFactory {

    static final String INPUT_URL_VARIABLE = "BYTECHEF_INPUT_URL";
    static final String OUTPUT_URL_VARIABLE = "BYTECHEF_OUTPUT_URL";
    static final String WORK_DIRECTORY = "/bytechef/work";

    private static final String EXIT_CODE_FILE = ".exit-code";
    private static final String INIT_SCRIPT =
        "curl -fsS \"$" + INPUT_URL_VARIABLE + "\" -o /tmp/input.tar && tar -xf /tmp/input.tar -C " + WORK_DIRECTORY +
            " && mkdir -p " + WORK_DIRECTORY + "/output && chmod 0777 " + WORK_DIRECTORY + " " + WORK_DIRECTORY +
            "/output";
    // The code's exit code is kept in a file, because the exit code of a pipeline is that of its last command.
    private static final String MAIN_SCRIPT =
        "cd " + WORK_DIRECTORY + " && { \"$@\" 2>" + RemoteJobSpec.STDERR_FILE_NAME + "; echo $? >" + EXIT_CODE_FILE +
            "; } | tee " + RemoteJobSpec.STDOUT_FILE_NAME + "; cat " + RemoteJobSpec.STDERR_FILE_NAME +
            " >&2; exit \"$(cat " + EXIT_CODE_FILE + ")\"";
    private static final String OUTPUT_SCRIPT =
        "cd " + WORK_DIRECTORY + " && tar -cf /tmp/output.tar output " + RemoteJobSpec.STDOUT_FILE_NAME + " " +
            RemoteJobSpec.STDERR_FILE_NAME + " && curl -fsS -T /tmp/output.tar \"$" + OUTPUT_URL_VARIABLE + "\"";
    private static final String ROOT_USER_OPTION = "--user 0 ";
    private static final long TIMEOUT_MARGIN_SECONDS = 60;
    private static final String VOLUME_OPTION =
        "--mount type=volume,source=bytechef-work,target=" + WORK_DIRECTORY;

    private GoogleBatchJobFactory() {
    }

    static Job job(
        RemoteJobSpec spec, GoogleBatchRunnerSettings settings, Map<String, String> labels, String inputUrl,
        String outputUrl, Duration completionBudget) {

        List<String> mainCommands = new ArrayList<>(List.of("-c", MAIN_SCRIPT, "sh"));

        mainCommands.addAll(spec.interpreter());
        mainCommands.add(spec.remoteSourcePath());

        Runnable init = new Runnable()
            .setDisplayName("bytechef-init")
            .setEnvironment(new Environment().setVariables(Map.of(INPUT_URL_VARIABLE, inputUrl)))
            .setContainer(sidecar(settings, INIT_SCRIPT));

        Runnable main = new Runnable()
            .setDisplayName("main")
            .setEnvironment(new Environment().setVariables(spec.environment()))
            .setContainer(new Container()
                .setImageUri(settings.image())
                .setEntrypoint("sh")
                .setCommands(mainCommands)
                .setOptions(VOLUME_OPTION));

        Runnable output = new Runnable()
            .setDisplayName("bytechef-output")
            .setAlwaysRun(true)
            .setEnvironment(new Environment().setVariables(Map.of(OUTPUT_URL_VARIABLE, outputUrl)))
            .setContainer(sidecar(settings, OUTPUT_SCRIPT));

        TaskSpec taskSpec = new TaskSpec()
            .setRunnables(List.of(init, main, output))
            .setMaxRetryCount(0)
            .setMaxRunDuration(completionBudget.toSeconds() + TIMEOUT_MARGIN_SECONDS + "s")
            .setComputeResource(new ComputeResource()
                .setCpuMilli((long) settings.cpuMilli())
                .setMemoryMib((long) settings.memory()));

        return new Job()
            .setLabels(labels)
            .setTaskGroups(List.of(new TaskGroup()
                .setTaskCount(1L)
                .setTaskSpec(taskSpec)))
            .setAllocationPolicy(allocationPolicy(settings, labels))
            .setLogsPolicy(new LogsPolicy().setDestination("CLOUD_LOGGING"));
    }

    private static AllocationPolicy allocationPolicy(
        GoogleBatchRunnerSettings settings, Map<String, String> labels) {

        InstancePolicy instancePolicy = new InstancePolicy()
            .setMachineType(settings.machineType())
            .setProvisioningModel(settings.spot() ? "SPOT" : "STANDARD");

        Integer bootDiskSize = settings.bootDiskSize();

        if (bootDiskSize != null) {
            instancePolicy.setBootDisk(new Disk().setSizeGb((long) bootDiskSize));
        }

        AllocationPolicy allocationPolicy = new AllocationPolicy()
            .setLabels(labels)
            .setInstances(List.of(new InstancePolicyOrTemplate().setPolicy(instancePolicy)));

        if (settings.serviceAccount() != null) {
            allocationPolicy.setServiceAccount(new ServiceAccount().setEmail(settings.serviceAccount()));
        }

        if (settings.network() != null || settings.subnetwork() != null) {
            allocationPolicy.setNetwork(new NetworkPolicy()
                .setNetworkInterfaces(List.of(new NetworkInterface()
                    .setNetwork(networkPath(settings.network()))
                    .setSubnetwork(settings.subnetwork())
                    .setNoExternalIpAddress(settings.noExternalIp()))));
        }

        return allocationPolicy;
    }

    private static @Nullable String networkPath(
        @Nullable String network) {

        return network == null || network.contains("/") ? network : "global/networks/" + network;
    }

    private static Container sidecar(GoogleBatchRunnerSettings settings, String script) {
        return new Container()
            .setImageUri(settings.fileSidecarImage())
            .setEntrypoint("sh")
            .setCommands(List.of("-c", script))
            .setOptions(ROOT_USER_OPTION + VOLUME_OPTION);
    }
}
