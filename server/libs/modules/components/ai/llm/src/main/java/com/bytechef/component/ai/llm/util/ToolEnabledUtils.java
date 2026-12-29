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

package com.bytechef.component.ai.llm.util;

import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.configuration.domain.ClusterElement;
import java.util.Optional;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;

/**
 * @author Ivica Cardic
 */
public final class ToolEnabledUtils {

    private ToolEnabledUtils() {
    }

    public static void checkToolEnabled(
        ClusterElement clusterElement, ToolDefinition toolDefinition,
        ClusterElementDefinitionService clusterElementDefinitionService) {

        try {
            checkToolEnabled(clusterElement, clusterElementDefinitionService);
        } catch (RuntimeException exception) {
            throw new ToolExecutionException(toolDefinition, exception);
        }
    }

    public static Optional<ComponentDisabledException> fetchDisabledException(
        ClusterElement clusterElement, ClusterElementDefinitionService clusterElementDefinitionService) {

        try {
            checkToolEnabled(clusterElement, clusterElementDefinitionService);
        } catch (ComponentDisabledException exception) {
            return Optional.of(exception);
        }

        return Optional.empty();
    }

    private static void checkToolEnabled(
        ClusterElement clusterElement, ClusterElementDefinitionService clusterElementDefinitionService) {

        clusterElementDefinitionService.checkToolEnabled(
            clusterElement.getComponentName(), clusterElement.getComponentVersion(),
            clusterElement.getClusterElementName());
    }
}
