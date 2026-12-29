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

package com.bytechef.platform.configuration.workflow.connection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ClusterRootComponentConnectionFactoryTest {

    private static final ComponentConnection SKILL_COMPONENT_CONNECTION = new ComponentConnection(
        "slack", 1, "aiAgent_1", "slack", true);

    private final ClusterElementConnectionFactory clusterElementConnectionFactory = mock(
        ClusterElementConnectionFactory.class);
    private final ComponentDefinition componentDefinition = mock(ComponentDefinition.class);
    private final ComponentDefinitionService componentDefinitionService = mock(ComponentDefinitionService.class);

    @Test
    void testCreatePassesTheWorkflowIdToANestedClusterElement() {
        when(clusterElementConnectionFactory.create(any(), anyString(), any()))
            .thenReturn(List.of());
        when(clusterElementConnectionFactory.create(eq("published-workflow"), eq("aiAgent_1"), any()))
            .thenReturn(List.of(SKILL_COMPONENT_CONNECTION));
        when(clusterElementConnectionFactory.supports("aiAgentUtils", "skillsTool")).thenReturn(true);
        when(componentDefinitionService.getComponentDefinition(anyString(), anyInt()))
            .thenReturn(componentDefinition);

        ClusterRootComponentConnectionFactory clusterRootComponentConnectionFactory =
            new ClusterRootComponentConnectionFactory(
                List.of(clusterElementConnectionFactory), componentDefinitionService);

        Map<String, ?> skillsTool = Map.of(
            "name", "skillsTool_1", "type", "aiAgentUtils/v1/skillsTool", "parameters", Map.of("skills", List.of(1)));
        Map<String, ?> subagent = Map.of(
            "name", "aiAgentTool_1", "type", "aiAgent/v1/aiAgentTool", "parameters", Map.of(), "clusterElements",
            Map.of("tools", List.of(skillsTool)));

        List<ComponentConnection> componentConnections = clusterRootComponentConnectionFactory.create(
            "published-workflow", "aiAgent_1", Map.of(),
            Map.of("clusterElements", Map.of("tools", List.of(subagent))), componentDefinition);

        assertThat(componentConnections).containsExactly(SKILL_COMPONENT_CONNECTION);

        verify(clusterElementConnectionFactory).create(
            "published-workflow", "aiAgent_1", Map.of("skills", List.of(1)));
    }
}
