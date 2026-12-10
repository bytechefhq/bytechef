/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.remote.grpc;

import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProjectWorkflow;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowReferenceFacade;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.ConnectedUserWorkflowReferenceFacadeRemoteServiceGrpc;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.IdRequest;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.RemoteConnectedUserProjectWorkflow;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.RemoteConnectedUserProjectWorkflows;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ConnectedUserWorkflowReferenceFacadeRemoteServiceGrpcServer
    extends
    ConnectedUserWorkflowReferenceFacadeRemoteServiceGrpc.ConnectedUserWorkflowReferenceFacadeRemoteServiceImplBase {

    private final ConnectedUserWorkflowReferenceFacade connectedUserWorkflowReferenceFacade;

    @SuppressFBWarnings("EI")
    public ConnectedUserWorkflowReferenceFacadeRemoteServiceGrpcServer(
        ConnectedUserWorkflowReferenceFacade connectedUserWorkflowReferenceFacade) {

        this.connectedUserWorkflowReferenceFacade = connectedUserWorkflowReferenceFacade;
    }

    @Override
    public void getConnectedUserWorkflows(
        IdRequest request, StreamObserver<RemoteConnectedUserProjectWorkflows> responseObserver) {

        List<ConnectedUserProjectWorkflow> connectedUserProjectWorkflows =
            connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(request.getId());

        RemoteConnectedUserProjectWorkflows.Builder builder = RemoteConnectedUserProjectWorkflows.newBuilder();

        for (ConnectedUserProjectWorkflow connectedUserProjectWorkflow : connectedUserProjectWorkflows) {
            builder.addConnectedUserProjectWorkflows(toProto(connectedUserProjectWorkflow));
        }

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    private static RemoteConnectedUserProjectWorkflow toProto(
        ConnectedUserProjectWorkflow connectedUserProjectWorkflow) {

        RemoteConnectedUserProjectWorkflow.Builder builder = RemoteConnectedUserProjectWorkflow.newBuilder()
            .setDangling(connectedUserProjectWorkflow.isDangling())
            .setEnabled(connectedUserProjectWorkflow.isEnabled())
            .setVersion(connectedUserProjectWorkflow.getVersion());

        if (connectedUserProjectWorkflow.getId() != null) {
            builder.setId(connectedUserProjectWorkflow.getId());
        }

        if (connectedUserProjectWorkflow.getConnectedUserProjectId() != null) {
            builder.setConnectedUserProjectId(connectedUserProjectWorkflow.getConnectedUserProjectId());
        }

        if (connectedUserProjectWorkflow.getProjectWorkflowId() != null) {
            builder.setProjectWorkflowId(connectedUserProjectWorkflow.getProjectWorkflowId());
        }

        if (connectedUserProjectWorkflow.getWorkflowVersion() != null) {
            builder.setWorkflowVersion(connectedUserProjectWorkflow.getWorkflowVersion());
        }

        if (connectedUserProjectWorkflow.getAutomationUuid() != null) {
            builder.setAutomationUuid(connectedUserProjectWorkflow.getAutomationUuid());
        }

        if (connectedUserProjectWorkflow.getCopiedFromWorkflowUuid() != null) {
            builder.setCopiedFromWorkflowUuid(connectedUserProjectWorkflow.getCopiedFromWorkflowUuid());
        }

        if (connectedUserProjectWorkflow.getProjectDeploymentId() != null) {
            builder.setProjectDeploymentId(connectedUserProjectWorkflow.getProjectDeploymentId());
        }

        if (connectedUserProjectWorkflow.getDanglingReason() != null) {
            builder.setDanglingReason(connectedUserProjectWorkflow.getDanglingReason());
        }

        if (connectedUserProjectWorkflow.getProvisionedBy() != null) {
            builder.setProvisionedBy(connectedUserProjectWorkflow.getProvisionedBy());
        }

        return builder.build();
    }
}
