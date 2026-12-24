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

package com.bytechef.platform.configuration.facade;

import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.workflow.validator.outline.WorkflowNode;
import com.bytechef.platform.workflow.validator.outline.WorkflowNodeKind;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Finds the slot of a new cluster element and puts the element there.
 *
 * @author Ivica Cardic
 */
final class ClusterElementPlacement {

    private static final Logger log = LoggerFactory.getLogger(ClusterElementPlacement.class);

    private static final String CLUSTER_ELEMENTS = "clusterElements";

    private final ComponentDefinitionService componentDefinitionService;

    ClusterElementPlacement(ComponentDefinitionService componentDefinitionService) {
        this.componentDefinitionService = componentDefinitionService;
    }

    /**
     * Returns the slot of the given node.
     *
     * @throws IllegalArgumentException when the node has no such slot
     */
    ClusterElementType getClusterElementType(WorkflowNode ownerNode, String key) {
        List<ClusterElementType> clusterElementTypes = fetchClusterElementTypes(ownerNode);

        if (clusterElementTypes == null) {
            throw new IllegalArgumentException(
                "the definition of '" + ownerNode.name() + "' could not be read, so its cluster element types are " +
                    "unknown");
        }

        if (clusterElementTypes.isEmpty()) {
            throw new IllegalArgumentException("'" + ownerNode.name() + "' takes no cluster elements");
        }

        for (ClusterElementType clusterElementType : clusterElementTypes) {
            if (key.equals(clusterElementType.key())) {
                return clusterElementType;
            }
        }

        throw new IllegalArgumentException(
            "'" + ownerNode.name() + "' has no cluster element type '" + key + "'; it has " +
                clusterElementTypes.stream()
                    .map(ClusterElementType::key)
                    .collect(Collectors.joining(", ")));
    }

    /**
     * Tells whether the given node has the slot. True when its definition cannot be read.
     */
    boolean hasSlot(WorkflowNode ownerNode, String key) {
        List<ClusterElementType> clusterElementTypes = fetchClusterElementTypes(ownerNode);

        return clusterElementTypes == null || clusterElementTypes.stream()
            .anyMatch(clusterElementType -> key.equals(clusterElementType.key()));
    }

    /**
     * Refuses a slot for one element that is taken.
     */
    void checkFree(WorkflowNode ownerNode, ClusterElementType clusterElementType) {
        JsonNode slotJsonNode = getSlot(ownerNode, clusterElementType);

        if (clusterElementType.multipleElements() || slotJsonNode.isEmpty()) {
            return;
        }

        JsonNode elementJsonNode = slotJsonNode.isArray() ? slotJsonNode.get(0) : slotJsonNode;

        String elementName = elementJsonNode.path("name")
            .asString("");

        if (elementName.isBlank()) {
            throw new IllegalArgumentException(
                "'" + clusterElementType.key() + "' of '" + ownerNode.name() + "' holds an element without a name, " +
                    "which only the complete definition can replace");
        }

        throw new IllegalArgumentException(
            "'" + clusterElementType.key() + "' of '" + ownerNode.name() + "' already holds '" + elementName +
                "'; put it under that name to replace it");
    }

    void insert(WorkflowNode ownerNode, ClusterElementType clusterElementType, ObjectNode elementObjectNode) {
        ObjectNode ownerObjectNode = (ObjectNode) ownerNode.jsonNode();
        JsonNode slotJsonNode = getSlot(ownerNode, clusterElementType);

        ObjectNode clusterElementsObjectNode =
            ownerObjectNode.get(CLUSTER_ELEMENTS) instanceof ObjectNode existingObjectNode
                ? existingObjectNode : ownerObjectNode.putObject(CLUSTER_ELEMENTS);

        if (!clusterElementType.multipleElements()) {
            clusterElementsObjectNode.set(clusterElementType.key(), elementObjectNode);
        } else if (slotJsonNode instanceof ArrayNode slotArrayNode) {
            slotArrayNode.add(elementObjectNode);
        } else {
            ArrayNode slotArrayNode = clusterElementsObjectNode.putArray(clusterElementType.key());

            if (!slotJsonNode.isEmpty()) {
                slotArrayNode.add(slotJsonNode);
            }

            slotArrayNode.add(elementObjectNode);
        }
    }

    private static JsonNode getSlot(WorkflowNode ownerNode, ClusterElementType clusterElementType) {
        return ownerNode.jsonNode()
            .path(CLUSTER_ELEMENTS)
            .path(clusterElementType.key());
    }

    private @Nullable List<ClusterElementType> fetchClusterElementTypes(WorkflowNode ownerNode) {
        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(
            ownerNode.jsonNode()
                .path("type")
                .asString(""));

        String operation = workflowNodeType.operation();

        if (ownerNode.kind() == WorkflowNodeKind.TRIGGER || operation == null) {
            return List.of();
        }

        ComponentDefinition componentDefinition = fetchComponentDefinition(ownerNode, workflowNodeType);

        if (componentDefinition == null) {
            return null;
        }

        List<ClusterElementType> clusterElementTypes = componentDefinition.getClusterElementTypes();

        Map<String, List<String>> operationClusterElementTypes = ownerNode.kind() == WorkflowNodeKind.TASK
            ? componentDefinition.getActionClusterElementTypes()
            : componentDefinition.getClusterElementClusterElementTypes();

        List<String> namesOrKeys = operationClusterElementTypes == null
            ? null : operationClusterElementTypes.get(operation);

        if (namesOrKeys == null) {
            return clusterElementTypes;
        }

        return clusterElementTypes.stream()
            .filter(
                clusterElementType -> namesOrKeys.contains(clusterElementType.name()) ||
                    namesOrKeys.contains(clusterElementType.key()))
            .toList();
    }

    private @Nullable ComponentDefinition fetchComponentDefinition(
        WorkflowNode ownerNode, WorkflowNodeType workflowNodeType) {

        try {
            return componentDefinitionService.getComponentDefinition(
                workflowNodeType.name(), workflowNodeType.version());
        } catch (RuntimeException exception) {
            log.warn("Cannot read the definition of node '{}'", ownerNode.name(), exception);

            return null;
        }
    }
}
