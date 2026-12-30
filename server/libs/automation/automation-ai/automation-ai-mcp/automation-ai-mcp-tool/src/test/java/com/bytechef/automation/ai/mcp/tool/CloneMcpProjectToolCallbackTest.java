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

package com.bytechef.automation.ai.mcp.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.mcp.domain.McpProject;
import com.bytechef.automation.ai.mcp.facade.McpProjectFacade;
import com.bytechef.automation.ai.mcp.facade.WorkspaceMcpServerFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CloneMcpProjectToolCallbackTest {

    private static final String INPUT = "{\"mcpProjectId\":5,\"targetMcpServerId\":\"10\"}";

    private final McpProjectFacade mcpProjectFacade = mock(McpProjectFacade.class);
    private final ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
    private final WorkspaceMcpServerFacade workspaceMcpServerFacade = mock(WorkspaceMcpServerFacade.class);

    private final CloneMcpProjectToolCallback callback = new CloneMcpProjectToolCallback(
        mcpProjectFacade, projectDeploymentFacade, workspaceMcpServerFacade);

    @BeforeEach
    void beforeEach() {
        McpProject clone = new McpProject(60L, 10L);

        clone.setId(6L);

        when(mcpProjectFacade.cloneMcpProject(5L, 10L)).thenReturn(clone);
        when(mcpProjectFacade.getMcpProject(5L)).thenReturn(new McpProject(50L, 9L));
        when(workspaceMcpServerFacade.getWorkspaceMcpServer(10L))
            .thenReturn(new McpServer("Support", PlatformType.AUTOMATION, Environment.PRODUCTION));
    }

    @Test
    void testClonesTheProject() {
        assertThat(callback.call(INPUT))
            .isEqualTo("{\"mcpProjectId\":6,\"projectDeploymentId\":60,\"mcpServerId\":10}");
    }

    @Test
    void testRefusesACloneThatLoosensTheApprovalsOfAnAgentInTheTargetEnvironment() {
        when(projectDeploymentFacade.fetchAgentApprovalLockReason(50L, Environment.PRODUCTION))
            .thenReturn(Optional.of("Locked"));

        assertThat(callback.call(INPUT)).isEqualTo("{\"error\":\"Locked\"}");

        verify(mcpProjectFacade, never()).cloneMcpProject(anyLong(), anyLong());
    }
}
