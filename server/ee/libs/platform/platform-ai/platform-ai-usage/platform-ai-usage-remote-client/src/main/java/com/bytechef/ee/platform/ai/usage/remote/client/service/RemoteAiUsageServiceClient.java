/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.remote.client.service;

import com.bytechef.ee.platform.ai.usage.remote.grpc.AiUsageProtoMapper;
import com.bytechef.ee.platform.ai.usage.remote.grpc.proto.AiUsageRemoteServiceGrpc;
import com.bytechef.ee.platform.ai.usage.remote.grpc.proto.AiUsageRemoteServiceGrpc.AiUsageRemoteServiceBlockingStub;
import com.bytechef.ee.platform.ai.usage.remote.grpc.proto.SaveAiUsageRequest;
import com.bytechef.ee.platform.ai.usage.service.AiUsageService;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.ai.usage.AiUsageEvent;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteAiUsageServiceClient implements AiUsageService {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final AiUsageProtoMapper aiUsageProtoMapper;
    private final GrpcChannels grpcChannels;

    public RemoteAiUsageServiceClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.aiUsageProtoMapper = new AiUsageProtoMapper(objectMapper);
        this.grpcChannels = grpcChannels;
    }

    @Override
    public void save(AiUsageEvent aiUsageEvent) {
        AiUsageRemoteServiceBlockingStub stub = AiUsageRemoteServiceGrpc.newBlockingStub(
            grpcChannels.getChannel(CONFIGURATION_APP));

        SaveAiUsageRequest saveAiUsageRequest = SaveAiUsageRequest.newBuilder()
            .setAiUsageEvent(aiUsageProtoMapper.toBytes(aiUsageEvent))
            .build();

        stub.save(saveAiUsageRequest);
    }
}
