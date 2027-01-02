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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.ai.llm.tool.ClusterElementToolCallbacks;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.exception.ErrorType;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ai.agent.ToolCallbackProviderFunction;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.micrometer.observation.ObservationRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionExceptionProcessor;
import org.springframework.ai.tool.observation.ToolCallingObservationConvention;
import org.springframework.ai.tool.resolution.ToolCallbackResolver;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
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

    @Test
    void testTheModelIsToldThatAToolIsDisabledAndTheRunGoesOn() {
        String message = "Component 'slack' is disabled by an administrator and cannot be executed.";

        ComponentDisabledException componentDisabledException = new ComponentDisabledException(
            message, mock(ErrorType.class));

        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);
        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getComponentName()).thenReturn("slack");
        when(clusterElementDefinition.getName()).thenReturn("sendMessage");
        when(clusterElementDefinitionService.getClusterElementDefinition("slack", 1, "sendMessage"))
            .thenReturn(clusterElementDefinition);
        when(clusterElementDefinitionService.executeTool(
            any(), anyInt(), any(), any(), any(), any(ActionContextAware.class))).thenReturn("sent");

        ToolCallbackProviderFunction toolCallbackProviderFunction = (
            inputParameters, connectionParameters, context) -> ToolCallbackProvider.from();

        when(clusterElementDefinitionService.getClusterElement("slack", 1, "sendMessage")).thenReturn(new Object());
        when(clusterElementDefinitionService.getClusterElement("slack", 1, "slackTools"))
            .thenReturn(toolCallbackProviderFunction);

        for (String clusterElementName : List.of("sendMessage", "slackTools")) {
            doThrow(componentDisabledException).when(clusterElementDefinitionService)
                .checkToolEnabled("slack", 1, clusterElementName);
        }

        ClusterElementToolCallbacks clusterElementToolCallbacks = new ClusterElementToolCallbacks(
            new AiAgentToolFacade(
                clusterElementDefinitionService, mock(Evaluator.class), mock(JobService.class)),
            clusterElementDefinitionService, List.of(mock(ComponentRuleEnforcer.class)));

        List<ToolCallback> toolCallbacks = new ArrayList<>();

        for (String clusterElementName : List.of("sendMessage", "slackTools")) {
            ClusterElement clusterElement = new ClusterElement(
                null, null, Map.of(), null, "slack/v1/" + clusterElementName, Map.of(), clusterElementName + "_1");

            toolCallbacks.addAll(
                clusterElementToolCallbacks.build(
                    clusterElement, Map.of(),
                    mock(ActionContext.class, withSettings().extraInterfaces(ActionContextAware.class))));
        }

        assertThat(toolCallbacks).hasSize(2);

        ToolCallingManager toolCallingManager = agentToolCallingManagerFactory.create(10);

        for (ToolCallback toolCallback : toolCallbacks) {
            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            Prompt prompt = new Prompt(
                "go", ToolCallingChatOptions.builder()
                    .toolCallbacks(toolCallback)
                    .build());

            ToolExecutionResult toolExecutionResult = toolCallingManager.executeToolCalls(
                prompt, createChatResponse(toolDefinition.name()));

            List<Message> messages = toolExecutionResult.conversationHistory();

            ToolResponseMessage toolResponseMessage = (ToolResponseMessage) messages.getLast();

            assertThat(toolResponseMessage.getResponses())
                .extracting(ToolResponseMessage.ToolResponse::responseData)
                .containsExactly(message);
        }

        verify(clusterElementDefinitionService, never()).executeTool(
            any(), anyInt(), any(), any(), any(), any(ActionContextAware.class));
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
