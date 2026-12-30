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

package com.bytechef.automation.configuration.tool;

import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.component.definition.Respondents;
import java.util.Collection;
import java.util.Map;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
final class AgentWorkflowDefinitionUtils {

    private static final Pattern APPROVAL_TYPE_PATTERN = Pattern.compile(
        "aiAgentUtils/v\\d+/approvalToolGate|approval/v\\d+/requestApproval");
    private static final String CLUSTER_ELEMENTS = "clusterElements";
    private static final String PARAMETERS = "parameters";
    private static final String TASKS = "tasks";
    private static final String TYPE = "type";

    private AgentWorkflowDefinitionUtils() {
    }

    static String getDefinitionWithoutRespondents(ProjectWorkflowDTO projectWorkflow) {
        String definition = projectWorkflow.getDefinition();

        if (projectWorkflow.getProjectWorkflowType() != ProjectWorkflowType.AI_AGENT) {
            return definition;
        }

        Map<String, ?> definitionMap = JsonUtils.readMap(definition);

        return removeRespondents(definitionMap.get(TASKS)) ? JsonUtils.write(definitionMap) : definition;
    }

    private static boolean removeRespondents(@Nullable Object node) {
        boolean removed = false;

        if (node instanceof Collection<?> nodes) {
            for (Object curNode : nodes) {
                removed |= removeRespondents(curNode);
            }
        } else if (node instanceof Map<?, ?> nodeMap) {
            if (nodeMap.get(TYPE) instanceof String type && isApprovalType(type) &&
                nodeMap.get(PARAMETERS) instanceof Map<?, ?> parameters &&
                parameters.containsKey(Respondents.RESPONDENTS)) {

                parameters.remove(Respondents.RESPONDENTS);

                removed = true;
            }

            if (nodeMap.get(CLUSTER_ELEMENTS) instanceof Map<?, ?> clusterElements) {
                for (Object clusterElement : clusterElements.values()) {
                    removed |= removeRespondents(clusterElement);
                }
            }
        }

        return removed;
    }

    private static boolean isApprovalType(String type) {
        return APPROVAL_TYPE_PATTERN.matcher(type)
            .matches();
    }
}
