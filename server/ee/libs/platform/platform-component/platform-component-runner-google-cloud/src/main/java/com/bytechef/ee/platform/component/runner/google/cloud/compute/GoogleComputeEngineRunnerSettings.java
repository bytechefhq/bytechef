/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud.compute;

import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.platform.component.runner.google.cloud.GoogleCloudParameters;
import com.bytechef.ee.platform.component.runner.vm.MachineCleanup;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineParameters;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 * @version ee
 */
record GoogleComputeEngineRunnerSettings(
    String bucket, String zone, String machineType, String sourceImage, @Nullable Integer diskSize,
    @Nullable String network, @Nullable String subnetwork, @Nullable String serviceAccount, boolean assignPublicIp,
    @Nullable String instanceName, MachineCleanup machineCleanup) {

    static final String ASSIGN_PUBLIC_IP = "assignPublicIp";
    static final String DISK_SIZE = "diskSize";
    static final String INSTANCE_NAME = "instanceName";
    static final String MACHINE_TYPE = "machineType";
    static final String SOURCE_IMAGE = "sourceImage";
    static final String ZONE = "zone";

    static final String DEFAULT_MACHINE_TYPE = "e2-medium";
    static final String DEFAULT_SOURCE_IMAGE = "projects/debian-cloud/global/images/family/debian-12";

    private static final Pattern INSTANCE_NAME_PATTERN = Pattern.compile("^[a-z]([a-z0-9-]{0,61}[a-z0-9])?$");
    private static final Pattern MACHINE_TYPE_PATTERN = Pattern.compile("^[a-z0-9-]{1,63}$");
    private static final Pattern SOURCE_IMAGE_PATTERN = Pattern.compile(
        "^(projects/[a-z0-9.:-]{1,100}/)?global/images/(family/)?[a-z0-9-]{1,63}$");
    private static final String TYPE = GoogleComputeEngineTaskRunnerBackend.TYPE;
    private static final Pattern ZONE_PATTERN = Pattern.compile("^[a-z]{1,40}-[a-z]{1,40}[0-9]{1,3}-[a-z]$");

    static GoogleComputeEngineRunnerSettings of(Parameters parameters) {
        String zone = VirtualMachineParameters.requiredText(TYPE, parameters, ZONE, "a zone such as europe-west1-b");

        check(ZONE_PATTERN, zone, "a zone such as europe-west1-b");

        String machineType = text(parameters, MACHINE_TYPE, DEFAULT_MACHINE_TYPE);

        check(MACHINE_TYPE_PATTERN, machineType, "a machine type such as e2-medium");

        String sourceImage = text(parameters, SOURCE_IMAGE, DEFAULT_SOURCE_IMAGE);

        check(SOURCE_IMAGE_PATTERN, sourceImage, "an image such as projects/acme/global/images/family/tools");

        Integer diskSize = parameters.getInteger(DISK_SIZE);

        if (diskSize != null && diskSize < 1) {
            throw new IllegalArgumentException(
                "The %s runner's disk size must be greater than zero".formatted(TYPE));
        }

        String instanceName = VirtualMachineParameters.text(parameters, INSTANCE_NAME);

        if (instanceName != null) {
            check(INSTANCE_NAME_PATTERN, instanceName, "the name of an instance in the zone");
        }

        return new GoogleComputeEngineRunnerSettings(
            GoogleCloudParameters.bucket(TYPE, parameters), zone, machineType, sourceImage, diskSize,
            VirtualMachineParameters.text(parameters, GoogleCloudParameters.NETWORK),
            VirtualMachineParameters.text(parameters, GoogleCloudParameters.SUBNETWORK),
            VirtualMachineParameters.text(parameters, GoogleCloudParameters.SERVICE_ACCOUNT),
            parameters.getBoolean(ASSIGN_PUBLIC_IP, true), instanceName,
            VirtualMachineParameters.machineCleanup(TYPE, parameters));
    }

    static List<ModifiableValueProperty<?, ?>> properties() {
        return List.of(
            string(ZONE)
                .label("Zone")
                .description("The zone the machine runs in, for example europe-west1-b.")
                .required(true),
            string(INSTANCE_NAME)
                .label("Existing Instance")
                .description(
                    "The name of an instance in the zone to run the code on instead of a new one. The runner restarts "
                        +
                        "it to start the code, which interrupts whatever else runs on it, and never stops or deletes " +
                        "it. It takes one task at a time. The options that describe a new machine are then ignored.")
                .required(false),
            string(MACHINE_TYPE)
                .label("Machine Type")
                .description(
                    "The size of the machine. Its architecture must match the image. Defaults to e2-medium.")
                .defaultValue(DEFAULT_MACHINE_TYPE)
                .required(false),
            string(SOURCE_IMAGE)
                .label("Source Image")
                .description(
                    "The Linux machine image the code runs on, as projects/<project>/global/images/<image> or " +
                        "projects/<project>/global/images/family/<family>. It needs Google's guest agent, curl, tar " +
                        "and the interpreter for the action's language. Defaults to Debian 12, which has Bash, " +
                        "Python and Perl only.")
                .defaultValue(DEFAULT_SOURCE_IMAGE)
                .required(false),
            VirtualMachineParameters.entrypointProperty("on the machine image"),
            GoogleCloudParameters.bucketProperty("The machine reaches it only through signed URLs."),
            integer(DISK_SIZE)
                .label("Disk Size (GB)")
                .description("The size of the machine's disk. Defaults to the size of the image.")
                .required(false),
            string(GoogleCloudParameters.NETWORK)
                .label("Network")
                .description(
                    "The VPC network the machine joins, as global/networks/<name> or its projects/.../networks/... " +
                        "path. Defaults to the project's default network.")
                .required(false),
            string(GoogleCloudParameters.SUBNETWORK)
                .label("Subnetwork")
                .description(
                    "The subnetwork the machine joins, as its projects/.../regions/.../subnetworks/... path.")
                .required(false),
            bool(ASSIGN_PUBLIC_IP)
                .label("Assign Public IP")
                .description(
                    "Gives the machine a public IP. Without one it reaches Cloud Storage only through a NAT gateway " +
                        "or Private Google Access.")
                .defaultValue(true)
                .required(false),
            string(GoogleCloudParameters.SERVICE_ACCOUNT)
                .label("Service Account")
                .description(
                    "The email of the service account the machine runs as, for the code's own Google Cloud calls. " +
                        "Without one the machine has no credentials.")
                .required(false),
            VirtualMachineParameters.machineCleanupProperty(),
            VirtualMachineParameters.completionCheckIntervalProperty());
    }

    String region() {
        return zone.substring(0, zone.lastIndexOf('-'));
    }

    private static void check(Pattern pattern, String value, String expected) {
        if (!pattern.matcher(value)
            .matches()) {

            throw new IllegalArgumentException(
                "The %s runner expects %s, not '%s'".formatted(TYPE, expected, value));
        }
    }

    private static String text(Parameters parameters, String name, String defaultValue) {
        String value = VirtualMachineParameters.text(parameters, name);

        return value == null ? defaultValue : value;
    }
}
