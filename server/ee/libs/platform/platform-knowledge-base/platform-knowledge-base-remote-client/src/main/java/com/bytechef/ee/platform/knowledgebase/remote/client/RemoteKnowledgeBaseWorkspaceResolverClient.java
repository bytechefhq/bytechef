/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.knowledgebase.remote.client;

import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.JobPrincipalRequest;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.WorkflowIdRequest;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.WorkspaceIdResponse;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseWorkspaceResolver;
import java.util.OptionalLong;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteKnowledgeBaseWorkspaceResolverClient extends AbstractRemoteKnowledgeBaseClient
    implements KnowledgeBaseWorkspaceResolver {

    public RemoteKnowledgeBaseWorkspaceResolverClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        super(grpcChannels, objectMapper);
    }

    @Override
    public OptionalLong resolveByWorkflowId(String workflowId) {
        return toOptionalLong(
            call(
                () -> getStub().resolveWorkspaceByWorkflowId(
                    WorkflowIdRequest.newBuilder()
                        .setWorkflowId(workflowId)
                        .build())));
    }

    @Override
    public OptionalLong resolveByJobPrincipalId(long jobPrincipalId, PlatformType platformType) {
        return toOptionalLong(
            call(
                () -> getStub().resolveWorkspaceByJobPrincipalId(
                    JobPrincipalRequest.newBuilder()
                        .setJobPrincipalId(jobPrincipalId)
                        .setPlatformType(platformType.name())
                        .build())));
    }

    private static OptionalLong toOptionalLong(WorkspaceIdResponse workspaceIdResponse) {
        return workspaceIdResponse.hasWorkspaceId()
            ? OptionalLong.of(workspaceIdResponse.getWorkspaceId()) : OptionalLong.empty();
    }
}
