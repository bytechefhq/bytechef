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

package com.bytechef.platform.component.runner;

import java.util.Set;

/**
 * Names the components and cluster elements that run code or commands on the server. A script that an AI agent runs
 * stays in the strict sandbox, so it must not call them.
 *
 * @author Ivica Cardic
 */
public final class CodeComponents {

    private static final Set<String> CLUSTER_ELEMENT_NAMES = Set.of("aiAgentUtils/shellTools");
    private static final Set<String> COMPONENT_NAMES = Set.of(
        "bash", "claudeCode", "codeWorkflow", "commands", "script");

    private CodeComponents() {
    }

    public static Set<String> getClusterElementNames() {
        return CLUSTER_ELEMENT_NAMES;
    }

    public static Set<String> getComponentNames() {
        return COMPONENT_NAMES;
    }

    public static boolean isCodeClusterElement(String componentName, String clusterElementName) {
        return CLUSTER_ELEMENT_NAMES.stream()
            .anyMatch(name -> name.equalsIgnoreCase(componentName + "/" + clusterElementName));
    }

    public static boolean isCodeComponent(String componentName) {
        return COMPONENT_NAMES.contains(componentName);
    }
}
