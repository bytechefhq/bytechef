/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.vm;

import com.bytechef.ee.platform.component.runner.vm.VirtualMachineNames;
import com.bytechef.ee.platform.component.runner.vm.VirtualMachineRequest;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The body of the request that creates a machine. The disk, the network interface and the public IP are declared as
 * parts of the machine, so Azure deletes them with it.
 *
 * @author Ivica Cardic
 * @version ee
 */
final class AzureVirtualMachineFactory {

    static final String KEY_TAG = "bytechef-key";

    private static final String ADMIN_USERNAME = "bytechef";
    private static final String DELETE = "Delete";
    private static final int KEY_SIZE = 2048;
    private static final String NETWORK_API_VERSION = "2022-11-01";

    private AzureVirtualMachineFactory() {
    }

    static Map<String, Object> create(
        VirtualMachineRequest request, AzureVirtualMachineRunnerSettings runnerSettings) {

        Map<String, Object> properties = Map.of(
            "diagnosticsProfile", Map.of("bootDiagnostics", Map.of("enabled", true)),
            "hardwareProfile", Map.of("vmSize", runnerSettings.machineSize()),
            "networkProfile", networkProfile(request.name(), runnerSettings),
            "osProfile", osProfile(request),
            "storageProfile", storageProfile(runnerSettings));

        Map<String, Object> body = new HashMap<>(
            Map.of(
                "location", Objects.requireNonNull(runnerSettings.region()), "properties", properties, "tags",
                tags(request)));

        String identityId = runnerSettings.identityId();

        if (identityId != null) {
            body.put(
                "identity",
                Map.of("type", "UserAssigned", "userAssignedIdentities", Map.of(identityId, Map.of())));
        }

        return body;
    }

    static Map<String, Object> tags(VirtualMachineRequest request) {
        return Map.of(KEY_TAG, VirtualMachineNames.keyHash(request.key()));
    }

    private static Map<String, Object> networkProfile(
        String name, AzureVirtualMachineRunnerSettings runnerSettings) {

        Map<String, Object> ipConfigurationProperties = new HashMap<>(
            Map.of("primary", true, "subnet", Map.of("id", Objects.requireNonNull(runnerSettings.subnetId()))));

        if (runnerSettings.assignPublicIp()) {
            // Azure lets nothing in through a Standard address unless the subnet's security group allows it.
            ipConfigurationProperties.put(
                "publicIPAddressConfiguration",
                Map.of(
                    "name", name, "properties",
                    Map.of("deleteOption", DELETE, "publicIPAllocationMethod", "Static"), "sku",
                    Map.of("name", "Standard", "tier", "Regional")));
        }

        return Map.of(
            "networkApiVersion", NETWORK_API_VERSION, "networkInterfaceConfigurations",
            List.of(
                Map.of(
                    "name", name, "properties",
                    Map.of(
                        "deleteOption", DELETE, "ipConfigurations",
                        List.of(Map.of("name", "primary", "properties", ipConfigurationProperties)), "primary",
                        true))));
    }

    private static Map<String, Object> osProfile(VirtualMachineRequest request) {
        byte[] startupScript = request.startupScript()
            .getBytes(StandardCharsets.UTF_8);

        return Map.of(
            "adminUsername", ADMIN_USERNAME, "computerName", request.name(), "customData",
            Base64.getEncoder()
                .encodeToString(startupScript),
            "linuxConfiguration",
            Map.of(
                "disablePasswordAuthentication", true, "ssh",
                Map.of(
                    "publicKeys",
                    List.of(
                        Map.of(
                            "keyData", discardedPublicKey(), "path",
                            "/home/" + ADMIN_USERNAME + "/.ssh/authorized_keys")))));
    }

    private static Map<String, Object> storageProfile(AzureVirtualMachineRunnerSettings runnerSettings) {
        Map<String, Object> osDisk = new HashMap<>(
            Map.of(
                "createOption", "FromImage", "deleteOption", DELETE, "managedDisk",
                Map.of("storageAccountType", "StandardSSD_LRS")));

        Integer diskSize = runnerSettings.diskSize();

        if (diskSize != null) {
            osDisk.put("diskSizeGB", diskSize);
        }

        return Map.of("imageReference", imageReference(runnerSettings), "osDisk", osDisk);
    }

    private static Map<String, Object> imageReference(AzureVirtualMachineRunnerSettings runnerSettings) {
        String image = runnerSettings.image();

        if (runnerSettings.isImageId()) {
            String key = image.startsWith("/CommunityGalleries/")
                ? "communityGalleryImageId" : image.startsWith("/SharedGalleries/") ? "sharedGalleryImageId" : "id";

            return Map.of(key, image);
        }

        String[] parts = image.split(":");

        return Map.of("offer", parts[1], "publisher", parts[0], "sku", parts[2], "version", parts[3]);
    }

    /**
     * Azure creates no Linux machine without a way to log in. The private key is thrown away, so nobody can.
     */
    private static String discardedPublicKey() {
        KeyPair keyPair;

        try {
            KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");

            keyPairGenerator.initialize(KEY_SIZE);

            keyPair = keyPairGenerator.generateKeyPair();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("RSA is not available", exception);
        }

        RSAPublicKey publicKey = (RSAPublicKey) keyPair.getPublic();

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

        writeField(outputStream, "ssh-rsa".getBytes(StandardCharsets.US_ASCII));
        writeField(outputStream, bytes(publicKey.getPublicExponent()));
        writeField(outputStream, bytes(publicKey.getModulus()));

        return "ssh-rsa " + Base64.getEncoder()
            .encodeToString(outputStream.toByteArray());
    }

    private static byte[] bytes(BigInteger value) {
        return value.toByteArray();
    }

    private static void writeField(ByteArrayOutputStream outputStream, byte[] field) {
        outputStream.writeBytes(
            ByteBuffer.allocate(Integer.BYTES)
                .putInt(field.length)
                .array());
        outputStream.writeBytes(field);
    }
}
