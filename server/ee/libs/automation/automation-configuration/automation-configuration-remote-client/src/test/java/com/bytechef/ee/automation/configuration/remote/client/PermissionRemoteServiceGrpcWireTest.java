/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.configuration.remote.client.service.RemotePermissionServiceClient;
import com.bytechef.ee.automation.configuration.remote.grpc.PermissionRemoteServiceGrpcServer;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.PermissionRemoteServiceGrpc;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.WorkspaceScopeEnvironmentRequest;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.ee.remote.grpc.interceptor.UserContextClientInterceptor;
import com.bytechef.ee.remote.grpc.interceptor.UserContextServerInterceptor;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.authentication.NonPlatformUserAuthentication;
import io.grpc.StatusRuntimeException;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class PermissionRemoteServiceGrpcWireTest {

    private final PermissionService permissionService = mock(PermissionService.class);

    private InProcessGrpc inProcessGrpc;
    private RemotePermissionServiceClient remotePermissionServiceClient;

    @BeforeEach
    void beforeEach() throws Exception {
        inProcessGrpc = new InProcessGrpc(
            new PermissionRemoteServiceGrpcServer(permissionService), List.of(new UserContextServerInterceptor()),
            List.of(new UserContextClientInterceptor()));

        remotePermissionServiceClient = new RemotePermissionServiceClient(
            new FixedGrpcChannels(inProcessGrpc.channel()));
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();

        SecurityContextHolder.clearContext();
    }

    @Test
    void testServerFailurePropagatesInsteadOfDenying() {
        when(permissionService.hasWorkspaceScope(3L, "PROJECT_VIEW")).thenThrow(new IllegalStateException("down"));

        assertThatThrownBy(() -> remotePermissionServiceClient.hasWorkspaceScope(3L, "PROJECT_VIEW"))
            .isInstanceOf(StatusRuntimeException.class);

        verify(permissionService).hasWorkspaceScope(3L, "PROJECT_VIEW");
    }

    @Test
    void testEvictionsStayLocal() {
        remotePermissionServiceClient.evictWorkspaceScopeCache(1L, 2L);
        remotePermissionServiceClient.evictAllWorkspaceScopeCache();
        remotePermissionServiceClient.evictEmbeddedScopeCache(1L);
        remotePermissionServiceClient.evictAllEmbeddedScopeCache();

        verifyNoInteractions(permissionService);
    }

    @Test
    void testEnvironmentChecksCarryTheEnvironment() {
        when(permissionService.hasWorkspaceScope(3L, "PROJECT_VIEW", Environment.STAGING)).thenReturn(true);
        when(permissionService.hasWorkspaceScopeForProject(4L, "PROJECT_VIEW", Environment.STAGING)).thenReturn(true);
        when(permissionService.hasResourceScopeInEnvironment(5L, "McpServer", "MCP_VIEW", Environment.STAGING))
            .thenReturn(true);
        when(permissionService.hasWorkflowScope("workflow", "WORKFLOW_VIEW", Environment.STAGING)).thenReturn(true);
        when(permissionService.hasWorkflowScopeIfProjectWorkflow("workflow", "WORKFLOW_VIEW", Environment.STAGING))
            .thenReturn(true);

        assertThat(remotePermissionServiceClient.hasWorkspaceScope(3L, "PROJECT_VIEW", Environment.STAGING)).isTrue();
        assertThat(remotePermissionServiceClient.hasWorkspaceScope(3L, "PROJECT_VIEW", Environment.PRODUCTION))
            .isFalse();
        assertThat(
            remotePermissionServiceClient.hasWorkspaceScopeForProject(4L, "PROJECT_VIEW", Environment.STAGING))
                .isTrue();
        assertThat(
            remotePermissionServiceClient.hasWorkspaceScopeForProject(4L, "PROJECT_VIEW", Environment.PRODUCTION))
                .isFalse();
        assertThat(
            remotePermissionServiceClient.hasResourceScopeInEnvironment(
                5L, "McpServer", "MCP_VIEW", Environment.STAGING))
                    .isTrue();
        assertThat(
            remotePermissionServiceClient.hasResourceScopeInEnvironment(
                5L, "McpServer", "MCP_VIEW", Environment.PRODUCTION))
                    .isFalse();
        assertThat(remotePermissionServiceClient.hasWorkflowScope("workflow", "WORKFLOW_VIEW", Environment.STAGING))
            .isTrue();
        assertThat(
            remotePermissionServiceClient.hasWorkflowScope("workflow", "WORKFLOW_VIEW", Environment.PRODUCTION))
                .isFalse();
        assertThat(
            remotePermissionServiceClient.hasWorkflowScopeIfProjectWorkflow(
                "workflow", "WORKFLOW_VIEW", Environment.STAGING))
                    .isTrue();
        assertThat(
            remotePermissionServiceClient.hasWorkflowScopeIfProjectWorkflow(
                "workflow", "WORKFLOW_VIEW", Environment.PRODUCTION))
                    .isFalse();
    }

    @Test
    void testConnectionChecksCarryEveryArgument() {
        when(permissionService.canUseConnectionInWorkflow(1L, "workflow", Environment.STAGING)).thenReturn(true);
        when(permissionService.canUseConnectionInWorkspace(1L, 2L, Environment.STAGING)).thenReturn(true);
        when(permissionService.canUseEmbeddedConnection(1L, Environment.STAGING)).thenReturn(true);

        assertThat(remotePermissionServiceClient.canUseConnectionInWorkflow(1L, "workflow", Environment.STAGING))
            .isTrue();
        assertThat(remotePermissionServiceClient.canUseConnectionInWorkflow(1L, "workflow", Environment.PRODUCTION))
            .isFalse();
        assertThat(remotePermissionServiceClient.canUseConnectionInWorkspace(1L, 2L, Environment.STAGING)).isTrue();
        assertThat(remotePermissionServiceClient.canUseConnectionInWorkspace(2L, 1L, Environment.STAGING)).isFalse();
        assertThat(remotePermissionServiceClient.canUseEmbeddedConnection(1L, Environment.STAGING)).isTrue();
        assertThat(remotePermissionServiceClient.canUseEmbeddedConnection(1L, Environment.PRODUCTION)).isFalse();
    }

    @Test
    void testEmbeddedChecksReachTheMatchingMethod() {
        when(permissionService.hasEmbeddedScope("CONNECTION_VIEW")).thenReturn(true);
        when(permissionService.hasEmbeddedScope("CONNECTION_VIEW", Environment.STAGING)).thenReturn(true);
        when(permissionService.isEmbeddedMember()).thenReturn(true);
        when(permissionService.getMyEmbeddedScopes(null)).thenReturn(Set.of("CONNECTION_VIEW"));
        when(permissionService.getMyEmbeddedScopes(Environment.STAGING)).thenReturn(Set.of("CONNECTION_EDIT"));
        when(permissionService.getMyWorkspaceScopes(3L, Environment.STAGING)).thenReturn(Set.of("PROJECT_VIEW"));

        assertThat(remotePermissionServiceClient.hasEmbeddedScope("CONNECTION_VIEW")).isTrue();
        assertThat(remotePermissionServiceClient.hasEmbeddedScope("CONNECTION_VIEW", Environment.STAGING)).isTrue();
        assertThat(remotePermissionServiceClient.hasEmbeddedScope("CONNECTION_VIEW", Environment.PRODUCTION))
            .isFalse();
        assertThat(remotePermissionServiceClient.hasEmbeddedScopeInEveryEnvironment("CONNECTION_VIEW")).isFalse();
        assertThat(remotePermissionServiceClient.isEmbeddedMember()).isTrue();
        assertThat(remotePermissionServiceClient.getMyEmbeddedScopes(null)).containsExactly("CONNECTION_VIEW");
        assertThat(remotePermissionServiceClient.getMyEmbeddedScopes(Environment.STAGING))
            .containsExactly("CONNECTION_EDIT");
        assertThat(remotePermissionServiceClient.getMyWorkspaceScopes(3L, Environment.STAGING))
            .containsExactly("PROJECT_VIEW");
    }

    @Test
    void testUnknownEnvironmentIsRejected() {
        PermissionRemoteServiceGrpc.PermissionRemoteServiceBlockingStub stub =
            PermissionRemoteServiceGrpc.newBlockingStub(inProcessGrpc.channel());

        assertThatThrownBy(
            () -> stub.hasWorkspaceScopeInEnvironment(
                WorkspaceScopeEnvironmentRequest.newBuilder()
                    .setWorkspaceId(3L)
                    .setScope("PROJECT_VIEW")
                    .build()))
                        .isInstanceOf(StatusRuntimeException.class);

        verifyNoInteractions(permissionService);
    }

    @Test
    void testSkippedChecksAreNotGrantedToAConnectedUser() throws Throwable {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(new TestNonPlatformUserAuthenticationToken());

        Boolean granted = AutomationAuthorizationContext.callSkippingChecks(
            () -> remotePermissionServiceClient.isAuthorizationSkipped() ||
                remotePermissionServiceClient.hasWorkspaceScope(3L, "PROJECT_VIEW", Environment.STAGING));

        assertThat(granted).isFalse();

        verify(permissionService).hasWorkspaceScope(3L, "PROJECT_VIEW", Environment.STAGING);
    }

    @Test
    void testRoleAndOwnerChecksIgnoreTheSkipFlag() throws Throwable {
        Boolean granted = AutomationAuthorizationContext.callSkippingChecks(
            () -> remotePermissionServiceClient.isCurrentUser(1L) ||
                remotePermissionServiceClient.hasWorkspaceRole(3L, "ADMIN") ||
                remotePermissionServiceClient.isResourceOwner("McpServer", 5L) ||
                remotePermissionServiceClient.hasResourceRole(5L, "McpServer", "ADMIN") ||
                remotePermissionServiceClient.hasWorkspaceScopeInEveryEnvironment(3L, "PROJECT_VIEW"));

        assertThat(granted).isFalse();
    }

    private static class TestNonPlatformUserAuthenticationToken extends AbstractAuthenticationToken
        implements NonPlatformUserAuthentication {

        private TestNonPlatformUserAuthenticationToken() {
            super(List.of());

            setAuthenticated(true);
        }

        @Override
        public Object getCredentials() {
            return "";
        }

        @Override
        public Object getPrincipal() {
            return "external-user";
        }
    }
}
