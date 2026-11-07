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

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class DropDataTableToolCallbackTest {

    private final WorkspaceDataTableFacade workspaceDataTableFacade = mock(WorkspaceDataTableFacade.class);

    @Test
    void testRejectsMissingWorkspace() {
        DropDataTableToolCallback toolCallback = new DropDataTableToolCallback(workspaceDataTableFacade);

        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .environmentId(0L)
            .build();

        String result = toolCallback.call("{\"id\": 42}", new ToolContext(invocationContext.toToolContext()));

        assertThat(result).contains("Workspace context unavailable");

        verifyNoInteractions(workspaceDataTableFacade);
    }

    @Test
    void testRejectsMissingId() {
        DropDataTableToolCallback toolCallback = new DropDataTableToolCallback(workspaceDataTableFacade);

        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .environmentId(0L)
            .workspaceId(1L)
            .build();

        String result = toolCallback.call("{}", new ToolContext(invocationContext.toToolContext()));

        assertThat(result).contains("id is required");

        verifyNoInteractions(workspaceDataTableFacade);
    }
}
