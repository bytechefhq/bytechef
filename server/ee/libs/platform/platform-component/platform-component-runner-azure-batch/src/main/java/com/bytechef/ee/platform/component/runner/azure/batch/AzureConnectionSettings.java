/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import com.bytechef.platform.component.ComponentConnection;
import java.net.URI;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * @author Ivica Cardic
 * @version ee
 */
public record AzureConnectionSettings(
    String batchAccountEndpoint, String batchAccountKey, String storageAccountName, String storageAccountKey,
    String storageEndpoint, String tenantId, String clientId, String clientSecret, String subscriptionId) {

    static final String BATCH_ACCOUNT_ENDPOINT = "batchAccountEndpoint";
    static final String BATCH_ACCOUNT_KEY = "batchAccountKey";
    static final String CLIENT_ID = "clientId";
    static final String CLIENT_SECRET = "clientSecret";
    static final String STORAGE_ACCOUNT_KEY = "storageAccountKey";
    static final String STORAGE_ACCOUNT_NAME = "storageAccountName";
    static final String STORAGE_ENDPOINT = "storageEndpoint";
    static final String SUBSCRIPTION_ID = "subscriptionId";
    static final String TENANT_ID = "tenantId";

    private static final Pattern ID_PATTERN = Pattern.compile("^[0-9a-fA-F-]{36}$");
    private static final Pattern STORAGE_ACCOUNT_NAME_PATTERN = Pattern.compile("^[a-z0-9]{3,24}$");

    public static AzureConnectionSettings of(ComponentConnection connection) {
        Map<String, ?> parameters = connection.getParameters();

        String storageAccountName = text(parameters, STORAGE_ACCOUNT_NAME);
        String storageEndpoint = endpoint(text(parameters, STORAGE_ENDPOINT));

        return new AzureConnectionSettings(
            endpoint(text(parameters, BATCH_ACCOUNT_ENDPOINT)), text(parameters, BATCH_ACCOUNT_KEY),
            storageAccountName, text(parameters, STORAGE_ACCOUNT_KEY),
            storageEndpoint.isEmpty() ? "https://" + storageAccountName + ".blob.core.windows.net" : storageEndpoint,
            text(parameters, TENANT_ID), text(parameters, CLIENT_ID), text(parameters, CLIENT_SECRET),
            text(parameters, SUBSCRIPTION_ID));
    }

    /**
     * A Batch account's address starts with its name.
     */
    public String batchAccountName() {
        String host = URI.create(batchAccountEndpoint)
            .getHost();

        int index = host.indexOf('.');

        return index < 0 ? host : host.substring(0, index);
    }

    /**
     * What the runner for Azure Batch needs.
     */
    public void validateBatch() {
        checkEndpoint("Batch account endpoint", batchAccountEndpoint);
        checkKey("Batch account key", batchAccountKey);
        validateStorage();
    }

    /**
     * What the runner for virtual machines needs.
     */
    public void validateManagement() {
        checkId("tenant ID", tenantId);
        checkId("client ID", clientId);

        if (clientSecret.isEmpty()) {
            throw new IllegalArgumentException("The azure connection needs a client secret for this runner");
        }

        checkId("subscription ID", subscriptionId);
        validateStorage();
    }

    @Override
    public String toString() {
        return ("AzureConnectionSettings[batchAccountEndpoint=%s, batchAccountKey=***, storageAccountName=%s, " +
            "storageAccountKey=***, storageEndpoint=%s, tenantId=%s, clientId=%s, clientSecret=***, subscriptionId=%s]")
                .formatted(
                    batchAccountEndpoint, storageAccountName, storageEndpoint, tenantId, clientId, subscriptionId);
    }

    private void validateStorage() {
        if (!STORAGE_ACCOUNT_NAME_PATTERN.matcher(storageAccountName)
            .matches()) {

            throw new IllegalArgumentException("The azure connection needs a storage account name");
        }

        checkKey("storage account key", storageAccountKey);
        checkEndpoint("storage endpoint", storageEndpoint);
    }

    private static void checkEndpoint(String label, String endpoint) {
        URI uri;

        try {
            uri = URI.create(endpoint);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("The azure connection's %s is not an address".formatted(label),
                exception);
        }

        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getQuery() != null) {
            throw new IllegalArgumentException(
                "The azure connection's %s must be an https:// address".formatted(label));
        }
    }

    private static void checkId(String label, String id) {
        if (!ID_PATTERN.matcher(id)
            .matches()) {

            throw new IllegalArgumentException(
                "The azure connection needs a %s, such as 00000000-0000-0000-0000-000000000000, for this runner"
                    .formatted(label));
        }
    }

    private static void checkKey(String label, String key) {
        boolean valid = !key.isEmpty();

        if (valid) {
            try {
                Base64.getDecoder()
                    .decode(key);
            } catch (IllegalArgumentException exception) {
                valid = false;
            }
        }

        if (!valid) {
            throw new IllegalArgumentException(
                "The azure connection needs the %s, as the Azure portal shows it".formatted(label));
        }
    }

    /**
     * The Azure portal shows a Batch account's address without its scheme.
     */
    private static String endpoint(String value) {
        String endpoint = value;

        while (endpoint.endsWith("/")) {
            endpoint = endpoint.substring(0, endpoint.length() - 1);
        }

        if (endpoint.isEmpty() || endpoint.toLowerCase(Locale.ROOT)
            .contains("://")) {

            return endpoint;
        }

        return "https://" + endpoint;
    }

    private static String text(Map<String, ?> parameters, String name) {
        Object value = parameters.get(name);

        return value == null ? "" : value.toString()
            .trim();
    }
}
