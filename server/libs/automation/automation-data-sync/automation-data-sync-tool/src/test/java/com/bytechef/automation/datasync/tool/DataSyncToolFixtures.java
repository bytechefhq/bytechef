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

package com.bytechef.automation.datasync.tool;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.datasync.domain.DataSync;
import com.bytechef.automation.datasync.domain.DataSync.TriggerType;
import com.bytechef.automation.datasync.domain.DataSyncElement;
import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.dto.DataSyncDTO;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
final class DataSyncToolFixtures {

    static final long DATA_SYNC_ID = 42L;
    static final long PROJECT_ID = 7L;
    static final long WORKSPACE_ID = 1L;

    private DataSyncToolFixtures() {
    }

    static DataSyncDTO dataSyncDTO(DataSyncElement... elements) {
        DataSync dataSync = new DataSync();

        dataSync.setId(DATA_SYNC_ID);
        dataSync.setName("orders");
        dataSync.setTitle("Orders");
        dataSync.setWorkspaceId(WORKSPACE_ID);
        dataSync.setTriggerType(TriggerType.MANUAL);

        return new DataSyncDTO(dataSync, PROJECT_ID, List.of(elements), 3, null, "workflow-1");
    }

    static DataSyncElement element(
        long id, Kind kind, String componentName, String operationName, Map<String, ?> parameters,
        @Nullable Long connectionId) {

        DataSyncElement element = new DataSyncElement(DATA_SYNC_ID, kind);

        element.setId(id);
        element.setComponentName(componentName);
        element.setComponentVersion(1);
        element.setOperationName(operationName);
        element.setParameters(parameters);
        element.setConnectionId(connectionId);

        return element;
    }

    static DataSyncElement destination() {
        return element(12L, Kind.DESTINATION, "csvFile", "writer", Map.of(), null);
    }

    static DataSyncElement mapping() {
        return element(
            13L, Kind.PROCESSOR, DataSyncElement.PROCESSOR_COMPONENT_NAME, DataSyncElement.PROCESSOR_OPERATION_NAME,
            Map.of("mappings", List.of(Map.of("sourceField", "id", "destinationField", "orderId"))), null);
    }

    static DataSyncElement source() {
        return element(11L, Kind.SOURCE, "postgresql", "reader", Map.of("table", "orders"), 5L);
    }

    static ClusterElementDefinition operation(
        String componentName, String name, @Nullable String title, @Nullable String description) {

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getComponentName()).thenReturn(componentName);
        when(clusterElementDefinition.getComponentVersion()).thenReturn(1);
        when(clusterElementDefinition.getName()).thenReturn(name);
        when(clusterElementDefinition.getTitle()).thenReturn(title);
        when(clusterElementDefinition.getDescription()).thenReturn(description);

        return clusterElementDefinition;
    }

    static ToolContext toolContext() {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .workspaceId(WORKSPACE_ID)
            .build();

        return new ToolContext(invocationContext.toToolContext());
    }
}
