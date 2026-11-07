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

package com.bytechef.automation.data.table.tool.datatable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AggregateDataTableToolCallbackTest {

    private final JsonMapper jsonMapper = new JsonMapper();
    private final WorkspaceDataTableFacade workspaceDataTableFacade = mock(WorkspaceDataTableFacade.class);

    @Test
    void testToolDefinitionExposesAggregateDataTableName() {
        AggregateDataTableToolCallback toolCallback = new AggregateDataTableToolCallback(workspaceDataTableFacade);

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        assertThat(toolDefinition.name()).isEqualTo("aggregateDataTable");
        assertThat(toolDefinition.description()).isNotBlank();
        assertThat(toolDefinition.inputSchema()).contains("aggregations");
    }

    @Test
    void testCallAcceptsAllColumnsOnlyForCount() throws Exception {
        AggregateDataTableToolCallback toolCallback = new AggregateDataTableToolCallback(workspaceDataTableFacade);

        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .workspaceId(1L)
            .environmentId(0L)
            .build();

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"dataTableId": "42", "aggregations": [{"column": "*", "fn": "sum"}]}""",
                new ToolContext(invocationContext.toToolContext())));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).contains("only supported by the count function");

        verifyNoInteractions(workspaceDataTableFacade);
    }

    @Test
    void testCallReturnsErrorOnUnknownAggregationFn() throws Exception {
        AggregateDataTableToolCallback toolCallback = new AggregateDataTableToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(
            toolCallback.call(
                """
                    {"dataTableId": "42", "aggregations": [{"column": "amount", "fn": "median"}]}"""));

        assertThat(resultNode.has("error")).isTrue();
        assertThat(resultNode.get("error")
            .asString()).contains("median");

        verifyNoInteractions(workspaceDataTableFacade);
    }
}
