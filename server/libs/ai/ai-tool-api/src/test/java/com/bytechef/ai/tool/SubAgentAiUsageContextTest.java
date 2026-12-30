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

package com.bytechef.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.platform.ai.guardrails.CatalogGuardedChatModel;
import com.bytechef.platform.ai.guardrails.GuardrailsTarget;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.ai.guardrails.exception.GuardrailsException;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.ai.usage.GuardrailsRun;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import reactor.core.publisher.Flux;

/**
 * @author Ivica Cardic
 */
class SubAgentAiUsageContextTest {

    private static final GuardrailsException GUARDRAILS_EXCEPTION = new GuardrailsException("blocked");

    @Test
    void testHelperThatHidesAGuardrailFailureFailsInsteadOfReturningItsText() {
        WorkspaceGuardrailsProvider workspaceGuardrailsProvider = mock(WorkspaceGuardrailsProvider.class);

        when(workspaceGuardrailsProvider.getWorkspaceGuardrails(any(GuardrailsTarget.class)))
            .thenThrow(GUARDRAILS_EXCEPTION);

        ChatModel chatModel = CatalogGuardedChatModel.of(
            mock(ChatModel.class), List.of(workspaceGuardrailsProvider));

        Supplier<String> supplier = () -> {
            try {
                chatModel.call(new Prompt("Hello"));
            } catch (GuardrailsException exception) {
                return "Error: the helper failed";
            }

            return "done";
        };

        assertThatThrownBy(() -> SubAgentAiUsageContext.callInInstallation("buildWorkflow", supplier))
            .isSameAs(GUARDRAILS_EXCEPTION);
        assertThatThrownBy(() -> SubAgentAiUsageContext.callInWorkspace("buildWorkflow", 2L, supplier))
            .isSameAs(GUARDRAILS_EXCEPTION);

        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.AI_HUB);

        AiUsageContext aiUsageContext = builder.workspaceId(1L)
            .build();

        assertThatThrownBy(
            () -> AiUsageContextHolder.callWith(
                aiUsageContext, () -> SubAgentAiUsageContext.callInWorkspace("buildWorkflow", 2L, supplier)))
                    .isSameAs(GUARDRAILS_EXCEPTION);

        GuardrailsRun guardrailsRun = aiUsageContext.guardrailsRun();

        assertThatThrownBy(guardrailsRun::throwIfFailed).isSameAs(GUARDRAILS_EXCEPTION);
    }

    @Test
    void testFailureOfAHelperThatStreamsAndBlocksStopsTheRunOfTheChat() {
        WorkspaceGuardrailsProvider workspaceGuardrailsProvider = mock(WorkspaceGuardrailsProvider.class);

        when(workspaceGuardrailsProvider.getWorkspaceGuardrails(any(GuardrailsTarget.class)))
            .thenThrow(GUARDRAILS_EXCEPTION);

        ChatModel delegateChatModel = mock(ChatModel.class);

        ChatModel chatModel = CatalogGuardedChatModel.of(delegateChatModel, List.of(workspaceGuardrailsProvider));

        Supplier<String> supplier = () -> {
            Flux<ChatResponse> stream = chatModel.stream(new Prompt("Hello"));

            stream.blockLast();

            return "done";
        };

        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.AI_HUB);

        AiUsageContext aiUsageContext = builder.workspaceId(1L)
            .build();

        assertThatThrownBy(
            () -> AiUsageContextHolder.callWith(
                aiUsageContext, () -> SubAgentAiUsageContext.callInWorkspace("buildWorkflow", 2L, supplier)))
                    .isSameAs(GUARDRAILS_EXCEPTION);

        GuardrailsRun guardrailsRun = aiUsageContext.guardrailsRun();

        assertThatThrownBy(guardrailsRun::throwIfFailed).isSameAs(GUARDRAILS_EXCEPTION);

        verifyNoInteractions(delegateChatModel);
    }

    @Test
    void testHelperWithoutAFailureReturnsItsText() {
        assertThat(SubAgentAiUsageContext.callInWorkspace("buildWorkflow", 2L, () -> "done")).isEqualTo("done");
    }

    @Test
    void testGuardrailFailureIsNeverAToolError() {
        ToolExecutionException toolExecutionException = new ToolExecutionException(
            ToolDefinition.builder()
                .name("buildWorkflow")
                .description("Builds")
                .inputSchema("{}")
                .build(),
            new IllegalStateException(GUARDRAILS_EXCEPTION));

        assertThatThrownBy(
            () -> DelegateToolErrors.toToolError(getClass(), "buildWorkflow", toolExecutionException))
                .isSameAs(GUARDRAILS_EXCEPTION);
    }
}
