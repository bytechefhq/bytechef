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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.bytechef.automation.configuration.tool.model.WorkflowView;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ReadProjectWorkflowToolsTest {

    private final ProjectWorkflowTools projectWorkflowTools = mock(ProjectWorkflowTools.class);
    private final ReadProjectWorkflowTools readProjectWorkflowTools =
        new ReadProjectWorkflowTools(projectWorkflowTools);
    private final ToolContext toolContext = new ToolContext(Map.of("key", "value"));

    @Test
    void testGetWorkflowTakesOptionalViewAndNodeNames() {
        String getWorkflowInputSchema = Arrays.stream(ToolCallbacks.from(readProjectWorkflowTools))
            .filter(toolCallback -> "getWorkflow".equals(toolCallback.getToolDefinition()
                .name()))
            .findFirst()
            .orElseThrow()
            .getToolDefinition()
            .inputSchema();

        Map<String, ?> inputSchema = JsonUtils.readMap(getWorkflowInputSchema);

        assertThat(inputSchema).extractingByKey("properties")
            .asInstanceOf(InstanceOfAssertFactories.MAP)
            .containsKeys("workflowId", "view", "nodeNames");
        assertThat(inputSchema).extractingByKey("required")
            .asInstanceOf(InstanceOfAssertFactories.LIST)
            .containsExactly("workflowId");
    }

    @Test
    void testEveryToolPassesTheToolContextThrough() {
        readProjectWorkflowTools.getWorkflow("wf-1", WorkflowView.OUTLINE, List.of("slack_1"), toolContext);
        readProjectWorkflowTools.listWorkflows(7L, "send", toolContext);
        readProjectWorkflowTools.searchWorkflows("standup", 7L, 1L, toolContext);

        verify(projectWorkflowTools).getWorkflow("wf-1", WorkflowView.OUTLINE, List.of("slack_1"), toolContext);
        verify(projectWorkflowTools).listWorkflows(7L, "send", toolContext);
        verify(projectWorkflowTools).searchWorkflows("standup", 7L, 1L, toolContext);
    }

    @Test
    void testListAndSearchDescriptionsPointToGetWorkflow() {
        Map<String, String> descriptions = Arrays.stream(ToolCallbacks.from(readProjectWorkflowTools))
            .collect(Collectors.toMap(
                toolCallback -> toolCallback.getToolDefinition()
                    .name(),
                toolCallback -> toolCallback.getToolDefinition()
                    .description()));

        assertThat(descriptions.get("listWorkflows"))
            .contains("Definitions are not included: call getWorkflow with a workflow id to read one.");
        assertThat(descriptions.get("searchWorkflows"))
            .contains("Definitions are not included: call getWorkflow with a workflow id to read one.");
    }
}
