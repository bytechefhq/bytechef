/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.remote.client.service;

import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.platform.component.remote.grpc.ComponentProtoMapper;
import com.bytechef.ee.platform.component.remote.grpc.proto.ClusterElementCallChatModelRequest;
import com.bytechef.ee.platform.component.remote.grpc.proto.ClusterElementCallChatModelResponse;
import com.bytechef.ee.platform.component.remote.grpc.proto.ClusterElementDefinitionRemoteServiceGrpc.ClusterElementDefinitionRemoteServiceBlockingStub;
import com.bytechef.ee.platform.component.remote.grpc.proto.RemoteChatMessage;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * Chat model of a component that runs on a worker. It carries plain text conversations; the model's options come from
 * the component's input parameters, so tools, media and the options of the prompt are not sent.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteChatModel implements ChatModel {

    private final ComponentProtoMapper componentProtoMapper;
    private final ClusterElementCallChatModelRequest callChatModelRequest;
    private final Supplier<ClusterElementDefinitionRemoteServiceBlockingStub> stubSupplier;

    RemoteChatModel(
        String componentName, int componentVersion, String clusterElementName, Parameters inputParameters,
        Parameters connectionParameters, boolean responseFormatRequired, ComponentProtoMapper componentProtoMapper,
        Supplier<ClusterElementDefinitionRemoteServiceBlockingStub> stubSupplier) {

        this.componentProtoMapper = componentProtoMapper;
        this.callChatModelRequest = ClusterElementCallChatModelRequest.newBuilder()
            .setComponentName(componentName)
            .setComponentVersion(componentVersion)
            .setClusterElementName(clusterElementName)
            .setInputParameters(componentProtoMapper.toBytes(inputParameters.toMap()))
            .setConnectionParameters(componentProtoMapper.toBytes(connectionParameters.toMap()))
            .setResponseFormatRequired(responseFormatRequired)
            .build();
        this.stubSupplier = stubSupplier;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        ClusterElementCallChatModelRequest.Builder builder = callChatModelRequest.toBuilder();

        for (Message message : prompt.getInstructions()) {
            builder.addMessages(toRemoteChatMessage(message));
        }

        AiUsageContext aiUsageContext = AiUsageContextHolder.fetchCurrent();

        if (aiUsageContext != null) {
            builder.setAiUsageContext(componentProtoMapper.toBytes(aiUsageContext));
        }

        ClusterElementDefinitionRemoteServiceBlockingStub stub = stubSupplier.get();

        ClusterElementCallChatModelResponse callChatModelResponse = stub.callChatModel(builder.build());

        ChatResponseMetadata chatResponseMetadata = ChatResponseMetadata.builder()
            .usage(
                new DefaultUsage(
                    callChatModelResponse.getPromptTokens(), callChatModelResponse.getCompletionTokens(),
                    callChatModelResponse.getTotalTokens()))
            .build();

        return new ChatResponse(
            List.of(new Generation(new AssistantMessage(callChatModelResponse.getText()))), chatResponseMetadata);
    }

    private static RemoteChatMessage toRemoteChatMessage(Message message) {
        MessageType messageType = message.getMessageType();
        String text = message.getText();

        return RemoteChatMessage.newBuilder()
            .setType(messageType.name())
            .setText(text == null ? "" : text)
            .build();
    }
}
