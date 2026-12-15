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

package com.bytechef.automation.datasync.tool.config;

import com.agui.core.exception.AGUIException;
import com.agui.core.state.State;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.copilot.agent.AiAgentSpringAIAgent;
import com.bytechef.ai.copilot.annotation.ConditionalOnCopilot;
import com.bytechef.ai.copilot.tool.InteractivePickerToolCallbacks;
import com.bytechef.automation.datasync.tool.DataSyncAgentType;
import com.bytechef.automation.datasync.tool.DataSyncToolCallbacksFactory;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.component.tool.ComponentTools;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.Resource;

/**
 * @author Ivica Cardic
 */
@AutoConfiguration(after = DataSyncToolCallbacksFactoryConfiguration.class)
@ConditionalOnBean(DataSyncToolCallbacksFactory.class)
@ConditionalOnCopilot
public class DataSyncAgentConfiguration {

    private static final String GET_CLUSTER_ELEMENT_TOOL_NAME = "getClusterElement";
    private static final Set<String> UNAVAILABLE_TOOL_NAMES = Set.of("deleteDataSync", "runDataSyncDeployment");

    private final State state = new State();

    @Bean
    AiAgentSpringAIAgent dataSyncAskSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, ComponentTools componentTools,
        DataSyncToolCallbacksFactory dataSyncToolCallbacksFactory,
        InteractivePickerToolCallbacks interactivePickerToolCallbacks,
        @Value("classpath:prompt_data_sync_ask.txt") Resource promptResource,
        SecurityContextRehydrator securityContextRehydrator, OverrideChatClientResolver overrideChatClientResolver)
        throws AGUIException {

        return AiAgentSpringAIAgent.builder()
            .agentId(DataSyncAgentType.DATA_SYNC_ASK.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(readPrompt(promptResource))
            .state(state)
            .toolCallbacks(
                readToolCallbacks(
                    componentTools, dataSyncToolCallbacksFactory, interactivePickerToolCallbacks,
                    securityContextRehydrator))
            .overrideChatClientResolver(overrideChatClientResolver)
            .build();
    }

    @Bean
    AiAgentSpringAIAgent dataSyncBuildSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, ComponentTools componentTools,
        DataSyncToolCallbacksFactory dataSyncToolCallbacksFactory,
        InteractivePickerToolCallbacks interactivePickerToolCallbacks,
        @Value("classpath:prompt_data_sync_build.txt") Resource promptResource,
        SecurityContextRehydrator securityContextRehydrator, OverrideChatClientResolver overrideChatClientResolver)
        throws AGUIException {

        return AiAgentSpringAIAgent.builder()
            .agentId(DataSyncAgentType.DATA_SYNC_BUILD.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(readPrompt(promptResource))
            .state(state)
            .toolCallbacks(
                writeToolCallbacks(
                    componentTools, dataSyncToolCallbacksFactory, interactivePickerToolCallbacks,
                    securityContextRehydrator))
            .overrideChatClientResolver(overrideChatClientResolver)
            .build();
    }

    List<ToolCallback> readToolCallbacks(
        ComponentTools componentTools, DataSyncToolCallbacksFactory dataSyncToolCallbacksFactory,
        InteractivePickerToolCallbacks interactivePickerToolCallbacks,
        SecurityContextRehydrator securityContextRehydrator) {

        return toAgentToolCallbacks(
            dataSyncToolCallbacksFactory.readToolCallbacks(), componentTools, interactivePickerToolCallbacks.read(),
            securityContextRehydrator);
    }

    List<ToolCallback> writeToolCallbacks(
        ComponentTools componentTools, DataSyncToolCallbacksFactory dataSyncToolCallbacksFactory,
        InteractivePickerToolCallbacks interactivePickerToolCallbacks,
        SecurityContextRehydrator securityContextRehydrator) {

        return toAgentToolCallbacks(
            dataSyncToolCallbacksFactory.writeToolCallbacks(), componentTools, interactivePickerToolCallbacks.write(),
            securityContextRehydrator);
    }

    private static List<ToolCallback> toAgentToolCallbacks(
        List<ToolCallback> dataSyncToolCallbacks, ComponentTools componentTools,
        List<ToolCallback> pickerToolCallbacks, SecurityContextRehydrator securityContextRehydrator) {

        Stream<ToolCallback> availableToolCallbacks = dataSyncToolCallbacks.stream()
            .filter(toolCallback -> !UNAVAILABLE_TOOL_NAMES.contains(getName(toolCallback)));

        Stream<ToolCallback> componentToolCallbacks = Stream.of(ToolCallbacks.from(componentTools))
            .filter(toolCallback -> GET_CLUSTER_ELEMENT_TOOL_NAME.equals(getName(toolCallback)));

        return Stream.of(availableToolCallbacks, componentToolCallbacks, pickerToolCallbacks.stream())
            .flatMap(toolCallbacks -> toolCallbacks)
            .map(toolCallback -> RehydrateContextToolCallback.wrap(toolCallback, securityContextRehydrator))
            .toList();
    }

    private static String getName(ToolCallback toolCallback) {
        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        return toolDefinition.name();
    }

    private static String readPrompt(Resource resource) {
        try (InputStream inputStream = resource.getInputStream()) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(
                "Failed to read Data Sync prompt resource: " + resource.getDescription(), exception);
        }
    }
}
