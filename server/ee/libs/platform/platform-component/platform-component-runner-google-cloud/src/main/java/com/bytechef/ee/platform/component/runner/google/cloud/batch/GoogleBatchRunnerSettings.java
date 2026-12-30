/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud.batch;

import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudParameters;
import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 * @version ee
 */
record GoogleBatchRunnerSettings(
    String image, String region, String bucket, @Nullable String machineType, int cpuMilli, int memory,
    @Nullable Integer bootDiskSize, boolean spot, @Nullable String serviceAccount, @Nullable String network,
    @Nullable String subnetwork, boolean noExternalIp, String fileSidecarImage) {

    static final String BOOT_DISK_SIZE = "bootDiskSize";
    static final String CPU = "cpu";
    static final String FILE_SIDECAR_IMAGE = "fileSidecarImage";
    static final String MACHINE_TYPE = "machineType";
    static final String MEMORY = "memory";
    static final String NO_EXTERNAL_IP = "noExternalIp";
    static final String SPOT = "spot";

    private static final BigDecimal DEFAULT_CPU = BigDecimal.TWO;
    private static final String DEFAULT_FILE_SIDECAR_IMAGE = "curlimages/curl:8.11.1";
    private static final int DEFAULT_MEMORY = 2048;
    private static final BigDecimal MAX_CPU = new BigDecimal("1000");
    private static final BigDecimal MILLIS = new BigDecimal("1000");

    static GoogleBatchRunnerSettings of(String languageId, Parameters parameters) {
        String type = GoogleBatchTaskRunnerBackend.TYPE;

        int memory = parameters.getInteger(MEMORY, DEFAULT_MEMORY);

        if (memory <= 0) {
            throw new IllegalArgumentException("The %s runner's memory must be greater than zero".formatted(type));
        }

        Integer bootDiskSize = parameters.getInteger(BOOT_DISK_SIZE);

        if (bootDiskSize != null && bootDiskSize <= 0) {
            throw new IllegalArgumentException(
                "The %s runner's boot disk size must be greater than zero".formatted(type));
        }

        String network = GoogleCloudParameters.text(parameters, GoogleCloudParameters.NETWORK);
        String subnetwork = GoogleCloudParameters.text(parameters, GoogleCloudParameters.SUBNETWORK);
        boolean noExternalIp = parameters.getBoolean(NO_EXTERNAL_IP, false);

        if (noExternalIp && (network == null || subnetwork == null)) {
            throw new IllegalArgumentException(
                "The %s runner needs a network and a subnetwork to run without an external IP".formatted(type));
        }

        String fileSidecarImage = GoogleCloudParameters.text(parameters, FILE_SIDECAR_IMAGE);

        return new GoogleBatchRunnerSettings(
            GoogleCloudParameters.image(type, languageId, parameters), GoogleCloudParameters.region(type, parameters),
            GoogleCloudParameters.bucket(type, parameters), GoogleCloudParameters.text(parameters, MACHINE_TYPE),
            cpuMilli(type, parameters), memory, bootDiskSize, parameters.getBoolean(SPOT, false),
            GoogleCloudParameters.text(parameters, GoogleCloudParameters.SERVICE_ACCOUNT), network, subnetwork,
            noExternalIp, fileSidecarImage == null ? DEFAULT_FILE_SIDECAR_IMAGE : fileSidecarImage);
    }

    static List<ModifiableValueProperty<?, ?>> properties() {
        return List.of(
            GoogleCloudParameters.imageProperty(""),
            GoogleCloudParameters.entrypointProperty("The image must provide /bin/sh."),
            GoogleCloudParameters.regionProperty(),
            GoogleCloudParameters.bucketProperty("The job reaches it only through signed URLs."),
            string(MACHINE_TYPE)
                .label("Machine Type")
                .description(
                    "The Compute Engine machine type of the job's virtual machine, such as e2-standard-4. When " +
                        "it is empty, Batch picks one that fits the CPU and memory.")
                .required(false),
            string(CPU)
                .label("CPU")
                .description("The vCPUs the job needs, such as 0.5 or 2. Defaults to 2.")
                .defaultValue("2")
                .required(false),
            integer(MEMORY)
                .label("Memory (MiB)")
                .description("The memory the job needs, in MiB. Defaults to 2048.")
                .defaultValue(DEFAULT_MEMORY)
                .required(false),
            integer(BOOT_DISK_SIZE)
                .label("Boot Disk Size (GB)")
                .description(
                    "The size of the virtual machine's disk, which holds the image and the working directory. " +
                        "When it is empty, Batch uses its default.")
                .required(false),
            bool(SPOT)
                .label("Spot")
                .description(
                    "Runs the job on a Spot virtual machine, which costs less but may be taken away; the task then " +
                        "fails.")
                .defaultValue(false)
                .required(false),
            GoogleCloudParameters.serviceAccountProperty(),
            GoogleCloudParameters.networkProperty(),
            GoogleCloudParameters.subnetworkProperty(),
            bool(NO_EXTERNAL_IP)
                .label("No External IP")
                .description(
                    "Runs the virtual machine without a public IP. It then needs Private Google Access, and Cloud " +
                        "NAT to pull images from outside Google Cloud.")
                .defaultValue(false)
                .required(false),
            GoogleCloudParameters.completionCheckIntervalProperty(),
            string(FILE_SIDECAR_IMAGE)
                .label("File Sidecar Image")
                .description(
                    "The image that moves files in and out of the job; it needs sh, curl and tar. Defaults to a " +
                        "small curl image; change it when the job can only pull from a private registry.")
                .defaultValue(DEFAULT_FILE_SIDECAR_IMAGE)
                .required(false));
    }

    private static int cpuMilli(String type, Parameters parameters) {
        String value = GoogleCloudParameters.text(parameters, CPU);

        BigDecimal cpu;

        try {
            cpu = value == null ? DEFAULT_CPU : new BigDecimal(value);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                "The %s runner cannot read '%s' as a cpu amount".formatted(type, value), exception);
        }

        if (cpu.signum() <= 0 || cpu.compareTo(MAX_CPU) > 0) {
            throw new IllegalArgumentException(
                "The %s runner's cpu must be greater than 0 and at most 1000".formatted(type));
        }

        return Math.max(
            1, cpu.multiply(MILLIS)
                .intValue());
    }
}
