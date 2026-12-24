/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud.run;

import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudParameters;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 * @version ee
 */
record GoogleCloudRunRunnerSettings(
    String image, String region, String bucket, String cpu, String memory, @Nullable String serviceAccount,
    @Nullable String network, @Nullable String subnetwork) {

    static final String CPU = "cpu";
    static final String MEMORY = "memory";

    private static final Set<String> CPUS = Set.of("1", "2", "4", "6", "8");
    private static final String DEFAULT_CPU = "1";
    private static final String DEFAULT_MEMORY = "2Gi";
    private static final Pattern MEMORY_PATTERN = Pattern.compile("^[1-9][0-9]{0,6}(Mi|Gi|M|G)$");

    static GoogleCloudRunRunnerSettings of(String languageId, Parameters parameters) {
        String type = GoogleCloudRunTaskRunnerBackend.TYPE;

        String cpu = GoogleCloudParameters.text(parameters, CPU);

        if (cpu != null && !CPUS.contains(cpu)) {
            throw new IllegalArgumentException(
                "The %s runner's cpu '%s' is not a Cloud Run size; use 1, 2, 4, 6 or 8".formatted(type, cpu));
        }

        String memory = GoogleCloudParameters.text(parameters, MEMORY);

        if (memory != null && !MEMORY_PATTERN.matcher(memory)
            .matches()) {

            throw new IllegalArgumentException(
                "The %s runner cannot read '%s' as a memory amount; use a form such as 512Mi or 2Gi".formatted(
                    type, memory));
        }

        return new GoogleCloudRunRunnerSettings(
            GoogleCloudParameters.image(type, languageId, parameters), GoogleCloudParameters.region(type, parameters),
            GoogleCloudParameters.bucket(type, parameters), cpu == null ? DEFAULT_CPU : cpu,
            memory == null ? DEFAULT_MEMORY : memory,
            GoogleCloudParameters.text(parameters, GoogleCloudParameters.SERVICE_ACCOUNT),
            GoogleCloudParameters.text(parameters, GoogleCloudParameters.NETWORK),
            GoogleCloudParameters.text(parameters, GoogleCloudParameters.SUBNETWORK));
    }

    static List<ModifiableValueProperty<?, ?>> properties() {
        return List.of(
            GoogleCloudParameters.imageProperty(
                " Cloud Run pulls from Artifact Registry, Docker Hub and GitHub Container Registry only, so C#, F# and "
                    +
                    "PowerShell need an image from one of them."),
            GoogleCloudParameters.entrypointProperty("The image must provide /bin/sh and tar."),
            GoogleCloudParameters.regionProperty(),
            GoogleCloudParameters.bucketProperty(
                "The job mounts the run's own folder of it, so the job's service account needs the Storage Object " +
                    "User role on the bucket."),
            string(CPU)
                .label("CPU")
                .description("The vCPUs of the job. Defaults to 1. More than 2 need at least 2Gi of memory.")
                .options(
                    option("1", "1"), option("2", "2"), option("4", "4"), option("6", "6"), option("8", "8"))
                .defaultValue(DEFAULT_CPU)
                .required(false),
            string(MEMORY)
                .label("Memory")
                .description(
                    "The memory of the job, from 512Mi to 32Gi. Defaults to 2Gi. Files the code writes count " +
                        "against it, since a Cloud Run container's file system is held in memory.")
                .defaultValue(DEFAULT_MEMORY)
                .required(false),
            GoogleCloudParameters.serviceAccountProperty(),
            GoogleCloudParameters.networkProperty(),
            GoogleCloudParameters.subnetworkProperty(),
            GoogleCloudParameters.completionCheckIntervalProperty());
    }
}
