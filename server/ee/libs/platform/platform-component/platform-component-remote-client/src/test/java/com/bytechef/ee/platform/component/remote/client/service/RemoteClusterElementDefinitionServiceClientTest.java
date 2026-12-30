/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.ai.agent.BaseToolFunction;
import com.bytechef.ee.platform.component.remote.grpc.ClusterElementDefinitionRemoteServiceGrpcServer;
import com.bytechef.ee.platform.component.remote.grpc.ComponentProtoMapper;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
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
class RemoteClusterElementDefinitionServiceClientTest {

    private final ClusterElementDefinitionService clusterElementDefinitionService = mock(
        ClusterElementDefinitionService.class);
    private final List<AiUsageContext> aiUsageContexts = new ArrayList<>();
    private final List<Parameters> parameters = new ArrayList<>();
    private final List<Prompt> prompts = new ArrayList<>();

    private InProcessGrpc inProcessGrpc;
    private RemoteClusterElementDefinitionServiceClient remoteClusterElementDefinitionServiceClient;

    @BeforeEach
    void beforeEach() throws IOException {
        JsonMapper jsonMapper = new JsonMapper();

        inProcessGrpc = new InProcessGrpc(
            new ClusterElementDefinitionRemoteServiceGrpcServer(
                clusterElementDefinitionService, new ComponentProtoMapper(jsonMapper)),
            List.of(), List.of());

        remoteClusterElementDefinitionServiceClient = new RemoteClusterElementDefinitionServiceClient(
            new FixedGrpcChannels(inProcessGrpc.channel()), createDiscoveryClient(), jsonMapper);
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testGetClusterElementReturnsAModelThatIsCalledOnTheWorker() throws Exception {
        mockClusterElementDefinition("model", ModelFunction.MODEL);

        ChatModel chatModel = mock(ChatModel.class);

        when(chatModel.getOptions()).thenReturn(
            ChatOptions.builder()
                .build());
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            prompts.add(invocation.getArgument(0));
            aiUsageContexts.add(AiUsageContextHolder.fetchCurrent());

            return new ChatResponse(
                List.of(new Generation(new AssistantMessage("Hi"))),
                ChatResponseMetadata.builder()
                    .usage(new DefaultUsage(5, 2, 7))
                    .build());
        });

        ModelFunction workerModelFunction = (inputParameters, connectionParameters, responseFormatRequired) -> {
            parameters.add(inputParameters);
            parameters.add(connectionParameters);

            return chatModel;
        };

        when(clusterElementDefinitionService.getClusterElement("ollama", 1, "model")).thenReturn(workerModelFunction);

        ModelFunction modelFunction = remoteClusterElementDefinitionServiceClient.getClusterElement(
            "ollama", 1, "model");

        ChatModel remoteChatModel = (ChatModel) modelFunction.apply(
            ParametersFactory.create(Map.of("model", "llama")), ParametersFactory.create(Map.of("url", "http://model")),
            false);

        AiUsageContext aiUsageContext = AiUsageContext.builder(AiUsageSource.WORKFLOW)
            .environmentId(2L)
            .workflowId("workflow1")
            .build();

        List<Message> messages = List.of(
            new SystemMessage("Be brief"), new UserMessage("Hello"), new AssistantMessage("Yes?"),
            new UserMessage("Greet me"));

        ChatResponse chatResponse = AiUsageContextHolder.callWith(
            aiUsageContext, () -> remoteChatModel.call(new Prompt(messages)));

        assertThat(chatResponse.getResults()).extracting(generation -> generation.getOutput()
            .getText())
            .containsExactly("Hi");

        Usage usage = chatResponse.getMetadata()
            .getUsage();

        assertThat(usage.getPromptTokens()).isEqualTo(5);
        assertThat(usage.getCompletionTokens()).isEqualTo(2);
        assertThat(usage.getTotalTokens()).isEqualTo(7);

        assertThat(aiUsageContexts).containsExactly(aiUsageContext);
        assertThat(parameters).extracting(Parameters::toMap)
            .containsExactly(Map.of("model", "llama"), Map.of("url", "http://model"));
        assertThat(prompts).hasSize(1);
        assertThat(prompts.getFirst()
            .getInstructions()).extracting(Message::getText)
                .containsExactly("Be brief", "Hello", "Yes?", "Greet me");
    }

    @Test
    void testGetClusterElementRejectsAnElementThatOnlyAWorkerCanUse() {
        mockClusterElementDefinition("tool", BaseToolFunction.TOOLS);

        assertThatThrownBy(() -> remoteClusterElementDefinitionServiceClient.getClusterElement("ollama", 1, "tool"))
            .isInstanceOf(UnsupportedOperationException.class)
            .hasMessageContaining("can only be used on a worker");
        assertThatThrownBy(
            () -> remoteClusterElementDefinitionServiceClient.getClusterElement(
                "ollama", 1, "tool", BaseToolFunction.TOOLS))
                    .isInstanceOf(UnsupportedOperationException.class)
                    .hasMessageContaining("can only be used on a worker");
    }

    private void mockClusterElementDefinition(String name, ClusterElementType clusterElementType) {
        ClusterElementDefinition clusterElementDefinition = new ClusterElementDefinition(
            ComponentDsl.<Object>clusterElement(name)
                .title(name)
                .type(clusterElementType),
            "ollama", 1, null);

        when(clusterElementDefinitionService.getClusterElementDefinition("ollama", 1, name))
            .thenReturn(clusterElementDefinition);
    }

    private static SimpleDiscoveryClient createDiscoveryClient() {
        InstanceProperties instanceProperties = new InstanceProperties();

        instanceProperties.setHost("worker-1");
        instanceProperties.setInstanceId("worker-1");
        instanceProperties.setMetadata(Map.of("components", "[{\"name\":\"ollama\"}]", "grpc-port", "9090"));
        instanceProperties.setPort(8080);
        instanceProperties.setServiceId("worker-app");

        SimpleDiscoveryProperties simpleDiscoveryProperties = new SimpleDiscoveryProperties();

        simpleDiscoveryProperties.setInstances(Map.of("worker-app", List.of(instanceProperties)));

        return new SimpleDiscoveryClient(simpleDiscoveryProperties);
    }
}
