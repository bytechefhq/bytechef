/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.remote.client.facade;

import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProjectWorkflow;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowCopyDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowReferenceDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowReferenceValuesDTO;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowReferenceFacade;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.ConnectedUserWorkflowReferenceFacadeRemoteServiceGrpc;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.ConnectedUserWorkflowReferenceFacadeRemoteServiceGrpc.ConnectedUserWorkflowReferenceFacadeRemoteServiceBlockingStub;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.IdRequest;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.RemoteConnectedUserProjectWorkflow;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.RemoteConnectedUserProjectWorkflows;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteConnectedUserWorkflowReferenceFacadeClient implements ConnectedUserWorkflowReferenceFacade {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final GrpcChannels grpcChannels;

    public RemoteConnectedUserWorkflowReferenceFacadeClient(GrpcChannels grpcChannels) {
        this.grpcChannels = grpcChannels;
    }

    @Override
    public void deleteReference(String externalUserId, String automationUuid, Environment environment) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ConnectedUserProjectWorkflow enableReference(
        String externalUserId, String automationUuid, boolean enable, Environment environment) {

        throw new UnsupportedOperationException();
    }

    @Override
    public List<ConnectedUserProjectWorkflow> getConnectedUserWorkflows(long connectedUserId) {
        RemoteConnectedUserProjectWorkflows remoteConnectedUserProjectWorkflows = getStub().getConnectedUserWorkflows(
            IdRequest.newBuilder()
                .setId(connectedUserId)
                .build());

        return remoteConnectedUserProjectWorkflows.getConnectedUserProjectWorkflowsList()
            .stream()
            .map(RemoteConnectedUserWorkflowReferenceFacadeClient::toConnectedUserProjectWorkflow)
            .toList();
    }

    @Override
    public ConnectedUserProjectWorkflow getOrCreateReference(
        String externalUserId, String automationUuid, Environment environment) {

        throw new UnsupportedOperationException();
    }

    @Override
    public ConnectedUserProjectWorkflow getOrCreateReference(
        String externalUserId, String automationUuid, Environment environment,
        Map<String, Long> requestedConnectionIds) {

        throw new UnsupportedOperationException();
    }

    @Override
    public ConnectedUserProjectWorkflow getOrCreateReference(
        String externalUserId, String automationUuid, Environment environment,
        Map<String, Long> requestedConnectionIds, @Nullable Map<String, ?> inputs) {

        throw new UnsupportedOperationException();
    }

    @Override
    public ConnectedUserProjectWorkflow getOrCreateReference(
        String externalUserId, String automationUuid, Environment environment,
        Map<String, Long> requestedConnectionIds, @Nullable Map<String, ?> inputs, @Nullable String provisionedBy) {

        throw new UnsupportedOperationException();
    }

    @Override
    public ConnectedUserWorkflowReferenceValuesDTO getReferenceValues(long referenceId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ConnectedUserWorkflowCopyDTO> getCopies(Set<String> automationUuids, Environment environment) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ConnectedUserWorkflowReferenceDTO> getReferences(Set<String> automationUuids) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ConnectedUserWorkflowReferenceDTO> getReferences(
        Set<String> automationUuids, Environment environment) {

        throw new UnsupportedOperationException();
    }

    @Override
    public void updateReferenceInputs(
        String externalUserId, String automationUuid, Map<String, ?> inputs, Environment environment) {

        throw new UnsupportedOperationException();
    }

    private ConnectedUserWorkflowReferenceFacadeRemoteServiceBlockingStub getStub() {
        return ConnectedUserWorkflowReferenceFacadeRemoteServiceGrpc.newBlockingStub(
            grpcChannels.getChannel(CONFIGURATION_APP));
    }

    private static ConnectedUserProjectWorkflow toConnectedUserProjectWorkflow(
        RemoteConnectedUserProjectWorkflow remoteConnectedUserProjectWorkflow) {

        ConnectedUserProjectWorkflow connectedUserProjectWorkflow = new ConnectedUserProjectWorkflow();

        connectedUserProjectWorkflow.setDangling(remoteConnectedUserProjectWorkflow.getDangling());
        connectedUserProjectWorkflow.setEnabled(remoteConnectedUserProjectWorkflow.getEnabled());
        connectedUserProjectWorkflow.setVersion(remoteConnectedUserProjectWorkflow.getVersion());

        if (remoteConnectedUserProjectWorkflow.hasId()) {
            connectedUserProjectWorkflow.setId(
                remoteConnectedUserProjectWorkflow.getId());
        }

        if (remoteConnectedUserProjectWorkflow.hasConnectedUserProjectId()) {
            connectedUserProjectWorkflow.setConnectedUserProjectId(
                remoteConnectedUserProjectWorkflow.getConnectedUserProjectId());
        }

        if (remoteConnectedUserProjectWorkflow.hasProjectWorkflowId()) {
            connectedUserProjectWorkflow.setProjectWorkflowId(
                remoteConnectedUserProjectWorkflow.getProjectWorkflowId());
        }

        if (remoteConnectedUserProjectWorkflow.hasWorkflowVersion()) {
            connectedUserProjectWorkflow.setWorkflowVersion(
                remoteConnectedUserProjectWorkflow.getWorkflowVersion());
        }

        if (remoteConnectedUserProjectWorkflow.hasAutomationUuid()) {
            connectedUserProjectWorkflow.setAutomationUuid(
                remoteConnectedUserProjectWorkflow.getAutomationUuid());
        }

        if (remoteConnectedUserProjectWorkflow.hasCopiedFromWorkflowUuid()) {
            connectedUserProjectWorkflow.setCopiedFromWorkflowUuid(
                remoteConnectedUserProjectWorkflow.getCopiedFromWorkflowUuid());
        }

        if (remoteConnectedUserProjectWorkflow.hasProjectDeploymentId()) {
            connectedUserProjectWorkflow.setProjectDeploymentId(
                remoteConnectedUserProjectWorkflow.getProjectDeploymentId());
        }

        if (remoteConnectedUserProjectWorkflow.hasDanglingReason()) {
            connectedUserProjectWorkflow.setDanglingReason(
                remoteConnectedUserProjectWorkflow.getDanglingReason());
        }

        if (remoteConnectedUserProjectWorkflow.hasProvisionedBy()) {
            connectedUserProjectWorkflow.setProvisionedBy(
                remoteConnectedUserProjectWorkflow.getProvisionedBy());
        }

        return connectedUserProjectWorkflow;
    }
}
