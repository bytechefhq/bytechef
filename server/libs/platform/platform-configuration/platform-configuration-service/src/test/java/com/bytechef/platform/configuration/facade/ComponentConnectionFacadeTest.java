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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.workflow.connection.ClusterElementConnectionFactory;
import com.bytechef.platform.configuration.workflow.connection.ComponentConnectionFactory;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ComponentConnectionFacadeTest {

    private static final String WORKFLOW_DEFINITION = """
        {
            "label": "Orders",
            "triggers": [{"name": "trigger_1", "type": "shopify/v1/newOrder"}],
            "tasks": [
                {"name": "slack_1", "type": "slack/v1/sendMessage"},
                {"name": "http_1", "type": "http/v1/get"},
                {
                    "name": "loop_2",
                    "type": "loop/v1",
                    "parameters": {"iteratee": [{"name": "jira_1", "type": "jira/v1/createIssue"}]}
                },
                {"name": "gmail_1", "type": "gmail/v1/send", "disabled": true},
                {
                    "name": "loop_1",
                    "type": "loop/v1",
                    "disabled": true,
                    "parameters": {"iteratee": [{"name": "github_1", "type": "github/v1/createIssue"}]}
                }
            ]
        }""";

    private static final String AGENT_WORKFLOW_DEFINITION = """
        {
            "label": "Agent",
            "tasks": [
                {
                    "name": "aiAgent_1",
                    "type": "aiAgent/v1/chat",
                    "clusterElements": {
                        "tools": [
                            {
                                "name": "skillsTool_1",
                                "type": "aiAgentUtils/v1/skillsTool",
                                "parameters": {"skills": [1]}
                            }
                        ]
                    }
                }
            ]
        }""";

    private final ComponentConnectionFacade componentConnectionFacade = mock(ComponentConnectionFacade.class);

    @Test
    void testGetRequiredComponentConnectionsSkipsOptionalConnectionsAndDisabledTasks() {
        when(componentConnectionFacade.getComponentConnections(any(), any(WorkflowTrigger.class)))
            .thenAnswer(invocation -> {
                WorkflowTrigger workflowTrigger = invocation.getArgument(1);

                return componentConnections(workflowTrigger.getName());
            });
        when(componentConnectionFacade.getComponentConnections(any(), any(WorkflowTask.class)))
            .thenAnswer(invocation -> {
                WorkflowTask workflowTask = invocation.getArgument(1);

                return componentConnections(workflowTask.getName());
            });
        doCallRealMethod().when(componentConnectionFacade)
            .getComponentConnections(any(Workflow.class));
        doCallRealMethod().when(componentConnectionFacade)
            .getRequiredComponentConnections(any());

        Workflow workflow = new Workflow("orders", WORKFLOW_DEFINITION, Workflow.Format.JSON);

        assertThat(componentConnectionFacade.getRequiredComponentConnections(workflow))
            .extracting(ComponentConnection::workflowNodeName)
            .containsExactly("trigger_1", "slack_1", "loop_2", "jira_1");
        assertThat(componentConnectionFacade.getComponentConnections(workflow))
            .extracting(ComponentConnection::workflowNodeName)
            .containsExactly("trigger_1", "slack_1", "http_1", "loop_2", "jira_1");
    }

    @Test
    void testGetComponentConnectionsPassesTheIdOfTheWorkflow() {
        doCallRealMethod().when(componentConnectionFacade)
            .getComponentConnections(any(Workflow.class));

        Workflow workflow = new Workflow("orders", WORKFLOW_DEFINITION, Workflow.Format.JSON);

        componentConnectionFacade.getComponentConnections(workflow);

        verify(componentConnectionFacade).getComponentConnections(eq("orders"), any(WorkflowTrigger.class));
        verify(componentConnectionFacade, times(4)).getComponentConnections(eq("orders"), any(WorkflowTask.class));
    }

    @Test
    void testGetComponentConnectionsPassesTheWorkflowIdToTheConnectionFactory() {
        Workflow workflow = new Workflow("orders", WORKFLOW_DEFINITION, Workflow.Format.JSON);
        ComponentConnectionFacade workflowComponentConnectionFacade = createWorkflowComponentConnectionFacade(workflow);

        assertThat(workflowComponentConnectionFacade.getComponentConnections("orders", workflow.getTask("slack_1")))
            .extracting(ComponentConnection::key)
            .containsExactly("orders");
        assertThat(
            workflowComponentConnectionFacade.getComponentConnections(
                "orders", WorkflowTrigger.of("trigger_1", workflow)))
                    .extracting(ComponentConnection::key)
                    .containsExactly("orders");
        assertThat(workflowComponentConnectionFacade.getWorkflowNodeComponentConnections("orders", "slack_1"))
            .extracting(ComponentConnection::key)
            .containsExactly("orders");
        assertThat(workflowComponentConnectionFacade.getWorkflowNodeComponentConnections("orders", "trigger_1"))
            .extracting(ComponentConnection::key)
            .containsExactly("orders");
        assertThat(workflowComponentConnectionFacade.getComponentConnection("orders", "slack_1", "orders"))
            .isNotNull();
        assertThat(workflowComponentConnectionFacade.getComponentConnection("orders", "trigger_1", "orders"))
            .isNotNull();
    }

    @Test
    void testGetClusterElementComponentConnectionsPassesTheWorkflowIdToTheConnectionFactory() {
        Workflow workflow = new Workflow("agent", AGENT_WORKFLOW_DEFINITION, Workflow.Format.JSON);
        ComponentConnectionFacade workflowComponentConnectionFacade = createWorkflowComponentConnectionFacade(workflow);

        assertThat(
            workflowComponentConnectionFacade.getClusterElementComponentConnections(
                "agent", "aiAgent_1", "tools", "skillsTool_1"))
                    .extracting(ComponentConnection::key)
                    .containsExactly("agent");
        assertThat(
            workflowComponentConnectionFacade.getClusterElementComponentConnection(
                "agent", "aiAgent_1", "tools", "skillsTool_1", "agent"))
                    .isNotNull();
    }

    private static ComponentConnectionFacade createWorkflowComponentConnectionFacade(Workflow workflow) {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);
        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);
        ComponentDefinitionService componentDefinitionService = mock(ComponentDefinitionService.class);
        ComponentConnectionFactory componentConnectionFactory = (
            workflowId, workflowNodeName, parameters, extensions, curComponentDefinition) -> List.of(
                new ComponentConnection("slack", 1, workflowNodeName, String.valueOf(workflowId), true));
        WorkflowService workflowService = mock(WorkflowService.class);

        when(clusterElementDefinitionService.getClusterElementType(anyString(), anyInt(), anyString()))
            .thenReturn(new ClusterElementType("TOOLS", "tools", "Tools", true, false));
        when(componentDefinitionService.fetchComponentDefinition(anyString(), any()))
            .thenReturn(Optional.of(componentDefinition));
        when(workflowService.getWorkflow(workflow.getId())).thenReturn(workflow);

        return new ComponentConnectionFacadeImpl(
            clusterElementDefinitionService, List.of(new WorkflowIdClusterElementConnectionFactory()),
            componentDefinitionService, curComponentDefinition -> Optional.of(componentConnectionFactory),
            workflowService);
    }

    private static List<ComponentConnection> componentConnections(String workflowNodeName) {
        String componentName = workflowNodeName.substring(0, workflowNodeName.indexOf('_'));

        return List.of(
            new ComponentConnection(
                componentName, 1, workflowNodeName, componentName, !componentName.equals("http")));
    }

    private static class WorkflowIdClusterElementConnectionFactory implements ClusterElementConnectionFactory {

        @Override
        public boolean supports(String componentName, String clusterElementName) {
            return "skillsTool".equals(clusterElementName);
        }

        @Override
        public List<ComponentConnection> create(
            @Nullable String workflowId, String workflowNodeName, Map<String, ?> parameters) {

            return List.of(new ComponentConnection("slack", 1, workflowNodeName, String.valueOf(workflowId), true));
        }
    }
}
