/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.grpc;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.BoolResponse;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.ConnectionEnvironmentRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.ConnectionWorkflowRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.ConnectionWorkspaceRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.EmbeddedScopeEnvironmentRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.EmbeddedScopeRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.EmbeddedScopesRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.IdRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.OptionalStringResponse;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.PermissionRemoteServiceGrpc;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.ProjectScopeEnvironmentRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.ProjectScopeRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.ResourceOwnerRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.ResourceRoleRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.ResourceScopeEnvironmentRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.ResourceScopeRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.StringsResponse;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.WorkflowScopeEnvironmentRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.WorkflowScopeRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.WorkspaceEnvironmentRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.WorkspaceRoleRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.WorkspaceScopeEnvironmentRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.WorkspaceScopeRequest;
import com.bytechef.platform.configuration.domain.Environment;
import com.google.protobuf.Empty;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.io.Serializable;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class PermissionRemoteServiceGrpcServer extends PermissionRemoteServiceGrpc.PermissionRemoteServiceImplBase {

    private final PermissionService permissionService;

    @SuppressFBWarnings("EI")
    public PermissionRemoteServiceGrpcServer(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    @Override
    public void getMyWorkspaceRole(IdRequest request, StreamObserver<OptionalStringResponse> responseObserver) {
        String workspaceRole = permissionService.getMyWorkspaceRole(request.getId());

        OptionalStringResponse.Builder builder = OptionalStringResponse.newBuilder();

        if (workspaceRole != null) {
            builder.setValue(workspaceRole);
        }

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    @Override
    public void getMyWorkspaceScopes(IdRequest request, StreamObserver<StringsResponse> responseObserver) {
        respond(permissionService.getMyWorkspaceScopes(request.getId()), responseObserver);
    }

    @Override
    public void hasResourceRole(ResourceRoleRequest request, StreamObserver<BoolResponse> responseObserver) {
        respond(
            permissionService.hasResourceRole(request.getId(), request.getResourceType(), request.getMinimumRole()),
            responseObserver);
    }

    @Override
    public void hasResourceScope(ResourceScopeRequest request, StreamObserver<BoolResponse> responseObserver) {
        Serializable resourceId = toResourceId(request);

        if (resourceId == null) {
            respondMissingResourceId(responseObserver);

            return;
        }

        respond(
            permissionService.hasResourceScope(resourceId, request.getResourceType(), request.getScope()),
            responseObserver);
    }

    @Override
    public void hasWorkflowScope(WorkflowScopeRequest request, StreamObserver<BoolResponse> responseObserver) {
        respond(permissionService.hasWorkflowScope(request.getWorkflowId(), request.getScope()), responseObserver);
    }

    @Override
    public void hasWorkspaceRole(WorkspaceRoleRequest request, StreamObserver<BoolResponse> responseObserver) {
        respond(
            permissionService.hasWorkspaceRole(request.getWorkspaceId(), request.getMinimumRole()), responseObserver);
    }

    @Override
    public void hasWorkspaceScope(WorkspaceScopeRequest request, StreamObserver<BoolResponse> responseObserver) {
        respond(permissionService.hasWorkspaceScope(request.getWorkspaceId(), request.getScope()), responseObserver);
    }

    @Override
    public void hasWorkspaceScopeForProject(
        ProjectScopeRequest request, StreamObserver<BoolResponse> responseObserver) {

        respond(
            permissionService.hasWorkspaceScopeForProject(request.getProjectId(), request.getScope()),
            responseObserver);
    }

    @Override
    public void isCurrentUser(IdRequest request, StreamObserver<BoolResponse> responseObserver) {
        respond(permissionService.isCurrentUser(request.getId()), responseObserver);
    }

    @Override
    public void isResourceOwner(ResourceOwnerRequest request, StreamObserver<BoolResponse> responseObserver) {
        respond(permissionService.isResourceOwner(request.getResourceType(), request.getId()), responseObserver);
    }

    @Override
    public void isTenantAdmin(Empty request, StreamObserver<BoolResponse> responseObserver) {
        respond(permissionService.isTenantAdmin(), responseObserver);
    }

    @Override
    public void canUseConnectionInWorkflow(
        ConnectionWorkflowRequest request, StreamObserver<BoolResponse> responseObserver) {

        respond(
            permissionService.canUseConnectionInWorkflow(
                request.getConnectionId(), request.getWorkflowId(), toEnvironment(request.getEnvironment())),
            responseObserver);
    }

    @Override
    public void canUseConnectionInWorkspace(
        ConnectionWorkspaceRequest request, StreamObserver<BoolResponse> responseObserver) {

        respond(
            permissionService.canUseConnectionInWorkspace(
                request.getConnectionId(), request.getWorkspaceId(), toEnvironment(request.getEnvironment())),
            responseObserver);
    }

    @Override
    public void canUseEmbeddedConnection(
        ConnectionEnvironmentRequest request, StreamObserver<BoolResponse> responseObserver) {

        respond(
            permissionService.canUseEmbeddedConnection(
                request.getConnectionId(), toEnvironment(request.getEnvironment())),
            responseObserver);
    }

    @Override
    public void getMyEmbeddedScopes(EmbeddedScopesRequest request, StreamObserver<StringsResponse> responseObserver) {
        Environment environment = request.hasEnvironment() ? toEnvironment(request.getEnvironment()) : null;

        respond(permissionService.getMyEmbeddedScopes(environment), responseObserver);
    }

    @Override
    public void getMyWorkspaceScopesInEnvironment(
        WorkspaceEnvironmentRequest request, StreamObserver<StringsResponse> responseObserver) {

        respond(
            permissionService.getMyWorkspaceScopes(
                request.getWorkspaceId(), toEnvironment(request.getEnvironment())),
            responseObserver);
    }

    @Override
    public void hasEmbeddedScope(
        EmbeddedScopeRequest request, StreamObserver<BoolResponse> responseObserver) {

        respond(
            permissionService.hasEmbeddedScope(request.getScope()),
            responseObserver);
    }

    @Override
    public void hasEmbeddedScopeInEnvironment(
        EmbeddedScopeEnvironmentRequest request, StreamObserver<BoolResponse> responseObserver) {

        respond(
            permissionService.hasEmbeddedScope(request.getScope(), toEnvironment(request.getEnvironment())),
            responseObserver);
    }

    @Override
    public void hasEmbeddedScopeInEveryEnvironment(
        EmbeddedScopeRequest request, StreamObserver<BoolResponse> responseObserver) {

        respond(
            permissionService.hasEmbeddedScopeInEveryEnvironment(request.getScope()),
            responseObserver);
    }

    @Override
    public void hasResourceScopeInEnvironment(
        ResourceScopeEnvironmentRequest request, StreamObserver<BoolResponse> responseObserver) {

        ResourceScopeRequest resourceScopeRequest = request.getResourceScope();

        Serializable resourceId = toResourceId(resourceScopeRequest);

        if (resourceId == null) {
            respondMissingResourceId(responseObserver);

            return;
        }

        respond(
            permissionService.hasResourceScopeInEnvironment(
                resourceId, resourceScopeRequest.getResourceType(), resourceScopeRequest.getScope(),
                toEnvironment(request.getEnvironment())),
            responseObserver);
    }

    @Override
    public void hasWorkflowScopeIfProjectWorkflow(
        WorkflowScopeEnvironmentRequest request, StreamObserver<BoolResponse> responseObserver) {

        respond(
            permissionService.hasWorkflowScopeIfProjectWorkflow(
                request.getWorkflowId(), request.getScope(), toEnvironment(request.getEnvironment())),
            responseObserver);
    }

    @Override
    public void hasWorkflowScopeInEnvironment(
        WorkflowScopeEnvironmentRequest request, StreamObserver<BoolResponse> responseObserver) {

        respond(
            permissionService.hasWorkflowScope(
                request.getWorkflowId(), request.getScope(), toEnvironment(request.getEnvironment())),
            responseObserver);
    }

    @Override
    public void hasWorkspaceScopeForProjectInEnvironment(
        ProjectScopeEnvironmentRequest request, StreamObserver<BoolResponse> responseObserver) {

        respond(
            permissionService.hasWorkspaceScopeForProject(
                request.getProjectId(), request.getScope(), toEnvironment(request.getEnvironment())),
            responseObserver);
    }

    @Override
    public void hasWorkspaceScopeInEnvironment(
        WorkspaceScopeEnvironmentRequest request, StreamObserver<BoolResponse> responseObserver) {

        respond(
            permissionService.hasWorkspaceScope(
                request.getWorkspaceId(), request.getScope(), toEnvironment(request.getEnvironment())),
            responseObserver);
    }

    @Override
    public void hasWorkspaceScopeInEveryEnvironment(
        WorkspaceScopeRequest request, StreamObserver<BoolResponse> responseObserver) {

        respond(
            permissionService.hasWorkspaceScopeInEveryEnvironment(request.getWorkspaceId(), request.getScope()),
            responseObserver);
    }

    @Override
    public void isEmbeddedMember(Empty request, StreamObserver<BoolResponse> responseObserver) {
        respond(permissionService.isEmbeddedMember(), responseObserver);
    }

    private static void respond(boolean value, StreamObserver<BoolResponse> responseObserver) {
        responseObserver.onNext(
            BoolResponse.newBuilder()
                .setValue(value)
                .build());
        responseObserver.onCompleted();
    }

    private static void respond(Set<String> values, StreamObserver<StringsResponse> responseObserver) {
        responseObserver.onNext(
            StringsResponse.newBuilder()
                .addAllValues(values)
                .build());
        responseObserver.onCompleted();
    }

    private static void respondMissingResourceId(StreamObserver<BoolResponse> responseObserver) {
        responseObserver.onError(
            Status.INVALID_ARGUMENT
                .withDescription("A resource scope check needs a resource id")
                .asRuntimeException());
    }

    private static Environment toEnvironment(String environment) {
        try {
            return Environment.valueOf(environment);
        } catch (IllegalArgumentException illegalArgumentException) {
            throw Status.INVALID_ARGUMENT
                .withDescription("Unknown environment: " + environment)
                .withCause(illegalArgumentException)
                .asRuntimeException();
        }
    }

    private static @Nullable Serializable toResourceId(ResourceScopeRequest resourceScopeRequest) {
        return switch (resourceScopeRequest.getResourceIdCase()) {
            case NUMERIC_ID -> resourceScopeRequest.getNumericId();
            case STRING_ID -> resourceScopeRequest.getStringId();
            case RESOURCEID_NOT_SET -> null;
        };
    }
}
