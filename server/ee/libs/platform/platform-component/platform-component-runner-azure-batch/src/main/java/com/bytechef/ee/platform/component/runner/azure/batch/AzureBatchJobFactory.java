/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import com.bytechef.platform.component.runner.remote.RemoteJobSpec;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Builds a job of one container task. Batch itself moves the input archive and the script to the node and the output
 * archive back, so the image needs no client for Azure storage; the script unpacks the one and packs the other.
 *
 * @author Ivica Cardic
 * @version ee
 */
final class AzureBatchJobFactory {

    static final String TASK_ID = "main";
    /** Inside the container, so that the task leaves nothing of its own on a node that other tasks use. */
    static final String WORK_DIRECTORY = "/tmp/bytechef";

    private static final Duration TIMEOUT_MARGIN = Duration.ofMinutes(1);

    private AzureBatchJobFactory() {
    }

    static Map<String, ?> job(String jobId, RemoteJobKey key, AzureBatchRunnerSettings settings) {
        List<Map<String, String>> metadata = new ArrayList<>();

        metadata.add(item(AzureBatchJobNames.METADATA_MANAGED_BY, AzureBatchJobNames.MANAGED_BY));
        metadata.add(item(AzureBatchJobNames.METADATA_KEY, key.value()));

        Long executionJobId = key.jobId();

        if (executionJobId != null) {
            metadata.add(item(AzureBatchJobNames.METADATA_JOB_ID, String.valueOf(executionJobId)));
        }

        return Map.of(
            "id", jobId, "metadata", metadata, "onAllTasksComplete", "noaction", "poolInfo",
            Map.of("poolId", settings.poolId()));
    }

    static Map<String, ?> task(
        RemoteJobSpec spec, AzureBatchRunnerSettings settings, String prefix, String inputUrl, String scriptUrl,
        String outputContainerUrl, Duration completionBudget) {

        List<Map<String, String>> environmentSettings = spec.environment()
            .entrySet()
            .stream()
            .sorted(Map.Entry.comparingByKey())
            .map(entry -> item(entry.getKey(), entry.getValue()))
            .toList();

        // Batch passes the command line on as the container's command and starts it in the task's directory, where the
        // script is. Root owns the container, so that the output can be written there whatever user the image names.
        return Map.of(
            "id", TASK_ID,
            "commandLine", AzureBatchJobNames.SCRIPT_BLOB,
            "containerSettings",
            Map.of("imageName", settings.image(), "containerRunOptions", "--user 0 --entrypoint /bin/sh"),
            "userIdentity", Map.of("autoUser", Map.of("scope", "pool", "elevationLevel", "admin")),
            "environmentSettings", environmentSettings,
            "resourceFiles", List.of(
                Map.of("httpUrl", inputUrl, "filePath", AzureBatchJobNames.INPUT_BLOB),
                Map.of("httpUrl", scriptUrl, "filePath", AzureBatchJobNames.SCRIPT_BLOB)),
            "outputFiles", List.of(
                Map.of(
                    "filePattern", AzureBatchJobNames.OUTPUT_BLOB,
                    "destination", Map.of(
                        "container", Map.of(
                            "containerUrl", outputContainerUrl, "path", prefix + AzureBatchJobNames.OUTPUT_BLOB)),
                    "uploadOptions", Map.of("uploadCondition", "taskcompletion"))),
            "constraints", Map.of(
                "maxTaskRetryCount", 0, "maxWallClockTime", completionBudget.plus(TIMEOUT_MARGIN)
                    .toString()));
    }

    static String script(RemoteJobSpec spec) {
        String command = spec.interpreter()
            .stream()
            .map(AzureBatchJobFactory::quote)
            .collect(Collectors.joining(" "));

        String input = "\"$stage/" + AzureBatchJobNames.INPUT_BLOB + "\"";
        String output = "\"$stage/" + AzureBatchJobNames.OUTPUT_BLOB + "\"";

        return String.join(
            "\n",
            "#!/bin/sh",
            "stage=$(pwd)",
            "mkdir -p " + WORK_DIRECTORY + " && cd " + WORK_DIRECTORY + " && tar -xf " + input +
                " && mkdir -p output || exit 1",
            command + " " + quote(spec.remoteSourcePath()),
            "exit_code=$?",
            "tar -cf " + output + " output || { rm -f " + output + "; exit 1; }",
            "exit $exit_code",
            "");
    }

    private static Map<String, String> item(String name, String value) {
        return Map.of("name", name, "value", value);
    }

    private static String quote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }
}
