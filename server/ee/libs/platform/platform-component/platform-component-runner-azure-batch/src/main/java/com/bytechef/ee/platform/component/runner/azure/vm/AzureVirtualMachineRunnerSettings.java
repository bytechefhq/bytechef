/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.vm;

import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.platform.component.runner.vm.MachineCleanup;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineParameters;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 * @version ee
 */
record AzureVirtualMachineRunnerSettings(
    String container, @Nullable String region, String resourceGroup, @Nullable String subnetId, String machineSize,
    String image, @Nullable Integer diskSize, @Nullable String identityId, boolean assignPublicIp,
    @Nullable String machineName, MachineCleanup machineCleanup) {

    static final String ASSIGN_PUBLIC_IP = "assignPublicIp";
    static final String CONTAINER = "container";
    static final String DISK_SIZE = "diskSize";
    static final String IDENTITY_ID = "identityId";
    static final String IMAGE = "image";
    static final String MACHINE_NAME = "machineName";
    static final String MACHINE_SIZE = "machineSize";
    static final String REGION = "region";
    static final String RESOURCE_GROUP = "resourceGroup";
    static final String SUBNET_ID = "subnetId";

    static final String DEFAULT_IMAGE = "Canonical:ubuntu-24_04-lts:server:latest";
    static final String DEFAULT_MACHINE_SIZE = "Standard_B2s_v2";

    private static final Pattern CONTAINER_PATTERN = Pattern.compile("^[a-z0-9]([a-z0-9-]{1,61})[a-z0-9]$");
    private static final Pattern IDENTITY_ID_PATTERN = Pattern.compile(
        "^/subscriptions/[^/?#]+/resource[gG]roups/[^/?#]+/providers/Microsoft\\.ManagedIdentity" +
            "/userAssignedIdentities/[^/?#]+$");
    private static final Pattern IMAGE_ID_PATTERN = Pattern.compile("^/[A-Za-z0-9._()/-]{1,500}$");
    private static final Pattern IMAGE_URN_PATTERN = Pattern.compile("^[\\w.-]+:[\\w.-]+:[\\w.-]+:[\\w.-]+$");
    private static final Pattern MACHINE_NAME_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$");
    private static final Pattern MACHINE_SIZE_PATTERN = Pattern.compile("^[A-Za-z]+_[A-Za-z0-9_-]{1,60}$");
    private static final Pattern REGION_PATTERN = Pattern.compile("^[a-z0-9]{2,40}$");
    private static final Pattern RESOURCE_GROUP_PATTERN = Pattern.compile("^[\\w.()-]{1,90}$");
    private static final Pattern SUBNET_ID_PATTERN = Pattern.compile(
        "^/subscriptions/[^/?#]+/resource[gG]roups/[^/?#]+/providers/Microsoft\\.Network/virtualNetworks/[^/?#]+" +
            "/subnets/[^/?#]+$");
    private static final String TYPE = AzureVirtualMachineTaskRunnerBackend.TYPE;

    static AzureVirtualMachineRunnerSettings of(Parameters parameters) {
        String machineName = VirtualMachineParameters.text(parameters, MACHINE_NAME);
        String region = null;
        String subnetId = null;

        if (machineName == null) {
            region = required(parameters, REGION, REGION_PATTERN, "a region such as westeurope");
            subnetId = required(
                parameters, SUBNET_ID, SUBNET_ID_PATTERN,
                "a subnet's resource ID, such as /subscriptions/.../virtualNetworks/<network>/subnets/<subnet>");
        } else {
            check(MACHINE_NAME_PATTERN, machineName, "the name of a virtual machine in the resource group");
        }

        String resourceGroup = required(
            parameters, RESOURCE_GROUP, RESOURCE_GROUP_PATTERN, "the name of a resource group");
        String container = required(parameters, CONTAINER, CONTAINER_PATTERN, "the name of a blob container");

        String machineSize = text(parameters, MACHINE_SIZE, DEFAULT_MACHINE_SIZE);

        check(MACHINE_SIZE_PATTERN, machineSize, "a machine size such as Standard_B2s_v2");

        String image = text(parameters, IMAGE, DEFAULT_IMAGE);

        if (!isImageId(image)) {
            check(IMAGE_URN_PATTERN, image, "an image as publisher:offer:sku:version or as a resource ID");
        }

        String identityId = VirtualMachineParameters.text(parameters, IDENTITY_ID);

        if (identityId != null) {
            check(IDENTITY_ID_PATTERN, identityId, "the resource ID of a user-assigned managed identity");
        }

        Integer diskSize = parameters.getInteger(DISK_SIZE);

        if (diskSize != null && diskSize < 1) {
            throw new IllegalArgumentException(
                "The %s runner's disk size must be greater than zero".formatted(TYPE));
        }

        return new AzureVirtualMachineRunnerSettings(
            container, region, resourceGroup, subnetId, machineSize, image, diskSize, identityId,
            parameters.getBoolean(ASSIGN_PUBLIC_IP, true), machineName,
            VirtualMachineParameters.machineCleanup(TYPE, parameters));
    }

    static List<ModifiableValueProperty<?, ?>> properties() {
        return List.of(
            string(RESOURCE_GROUP)
                .label("Resource Group")
                .description("The existing resource group the machine is in or is created in.")
                .required(true),
            string(MACHINE_NAME)
                .label("Existing Machine")
                .description(
                    "The name of a Linux machine in the resource group to run the code on instead of a new one. The " +
                        "runner starts it if it is stopped, and never stops or deletes it. The options that " +
                        "describe a new machine are then ignored.")
                .required(false),
            string(REGION)
                .label("Region")
                .description(
                    "The region a new machine runs in, for example westeurope. The subnet has to be in it. Required " +
                        "unless an existing machine is named.")
                .required(false),
            string(SUBNET_ID)
                .label("Subnet ID")
                .description(
                    "The resource ID of the subnet a new machine joins, as /subscriptions/<subscription>/" +
                        "resourceGroups/<group>/providers/Microsoft.Network/virtualNetworks/<network>/subnets/" +
                        "<subnet>. Required unless an existing machine is named.")
                .required(false),
            string(MACHINE_SIZE)
                .label("Machine Size")
                .description(
                    "The size of the machine. Its architecture must match the image. Defaults to Standard_B2s_v2.")
                .defaultValue(DEFAULT_MACHINE_SIZE)
                .required(false),
            string(IMAGE)
                .label("Image")
                .description(
                    "The generalized Linux machine image the code runs on, as publisher:offer:sku:version or as the " +
                        "resource ID of an image of your own. It needs cloud-init, curl, tar and the interpreter for " +
                        "the action's language. Defaults to Ubuntu 24.04, which has Bash, Python and Perl only.")
                .defaultValue(DEFAULT_IMAGE)
                .required(false),
            VirtualMachineParameters.entrypointProperty("on the machine image"),
            string(CONTAINER)
                .label("Blob Container")
                .description(
                    "The blob container of the connection's storage account that inputs and outputs are staged in. " +
                        "The machine reaches it only through signed URLs.")
                .required(true),
            integer(DISK_SIZE)
                .label("Disk Size (GB)")
                .description("The size of the machine's disk. Defaults to the size of the image.")
                .required(false),
            bool(ASSIGN_PUBLIC_IP)
                .label("Assign Public IP")
                .description(
                    "Gives the machine a public IP. Without one it reaches the storage account only through a NAT " +
                        "gateway or a private endpoint.")
                .defaultValue(true)
                .required(false),
            string(IDENTITY_ID)
                .label("Managed Identity ID")
                .description(
                    "The resource ID of the user-assigned managed identity the machine runs as, for the code's own " +
                        "Azure calls. Without one the machine has no credentials.")
                .required(false),
            VirtualMachineParameters.machineCleanupProperty(),
            VirtualMachineParameters.completionCheckIntervalProperty());
    }

    boolean isImageId() {
        return isImageId(image);
    }

    private static void check(Pattern pattern, String value, String expected) {
        if (!pattern.matcher(value)
            .matches()) {

            throw new IllegalArgumentException(
                "The %s runner expects %s, not '%s'".formatted(TYPE, expected, value));
        }
    }

    private static boolean isImageId(String image) {
        return IMAGE_ID_PATTERN.matcher(image)
            .matches();
    }

    private static String required(Parameters parameters, String name, Pattern pattern, String expected) {
        String value = VirtualMachineParameters.requiredText(TYPE, parameters, name, expected);

        check(pattern, value, expected);

        return value;
    }

    private static String text(Parameters parameters, String name, String defaultValue) {
        String value = VirtualMachineParameters.text(parameters, name);

        return value == null ? defaultValue : value;
    }
}
