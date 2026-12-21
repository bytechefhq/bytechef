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

import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;

/**
 * @author Ivica Cardic
 */
class ReadProjectWorkflowToolsTest {

    private final ProjectWorkflowTools projectWorkflowTools = mock(ProjectWorkflowTools.class);
    private final ReadProjectWorkflowTools readProjectWorkflowTools =
        new ReadProjectWorkflowTools(projectWorkflowTools);
    private final ToolContext toolContext = new ToolContext(Map.of("key", "value"));

    @Test
    void testEveryToolPassesTheToolContextThrough() {
        readProjectWorkflowTools.getWorkflow("wf-1", toolContext);
        readProjectWorkflowTools.listWorkflows(7L, "send", toolContext);
        readProjectWorkflowTools.searchWorkflows("standup", 7L, 1L, toolContext);

        verify(projectWorkflowTools).getWorkflow("wf-1", toolContext);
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
