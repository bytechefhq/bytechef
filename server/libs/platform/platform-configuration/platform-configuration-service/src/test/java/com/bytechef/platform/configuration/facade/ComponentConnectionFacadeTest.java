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
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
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

    private final ComponentConnectionFacade componentConnectionFacade = mock(ComponentConnectionFacade.class);

    @Test
    void testGetRequiredComponentConnectionsSkipsOptionalConnectionsAndDisabledTasks() {
        when(componentConnectionFacade.getComponentConnections(any(WorkflowTrigger.class)))
            .thenAnswer(invocation -> {
                WorkflowTrigger workflowTrigger = invocation.getArgument(0);

                return componentConnections(workflowTrigger.getName());
            });
        when(componentConnectionFacade.getComponentConnections(any(WorkflowTask.class)))
            .thenAnswer(invocation -> {
                WorkflowTask workflowTask = invocation.getArgument(0);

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

    private static List<ComponentConnection> componentConnections(String workflowNodeName) {
        String componentName = workflowNodeName.substring(0, workflowNodeName.indexOf('_'));

        return List.of(
            new ComponentConnection(
                componentName, 1, workflowNodeName, componentName, !componentName.equals("http")));
    }
}
