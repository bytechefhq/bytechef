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

package com.bytechef.automation.connection.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.connection.AgentConnectionLister.AgentConnection;
import com.bytechef.ai.tool.connection.AgentConnectionLister.AgentConnectionRequest;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.platform.component.tool.PropertyOptionsResolver;
import com.bytechef.platform.connection.domain.ConnectionStatus;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.security.domain.ResourceVisibility;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
class WorkspaceAgentConnectionListerTest {

    private final PropertyOptionsResolver propertyOptionsResolver = mock(PropertyOptionsResolver.class);
    private final WorkspaceConnectionFacade workspaceConnectionFacade = mock(WorkspaceConnectionFacade.class);
    private final WorkspaceAgentConnectionLister workspaceAgentConnectionLister = new WorkspaceAgentConnectionLister(
        workspaceConnectionFacade, propertyOptionsResolver);

    @BeforeEach
    void beforeEach() {
        when(propertyOptionsResolver.withUserSecurityContext(any(), any())).thenAnswer(invocation -> {
            Supplier<?> supplier = invocation.getArgument(1);

            SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken("ana", "password"));

            try {
                return supplier.get();
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testMarksOnlyAPrivateConnectionOfAnotherUser() {
        assertThat(list("ana", ResourceVisibility.PRIVATE, ConnectionStatus.ACTIVE).privateToOtherUser()).isFalse();
        assertThat(list("ben", ResourceVisibility.WORKSPACE, ConnectionStatus.ACTIVE).privateToOtherUser()).isFalse();
        assertThat(list("ben", ResourceVisibility.PRIVATE, ConnectionStatus.ACTIVE).privateToOtherUser()).isTrue();
    }

    @Test
    void testMarksOnlyAnActiveConnectionAsExecutable() {
        assertThat(list("ana", ResourceVisibility.WORKSPACE, ConnectionStatus.ACTIVE).executable()).isTrue();
        assertThat(list("ana", ResourceVisibility.WORKSPACE, ConnectionStatus.PENDING_REASSIGNMENT).executable())
            .isFalse();
        assertThat(list("ana", ResourceVisibility.WORKSPACE, ConnectionStatus.REVOKED).executable()).isFalse();
    }

    private AgentConnection list(String createdBy, ResourceVisibility visibility, ConnectionStatus status) {
        ConnectionDTO connectionDTO = ConnectionDTO.builder()
            .componentName("mcpClient")
            .createdBy(createdBy)
            .id(11L)
            .name("GitHub")
            .status(status)
            .visibility(visibility)
            .build();

        when(workspaceConnectionFacade.getConnections(7L, "mcpClient", null, 1L, null))
            .thenReturn(List.of(connectionDTO));

        List<AgentConnection> agentConnections = workspaceAgentConnectionLister.listConnections(
            new AgentConnectionRequest(7L, 3L, null, 1, "mcpClient", null));

        return agentConnections.getFirst();
    }
}
