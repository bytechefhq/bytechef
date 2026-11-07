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
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CreateDataTableFromCsvToolCallbackTest {

    private final JsonMapper jsonMapper = new JsonMapper();
    private final WorkspaceDataTableFacade workspaceDataTableFacade = mock(WorkspaceDataTableFacade.class);

    private static ToolContext toolContextWithWorkspace() {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .workspaceId(1L)
            .environmentId(0L)
            .build();

        return new ToolContext(invocationContext.toToolContext());
    }

    @Test
    void testRejectsMismatchedColumnCount() {
        CreateDataTableFromCsvToolCallback toolCallback =
            new CreateDataTableFromCsvToolCallback(workspaceDataTableFacade);

        String result = toolCallback.call(
            buildInput("bad", "name,age,city\nalice,30\nbob,25,nyc"), toolContextWithWorkspace());

        assertThat(result).contains("error");
        assertThat(result).contains("CSV row 2 has 2 columns");

        verifyNoInteractions(workspaceDataTableFacade);
    }

    @Test
    void testRejectsBlankBaseName() {
        CreateDataTableFromCsvToolCallback toolCallback =
            new CreateDataTableFromCsvToolCallback(workspaceDataTableFacade);

        String result = toolCallback.call(
            "{\"baseName\":\"\",\"csvContent\":\"id\\n1\"}", toolContextWithWorkspace());

        assertThat(result).contains("baseName is required");

        verifyNoInteractions(workspaceDataTableFacade);
    }

    @Test
    void testRejectsWhenWorkspaceContextMissing() {
        CreateDataTableFromCsvToolCallback toolCallback =
            new CreateDataTableFromCsvToolCallback(workspaceDataTableFacade);

        String result = toolCallback.call(buildInput("t", "id\n1"));

        assertThat(result).contains("Workspace context unavailable");

        verifyNoInteractions(workspaceDataTableFacade);
    }

    private String buildInput(String baseName, String csv) {
        return jsonMapper.writeValueAsString(Map.of("baseName", baseName, "csvContent", csv));
    }
}
