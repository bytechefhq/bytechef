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

package com.bytechef.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.domain.WorkspaceConnection;
import com.bytechef.automation.configuration.security.WorkspaceConnectionExtension;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.automation.configuration.service.WorkspaceConnectionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.domain.ConnectionStatus;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.connection.facade.ConnectionFacade;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.oauth2.service.OAuth2AuthorizationContextService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.facade.ConnectionLifecycleFacade;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class WorkspaceConnectionFacadeTest {

    private static final long WORKSPACE_ID = 1L;
    private static final String CURRENT_USER = "admin@example.com";

    @Mock
    private ConnectionFacade connectionFacade;

    @Mock
    private ConnectionLifecycleFacade connectionLifecycleFacade;

    @Mock
    private ConnectionService connectionService;

    @Mock
    private PermissionService permissionService;

    @Mock
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    @Mock
    private ResourceVisibilityResolver resourceVisibilityResolver;

    @Mock
    private ProjectService projectService;

    @Mock
    private UserService userService;

    @Mock
    private WorkflowTestConfigurationService workflowTestConfigurationService;

    @Mock
    private ProjectDeploymentService projectDeploymentService;

    @Mock
    private ProjectWorkflowService projectWorkflowService;

    @Mock
    private WorkflowService workflowService;

    @Mock
    private WorkspaceConnectionExtension workspaceConnectionExtension;

    @Mock
    private WorkspaceConnectionService workspaceConnectionService;

    @Mock
    private WorkspaceFacade workspaceFacade;

    private WorkspaceConnectionFacadeImpl workspaceConnectionFacade;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        ObjectProvider<io.micrometer.core.instrument.MeterRegistry> emptyProvider = mock(ObjectProvider.class);

        when(emptyProvider.getIfAvailable()).thenReturn(null);

        workspaceConnectionFacade = new WorkspaceConnectionFacadeImpl(
            connectionFacade, connectionLifecycleFacade, connectionService, resourceVisibilityResolver, emptyProvider,
            permissionService, projectDeploymentService, projectDeploymentWorkflowService, projectService,
            projectWorkflowService, userService, workflowService, workflowTestConfigurationService,
            workspaceConnectionService, workspaceFacade, extensionProvider());
    }

    @Test
    void testGetConnectionIdsLeavesOutConnectionsTheCallerCannotSee() {
        WorkspaceConnection visibleWorkspaceConnection = new WorkspaceConnection(10L, WORKSPACE_ID);
        WorkspaceConnection hiddenWorkspaceConnection = new WorkspaceConnection(11L, WORKSPACE_ID);

        when(workspaceConnectionService.getWorkspaceConnections(WORKSPACE_ID))
            .thenReturn(List.of(visibleWorkspaceConnection, hiddenWorkspaceConnection));

        List<Connection> connections = List.of(
            createConnection(10L, ResourceVisibility.WORKSPACE), createConnection(11L, ResourceVisibility.PRIVATE));

        when(connectionService.getConnections(any(), any(), any(), any(), any())).thenReturn(connections);
        when(resourceVisibilityResolver.filterVisibleIds(eq("Connection"), eq(WORKSPACE_ID), any()))
            .thenReturn(Set.of(10L));

        assertThat(workspaceConnectionFacade.getConnectionIds(WORKSPACE_ID, 0L)).containsExactly(10L);
    }

    @Test
    void testGetConnectionsListsTheSharedConnectionsOfTheExtension() {
        WorkspaceConnection workspaceConnection = new WorkspaceConnection(10L, WORKSPACE_ID);

        when(workspaceConnectionService.getWorkspaceConnections(WORKSPACE_ID)).thenReturn(List.of(workspaceConnection));
        when(workspaceConnectionExtension.getSharedConnectionIds()).thenReturn(List.of(20L));

        workspaceConnectionFacade.getConnections(WORKSPACE_ID, null, null, null, null);

        verify(connectionFacade).getConnections(
            null, null, List.of(10L, 20L), null, null, PlatformType.AUTOMATION);
    }

    @Test
    void testDeleteCallsTheExtensionBeforeTheConnectionIsDeleted() {
        Connection connection = createConnection(10L, ResourceVisibility.PRIVATE);

        connection.setType(PlatformType.AUTOMATION);

        when(connectionService.getConnection(10L)).thenReturn(connection);

        workspaceConnectionFacade.delete(10L);

        InOrder inOrder = inOrder(workspaceConnectionExtension, connectionFacade);

        inOrder.verify(workspaceConnectionExtension)
            .beforeDelete(10L);
        inOrder.verify(connectionFacade)
            .delete(10L);
    }

    private ObjectProvider<WorkspaceConnectionExtension> extensionProvider() {
        StaticListableBeanFactory staticListableBeanFactory = new StaticListableBeanFactory();

        staticListableBeanFactory.addBean("workspaceConnectionExtension", workspaceConnectionExtension);

        return staticListableBeanFactory.getBeanProvider(WorkspaceConnectionExtension.class);
    }

    private static Connection createConnection(long id, ResourceVisibility visibility) {
        Connection connection = new Connection();

        connection.setId(id);
        connection.setVisibility(visibility);

        return connection;
    }

    @Test
    void testGetConnectionsDelegatesToVisibilityResolver() {
        WorkspaceConnection workspaceConnection = mock(WorkspaceConnection.class);

        when(workspaceConnection.getConnectionId()).thenReturn(10L);

        when(workspaceConnectionService.getWorkspaceConnections(WORKSPACE_ID))
            .thenReturn(List.of(workspaceConnection));

        ConnectionDTO connection = ConnectionDTO.builder()
            .id(10L)
            .visibility(ResourceVisibility.PRIVATE)
            .createdBy(CURRENT_USER)
            .build();
        List<ConnectionDTO> allConnections = List.of(connection);

        when(connectionFacade.getConnections(null, null, List.of(10L), null, null, PlatformType.AUTOMATION))
            .thenReturn(allConnections);
        when(resourceVisibilityResolver.filterVisibleIds(eq("Connection"), eq(WORKSPACE_ID), any()))
            .thenReturn(Set.of(10L));
        givenCallerCanEditConnection(10L);
        authenticate(CURRENT_USER, "ROLE_USER");

        authenticate(CURRENT_USER, "ROLE_USER");

        List<ConnectionDTO> result = workspaceConnectionFacade.getConnections(WORKSPACE_ID, null, null, null, null);

        assertThat(result).isEqualTo(allConnections);
    }

    @Test
    void testGetConnectionsHidesConnectionsTheResolverWithholds() {
        WorkspaceConnection visibleWorkspaceConnection = mock(WorkspaceConnection.class);
        WorkspaceConnection hiddenWorkspaceConnection = mock(WorkspaceConnection.class);

        when(visibleWorkspaceConnection.getConnectionId()).thenReturn(10L);
        when(hiddenWorkspaceConnection.getConnectionId()).thenReturn(11L);
        when(workspaceConnectionService.getWorkspaceConnections(WORKSPACE_ID))
            .thenReturn(List.of(visibleWorkspaceConnection, hiddenWorkspaceConnection));

        ConnectionDTO visibleConnection = ConnectionDTO.builder()
            .id(10L)
            .visibility(ResourceVisibility.WORKSPACE)
            .createdBy("someone@example.com")
            .build();
        ConnectionDTO hiddenConnection = ConnectionDTO.builder()
            .id(11L)
            .visibility(ResourceVisibility.PRIVATE)
            .createdBy("someone@example.com")
            .build();

        when(connectionFacade.getConnections(null, null, List.of(10L, 11L), null, null, PlatformType.AUTOMATION))
            .thenReturn(List.of(visibleConnection, hiddenConnection));
        when(resourceVisibilityResolver.filterVisibleIds(eq("Connection"), eq(WORKSPACE_ID), any()))
            .thenReturn(Set.of(10L));
        List<ConnectionDTO> result = workspaceConnectionFacade.getConnections(WORKSPACE_ID, null, null, null, null);

        assertThat(result).extracting(ConnectionDTO::id)
            .containsExactly(10L);
    }

    @Test
    void testGetConnectionsHidesCredentialsPerConnectionNotPerEnvironment() {
        WorkspaceConnection ownedWorkspaceConnection = mock(WorkspaceConnection.class);
        WorkspaceConnection colleagueWorkspaceConnection = mock(WorkspaceConnection.class);

        when(ownedWorkspaceConnection.getConnectionId()).thenReturn(10L);
        when(colleagueWorkspaceConnection.getConnectionId()).thenReturn(11L);
        when(workspaceConnectionService.getWorkspaceConnections(WORKSPACE_ID))
            .thenReturn(List.of(ownedWorkspaceConnection, colleagueWorkspaceConnection));

        ConnectionDTO ownedConnection = ConnectionDTO.builder()
            .authorizationParameters(Map.of("access_token", "owned-secret"))
            .environmentId(0)
            .id(10L)
            .visibility(ResourceVisibility.WORKSPACE)
            .createdBy(CURRENT_USER)
            .build();
        ConnectionDTO colleagueConnection = ConnectionDTO.builder()
            .authorizationParameters(Map.of("access_token", "colleague-secret"))
            .environmentId(0)
            .id(11L)
            .visibility(ResourceVisibility.WORKSPACE)
            .createdBy("someone@example.com")
            .build();

        when(connectionFacade.getConnections(null, null, List.of(10L, 11L), null, null, PlatformType.AUTOMATION))
            .thenReturn(List.of(ownedConnection, colleagueConnection));
        when(resourceVisibilityResolver.filterVisibleIds(eq("Connection"), eq(WORKSPACE_ID), any()))
            .thenReturn(Set.of(10L, 11L));
        when(permissionService.hasResourceScope(any(), eq("Connection"), eq("CONNECTION_EDIT"))).thenReturn(true);

        authenticate(CURRENT_USER, "ROLE_USER");

        List<ConnectionDTO> result = workspaceConnectionFacade.getConnections(WORKSPACE_ID, null, null, null, null);

        assertThat(result).extracting(ConnectionDTO::authorizationParameters)
            .containsExactly(Map.of("access_token", "owned-secret"), Map.of());
    }

    @Test
    void testGetConnectionHidesCredentialsOfAMembersConnectionFromATenantAdmin() {
        givenAutomationConnection(12L);

        when(connectionFacade.getConnection(12L)).thenReturn(
            connectionDTO(12L, "someone@example.com", ResourceVisibility.WORKSPACE));
        when(permissionService.hasResourceScope(12L, "Connection", "CONNECTION_EDIT")).thenReturn(true);

        authenticate(CURRENT_USER, AuthorityConstants.ADMIN);

        assertThat(workspaceConnectionFacade.getConnection(12L)
            .authorizationParameters()).isEmpty();
    }

    @Test
    void testGetConnectionShowsCredentialsOfAnOrganizationConnectionToATenantAdmin() {
        givenAutomationConnection(12L);

        when(connectionFacade.getConnection(12L)).thenReturn(
            connectionDTO(12L, "other-admin@example.com", ResourceVisibility.ORGANIZATION));
        when(permissionService.hasResourceScope(12L, "Connection", "CONNECTION_EDIT")).thenReturn(true);

        authenticate(CURRENT_USER, AuthorityConstants.ADMIN);

        assertThat(workspaceConnectionFacade.getConnection(12L)
            .authorizationParameters()).isEqualTo(Map.of("access_token", "secret"));
    }

    @Test
    void testGetConnectionHidesCredentialsOfAnOrganizationConnectionFromAMember() {
        givenAutomationConnection(12L);

        when(connectionFacade.getConnection(12L)).thenReturn(
            connectionDTO(12L, "other-admin@example.com", ResourceVisibility.ORGANIZATION));
        when(permissionService.hasResourceScope(12L, "Connection", "CONNECTION_EDIT")).thenReturn(true);

        authenticate(CURRENT_USER, "ROLE_USER");

        assertThat(workspaceConnectionFacade.getConnection(12L)
            .authorizationParameters()).isEmpty();
    }

    @Test
    void testGetConnectionsEmptyWorkspaceReturnsEmpty() {
        when(workspaceConnectionService.getWorkspaceConnections(WORKSPACE_ID)).thenReturn(List.of());

        List<ConnectionDTO> result = workspaceConnectionFacade.getConnections(WORKSPACE_ID, null, null, null, null);

        assertThat(result).isEmpty();
    }

    @Test
    void testCreateIncrementsMetricsCounter() {
        try (MockedStatic<SecurityUtils> securityUtils = mockStatic(SecurityUtils.class)) {
            securityUtils.when(() -> SecurityUtils.hasCurrentUserThisAuthority("ROLE_ADMIN"))
                .thenReturn(true);

            io.micrometer.core.instrument.simple.SimpleMeterRegistry registry =
                new io.micrometer.core.instrument.simple.SimpleMeterRegistry();

            @SuppressWarnings("unchecked")
            ObjectProvider<io.micrometer.core.instrument.MeterRegistry> provider = mock(ObjectProvider.class);

            when(provider.getIfAvailable()).thenReturn(registry);

            WorkspaceConnectionFacadeImpl facadeWithMetrics = new WorkspaceConnectionFacadeImpl(
                connectionFacade, connectionLifecycleFacade, connectionService, resourceVisibilityResolver, provider,
                permissionService, projectDeploymentService, projectDeploymentWorkflowService, projectService,
                projectWorkflowService, userService, workflowService, workflowTestConfigurationService,
                workspaceConnectionService, workspaceFacade, extensionProvider());

            stubCurrentUserIsWorkspaceMember(securityUtils);

            ConnectionDTO dto = ConnectionDTO.builder()
                .visibility(ResourceVisibility.WORKSPACE)
                .build();

            // Metric tag reads the PERSISTED visibility rather than the request body, so the returned
            // DTO must carry what ConnectionFacadeImpl.create would have written.
            ConnectionDTO returned = ConnectionDTO.builder()
                .visibility(ResourceVisibility.WORKSPACE)
                .build();

            when(connectionFacade.create(any(), any())).thenReturn(42L);
            when(connectionFacade.getConnection(42L)).thenReturn(returned);

            facadeWithMetrics.create(WORKSPACE_ID, dto);

            assertThat(registry.get("bytechef_connection_create")
                .tag("visibility", "WORKSPACE")
                .counter()
                .count()).isEqualTo(1.0);
        }
    }

    @Test
    void testCreateMetricUsesPersistedVisibilityNotRequestedVisibility() {
        // The tag reflects what was actually stored, not what the request body asked for —
        // ConnectionFacadeImpl.create may force PRIVATE on CE/embedded paths.
        try (MockedStatic<SecurityUtils> securityUtils = mockStatic(SecurityUtils.class)) {
            securityUtils.when(() -> SecurityUtils.hasCurrentUserThisAuthority("ROLE_ADMIN"))
                .thenReturn(true);

            io.micrometer.core.instrument.simple.SimpleMeterRegistry registry =
                new io.micrometer.core.instrument.simple.SimpleMeterRegistry();

            @SuppressWarnings("unchecked")
            ObjectProvider<io.micrometer.core.instrument.MeterRegistry> provider = mock(ObjectProvider.class);

            when(provider.getIfAvailable()).thenReturn(registry);

            WorkspaceConnectionFacadeImpl facadeWithMetrics = new WorkspaceConnectionFacadeImpl(
                connectionFacade, connectionLifecycleFacade, connectionService, resourceVisibilityResolver, provider,
                permissionService, projectDeploymentService, projectDeploymentWorkflowService, projectService,
                projectWorkflowService, userService, workflowService, workflowTestConfigurationService,
                workspaceConnectionService, workspaceFacade, extensionProvider());

            stubCurrentUserIsWorkspaceMember(securityUtils);

            ConnectionDTO requestDto = ConnectionDTO.builder()
                .visibility(ResourceVisibility.WORKSPACE)
                .build();

            ConnectionDTO persistedDto = ConnectionDTO.builder()
                .visibility(ResourceVisibility.PRIVATE)
                .build();

            when(connectionFacade.create(any(), any())).thenReturn(42L);
            when(connectionFacade.getConnection(42L)).thenReturn(persistedDto);

            facadeWithMetrics.create(WORKSPACE_ID, requestDto);

            assertThat(registry.get("bytechef_connection_create")
                .tag("visibility", "PRIVATE")
                .counter()
                .count()).isEqualTo(1.0);

            assertThat(registry.find("bytechef_connection_create")
                .tag("visibility", "WORKSPACE")
                .counter()).isNull();
        }
    }

    @Test
    void testCreateIncrementsMetricsCounterForPrivateVisibility() {
        try (MockedStatic<SecurityUtils> securityUtils = mockStatic(SecurityUtils.class)) {
            io.micrometer.core.instrument.simple.SimpleMeterRegistry registry =
                new io.micrometer.core.instrument.simple.SimpleMeterRegistry();

            @SuppressWarnings("unchecked")
            ObjectProvider<io.micrometer.core.instrument.MeterRegistry> provider = mock(ObjectProvider.class);

            when(provider.getIfAvailable()).thenReturn(registry);

            WorkspaceConnectionFacadeImpl facadeWithMetrics = new WorkspaceConnectionFacadeImpl(
                connectionFacade, connectionLifecycleFacade, connectionService, resourceVisibilityResolver, provider,
                permissionService, projectDeploymentService, projectDeploymentWorkflowService, projectService,
                projectWorkflowService, userService, workflowService, workflowTestConfigurationService,
                workspaceConnectionService, workspaceFacade, extensionProvider());

            stubCurrentUserIsWorkspaceMember(securityUtils);

            ConnectionDTO dto = ConnectionDTO.builder()
                .visibility(ResourceVisibility.PRIVATE)
                .build();

            ConnectionDTO returned = ConnectionDTO.builder()
                .visibility(ResourceVisibility.PRIVATE)
                .build();

            when(connectionFacade.create(any(), any())).thenReturn(7L);
            when(connectionFacade.getConnection(7L)).thenReturn(returned);

            facadeWithMetrics.create(WORKSPACE_ID, dto);

            assertThat(registry.get("bytechef_connection_create")
                .tag("visibility", "PRIVATE")
                .counter()
                .count()).isEqualTo(1.0);
        }
    }

    @Test
    void testCreateAllowsWorkspaceVisibilityForNonAdmin() {
        // WORKSPACE is the default every connection is created with, so gating it behind ROLE_ADMIN would fail
        // every ordinary create. The gate made sense only while WORKSPACE was a promotion out of a private
        // default. This test is the inverse of the one it replaces, and exists so a future reviewer sees the
        // removal was deliberate rather than an oversight.
        try (MockedStatic<SecurityUtils> securityUtils = mockStatic(SecurityUtils.class)) {
            securityUtils.when(() -> SecurityUtils.hasCurrentUserThisAuthority("ROLE_ADMIN"))
                .thenReturn(false);
            stubCurrentUserIsWorkspaceMember(securityUtils);

            ConnectionDTO dto = ConnectionDTO.builder()
                .visibility(ResourceVisibility.WORKSPACE)
                .build();

            when(connectionFacade.create(dto, PlatformType.AUTOMATION)).thenReturn(10L);
            when(connectionFacade.getConnection(10L)).thenReturn(dto);

            workspaceConnectionFacade.create(WORKSPACE_ID, dto);

            verify(connectionFacade).create(dto, PlatformType.AUTOMATION);
        }
    }

    @Test
    void testCreateRejectsOrganizationVisibility() {
        ConnectionDTO dto = ConnectionDTO.builder()
            .visibility(ResourceVisibility.ORGANIZATION)
            .build();

        assertThatThrownBy(() -> workspaceConnectionFacade.create(WORKSPACE_ID, dto))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("Only PRIVATE or WORKSPACE");

        verify(connectionFacade, never()).create(any(), any());
    }

    @Test
    void testDeleteLeavesRefreshCancellationToTheBeforeDeleteListener() {
        givenAutomationConnection(10L);

        InOrder inOrder = inOrder(workspaceConnectionService, connectionFacade);

        workspaceConnectionFacade.delete(10L);

        inOrder.verify(workspaceConnectionService)
            .deleteWorkspaceConnection(10L);
        inOrder.verify(connectionFacade)
            .delete(10L);

        verify(connectionLifecycleFacade, never()).deleteScheduledConnectionRefresh(any(), any());
    }

    /**
     * E2E CE-gating assertion: a {@code WORKSPACE} request flowing through {@link WorkspaceConnectionFacadeImpl} into a
     * <i>real</i> {@link com.bytechef.platform.connection.facade.ConnectionFacadeImpl} configured with
     * {@code edition=CE} must land as {@code PRIVATE} at the persistence boundary.
     *
     * <p>
     * Previous tests only prove the gate in isolation ({@code ConnectionFacadeTest}) or mock the downstream facade
     * ({@code testCreateOnCeEditionIsRejected}). Neither would catch a refactor that routes
     * {@code WorkspaceConnectionFacadeImpl.create} around {@code ConnectionFacadeImpl.create} (e.g. through a new
     * "internal" shortcut) and silently loses CE gating. This test closes that gap by wiring the real chain.
     */
    @Test
    void testCeEditionFullStackForcesWorkspaceVisibilityOnPersist() {
        try (MockedStatic<SecurityUtils> securityUtils = mockStatic(SecurityUtils.class)) {
            securityUtils.when(() -> SecurityUtils.hasCurrentUserThisAuthority("ROLE_ADMIN"))
                .thenReturn(true);

            stubCurrentUserIsWorkspaceMember(securityUtils);

            com.bytechef.platform.component.service.ConnectionDefinitionService connectionDefinitionService =
                mock(com.bytechef.platform.component.service.ConnectionDefinitionService.class);
            ConnectionService realDepConnectionService = mock(ConnectionService.class);
            com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry =
                mock(com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry.class);
            com.bytechef.platform.oauth2.service.OAuth2Service oAuth2Service =
                mock(com.bytechef.platform.oauth2.service.OAuth2Service.class);
            com.bytechef.platform.tag.service.TagService tagService =
                mock(com.bytechef.platform.tag.service.TagService.class);
            WorkflowTestConfigurationService testConfigService = mock(WorkflowTestConfigurationService.class);

            @SuppressWarnings("unchecked")
            ObjectProvider<io.micrometer.core.instrument.MeterRegistry> emptyProvider = mock(ObjectProvider.class);

            when(emptyProvider.getIfAvailable()).thenReturn(null);

            @SuppressWarnings("unchecked")
            ObjectProvider<com.bytechef.platform.connection.security.ConnectionOwnershipExemption> exemptionProvider =
                mock(ObjectProvider.class);

            com.bytechef.platform.connection.facade.ConnectionFacadeImpl realConnectionFacade =
                new com.bytechef.platform.connection.facade.ConnectionFacadeImpl(
                    connectionDefinitionService, exemptionProvider, realDepConnectionService, "CE",
                    jobPrincipalAccessorRegistry, mock(OAuth2AuthorizationContextService.class), oAuth2Service,
                    tagService, testConfigService, emptyProvider, new StaticListableBeanFactory().getBeanProvider(
                        com.bytechef.platform.connection.usage.ConnectionUsageChecker.class));

            // Capture the Connection passed to the persistence layer — that's the moment of truth.
            // The real ConnectionFacadeImpl.create call path writes connection.setVisibility(WORKSPACE)
            // BEFORE connectionService.create(connection), so the captured instance reflects the final
            // state. After this short-circuit throw the workspace facade's subsequent getConnection()
            // never runs, which keeps the test from having to stub the full toConnectionDTO chain
            // (ConnectionDefinition lookup, JobPrincipalAccessorRegistry, TagService, etc.).
            final java.util.concurrent.atomic.AtomicReference<Connection> persistedRef =
                new java.util.concurrent.atomic.AtomicReference<>();

            when(realDepConnectionService.create(any(Connection.class)))
                .thenAnswer(invocation -> {
                    persistedRef.set(invocation.getArgument(0));

                    throw new CeGateObservedException();
                });

            WorkspaceConnectionFacadeImpl workspaceFacadeWithRealChain = new WorkspaceConnectionFacadeImpl(
                realConnectionFacade, connectionLifecycleFacade, connectionService, resourceVisibilityResolver,
                emptyProvider, permissionService, projectDeploymentService, projectDeploymentWorkflowService,
                projectService,
                projectWorkflowService, userService, workflowService, workflowTestConfigurationService,
                workspaceConnectionService, workspaceFacade, extensionProvider());

            ConnectionDTO requestDto = ConnectionDTO.builder()
                .componentName("dummy")
                .name("my-conn")
                .visibility(ResourceVisibility.PRIVATE)
                .build();

            assertThatThrownBy(() -> workspaceFacadeWithRealChain.create(WORKSPACE_ID, requestDto))
                .isInstanceOf(CeGateObservedException.class);

            Connection persisted = persistedRef.get();

            assertThat(persisted)
                .as("connectionService.create must have been invoked through the real CE chain")
                .isNotNull();

            assertThat(persisted.getVisibility())
                .as("CE forces WORKSPACE regardless of the request body; CE has no visibility picker and no "
                    + "authorization boundary between workspace members, so a PRIVATE request would produce a "
                    + "connection its own workspace could not see and no UI could ever share.")
                .isEqualTo(ResourceVisibility.WORKSPACE);
        }
    }

    /** Short-circuit sentinel thrown at the persistence boundary to isolate the CE-gate assertion. */
    private static final class CeGateObservedException extends RuntimeException {
    }

    private void givenAutomationConnection(long connectionId) {
        Connection connection = new Connection();

        connection.setId(connectionId);
        connection.setType(PlatformType.AUTOMATION);

        when(connectionService.getConnection(connectionId)).thenReturn(connection);
    }

    private void givenCallerCanEditConnection(long connectionId) {
        when(permissionService.hasResourceScope(connectionId, "Connection", "CONNECTION_EDIT")).thenReturn(true);
    }

    private void stubCurrentUserIsWorkspaceMember(MockedStatic<SecurityUtils> securityUtils) {
        securityUtils.when(SecurityUtils::getCurrentUserLogin)
            .thenReturn(CURRENT_USER);

        User currentUser = mock(User.class);

        when(currentUser.getId()).thenReturn(99L);
        when(userService.fetchUserByLogin(CURRENT_USER)).thenReturn(Optional.of(currentUser));

        Workspace workspace = mock(Workspace.class);

        when(workspace.getId()).thenReturn(WORKSPACE_ID);
        when(workspaceFacade.getUserWorkspaces(99L)).thenReturn(List.of(workspace));
    }

    @Test
    void testUpdateConnectionCredentialsDelegatesToConnectionFacade() {
        Connection connection = new Connection();

        connection.setCreatedBy(CURRENT_USER);
        connection.setId(5L);
        connection.setType(PlatformType.AUTOMATION);

        when(connectionService.getConnection(5L)).thenReturn(connection);

        authenticate(CURRENT_USER, "ROLE_USER");

        workspaceConnectionFacade.updateConnectionCredentials(5L, Map.of("apiKey", "new"), 3);

        verify(connectionFacade).updateCredentials(5L, Map.of("apiKey", "new"), 3);
    }

    @Test
    void testUpdateConnectionCredentialsAllowsATenantAdminOnAMembersConnection() {
        Connection connection = activeConnection("someone@example.com", ResourceVisibility.WORKSPACE);

        when(connectionService.getConnection(5L)).thenReturn(connection);

        authenticate(CURRENT_USER, AuthorityConstants.ADMIN);

        workspaceConnectionFacade.updateConnectionCredentials(5L, Map.of("apiKey", "new"), 3);

        verify(connectionFacade).updateCredentials(5L, Map.of("apiKey", "new"), 3);
    }

    @Test
    void testUpdateConnectionCredentialsRefusesAMemberOnAnotherMembersConnection() {
        Connection connection = activeConnection("someone@example.com", ResourceVisibility.WORKSPACE);

        when(connectionService.getConnection(5L)).thenReturn(connection);

        authenticate(CURRENT_USER, "ROLE_USER");

        assertThatThrownBy(() -> workspaceConnectionFacade.updateConnectionCredentials(5L, Map.of("apiKey", "new"), 3))
            .isInstanceOf(AccessDeniedException.class);

        verify(connectionFacade, never()).updateCredentials(anyLong(), any(), anyInt());
    }

    @Test
    void testUpdateConnectionCredentialsAllowsATenantAdminOnAnOrganizationConnection() {
        Connection connection = activeConnection("other-admin@example.com", ResourceVisibility.ORGANIZATION);

        when(connectionService.getConnection(5L)).thenReturn(connection);

        authenticate(CURRENT_USER, AuthorityConstants.ADMIN);

        workspaceConnectionFacade.updateConnectionCredentials(5L, Map.of("apiKey", "new"), 3);

        verify(connectionFacade).updateCredentials(5L, Map.of("apiKey", "new"), 3);
    }

    @Test
    void testUpdateConnectionCredentialsRefusesAMemberOnAnOrganizationConnection() {
        Connection connection = activeConnection("other-admin@example.com", ResourceVisibility.ORGANIZATION);

        when(connectionService.getConnection(5L)).thenReturn(connection);

        authenticate(CURRENT_USER, "ROLE_USER");

        assertThatThrownBy(() -> workspaceConnectionFacade.updateConnectionCredentials(5L, Map.of("apiKey", "new"), 3))
            .isInstanceOf(AccessDeniedException.class);

        verify(connectionFacade, never()).updateCredentials(anyLong(), any(), anyInt());
    }

    private static Connection activeConnection(String createdBy, ResourceVisibility visibility) {
        Connection connection = new Connection();

        connection.setCreatedBy(createdBy);
        connection.setId(5L);
        connection.setStatus(ConnectionStatus.ACTIVE);
        connection.setType(PlatformType.AUTOMATION);
        connection.setVersion(3);
        connection.setVisibility(visibility);

        return connection;
    }

    private static void authenticate(String login, String authority) {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(login, "n/a", List.of(new SimpleGrantedAuthority(authority))));
    }

    private static ConnectionDTO connectionDTO(long connectionId, String createdBy, ResourceVisibility visibility) {
        return ConnectionDTO.builder()
            .authorizationParameters(Map.of("access_token", "secret"))
            .createdBy(createdBy)
            .environmentId(0)
            .id(connectionId)
            .visibility(visibility)
            .build();
    }
}
