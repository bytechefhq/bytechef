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

package com.bytechef.platform.ai.guardrails;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.ai.guardrails.exception.GuardrailsException;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.ai.usage.GuardrailsRun;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class RunGuardrailsTest {

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testUnreadablePolicyIsLoggedWithItsCause(CapturedOutput capturedOutput) {
        List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders = List.of(
            new TargetedGuardrailsProvider(guardrailsTarget -> {
                throw new IllegalStateException("database error");
            }));

        assertThatThrownBy(() -> RunGuardrails.resolve(workspaceGuardrailsProviders, createContext()))
            .isInstanceOf(GuardrailsException.class);
        assertThat(capturedOutput.getAll()).contains("The workspace guardrails could not be read")
            .contains("IllegalStateException: database error");
    }

    @Test
    void testQueryWithoutAWorkspaceIsRefusedAndStopsTheRun() {
        List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders = List.of(
            new TargetedGuardrailsProvider(guardrailsTarget -> {
                if (guardrailsTarget.isUnresolved()) {
                    throw new GuardrailsException("no workspace");
                }

                return Optional.empty();
            }));

        assertThatThrownBy(() -> RunGuardrails.redactQuery(workspaceGuardrailsProviders, "query"))
            .isInstanceOf(GuardrailsException.class);

        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.COPILOT);

        AiUsageContext aiUsageContext = builder.build();

        assertThatThrownBy(
            () -> AiUsageContextHolder.callWith(
                aiUsageContext, () -> RunGuardrails.redactQuery(workspaceGuardrailsProviders, "query")))
                    .isInstanceOf(GuardrailsException.class);

        GuardrailsRun guardrailsRun = aiUsageContext.guardrailsRun();

        assertThatThrownBy(guardrailsRun::throwIfFailed).hasMessage("no workspace");

        assertThat(
            AiUsageContextHolder.callWith(
                createContext(), () -> RunGuardrails.redactQuery(workspaceGuardrailsProviders, "query")))
                    .isEqualTo("query");
    }

    @Test
    void testFailedLookupIsTriedAgain() {
        AtomicBoolean failing = new AtomicBoolean(true);
        List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders = List.of(
            new TargetedGuardrailsProvider(guardrailsTarget -> {
                if (failing.get()) {
                    throw new IllegalStateException("database error");
                }

                return Optional.of(new HidingWorkspaceGuardrails("Jane"));
            }));

        AiUsageContext aiUsageContext = createContext();

        assertThatThrownBy(() -> RunGuardrails.resolve(workspaceGuardrailsProviders, aiUsageContext))
            .isInstanceOf(GuardrailsException.class);

        failing.set(false);

        assertThat(RunGuardrails.resolve(workspaceGuardrailsProviders, aiUsageContext)).hasSize(1);
    }

    @Test
    void testParallelHelpersOfARunShareItsGuardrails() throws Exception {
        TargetedGuardrailsProvider targetedGuardrailsProvider = new TargetedGuardrailsProvider(
            guardrailsTarget -> Optional.of(new HidingWorkspaceGuardrails("Jane")));

        AiUsageContext aiUsageContext = createContext();
        List<List<WorkspaceGuardrails>> resolvedWorkspaceGuardrails = new ArrayList<>();

        try (ExecutorService executorService = Executors.newFixedThreadPool(8)) {
            List<Future<List<WorkspaceGuardrails>>> futures = new ArrayList<>();

            for (int index = 0; index < 32; index++) {
                futures.add(
                    executorService.submit(
                        () -> RunGuardrails.resolve(
                            List.of(targetedGuardrailsProvider), aiUsageContext.inWorkspace(1L))));
            }

            for (Future<List<WorkspaceGuardrails>> future : futures) {
                resolvedWorkspaceGuardrails.add(future.get());
            }
        }

        assertThat(targetedGuardrailsProvider.getGuardrailsTargets()).hasSize(1);
        assertThat(resolvedWorkspaceGuardrails).allSatisfy(
            workspaceGuardrails -> assertThat(workspaceGuardrails).isSameAs(resolvedWorkspaceGuardrails.getFirst()));
    }

    @Test
    void testHelperForAnotherWorkspaceNeverSharesTheGuardrailsOfTheChat() {
        TargetedGuardrailsProvider targetedGuardrailsProvider = new TargetedGuardrailsProvider(
            guardrailsTarget -> Optional.of(
                new HidingWorkspaceGuardrails(Long.valueOf(3)
                    .equals(guardrailsTarget.workspaceId()) ? "Joe" : "Jane")));

        List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders = List.of(targetedGuardrailsProvider);
        AiUsageContext aiUsageContext = createContext();

        List<WorkspaceGuardrails> workspaceGuardrails = RunGuardrails.resolve(
            workspaceGuardrailsProviders, aiUsageContext);

        List<WorkspaceGuardrails> otherWorkspaceGuardrails = RunGuardrails.resolve(
            workspaceGuardrailsProviders, aiUsageContext.inWorkspace(2L));

        assertThat(otherWorkspaceGuardrails).isEqualTo(workspaceGuardrails);
        assertThat(otherWorkspaceGuardrails.getFirst()).isNotSameAs(workspaceGuardrails.getFirst());
        assertThat(RunGuardrails.resolve(workspaceGuardrailsProviders, aiUsageContext.inWorkspace(3L)))
            .containsExactly(new HidingWorkspaceGuardrails("Joe"));
        assertThat(targetedGuardrailsProvider.getGuardrailsTargets()
            .getLast()
            .parent()).isEqualTo(GuardrailsTarget.of(aiUsageContext));
    }

    @Test
    void testFailureInAHelperForAnotherWorkspaceStopsTheRunOfTheChat() {
        GuardrailsException guardrailsException = new GuardrailsException("blocked");
        AiUsageContext aiUsageContext = createContext();

        GuardrailsRun guardrailsRun = aiUsageContext.guardrailsRun();
        GuardrailsRun helperGuardrailsRun = guardrailsRun.forWorkspace(2L);

        guardrailsRun.throwIfFailed();

        helperGuardrailsRun.recordFailure(guardrailsException);
        helperGuardrailsRun.recordFailure(new GuardrailsException("second"));

        assertThatThrownBy(guardrailsRun::throwIfFailed).isSameAs(guardrailsException);
        assertThatThrownBy(helperGuardrailsRun::throwIfFailed).isSameAs(guardrailsException);
    }

    @Test
    void testToolWithAHiddenValueInItsArgumentsIsNotRun() {
        ToolCallback toolCallback = createToolCallback("done");

        String result = callTool(toolCallback, "{\"text\":\"[HIDDEN]\"}", createResolvedContext());

        assertThat(result).isEqualTo("{\"error\":\"not run\"}");
        verify(toolCallback, never()).call(any());
        assertThat(callTool(toolCallback, "{}", createResolvedContext())).isEqualTo("done");
    }

    @Test
    void testToolThatHidesAGuardrailFailureStopsTheRun() {
        AiUsageContext aiUsageContext = createResolvedContext();
        GuardrailsException guardrailsException = new GuardrailsException("blocked");
        ToolCallback toolCallback = createToolCallback("done");

        when(toolCallback.call(any())).thenAnswer(invocation -> {
            GuardrailsRun guardrailsRun = aiUsageContext.guardrailsRun();

            guardrailsRun.recordFailure(guardrailsException);

            return "Error: the helper failed";
        });

        assertThatThrownBy(() -> callTool(toolCallback, "{}", aiUsageContext)).isSameAs(guardrailsException);
    }

    @Test
    void testToolsOfARunWithoutAContextAreLeftAlone() {
        Prompt prompt = createPrompt(createToolCallback("done"));

        assertThat(RunGuardrails.guardToolCallbacks(prompt)).isSameAs(prompt);
        assertThat(AiUsageContextHolder.callWith(createContext(), () -> RunGuardrails.guardToolCallbacks(prompt)))
            .isSameAs(prompt);
    }

    @Test
    void testForwardedTextGetsTheLabelsOfTheRun() {
        assertThat(RunGuardrails.labelForwardedText("Ask Jane")).isEqualTo("Ask Jane");
        assertThat(
            AiUsageContextHolder.callWith(createContext(), () -> RunGuardrails.labelForwardedText("Ask Jane")))
                .isEqualTo("Ask Jane");
        assertThat(
            AiUsageContextHolder.callWith(
                createResolvedContext(), () -> RunGuardrails.labelForwardedText("Ask Jane")))
                    .isEqualTo("Ask [HIDDEN]");
    }

    @Test
    void testForwardedTextWithASecretOrALabelStaysInItsWorkspace() {
        AiUsageContext aiUsageContext = createResolvedContext();

        AiUsageContext otherAiUsageContext = aiUsageContext.inWorkspace(2L);

        for (AiUsageContext curAiUsageContext : List.of(otherAiUsageContext, otherAiUsageContext.inWorkspace(3L))) {
            assertThat(
                AiUsageContextHolder.callWith(
                    curAiUsageContext, () -> RunGuardrails.labelForwardedText("Ask Jane"))).isNull();
            assertThat(
                AiUsageContextHolder.callWith(
                    curAiUsageContext,
                    () -> RunGuardrails.labelForwardedText("Ask [REDACTED_SECRET_1_0a1b2c3d]"))).isNull();
            assertThat(
                AiUsageContextHolder.callWith(
                    curAiUsageContext, () -> RunGuardrails.labelForwardedText("Ask Joe"))).isEqualTo("Ask Joe");
        }
    }

    @Test
    void testResultHidesASecretOfARunWhoseGuardrailsWereReadDuringTheCall() {
        ToolCallback toolCallback = createToolCallback("done");
        AiUsageContext aiUsageContext = createContext();

        when(toolCallback.call(any())).thenAnswer(invocation -> {
            RunGuardrails.resolve(
                List.of(
                    new TargetedGuardrailsProvider(
                        guardrailsTarget -> Optional.of(new HidingWorkspaceGuardrails("Jane")))),
                aiUsageContext);

            return "Saved Jane";
        });

        ToolCallback serverToolCallback = RunGuardrails.toServerToolCallback(toolCallback, UnaryOperator.identity());

        assertThat(AiUsageContextHolder.callWith(aiUsageContext, () -> serverToolCallback.call("{}")))
            .isEqualTo("Saved [HIDDEN]");
    }

    private static String callTool(ToolCallback toolCallback, String toolInput, AiUsageContext aiUsageContext) {
        Prompt prompt = AiUsageContextHolder.callWith(
            aiUsageContext, () -> RunGuardrails.guardToolCallbacks(createPrompt(toolCallback)));

        ToolCallingChatOptions toolCallingChatOptions = (ToolCallingChatOptions) Objects.requireNonNull(
            prompt.getOptions());

        List<ToolCallback> toolCallbacks = Objects.requireNonNull(toolCallingChatOptions.getToolCallbacks());

        assertThat(toolCallbacks).hasSize(1);

        ToolCallback guardedToolCallback = toolCallbacks.getFirst();

        return guardedToolCallback.call(toolInput);
    }

    private static AiUsageContext createContext() {
        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.AI_HUB);

        return builder.workspaceId(1L)
            .build();
    }

    private static Prompt createPrompt(ToolCallback toolCallback) {
        return new Prompt(
            "Hello", ToolCallingChatOptions.builder()
                .toolCallbacks(toolCallback)
                .build());
    }

    private static AiUsageContext createResolvedContext() {
        AiUsageContext aiUsageContext = createContext();

        RunGuardrails.resolve(
            List.of(
                new TargetedGuardrailsProvider(
                    guardrailsTarget -> Optional.of(new HidingWorkspaceGuardrails("Jane")))),
            aiUsageContext);

        return aiUsageContext;
    }

    private static ToolCallback createToolCallback(String result) {
        ToolCallback toolCallback = mock(ToolCallback.class);

        when(toolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name("send")
                .description("Sends")
                .inputSchema("{}")
                .build());
        when(toolCallback.call(any())).thenReturn(result);

        return toolCallback;
    }
}
