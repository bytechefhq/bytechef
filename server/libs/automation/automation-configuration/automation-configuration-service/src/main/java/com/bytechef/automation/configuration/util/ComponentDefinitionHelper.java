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

package com.bytechef.automation.configuration.util;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.platform.configuration.dto.WorkflowDTO;
import com.bytechef.platform.configuration.dto.WorkflowTaskDTO;
import com.bytechef.platform.definition.WorkflowNodeType;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class ComponentDefinitionHelper {

    private static final Logger log = LoggerFactory.getLogger(ComponentDefinitionHelper.class);

    private final ComponentDefinitionService componentDefinitionService;

    public ComponentDefinitionHelper(ComponentDefinitionService componentDefinitionService) {
        this.componentDefinitionService = componentDefinitionService;
    }

    public List<ComponentDefinition> getComponentDefinitions(Workflow workflow) {
        Set<ComponentDefinition> componentDefinitions = new HashSet<>();

        for (WorkflowTask workflowTask : workflow.getTasks(true)) {
            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTask.getType());

            if (workflowNodeType.operation() == null) {
                continue;
            }

            ComponentDefinition componentDefinition = componentDefinitionService.getComponentDefinition(
                workflowNodeType.name(), workflowNodeType.version());

            componentDefinitions.add(componentDefinition);
        }

        return new ArrayList<>(componentDefinitions);
    }

    public List<ComponentDefinition> getComponentDefinitions(List<String> componentNames) {
        List<ComponentDefinition> componentDefinitions = new ArrayList<>();

        for (String componentName : componentNames) {
            try {
                componentDefinitions.add(componentDefinitionService.getComponentDefinition(componentName, null));
            } catch (IllegalArgumentException e) {
                log.warn("Skipping unknown component '{}' referenced by a workflow template", componentName);
            }
        }

        return componentDefinitions;
    }

    /**
     * Builds the read-only {@link WorkflowDTO} a template preview renders: its tasks, with cluster roots marked so the
     * preview draws their cluster elements, and its triggers, which the GraphQL layer reads from the wrapped workflow.
     */
    public static WorkflowDTO toWorkflowDTO(Workflow workflow, List<ComponentDefinition> componentDefinitions) {
        List<WorkflowTaskDTO> workflowTaskDTOs = CollectionUtils.map(
            workflow.getTasks(true),
            workflowTask -> new WorkflowTaskDTO(
                workflowTask, isClusterRoot(workflowTask, componentDefinitions),
                ClusterElementMap.of(workflowTask.getExtensions()), List.of()));

        return new WorkflowDTO(workflow, workflowTaskDTOs, List.of());
    }

    private static boolean isClusterRoot(WorkflowTask workflowTask, List<ComponentDefinition> componentDefinitions) {
        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTask.getType());

        return componentDefinitions.stream()
            .filter(Objects::nonNull)
            .filter(componentDefinition -> Objects.equals(componentDefinition.getName(), workflowNodeType.name()))
            .anyMatch(componentDefinition -> componentDefinition.isClusterRoot(workflowNodeType.operation()));
    }
}
