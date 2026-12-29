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

package com.bytechef.component.ai.agent.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;

import io.micrometer.observation.ObservationRegistry;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallLimitExceededException;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.execution.ToolExecutionExceptionProcessor;
import org.springframework.ai.tool.observation.ToolCallingObservationConvention;
import org.springframework.ai.tool.resolution.ToolCallbackResolver;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

/**
 * @author Ivica Cardic
 */
class AgentToolCallingManagerFactoryTest {

    private final DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
    private final ToolCallingManager defaultToolCallingManager = mock(ToolCallingManager.class);

    private final AgentToolCallingManagerFactory agentToolCallingManagerFactory =
        new AgentToolCallingManagerFactoryImpl(
            defaultToolCallingManager, beanFactory.getBeanProvider(ObservationRegistry.class),
            beanFactory.getBeanProvider(ToolCallingObservationConvention.class),
            beanFactory.getBeanProvider(ToolCallbackResolver.class),
            beanFactory.getBeanProvider(ToolExecutionExceptionProcessor.class));

    @Test
    void testCreateWithoutALimitReturnsTheDefaultToolCallingManager() {
        assertThat(agentToolCallingManagerFactory.create(null)).isSameAs(defaultToolCallingManager);
    }

    @ParameterizedTest
    @CsvSource({
        "-5,1", "0,1", "1,1", "200,200", "1000,1000", "5000,1000"
    })
    void testCreateClampsTheLimit(int maxToolCalls, int expectedLimit) {
        ToolCallingManager toolCallingManager = agentToolCallingManagerFactory.create(maxToolCalls);

        ToolCallLimitExceededException exception = catchThrowableOfType(
            ToolCallLimitExceededException.class,
            () -> toolCallingManager.executeToolCalls(createPrompt(expectedLimit), createChatResponse("next")));

        assertThat(exception.getToolName()).isNull();
        assertThat(exception.getLimit()).isEqualTo(expectedLimit);
    }

    @Test
    void testCreateKeepsTheLimitPerTool() {
        ToolCallingManager toolCallingManager = agentToolCallingManagerFactory.create(1000);

        ToolCallLimitExceededException exception = catchThrowableOfType(
            ToolCallLimitExceededException.class,
            () -> toolCallingManager.executeToolCalls(createPrompt(40, "lookUp"), createChatResponse("lookUp")));

        assertThat(exception.getToolName()).isEqualTo("lookUp");
        assertThat(exception.getLimit()).isEqualTo(40);
    }

    private static Prompt createPrompt(int toolCallCount) {
        List<String> toolNames = new ArrayList<>();

        for (int index = 0; index < toolCallCount; index++) {
            toolNames.add("tool" + index);
        }

        return createPrompt(toolNames);
    }

    private static Prompt createPrompt(int toolCallCount, String toolName) {
        List<String> toolNames = new ArrayList<>();

        for (int index = 0; index < toolCallCount; index++) {
            toolNames.add(toolName);
        }

        return createPrompt(toolNames);
    }

    private static Prompt createPrompt(List<String> toolNames) {
        List<ToolResponseMessage.ToolResponse> toolResponses = new ArrayList<>();

        for (String toolName : toolNames) {
            toolResponses.add(
                new ToolResponseMessage.ToolResponse("call_" + toolResponses.size(), toolName, "done"));
        }

        Message toolResponseMessage = ToolResponseMessage.builder()
            .responses(toolResponses)
            .build();

        return new Prompt(List.of(new UserMessage("go"), toolResponseMessage));
    }

    private static ChatResponse createChatResponse(String toolName) {
        AssistantMessage assistantMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new AssistantMessage.ToolCall("call_next", "function", toolName, "{}")))
            .build();

        return new ChatResponse(List.of(new Generation(assistantMessage)));
    }
}
