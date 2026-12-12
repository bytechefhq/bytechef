/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool.config;

import com.agui.core.exception.AGUIException;
import com.agui.core.state.State;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.copilot.agent.SliceSpringAIAgent;
import com.bytechef.ee.platform.ai.agent.eval.facade.AiAgentEvalFacade;
import com.bytechef.ee.platform.ai.agent.eval.tool.AiAgentEvalAgentType;
import com.bytechef.ee.platform.ai.agent.eval.tool.AiAgentEvalToolCallbacksFactory;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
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
@ConditionalOnEEVersion
@ConditionalOnExpression("${bytechef.ai.copilot.enabled:false} or ${bytechef.ai.hub.enabled:false}")
public class AiAgentEvalAgentConfiguration {

    @Value("classpath:prompt_ai_agent_eval_ask.txt")
    private Resource promptAiAgentEvalAskResource;

    @Value("classpath:prompt_ai_agent_eval_build.txt")
    private Resource promptAiAgentEvalBuildResource;

    private final State state = new State();

    @Bean
    AiAgentEvalToolCallbacksFactory aiAgentEvalToolCallbacksFactory(AiAgentEvalFacade aiAgentEvalFacade) {
        return new AiAgentEvalToolCallbacksFactory(aiAgentEvalFacade);
    }

    @Bean
    SliceSpringAIAgent aiAgentEvalAskSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel,
        AiAgentEvalToolCallbacksFactory aiAgentEvalToolCallbacksFactory,
        SecurityContextRehydrator securityContextRehydrator,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider)
        throws AGUIException {

        return SliceSpringAIAgent.builder()
            .agentId(AiAgentEvalAgentType.AI_AGENT_EVAL_ASK.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(readPrompt(promptAiAgentEvalAskResource))
            .state(state)
            .toolCallbacks(
                wrapToolCallbacks(securityContextRehydrator, aiAgentEvalToolCallbacksFactory.readToolCallbacks()))
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();
    }

    @Bean
    SliceSpringAIAgent aiAgentEvalBuildSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel,
        AiAgentEvalToolCallbacksFactory aiAgentEvalToolCallbacksFactory,
        SecurityContextRehydrator securityContextRehydrator,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider)
        throws AGUIException {

        return SliceSpringAIAgent.builder()
            .agentId(AiAgentEvalAgentType.AI_AGENT_EVAL_BUILD.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(readPrompt(promptAiAgentEvalBuildResource))
            .state(state)
            .toolCallbacks(
                wrapToolCallbacks(securityContextRehydrator, aiAgentEvalToolCallbacksFactory.writeToolCallbacks()))
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();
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
                "Failed to read AI agent eval prompt resource: " + resource.getDescription(), exception);
        }
    }
}
