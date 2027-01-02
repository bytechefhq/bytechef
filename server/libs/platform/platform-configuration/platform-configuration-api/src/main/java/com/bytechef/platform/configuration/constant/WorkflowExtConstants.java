/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.configuration.constant;

import java.util.List;

/**
 * @author Ivica Cardic
 */
public class WorkflowExtConstants {

    public static final String AUTHORIZATION_REQUIRED = "authorizationRequired";
    public static final String CALLER_REQUIRED = "callerRequired";
    public static final String CLUSTER_ELEMENTS = "clusterElements";
    public static final String COMPONENT_NAME = "componentName";
    public static final String COMPONENT_VERSION = "componentVersion";
    public static final String CONNECTIONS = "connections";
    public static final String GROUP_NAME = "groupName";
    public static final String INTERNAL_ONLY = "internalOnly";
    public static final String OBJECT_NAME = "objectName";
    public static final String TRIGGERS = "triggers";

    public static final List<String> WORKFLOW_RESERVED_WORDS = List.of(
        AUTHORIZATION_REQUIRED, "category", CLUSTER_ELEMENTS, COMPONENT_NAME, COMPONENT_VERSION, CONNECTIONS,
        GROUP_NAME, INTERNAL_ONLY, OBJECT_NAME, "tags", TRIGGERS);
}
