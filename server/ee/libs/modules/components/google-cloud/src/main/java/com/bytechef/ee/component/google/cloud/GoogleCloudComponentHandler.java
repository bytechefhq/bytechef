/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.google.cloud;

import static com.bytechef.component.definition.ComponentDsl.component;

import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ComponentCategory;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.ee.component.google.cloud.connection.GoogleCloudConnection;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 * @version ee
 */
@Component("googleCloud_v1_ComponentHandler")
@ConditionalOnEEVersion
public class GoogleCloudComponentHandler implements ComponentHandler {

    private static final ComponentDefinition COMPONENT_DEFINITION = component("googleCloud")
        .title("Google Cloud")
        .description("Runs script and commands tasks as Google Batch or Cloud Run jobs in a Google Cloud project.")
        .icon("path:assets/google-cloud.svg")
        .categories(ComponentCategory.DEVELOPER_TOOLS)
        .connection(GoogleCloudConnection.CONNECTION_DEFINITION);

    @Override
    public ComponentDefinition getDefinition() {
        return COMPONENT_DEFINITION;
    }
}
