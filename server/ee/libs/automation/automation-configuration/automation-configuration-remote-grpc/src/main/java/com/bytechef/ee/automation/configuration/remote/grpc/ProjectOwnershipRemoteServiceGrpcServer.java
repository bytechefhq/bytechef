/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.grpc;

import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwnerReference;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.FilterOwnedProjectDeploymentIdsRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.FilterOwnedProjectIdsRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.IdsRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.IdsResponse;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.ProjectOwnershipRemoteServiceGrpc;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.RemoteProjectDeploymentOwnerReference;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.RemoteProjectDeploymentOwnerReferences;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ProjectOwnershipRemoteServiceGrpcServer
    extends ProjectOwnershipRemoteServiceGrpc.ProjectOwnershipRemoteServiceImplBase {

    private final ProjectOwnershipService projectOwnershipService;

    @SuppressFBWarnings("EI")
    public ProjectOwnershipRemoteServiceGrpcServer(ProjectOwnershipService projectOwnershipService) {
        this.projectOwnershipService = projectOwnershipService;
    }

    @Override
    public void filterOwnedProjectDeploymentIds(
        FilterOwnedProjectDeploymentIdsRequest request, StreamObserver<IdsResponse> responseObserver) {

        reply(
            projectOwnershipService.getOwnedProjectDeploymentIds(
                request.getProjectDeploymentIdsList(),
                ProjectDeploymentOwner.valueOf(request.getProjectDeploymentOwner())),
            responseObserver);
    }

    @Override
    public void filterOwnedProjectIds(
        FilterOwnedProjectIdsRequest request, StreamObserver<IdsResponse> responseObserver) {

        Set<ProjectOwner> projectOwners = request.getProjectOwnersList()
            .stream()
            .map(ProjectOwner::valueOf)
            .collect(Collectors.toSet());

        reply(
            projectOwnershipService.getOwnedProjectIds(request.getProjectIdsList(), projectOwners), responseObserver);
    }

    @Override
    public void getProjectDeploymentOwnerReferences(
        IdsRequest request, StreamObserver<RemoteProjectDeploymentOwnerReferences> responseObserver) {

        Map<Long, ProjectDeploymentOwnerReference> projectDeploymentOwnerReferences =
            projectOwnershipService.getProjectDeploymentOwnerReferences(request.getIdsList());

        RemoteProjectDeploymentOwnerReferences.Builder builder = RemoteProjectDeploymentOwnerReferences.newBuilder();

        projectDeploymentOwnerReferences.forEach(
            (projectDeploymentId, projectDeploymentOwnerReference) -> builder.putOwnerReferences(
                projectDeploymentId, toProto(projectDeploymentOwnerReference)));

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    private static void reply(Set<Long> ids, StreamObserver<IdsResponse> responseObserver) {
        responseObserver.onNext(
            IdsResponse.newBuilder()
                .addAllIds(ids)
                .build());
        responseObserver.onCompleted();
    }

    private static RemoteProjectDeploymentOwnerReference toProto(
        ProjectDeploymentOwnerReference projectDeploymentOwnerReference) {

        ProjectDeploymentOwner projectDeploymentOwner = projectDeploymentOwnerReference.projectDeploymentOwner();

        RemoteProjectDeploymentOwnerReference.Builder builder = RemoteProjectDeploymentOwnerReference.newBuilder()
            .setProjectDeploymentOwner(projectDeploymentOwner.name());

        String name = projectDeploymentOwnerReference.name();

        if (name != null) {
            builder.setName(name);
        }

        return builder.build();
    }
}
