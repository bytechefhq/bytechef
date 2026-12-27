/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client.service;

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
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteProjectOwnershipServiceClient implements ProjectOwnershipService {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final GrpcChannels grpcChannels;

    public RemoteProjectOwnershipServiceClient(GrpcChannels grpcChannels) {
        this.grpcChannels = grpcChannels;
    }

    @Override
    public String getExcludeProjectsCondition(Set<ProjectOwner> projectOwners, String projectIdColumn) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String getSelectProjectDeploymentsCondition(
        ProjectDeploymentOwner projectDeploymentOwner, String projectDeploymentIdColumn) {

        throw new UnsupportedOperationException();
    }

    @Override
    public String getExcludeProjectDeploymentsCondition(
        Set<ProjectDeploymentOwner> projectDeploymentOwners, String projectDeploymentIdColumn) {

        throw new UnsupportedOperationException();
    }

    @Override
    public Set<Long> getOwnedProjectDeploymentIds(
        Collection<Long> projectDeploymentIds, ProjectDeploymentOwner projectDeploymentOwner) {

        if (projectDeploymentIds.isEmpty()) {
            return Set.of();
        }

        IdsResponse idsResponse = getStub().filterOwnedProjectDeploymentIds(
            FilterOwnedProjectDeploymentIdsRequest.newBuilder()
                .addAllProjectDeploymentIds(projectDeploymentIds)
                .setProjectDeploymentOwner(projectDeploymentOwner.name())
                .build());

        return Set.copyOf(idsResponse.getIdsList());
    }

    @Override
    public Set<Long> getOwnedProjectIds(Collection<Long> projectIds, Set<ProjectOwner> projectOwners) {
        if (projectIds.isEmpty()) {
            return Set.of();
        }

        IdsResponse idsResponse = getStub().filterOwnedProjectIds(
            FilterOwnedProjectIdsRequest.newBuilder()
                .addAllProjectIds(projectIds)
                .addAllProjectOwners(
                    projectOwners.stream()
                        .map(Enum::name)
                        .toList())
                .build());

        return Set.copyOf(idsResponse.getIdsList());
    }

    @Override
    public Map<Long, ProjectDeploymentOwnerReference> getProjectDeploymentOwnerReferences(
        Collection<Long> projectDeploymentIds) {

        if (projectDeploymentIds.isEmpty()) {
            return Map.of();
        }

        RemoteProjectDeploymentOwnerReferences remoteProjectDeploymentOwnerReferences =
            getStub().getProjectDeploymentOwnerReferences(
                IdsRequest.newBuilder()
                    .addAllIds(projectDeploymentIds)
                    .build());

        return remoteProjectDeploymentOwnerReferences.getOwnerReferencesMap()
            .entrySet()
            .stream()
            .collect(
                Collectors.toMap(Map.Entry::getKey, entry -> toProjectDeploymentOwnerReference(entry.getValue())));
    }

    private ProjectOwnershipRemoteServiceGrpc.ProjectOwnershipRemoteServiceBlockingStub getStub() {
        return ProjectOwnershipRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP));
    }

    private static ProjectDeploymentOwnerReference toProjectDeploymentOwnerReference(
        RemoteProjectDeploymentOwnerReference remoteProjectDeploymentOwnerReference) {

        return new ProjectDeploymentOwnerReference(
            ProjectDeploymentOwner.valueOf(remoteProjectDeploymentOwnerReference.getProjectDeploymentOwner()),
            remoteProjectDeploymentOwnerReference.hasName() ? remoteProjectDeploymentOwnerReference.getName() : null);
    }
}
