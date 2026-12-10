/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.ai.copilot.config;

import com.agui.core.exception.AGUIException;
import com.agui.core.state.State;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.copilot.annotation.ConditionalOnCopilot;
import com.bytechef.platform.ai.tool.PlatformAgentType;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SampleOutputTools;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.ai.tool.agent.SampleOutputSpringAIAgent;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

/**
 * @author Marko Kriskovic
 */
@Configuration
@ConditionalOnCopilot
public class SampleOutputAgentConfiguration {

    private final Resource promptSampleOutputAskResource;
    private final Resource promptSampleOutputBuildResource;
    private final State state = new State();

    public SampleOutputAgentConfiguration(
        @Value("classpath:prompt_sample_output_ask.txt") Resource promptSampleOutputAskResource,
        @Value("classpath:prompt_sample_output_build.txt") Resource promptSampleOutputBuildResource) {

        this.promptSampleOutputAskResource = promptSampleOutputAskResource;
        this.promptSampleOutputBuildResource = promptSampleOutputBuildResource;
    }

    @Bean
    SampleOutputSpringAIAgent sampleOutputAskSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider) throws AGUIException {

        return SampleOutputSpringAIAgent.builder()
            .agentId(PlatformAgentType.SAMPLE_OUTPUT_ASK.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(getSystemPrompt(promptSampleOutputAskResource))
            .state(state)
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();
    }

    @Bean
    SampleOutputSpringAIAgent sampleOutputBuildSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, SecurityContextRehydrator securityContextRehydrator,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider) throws AGUIException {

        List<ToolCallback> toolCallbacks = new ArrayList<>();

        for (ToolCallback toolCallback : ToolCallbacks.from(new SampleOutputTools())) {
            toolCallbacks.add(RehydrateContextToolCallback.wrap(toolCallback, securityContextRehydrator));
        }

        return SampleOutputSpringAIAgent.builder()
            .agentId(PlatformAgentType.SAMPLE_OUTPUT_BUILD.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(getSystemPrompt(promptSampleOutputBuildResource))
            .toolCallbacks(toolCallbacks)
            .state(state)
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();
    }

    private String getSystemPrompt(Resource systemPromptResource) {
        try {
            InputStream inputStream = systemPromptResource.getInputStream();

            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(
                "Failed to read system prompt resource: " + systemPromptResource.getDescription(), exception);
        }
    }
}
