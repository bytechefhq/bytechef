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

import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ListDataTablesToolCallbackTest {

    private final JsonMapper jsonMapper = new JsonMapper();
    private final WorkspaceDataTableFacade workspaceDataTableFacade = mock(WorkspaceDataTableFacade.class);

    @Test
    void testToolDefinitionExposesListDataTablesName() {
        ListDataTablesToolCallback toolCallback = new ListDataTablesToolCallback(workspaceDataTableFacade);

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        assertThat(toolDefinition.name()).isEqualTo("listDataTables");
        assertThat(toolDefinition.description()).isNotBlank();
    }

    @Test
    void testCallReturnsErrorWhenWorkspaceIdMissing() throws Exception {
        ListDataTablesToolCallback toolCallback = new ListDataTablesToolCallback(workspaceDataTableFacade);

        JsonNode resultNode = jsonMapper.readTree(toolCallback.call("{}"));

        assertThat(resultNode.has("error")).isTrue();

        verifyNoInteractions(workspaceDataTableFacade);
    }
}
