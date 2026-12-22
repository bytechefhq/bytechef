/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.remote.grpc;

import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.ee.platform.component.remote.grpc.proto.BoolResponse;
import com.bytechef.ee.platform.component.remote.grpc.proto.ClusterElementCallChatModelRequest;
import com.bytechef.ee.platform.component.remote.grpc.proto.ClusterElementCallChatModelResponse;
import com.bytechef.ee.platform.component.remote.grpc.proto.ClusterElementDefinitionRemoteServiceGrpc;
import com.bytechef.ee.platform.component.remote.grpc.proto.ClusterElementExecuteWorkflowNodeDescriptionRequest;
import com.bytechef.ee.platform.component.remote.grpc.proto.DefinitionPropertyRequest;
import com.bytechef.ee.platform.component.remote.grpc.proto.GetClusterElementDefinitionRequest;
import com.bytechef.ee.platform.component.remote.grpc.proto.GetClusterElementDefinitionsRequest;
import com.bytechef.ee.platform.component.remote.grpc.proto.GetClusterElementTypeRequest;
import com.bytechef.ee.platform.component.remote.grpc.proto.RemoteChatMessage;
import com.bytechef.ee.platform.component.remote.grpc.proto.RemoteClusterElementDefinition;
import com.bytechef.ee.platform.component.remote.grpc.proto.RemoteClusterElementDefinitions;
import com.bytechef.ee.platform.component.remote.grpc.proto.RemoteClusterElementType;
import com.bytechef.ee.platform.component.remote.grpc.proto.StringResponse;
import com.bytechef.ee.platform.component.remote.grpc.proto.StringsResponse;
import com.bytechef.platform.ai.advisor.TextGenerationFirstAdvisor;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import io.grpc.stub.StreamObserver;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ClusterElementDefinitionRemoteServiceGrpcServer
    extends ClusterElementDefinitionRemoteServiceGrpc.ClusterElementDefinitionRemoteServiceImplBase {

    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final ComponentProtoMapper componentProtoMapper;

    public ClusterElementDefinitionRemoteServiceGrpcServer(
        ClusterElementDefinitionService clusterElementDefinitionService, ComponentProtoMapper componentProtoMapper) {

        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.componentProtoMapper = componentProtoMapper;
    }

    @Override
    public void callChatModel(
        ClusterElementCallChatModelRequest request,
        StreamObserver<ClusterElementCallChatModelResponse> responseObserver) {

        AiUsageContext aiUsageContext =
            request.hasAiUsageContext() ? componentProtoMapper.toAiUsageContext(request.getAiUsageContext()) : null;

        ChatResponse chatResponse = aiUsageContext == null
            ? doCallChatModel(request)
            : AiUsageContextHolder.callWith(aiUsageContext, () -> doCallChatModel(request));

        responseObserver.onNext(toClusterElementCallChatModelResponse(chatResponse));
        responseObserver.onCompleted();
    }

    @Override
    public void clusterElementDefinesConnection(
        GetClusterElementDefinitionRequest request, StreamObserver<BoolResponse> responseObserver) {

        responseObserver.onNext(
            BoolResponse.newBuilder()
                .setValue(
                    clusterElementDefinitionService.clusterElementDefinesConnection(
                        request.getComponentName(), request.getComponentVersion(), request.getClusterElementName()))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void executeWorkflowNodeDescription(
        ClusterElementExecuteWorkflowNodeDescriptionRequest request, StreamObserver<StringResponse> responseObserver) {

        String workflowNodeDescription = clusterElementDefinitionService.executeWorkflowNodeDescription(
            request.getComponentName(), request.getComponentVersion(), request.getClusterElementName(),
            componentProtoMapper.toMap(request.getInputParameters()));

        StringResponse.Builder builder = StringResponse.newBuilder();

        if (workflowNodeDescription != null) {
            builder.setValue(workflowNodeDescription);
        }

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    @Override
    public void getClusterElementDefinition(
        GetClusterElementDefinitionRequest request, StreamObserver<RemoteClusterElementDefinition> responseObserver) {

        ClusterElementDefinition clusterElementDefinition;

        if (!request.hasComponentVersion()) {
            clusterElementDefinition = clusterElementDefinitionService.getClusterElementDefinition(
                request.getComponentName(), request.getClusterElementName());
        } else if (request.hasClusterElementTypeName()) {
            clusterElementDefinition = clusterElementDefinitionService.getClusterElementDefinition(
                request.getComponentName(), request.getComponentVersion(), request.getClusterElementName(),
                request.getClusterElementTypeName());
        } else {
            clusterElementDefinition = clusterElementDefinitionService.getClusterElementDefinition(
                request.getComponentName(), request.getComponentVersion(), request.getClusterElementName());
        }

        responseObserver.onNext(componentProtoMapper.toProto(clusterElementDefinition));
        responseObserver.onCompleted();
    }

    @Override
    public void getClusterElementDefinitions(
        GetClusterElementDefinitionsRequest request, StreamObserver<RemoteClusterElementDefinitions> responseObserver) {

        List<ClusterElementDefinition> clusterElementDefinitions;

        if (!request.hasClusterElementType()) {
            clusterElementDefinitions = clusterElementDefinitionService.getClusterElementDefinitions(
                request.getComponentName(), request.getComponentVersion());
        } else if (request.hasComponentName()) {
            clusterElementDefinitions = clusterElementDefinitionService.getClusterElementDefinitions(
                request.getComponentName(), request.getComponentVersion(),
                componentProtoMapper.toClusterElementType(request.getClusterElementType()));
        } else {
            clusterElementDefinitions = clusterElementDefinitionService.getClusterElementDefinitions(
                componentProtoMapper.toClusterElementType(request.getClusterElementType()));
        }

        RemoteClusterElementDefinitions.Builder builder = RemoteClusterElementDefinitions.newBuilder();

        for (ClusterElementDefinition clusterElementDefinition : clusterElementDefinitions) {
            builder.addClusterElementDefinitions(componentProtoMapper.toProto(clusterElementDefinition));
        }

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    @Override
    public void getClusterElementType(
        GetClusterElementTypeRequest request, StreamObserver<RemoteClusterElementType> responseObserver) {

        ClusterElementType clusterElementType = clusterElementDefinitionService.getClusterElementType(
            request.getRootComponentName(), request.getRootComponentVersion(), request.getClusterElementTypeName());

        responseObserver.onNext(componentProtoMapper.toProto(clusterElementType));
        responseObserver.onCompleted();
    }

    @Override
    public void getPropertyLookupDependsOn(
        DefinitionPropertyRequest request, StreamObserver<StringsResponse> responseObserver) {

        responseObserver.onNext(
            StringsResponse.newBuilder()
                .addAllValues(
                    clusterElementDefinitionService.getPropertyLookupDependsOn(
                        request.getComponentName(), request.getComponentVersion(), request.getOperationName(),
                        request.getPropertyName()))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void propertyHasOptionsDataSource(
        DefinitionPropertyRequest request, StreamObserver<BoolResponse> responseObserver) {

        responseObserver.onNext(
            BoolResponse.newBuilder()
                .setValue(
                    clusterElementDefinitionService.propertyHasOptionsDataSource(
                        request.getComponentName(), request.getComponentVersion(), request.getOperationName(),
                        request.getPropertyName()))
                .build());
        responseObserver.onCompleted();
    }

    private @Nullable ChatResponse doCallChatModel(ClusterElementCallChatModelRequest request) {
        ModelFunction modelFunction = clusterElementDefinitionService.getClusterElement(
            request.getComponentName(), request.getComponentVersion(), request.getClusterElementName());

        ChatModel chatModel;

        try {
            chatModel = (ChatModel) modelFunction.apply(
                ParametersFactory.create(componentProtoMapper.toMap(request.getInputParameters())),
                ParametersFactory.create(componentProtoMapper.toMap(request.getConnectionParameters())),
                request.getResponseFormatRequired());
        } catch (RuntimeException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalStateException(exception.getMessage(), exception);
        }

        List<Message> messages = request.getMessagesList()
            .stream()
            .map(ClusterElementDefinitionRemoteServiceGrpcServer::toMessage)
            .toList();

        return ChatClient.builder(chatModel)
            .defaultAdvisors(new TextGenerationFirstAdvisor())
            .build()
            .prompt()
            .messages(messages)
            .call()
            .chatResponse();
    }

    private static ClusterElementCallChatModelResponse toClusterElementCallChatModelResponse(
        @Nullable ChatResponse chatResponse) {

        ClusterElementCallChatModelResponse.Builder builder = ClusterElementCallChatModelResponse.newBuilder();

        if (chatResponse == null) {
            return builder.build();
        }

        Generation generation = chatResponse.getResult();

        if (generation != null) {
            AssistantMessage assistantMessage = generation.getOutput();

            String text = assistantMessage.getText();

            if (text != null) {
                builder.setText(text);
            }
        }

        Usage usage = chatResponse.getMetadata()
            .getUsage();

        return builder.setPromptTokens(usage.getPromptTokens())
            .setCompletionTokens(usage.getCompletionTokens())
            .setTotalTokens(usage.getTotalTokens())
            .build();
    }

    private static Message toMessage(RemoteChatMessage remoteChatMessage) {
        return switch (MessageType.valueOf(remoteChatMessage.getType())) {
            case ASSISTANT -> new AssistantMessage(remoteChatMessage.getText());
            case SYSTEM -> new SystemMessage(remoteChatMessage.getText());
            case USER -> new UserMessage(remoteChatMessage.getText());
            case TOOL -> throw new IllegalArgumentException("Tool messages are not supported");
        };
    }
}
