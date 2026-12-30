/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.google.cloud.connection;

import static com.bytechef.component.definition.ComponentDsl.authorization;
import static com.bytechef.component.definition.ComponentDsl.connection;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.ee.component.google.cloud.constant.GoogleCloudConstants.PROJECT_ID;
import static com.bytechef.ee.component.google.cloud.constant.GoogleCloudConstants.SERVICE_ACCOUNT_KEY;

import com.bytechef.component.definition.Authorization;
import com.bytechef.component.definition.ComponentDsl.ModifiableConnectionDefinition;
import com.bytechef.component.definition.Property.ControlType;

/**
 * @author Ivica Cardic
 * @version ee
 */
public final class GoogleCloudConnection {

    public static final ModifiableConnectionDefinition CONNECTION_DEFINITION = connection()
        .authorizations(
            authorization(Authorization.AuthorizationType.CUSTOM)
                .title("Service Account Key")
                .properties(
                    string(SERVICE_ACCOUNT_KEY)
                        .label("Service Account Key")
                        .description(
                            "The contents of the JSON key file of the service account ByteChef calls Google Cloud as.")
                        .controlType(ControlType.PASSWORD)
                        .required(true),
                    string(PROJECT_ID)
                        .label("Project ID")
                        .description(
                            "The project the jobs run in. Defaults to the project the service account belongs to.")
                        .required(false)));

    private GoogleCloudConnection() {
    }
}
