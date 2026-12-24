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
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.Workflow.Format;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.definition.ai.agent.McpRemoteTool;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElementNode;
import com.bytechef.platform.configuration.dto.McpClientToolDTO;
import com.bytechef.platform.configuration.facade.ComponentOperationConnectionResolver.ResolvedConnection;
import com.bytechef.platform.configuration.security.McpComponentConnectionAccess;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.PermissionEvaluator;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class McpClientToolFacadeTest {

    private static final long CONNECTION_ID = 7L;
    private static final long ENVIRONMENT_ID = 1L;
    private static final Workflow WORKFLOW = new Workflow(
        "workflow1",
        """
            {
                "tasks": [
                    {
                        "name": "aiAgent_1",
                        "type": "aiAgent/v1/chat",
                        "clusterElements": {
                            "tools": [
                                {"name": "mcpClient_1", "type": "mcpClient/v1/mcpTools"},
                                {"name": "slack_1", "type": "slack/v1/sendMessage"},
                                {
                                    "name": "aiAgentUtils_1",
                                    "type": "aiAgentUtils/v1/approvalToolGate",
                                    "clusterElements": {
                                        "tools": [{"name": "mcpClient_2", "type": "mcpClient/v1/mcpTools"}]
                                    }
                                }
                            ]
                        }
                    }
                ]
            }
            """,
        Format.JSON);

    private final ClusterElementDefinitionFacade clusterElementDefinitionFacade =
        mock(ClusterElementDefinitionFacade.class);
    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);
    private final ComponentOperationConnectionResolver componentOperationConnectionResolver =
        mock(ComponentOperationConnectionResolver.class);
    private final ConnectionService connectionService = mock(ConnectionService.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);

    private final McpClientToolFacade mcpClientToolFacade = new McpClientToolFacadeImpl(
        clusterElementDefinitionFacade, clusterElementDefinitionService, componentOperationConnectionResolver,
        connectionService, workflowService);

    @BeforeEach
    void beforeEach() {
        ClusterElementDefinition mcpToolsDefinition = mock(ClusterElementDefinition.class);

        when(mcpToolsDefinition.isMcpToolsProvider()).thenReturn(true);
        when(clusterElementDefinitionService.getClusterElementDefinition("mcpClient", 1, "mcpTools"))
            .thenReturn(mcpToolsDefinition);
        when(clusterElementDefinitionService.getClusterElementDefinition("slack", 1, "sendMessage"))
            .thenReturn(mock(ClusterElementDefinition.class));
        when(clusterElementDefinitionFacade.listMcpTools("mcpClient", 1, "mcpTools", Map.of(), CONNECTION_ID))
            .thenReturn(
                List.of(
                    createMcpRemoteTool("search", true), createMcpRemoteTool("create", false),
                    createMcpRemoteTool("fetch", null)));
        when(workflowService.getWorkflow("workflow1")).thenReturn(WORKFLOW);
    }

    @Test
    void testReadOnlyComesOnlyFromATrueHint() {
        stubConnection("mcpClient");

        assertThat(mcpClientToolFacade.getMcpServerMcpClientTools(1L, CONNECTION_ID))
            .extracting(McpClientToolDTO::name, McpClientToolDTO::readOnly)
            .containsExactly(
                tuple("search", true),
                tuple("create", false),
                tuple("fetch", false));
    }

    @Test
    void testMcpServerToolsRejectAConnectionOfAnotherComponent() {
        stubConnection("slack");

        assertThatThrownBy(() -> mcpClientToolFacade.getMcpServerMcpClientTools(1L, CONNECTION_ID))
            .isInstanceOf(ConfigurationException.class);

        verifyNothingListed();
    }

    @Test
    void testWorkflowNodeToolsUseTheTestConnection() {
        stubResolvedConnection("mcpClient_1", Optional.of(new ResolvedConnection(CONNECTION_ID)));

        assertThat(getWorkflowNodeMcpClientTools("mcpClient_1")).hasSize(3);
    }

    @Test
    void testWorkflowNodeToolsFindAnElementInsideAnApprovalGate() {
        stubResolvedConnection("mcpClient_2", Optional.of(new ResolvedConnection(CONNECTION_ID)));

        assertThat(getWorkflowNodeMcpClientTools("mcpClient_2")).hasSize(3);
    }

    @Test
    void testWorkflowNodeToolsFailWithoutAConnection() {
        stubResolvedConnection("mcpClient_1", Optional.empty());

        assertThatThrownBy(() -> getWorkflowNodeMcpClientTools("mcpClient_1"))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("connection");

        stubResolvedConnection("mcpClient_1", Optional.of(new ResolvedConnection(null)));

        assertThatThrownBy(() -> getWorkflowNodeMcpClientTools("mcpClient_1"))
            .isInstanceOf(ConfigurationException.class);

        verifyNothingListed();
    }

    @Test
    void testWorkflowNodeToolsFailForANodeThatIsNotAnMcpClient() {
        stubResolvedConnection("slack_1", Optional.of(new ResolvedConnection(CONNECTION_ID)));

        assertThatThrownBy(() -> getWorkflowNodeMcpClientTools("slack_1"))
            .isInstanceOf(ConfigurationException.class);

        verifyNothingListed();
    }

    @Test
    void testWorkflowNodeToolsFailForAnUnknownNode() {
        assertThatThrownBy(() -> getWorkflowNodeMcpClientTools("mcpClient_9"))
            .isInstanceOf(IllegalArgumentException.class);

        verifyNothingListed();
    }

    private static McpRemoteTool createMcpRemoteTool(String name, Boolean readOnlyHint) {
        return new McpRemoteTool(
            name, null, null, Map.of(), null, readOnlyHint == null ? null : Map.of("readOnlyHint", readOnlyHint));
    }

    private List<McpClientToolDTO> getWorkflowNodeMcpClientTools(String clusterElementWorkflowNodeName) {
        return mcpClientToolFacade.getWorkflowNodeMcpClientTools(
            "workflow1", "aiAgent_1", clusterElementWorkflowNodeName, ENVIRONMENT_ID);
    }

    private void stubConnection(String componentName) {
        Connection connection = new Connection();

        connection.setComponentName(componentName);

        when(connectionService.getConnection(CONNECTION_ID)).thenReturn(connection);
    }

    private void stubResolvedConnection(
        String clusterElementWorkflowNodeName, Optional<ResolvedConnection> resolvedConnection) {

        when(componentOperationConnectionResolver.resolve(
            "workflow1", "aiAgent_1", new ClusterElementNode("tools", clusterElementWorkflowNodeName), "mcpClient",
            null, ENVIRONMENT_ID)).thenReturn(resolvedConnection);
    }

    private void verifyNothingListed() {
        verify(clusterElementDefinitionFacade, never()).listMcpTools(
            anyString(), anyInt(), anyString(), any(), any());
    }

    @Nested
    @SpringJUnitConfig(AuthorizationTestConfiguration.class)
    class AuthorizationTest {

        @Autowired
        private ClusterElementDefinitionFacade clusterElementDefinitionFacade;

        @Autowired
        private ClusterElementDefinitionService clusterElementDefinitionService;

        @Autowired
        private ConnectionService connectionService;

        @Autowired
        private McpClientToolFacade mcpClientToolFacade;

        @Autowired
        private McpComponentConnectionAccess mcpComponentConnectionAccess;

        @Autowired
        private PermissionEvaluator permissionEvaluator;

        @BeforeEach
        void beforeEach() {
            SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken("user@localhost.com", "n/a", "ROLE_USER"));

            Connection connection = new Connection();

            connection.setComponentName("mcpClient");

            ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

            when(clusterElementDefinition.isMcpToolsProvider()).thenReturn(true);
            when(clusterElementDefinitionService.getClusterElementDefinition("mcpClient", 1, "mcpTools"))
                .thenReturn(clusterElementDefinition);
            when(connectionService.getConnection(anyLong())).thenReturn(connection);
        }

        @AfterEach
        void afterEach() {
            SecurityContextHolder.clearContext();

            reset(
                clusterElementDefinitionFacade, clusterElementDefinitionService, connectionService,
                mcpComponentConnectionAccess, permissionEvaluator);
        }

        @Test
        void testMcpServerToolsNeedAllThreeChecks() {
            grant(1L, "McpServer", "MCP_EDIT");
            grant(2L, "Connection", "WORKFLOW_VIEW");

            when(mcpComponentConnectionAccess.isMcpServerConnection(1L, 2L)).thenReturn(true);

            assertThatCode(() -> mcpClientToolFacade.getMcpServerMcpClientTools(1L, 2L)).doesNotThrowAnyException();
        }

        @Test
        void testMcpServerToolsAreRefusedWithViewAccessOnly() {
            grant(1L, "McpServer", "MCP_VIEW");
            grant(2L, "Connection", "WORKFLOW_VIEW");

            when(mcpComponentConnectionAccess.isMcpServerConnection(1L, 2L)).thenReturn(true);

            assertMcpServerToolsAreRefused();
        }

        @Test
        void testMcpServerToolsAreRefusedForAConnectionTheCallerCannotSee() {
            grant(1L, "McpServer", "MCP_EDIT");

            when(mcpComponentConnectionAccess.isMcpServerConnection(1L, 2L)).thenReturn(true);

            assertMcpServerToolsAreRefused();
        }

        @Test
        void testMcpServerToolsAreRefusedForAConnectionOfAnotherWorkspace() {
            grant(1L, "McpServer", "MCP_EDIT");
            grant(2L, "Connection", "WORKFLOW_VIEW");

            assertMcpServerToolsAreRefused();
        }

        @Test
        void testWorkflowNodeToolsAreRefusedWithViewAccessOnly() {
            grant("workflow1", "Workflow", "WORKFLOW_VIEW");

            assertThatThrownBy(
                () -> mcpClientToolFacade.getWorkflowNodeMcpClientTools("workflow1", "aiAgent_1", "mcpClient_1", 1L))
                    .isInstanceOf(AccessDeniedException.class);

            verifyNoInteractions(clusterElementDefinitionFacade);
        }

        private void assertMcpServerToolsAreRefused() {
            assertThatThrownBy(() -> mcpClientToolFacade.getMcpServerMcpClientTools(1L, 2L))
                .isInstanceOf(AccessDeniedException.class);

            verifyNoInteractions(clusterElementDefinitionFacade);
        }

        private void grant(Serializable id, String resourceType, String scope) {
            when(permissionEvaluator.hasPermission(any(), eq(id), eq(resourceType), eq(scope))).thenReturn(true);
        }
    }

    @Configuration
    @EnableMethodSecurity
    static class AuthorizationTestConfiguration {

        @Bean
        ClusterElementDefinitionFacade clusterElementDefinitionFacade() {
            return mock(ClusterElementDefinitionFacade.class);
        }

        @Bean
        ClusterElementDefinitionService clusterElementDefinitionService() {
            return mock(ClusterElementDefinitionService.class);
        }

        @Bean
        ConnectionService connectionService() {
            return mock(ConnectionService.class);
        }

        @Bean
        McpClientToolFacade mcpClientToolFacade(
            ClusterElementDefinitionFacade clusterElementDefinitionFacade,
            ClusterElementDefinitionService clusterElementDefinitionService, ConnectionService connectionService) {

            return new McpClientToolFacadeImpl(
                clusterElementDefinitionFacade, clusterElementDefinitionService,
                mock(ComponentOperationConnectionResolver.class), connectionService, mock(WorkflowService.class));
        }

        @Bean
        McpComponentConnectionAccess mcpComponentConnectionAccess() {
            return mock(McpComponentConnectionAccess.class);
        }

        @Bean
        static PermissionEvaluator permissionEvaluator() {
            return mock(PermissionEvaluator.class);
        }

        @Bean
        static MethodSecurityExpressionHandler methodSecurityExpressionHandler(
            PermissionEvaluator permissionEvaluator) {

            DefaultMethodSecurityExpressionHandler methodSecurityExpressionHandler =
                new DefaultMethodSecurityExpressionHandler();

            methodSecurityExpressionHandler.setPermissionEvaluator(permissionEvaluator);

            return methodSecurityExpressionHandler;
        }
    }
}
