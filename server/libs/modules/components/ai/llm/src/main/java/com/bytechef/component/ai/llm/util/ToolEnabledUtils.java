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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;

/**
 * @author Ivica Cardic
 */
public final class ToolEnabledUtils {

    public static final String CHECK_FAILED_MESSAGE =
        "The tool was not run because ByteChef could not check whether an administrator disabled it. Try again later.";

    private static final Logger log = LoggerFactory.getLogger(ToolEnabledUtils.class);

    private ToolEnabledUtils() {
    }

    public static void checkToolEnabled(
        ClusterElement clusterElement, ToolDefinition toolDefinition,
        ClusterElementDefinitionService clusterElementDefinitionService) {

        Optional<RuntimeException> refusalOptional = fetchRefusal(clusterElement, clusterElementDefinitionService);

        if (refusalOptional.isPresent()) {
            throw new ToolExecutionException(toolDefinition, refusalOptional.get());
        }
    }

    public static Optional<RuntimeException> fetchRefusal(
        ClusterElement clusterElement, ClusterElementDefinitionService clusterElementDefinitionService) {

        try {
            clusterElementDefinitionService.checkToolEnabled(
                clusterElement.getComponentName(), clusterElement.getComponentVersion(),
                clusterElement.getClusterElementName());

            return Optional.empty();
        } catch (ComponentDisabledException exception) {
            return Optional.of(exception);
        } catch (RuntimeException exception) {
            log.warn(
                "Could not check whether tool '{}' of component '{}' is enabled, so it is refused",
                clusterElement.getClusterElementName(), clusterElement.getComponentName(), exception);

            return Optional.of(new IllegalStateException(CHECK_FAILED_MESSAGE, exception));
        }
    }
}
