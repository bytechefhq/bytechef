/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.azure.connection;

import static com.bytechef.component.definition.ComponentDsl.authorization;
import static com.bytechef.component.definition.ComponentDsl.connection;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.ee.component.azure.constant.AzureConstants.BATCH_ACCOUNT_ENDPOINT;
import static com.bytechef.ee.component.azure.constant.AzureConstants.BATCH_ACCOUNT_KEY;
import static com.bytechef.ee.component.azure.constant.AzureConstants.STORAGE_ACCOUNT_KEY;
import static com.bytechef.ee.component.azure.constant.AzureConstants.STORAGE_ACCOUNT_NAME;
import static com.bytechef.ee.component.azure.constant.AzureConstants.STORAGE_ENDPOINT;

import com.bytechef.component.definition.Authorization;
import com.bytechef.component.definition.ComponentDsl.ModifiableConnectionDefinition;
import com.bytechef.component.definition.Property.ControlType;

/**
 * @author Ivica Cardic
 * @version ee
 */
public final class AzureConnection {

    public static final ModifiableConnectionDefinition CONNECTION_DEFINITION = connection()
        .authorizations(
            authorization(Authorization.AuthorizationType.CUSTOM)
                .title("Account Keys")
                .properties(
                    string(BATCH_ACCOUNT_ENDPOINT)
                        .label("Batch Account Endpoint")
                        .description(
                            "The address of the Batch account, such as https://acme.westeurope.batch.azure.com.")
                        .required(true),
                    string(BATCH_ACCOUNT_KEY)
                        .label("Batch Account Key")
                        .description("One of the Batch account's two access keys.")
                        .controlType(ControlType.PASSWORD)
                        .required(true),
                    string(STORAGE_ACCOUNT_NAME)
                        .label("Storage Account Name")
                        .description("The storage account inputs and outputs are staged in.")
                        .required(true),
                    string(STORAGE_ACCOUNT_KEY)
                        .label("Storage Account Key")
                        .description("One of the storage account's two access keys.")
                        .controlType(ControlType.PASSWORD)
                        .required(true),
                    string(STORAGE_ENDPOINT)
                        .label("Storage Endpoint")
                        .description(
                            "The address of the storage account's blobs. Defaults to " +
                                "https://<storage account>.blob.core.windows.net; change it for a sovereign cloud.")
                        .required(false)));

    private AzureConnection() {
    }
}
