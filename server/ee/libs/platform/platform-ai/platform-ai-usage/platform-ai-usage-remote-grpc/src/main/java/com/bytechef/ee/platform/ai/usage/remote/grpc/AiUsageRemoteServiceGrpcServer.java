/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.remote.grpc;

import com.bytechef.ee.platform.ai.usage.remote.grpc.proto.AiUsageRemoteServiceGrpc;
import com.bytechef.ee.platform.ai.usage.remote.grpc.proto.SaveAiUsageRequest;
import com.bytechef.ee.platform.ai.usage.service.AiUsageService;
import com.google.protobuf.Empty;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AiUsageRemoteServiceGrpcServer extends AiUsageRemoteServiceGrpc.AiUsageRemoteServiceImplBase {

    private final AiUsageProtoMapper aiUsageProtoMapper;
    private final AiUsageService aiUsageService;

    @SuppressFBWarnings("EI")
    public AiUsageRemoteServiceGrpcServer(AiUsageService aiUsageService, AiUsageProtoMapper aiUsageProtoMapper) {
        this.aiUsageProtoMapper = aiUsageProtoMapper;
        this.aiUsageService = aiUsageService;
    }

    @Override
    public void save(SaveAiUsageRequest request, StreamObserver<Empty> responseObserver) {
        aiUsageService.save(aiUsageProtoMapper.toAiUsageEvent(request.getAiUsageEvent()));

        responseObserver.onNext(Empty.getDefaultInstance());
        responseObserver.onCompleted();
    }
}
