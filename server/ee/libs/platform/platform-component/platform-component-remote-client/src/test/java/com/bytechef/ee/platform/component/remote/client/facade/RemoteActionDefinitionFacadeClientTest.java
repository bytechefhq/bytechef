/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.remote.client.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.component.remote.grpc.ActionDefinitionFacadeRemoteServiceGrpcServer;
import com.bytechef.ee.platform.component.remote.grpc.ComponentProtoMapper;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.cloud.client.discovery.simple.InstanceProperties;
import org.springframework.cloud.client.discovery.simple.SimpleDiscoveryClient;
import org.springframework.cloud.client.discovery.simple.SimpleDiscoveryProperties;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class RemoteActionDefinitionFacadeClientTest {

    private final ActionDefinitionFacade actionDefinitionFacade = mock(ActionDefinitionFacade.class);
    private final List<Optional<AiUsageContext>> aiUsageContexts = new CopyOnWriteArrayList<>();
    private final List<Optional<String>> idempotencyKeys = new CopyOnWriteArrayList<>();

    private InProcessGrpc inProcessGrpc;
    private RemoteActionDefinitionFacadeClient remoteActionDefinitionFacadeClient;

    @BeforeEach
    void beforeEach() throws IOException {
        JsonMapper jsonMapper = new JsonMapper();

        inProcessGrpc = new InProcessGrpc(
            new ActionDefinitionFacadeRemoteServiceGrpcServer(
                actionDefinitionFacade, new ComponentProtoMapper(jsonMapper)),
            List.of(), List.of());

        remoteActionDefinitionFacadeClient = new RemoteActionDefinitionFacadeClient(
            new ApplicationProperties(), new FixedGrpcChannels(inProcessGrpc.channel()), createDiscoveryClient(),
            jsonMapper);

        when(
            actionDefinitionFacade.executePerform(
                eq("openAi"), eq(1), eq("ask"), isNull(), isNull(), isNull(), isNull(), isNull(), any(), any(), any(),
                eq(2L), isNull(), anyBoolean(), any(), any(), any(), eq(false), any()))
                    .thenAnswer(invocation -> {
                        aiUsageContexts.add(Optional.ofNullable(AiUsageContextHolder.fetchCurrent()));
                        idempotencyKeys.add(Optional.ofNullable(invocation.getArgument(18)));

                        return "ok";
                    });
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testExecutePerformRunsInTheAiUsageContextOfTheCaller() throws Exception {
        AiUsageContext aiUsageContext = AiUsageContext.builder(AiUsageSource.OTHER)
            .connectedUserId(8L)
            .jobPrincipalId(4L)
            .platformType(PlatformType.EMBEDDED)
            .build();

        AiUsageContextHolder.runWith(aiUsageContext, this::executePerform);

        assertThat(aiUsageContexts).containsExactly(Optional.of(aiUsageContext));

        ExecutorService serverExecutorService = inProcessGrpc.serverExecutorService();

        assertThat(serverExecutorService.submit(AiUsageContextHolder::fetchCurrent)
            .get()).isNull();
    }

    @Test
    void testExecutePerformWithoutAnAiUsageContext() {
        executePerform();

        assertThat(aiUsageContexts).containsExactly(Optional.empty());
    }

    @Test
    void testExecutePerformCarriesTheIdempotencyKey() {
        remoteActionDefinitionFacadeClient.executePerform(
            "openAi", 1, "ask", null, null, null, null, null, Map.of(), Map.of(), Map.of(), 2L, null, false, null, null,
            null, false, "step-key");

        assertThat(idempotencyKeys).containsExactly(Optional.of("step-key"));
    }

    @Test
    void testExecutePerformWithoutAnIdempotencyKey() {
        executePerform();

        assertThat(idempotencyKeys).containsExactly(Optional.empty());
    }

    private static SimpleDiscoveryClient createDiscoveryClient() {
        InstanceProperties instanceProperties = new InstanceProperties();

        instanceProperties.setHost("worker-1");
        instanceProperties.setInstanceId("worker-1");
        instanceProperties.setMetadata(Map.of("components", "[{\"name\":\"openAi\"}]", "grpc-port", "9090"));
        instanceProperties.setPort(8080);
        instanceProperties.setServiceId("worker-app");

        SimpleDiscoveryProperties simpleDiscoveryProperties = new SimpleDiscoveryProperties();

        simpleDiscoveryProperties.setInstances(Map.of("worker-app", List.of(instanceProperties)));

        return new SimpleDiscoveryClient(simpleDiscoveryProperties);
    }

    private void executePerform() {
        remoteActionDefinitionFacadeClient.executePerform(
            "openAi", 1, "ask", null, null, null, null, null, Map.of(), Map.of(), Map.of(), 2L, null, false, null, null,
            null);
    }
}
