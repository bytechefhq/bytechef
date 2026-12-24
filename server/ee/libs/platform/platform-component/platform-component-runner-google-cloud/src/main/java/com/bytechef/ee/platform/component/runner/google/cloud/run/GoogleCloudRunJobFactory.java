/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud.run;

import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudJobNames;
import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import com.google.api.services.run.v2.model.GoogleCloudRunV2Container;
import com.google.api.services.run.v2.model.GoogleCloudRunV2EnvVar;
import com.google.api.services.run.v2.model.GoogleCloudRunV2ExecutionTemplate;
import com.google.api.services.run.v2.model.GoogleCloudRunV2GCSVolumeSource;
import com.google.api.services.run.v2.model.GoogleCloudRunV2Job;
import com.google.api.services.run.v2.model.GoogleCloudRunV2NetworkInterface;
import com.google.api.services.run.v2.model.GoogleCloudRunV2ResourceRequirements;
import com.google.api.services.run.v2.model.GoogleCloudRunV2TaskTemplate;
import com.google.api.services.run.v2.model.GoogleCloudRunV2Volume;
import com.google.api.services.run.v2.model.GoogleCloudRunV2VolumeMount;
import com.google.api.services.run.v2.model.GoogleCloudRunV2VpcAccess;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Builds a job of one container that mounts the run's folder of the staging bucket, unpacks its input from there and
 * leaves its output there.
 *
 * <p>
 * It uses no file sidecars, as the AWS Batch and Google Batch runners do: several containers in one Cloud Run job are a
 * preview feature, and its documentation does not say when such a job ends.
 *
 * @author Ivica Cardic
 * @version ee
 */
final class GoogleCloudRunJobFactory {

    static final String STAGE_DIRECTORY = "/bytechef/stage";
    /** Under /tmp, because the image's user may not be allowed to create a directory anywhere else. */
    static final String WORK_DIRECTORY = "/tmp/bytechef";

    private static final String EXIT_CODE_FILE = ".exit-code";
    private static final String OUTPUT_PATH = STAGE_DIRECTORY + "/" + GoogleCloudJobNames.OUTPUT_OBJECT;
    // The code's exit code is kept in a file, because the exit code of a pipeline is that of its last command.
    private static final String SCRIPT =
        "mkdir -p " + WORK_DIRECTORY + " && cd " + WORK_DIRECTORY + " && tar -xf " + STAGE_DIRECTORY + "/" +
            GoogleCloudJobNames.INPUT_OBJECT + " && mkdir -p " + RemoteJobSpec.OUTPUT_DIRECTORY_NAME +
            " || exit 1; { \"$@\" 2>" + RemoteJobSpec.STDERR_FILE_NAME + "; echo $? >" + EXIT_CODE_FILE +
            "; } | tee " + RemoteJobSpec.STDOUT_FILE_NAME + "; cat " + RemoteJobSpec.STDERR_FILE_NAME +
            " >&2; tar -cf " + OUTPUT_PATH + " " + RemoteJobSpec.OUTPUT_DIRECTORY_NAME + " " +
            RemoteJobSpec.STDOUT_FILE_NAME + " " + RemoteJobSpec.STDERR_FILE_NAME + " || { rm -f " + OUTPUT_PATH +
            "; exit 1; }; exit \"$(cat " + EXIT_CODE_FILE + ")\"";
    private static final long TIMEOUT_MARGIN_SECONDS = 60;
    private static final String VOLUME_NAME = "stage";

    private GoogleCloudRunJobFactory() {
    }

    static GoogleCloudRunV2Job job(
        RemoteJobSpec spec, GoogleCloudRunRunnerSettings settings, Map<String, String> labels, String prefix,
        Duration completionBudget) {

        List<String> arguments = new ArrayList<>(List.of("-c", SCRIPT, "sh"));

        arguments.addAll(spec.interpreter());
        arguments.add(spec.remoteSourcePath());

        List<GoogleCloudRunV2EnvVar> environmentVariables = spec.environment()
            .entrySet()
            .stream()
            .sorted(Map.Entry.comparingByKey())
            .map(entry -> new GoogleCloudRunV2EnvVar()
                .setName(entry.getKey())
                .setValue(entry.getValue()))
            .toList();

        GoogleCloudRunV2Container container = new GoogleCloudRunV2Container()
            .setName("main")
            .setImage(settings.image())
            .setCommand(List.of("sh"))
            .setArgs(arguments)
            .setEnv(environmentVariables)
            .setResources(new GoogleCloudRunV2ResourceRequirements()
                .setLimits(Map.of("cpu", settings.cpu(), "memory", settings.memory())))
            .setVolumeMounts(List.of(new GoogleCloudRunV2VolumeMount()
                .setName(VOLUME_NAME)
                .setMountPath(STAGE_DIRECTORY)));

        // The mount belongs to root, so its modes let an image with another user write the output.
        GoogleCloudRunV2Volume volume = new GoogleCloudRunV2Volume()
            .setName(VOLUME_NAME)
            .setGcs(new GoogleCloudRunV2GCSVolumeSource()
                .setBucket(settings.bucket())
                .setReadOnly(false)
                .setMountOptions(
                    List.of(
                        "only-dir=" + prefix.substring(0, prefix.length() - 1), "file-mode=666", "dir-mode=777")));

        GoogleCloudRunV2TaskTemplate taskTemplate = new GoogleCloudRunV2TaskTemplate()
            .setContainers(List.of(container))
            .setVolumes(List.of(volume))
            .setMaxRetries(0)
            .setExecutionEnvironment("EXECUTION_ENVIRONMENT_GEN2")
            .setServiceAccount(settings.serviceAccount())
            .setTimeout(completionBudget.toSeconds() + TIMEOUT_MARGIN_SECONDS + "s");

        if (settings.network() != null || settings.subnetwork() != null) {
            taskTemplate.setVpcAccess(new GoogleCloudRunV2VpcAccess()
                .setNetworkInterfaces(List.of(new GoogleCloudRunV2NetworkInterface()
                    .setNetwork(settings.network())
                    .setSubnetwork(settings.subnetwork()))));
        }

        return new GoogleCloudRunV2Job()
            .setLabels(labels)
            .setTemplate(new GoogleCloudRunV2ExecutionTemplate()
                .setTaskCount(1)
                .setParallelism(1)
                .setLabels(labels)
                .setTemplate(taskTemplate));
    }
}
