/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.platform.ai.usage.remote.grpc.AiUsageProtoMapper;
import com.bytechef.ee.platform.ai.usage.remote.grpc.AiUsageRemoteServiceGrpcServer;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageEvent;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.constant.PlatformType;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteAiUsageServiceClientTest {

    @Test
    void testSaveSendsTheEventToTheConfigurationApp() throws IOException {
        List<AiUsageEvent> savedAiUsageEvents = new CopyOnWriteArrayList<>();
        ObjectMapper objectMapper = JsonMapper.builder()
            .build();

        AiUsageRemoteServiceGrpcServer aiUsageRemoteServiceGrpcServer = new AiUsageRemoteServiceGrpcServer(
            savedAiUsageEvents::add, new AiUsageProtoMapper(objectMapper));

        try (InProcessGrpc inProcessGrpc = new InProcessGrpc(
            aiUsageRemoteServiceGrpcServer, List.of(), List.of())) {

            RemoteAiUsageServiceClient remoteAiUsageServiceClient = new RemoteAiUsageServiceClient(
                new FixedGrpcChannels(inProcessGrpc.channel()), objectMapper);

            AiUsageEvent aiUsageEvent = createEvent();

            remoteAiUsageServiceClient.save(aiUsageEvent);

            assertThat(savedAiUsageEvents).containsExactly(aiUsageEvent);
        }
    }

    private static AiUsageEvent createEvent() {
        AiUsageContext aiUsageContext = AiUsageContext.builder(AiUsageSource.WORKFLOW)
            .environmentId(2L)
            .jobId(5L)
            .platformType(PlatformType.AUTOMATION)
            .workflowId("workflow-1")
            .build();

        return new AiUsageEvent(
            aiUsageContext, "openAi", "gpt-5.1", null, 1_000L, 100L, null, null, 150,
            Instant.parse("2026-12-16T10:00:00Z"));
    }
}
