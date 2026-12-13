/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.tool.config;

import com.agui.core.exception.AGUIException;
import com.agui.core.state.State;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.copilot.agent.SliceSpringAIAgent;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.ee.automation.apiplatform.configuration.tool.ApiCollectionAgentType;
import com.bytechef.ee.automation.apiplatform.configuration.tool.ApiCollectionToolCallbacksFactory;
import com.bytechef.ee.automation.apiplatform.configuration.tool.GetApiCollectionToolCallback;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnExpression("${bytechef.ai.copilot.enabled:false} or ${bytechef.ai.hub.enabled:false}")
public class ApiCollectionAgentConfiguration {

    @Value("classpath:prompt_api_collection_ask.txt")
    private Resource promptApiCollectionAskResource;

    @Value("classpath:prompt_api_collection_build.txt")
    private Resource promptApiCollectionBuildResource;

    private final State state = new State();

    @Bean
    @ConditionalOnBean(ApiCollectionFacade.class)
    SliceSpringAIAgent apiCollectionAskSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, ApiCollectionFacade apiCollectionFacade,
        ProjectWorkflowFacade projectWorkflowFacade,
        ApiCollectionToolCallbacksFactory apiCollectionToolCallbacksFactory,
        SecurityContextRehydrator securityContextRehydrator,
        OverrideChatClientResolver overrideChatClientResolver)
        throws AGUIException {

        return SliceSpringAIAgent.builder()
            .agentId(ApiCollectionAgentType.API_COLLECTION_ASK.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(readPrompt(promptApiCollectionAskResource))
            .state(state)
            .toolCallbacks(
                askToolCallbacks(
                    securityContextRehydrator, apiCollectionToolCallbacksFactory,
                    new GetApiCollectionToolCallback(apiCollectionFacade, projectWorkflowFacade)))
            .overrideChatClientResolver(overrideChatClientResolver)
            .build();
    }

    @Bean
    @ConditionalOnBean(ApiCollectionFacade.class)
    SliceSpringAIAgent apiCollectionBuildSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, ApiCollectionFacade apiCollectionFacade,
        ProjectWorkflowFacade projectWorkflowFacade,
        ApiCollectionToolCallbacksFactory apiCollectionToolCallbacksFactory,
        SecurityContextRehydrator securityContextRehydrator,
        OverrideChatClientResolver overrideChatClientResolver)
        throws AGUIException {

        return SliceSpringAIAgent.builder()
            .agentId(ApiCollectionAgentType.API_COLLECTION_BUILD.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(readPrompt(promptApiCollectionBuildResource))
            .state(state)
            .toolCallbacks(
                buildToolCallbacks(
                    securityContextRehydrator, apiCollectionToolCallbacksFactory,
                    new GetApiCollectionToolCallback(apiCollectionFacade, projectWorkflowFacade)))
            .overrideChatClientResolver(overrideChatClientResolver)
            .build();
    }

    List<ToolCallback> askToolCallbacks(
        SecurityContextRehydrator securityContextRehydrator,
        ApiCollectionToolCallbacksFactory apiCollectionToolCallbacksFactory,
        GetApiCollectionToolCallback getApiCollectionToolCallback) {

        List<ToolCallback> toolCallbacks = new ArrayList<>(apiCollectionToolCallbacksFactory.readToolCallbacks());

        toolCallbacks.add(getApiCollectionToolCallback);

        return wrapToolCallbacks(securityContextRehydrator, toolCallbacks);
    }

    List<ToolCallback> buildToolCallbacks(
        SecurityContextRehydrator securityContextRehydrator,
        ApiCollectionToolCallbacksFactory apiCollectionToolCallbacksFactory,
        GetApiCollectionToolCallback getApiCollectionToolCallback) {

        List<ToolCallback> toolCallbacks = new ArrayList<>(apiCollectionToolCallbacksFactory.writeToolCallbacks());

        toolCallbacks.add(getApiCollectionToolCallback);

        return wrapToolCallbacks(securityContextRehydrator, toolCallbacks);
    }

    private List<ToolCallback> wrapToolCallbacks(
        SecurityContextRehydrator securityContextRehydrator, List<ToolCallback> toolCallbacks) {

        List<ToolCallback> wrapped = new ArrayList<>(toolCallbacks.size());

        for (ToolCallback toolCallback : toolCallbacks) {
            wrapped.add(RehydrateContextToolCallback.wrap(toolCallback, securityContextRehydrator));
        }

        return wrapped;
    }

    private String readPrompt(Resource resource) {
        try {
            InputStream inputStream = resource.getInputStream();

            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(
                "Failed to read api collection prompt resource: " + resource.getDescription(), exception);
        }
    }
}
