/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.huawei.cloud;

import static com.bytechef.component.definition.ComponentDsl.component;

import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ComponentCategory;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.ee.component.huawei.cloud.connection.HuaweiCloudConnection;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 * @version ee
 */
@Component("huaweiCloud_v1_ComponentHandler")
@ConditionalOnEEVersion
public class HuaweiCloudComponentHandler implements ComponentHandler {

    private static final ComponentDefinition COMPONENT_DEFINITION = component("huaweiCloud")
        .title("Huawei Cloud")
        .description("Runs script and commands tasks as pods in Huawei Cloud Container Instance.")
        .icon("path:assets/huawei-cloud.svg")
        .categories(ComponentCategory.DEVELOPER_TOOLS)
        .connection(HuaweiCloudConnection.CONNECTION_DEFINITION);

    @Override
    public ComponentDefinition getDefinition() {
        return COMPONENT_DEFINITION;
    }
}
