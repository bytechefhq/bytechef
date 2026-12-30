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

import com.bytechef.platform.ai.guardrails.exception.GuardrailsException;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.tenant.TenantContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

/**
 * @author Ivica Cardic
 */
class CatalogGuardedChatModelTest {

    private final EchoingChatModel echoingChatModel = new EchoingChatModel();

    @Test
    void testCallHidesTheTextFromTheModelAndReturnsTheRealOne() {
        ChatModel chatModel = guard(guardrailsTarget -> Optional.of(new HidingWorkspaceGuardrails("Jane")));

        String reply = AiUsageContextHolder.callWith(createContext(1L), () -> call(chatModel, "Hello Jane"));

        assertThat(echoingChatModel.prompts).containsExactly("Hello [HIDDEN]");
        assertThat(reply).isEqualTo("Hello Jane");
    }

    @Test
    void testStreamHidesTheTextFromTheModelAndReturnsTheRealOne() {
        ChatModel chatModel = guard(guardrailsTarget -> Optional.of(new HidingWorkspaceGuardrails("Jane")));

        String reply = AiUsageContextHolder.callWith(createContext(1L), () -> stream(chatModel, "Hello Jane"));

        assertThat(echoingChatModel.prompts).containsExactly("Hello [HIDDEN]");
        assertThat(reply).isEqualTo("Hello Jane");
    }

    @Test
    void testStreamUsesTheContextOfItsCallWhenItIsSubscribedLater() {
        TargetedGuardrailsProvider targetedGuardrailsProvider = new TargetedGuardrailsProvider(
            guardrailsTarget -> Optional.of(new HidingWorkspaceGuardrails("Jane")));

        ChatModel chatModel = CatalogGuardedChatModel.of(echoingChatModel, List.of(targetedGuardrailsProvider));

        Flux<ChatResponse> stream = AiUsageContextHolder.callWith(
            createContext(1L), () -> chatModel.stream(new Prompt("Hello Jane")));

        stream.blockLast();

        assertThat(echoingChatModel.prompts).containsExactly("Hello [HIDDEN]");
        assertThat(targetedGuardrailsProvider.getGuardrailsTargets()).extracting(GuardrailsTarget::workspaceId)
            .containsExactly(1L);
    }

    @Test
    void testStreamCreatedWithoutAContextUsesTheOneOfItsSubscription() {
        TargetedGuardrailsProvider targetedGuardrailsProvider = new TargetedGuardrailsProvider(
            guardrailsTarget -> Optional.empty());

        ChatModel chatModel = CatalogGuardedChatModel.of(echoingChatModel, List.of(targetedGuardrailsProvider));

        Flux<ChatResponse> stream = chatModel.stream(new Prompt("Hello"));

        AiUsageContextHolder.runWith(createContext(2L), stream::blockLast);

        assertThat(targetedGuardrailsProvider.getGuardrailsTargets()).extracting(GuardrailsTarget::workspaceId)
            .containsExactly(2L);
    }

    @Test
    void testModelWithoutAGuardrailsProviderAndAGuardedModelAreReturnedAsTheyAre() {
        assertThat(CatalogGuardedChatModel.of(echoingChatModel, List.of())).isSameAs(echoingChatModel);

        ChatModel chatModel = guard(guardrailsTarget -> Optional.empty());

        assertThat(
            CatalogGuardedChatModel.of(
                chatModel, List.of(new TargetedGuardrailsProvider(guardrailsTarget -> Optional.empty()))))
                    .isSameAs(chatModel);
    }

    @Test
    void testPromptOfAWorkspaceWithoutAPolicyIsLeftAlone() {
        ChatModel chatModel = guard(guardrailsTarget -> Optional.empty());

        String reply = AiUsageContextHolder.callWith(createContext(1L), () -> call(chatModel, "Hello Jane"));

        assertThat(echoingChatModel.prompts).containsExactly("Hello Jane");
        assertThat(reply).isEqualTo("Hello Jane");
    }

    @Test
    void testUnreadablePolicyFailsTheCallBeforeTheModelGetsThePrompt() {
        IllegalStateException cause = new IllegalStateException("database error");
        ChatModel chatModel = guard(guardrailsTarget -> {
            throw cause;
        });

        assertThatThrownBy(
            () -> AiUsageContextHolder.callWith(createContext(1L), () -> call(chatModel, "Hello Jane")))
                .isInstanceOf(GuardrailsException.class)
                .hasMessage("The workspace guardrails could not be read")
                .hasCause(cause);
        assertThatThrownBy(
            () -> AiUsageContextHolder.callWith(createContext(1L), () -> stream(chatModel, "Hello Jane")))
                .isInstanceOf(GuardrailsException.class);
        assertThatThrownBy(() -> call(chatModel, "Hello Jane")).isInstanceOf(GuardrailsException.class);
        assertThat(echoingChatModel.prompts).isEmpty();
    }

    @Test
    void testOneModelUsesThePolicyOfEachWorkspace() {
        ChatModel chatModel = guard(
            guardrailsTarget -> Optional.of(
                new HidingWorkspaceGuardrails(Long.valueOf(1)
                    .equals(guardrailsTarget.workspaceId()) ? "Jane" : "Joe")));

        AiUsageContextHolder.callWith(createContext(1L), () -> call(chatModel, "Jane and Joe"));
        AiUsageContextHolder.callWith(createContext(2L), () -> call(chatModel, "Jane and Joe"));
        AiUsageContextHolder.callWith(createContext(1L), () -> call(chatModel, "Jane and Joe"));

        assertThat(echoingChatModel.prompts).containsExactly(
            "[HIDDEN] and Joe", "Jane and [HIDDEN]", "[HIDDEN] and Joe");
    }

    @Test
    void testOneModelUsesThePolicyOfEachTenantForTheSameWorkspaceId() {
        ChatModel chatModel = guard(
            guardrailsTarget -> Optional.of(new HidingWorkspaceGuardrails(TenantContext.getCurrentTenantId())));

        TenantContext.runWithTenantId(
            "first", () -> AiUsageContextHolder.callWith(createContext(1L), () -> call(chatModel, "first second")));
        TenantContext.runWithTenantId(
            "second", () -> AiUsageContextHolder.callWith(createContext(1L), () -> call(chatModel, "first second")));

        assertThat(echoingChatModel.prompts).containsExactly("[HIDDEN] second", "first [HIDDEN]");
    }

    @Test
    void testRunReadsItsPolicyOnce() {
        AtomicInteger lookups = new AtomicInteger();
        ChatModel chatModel = guard(guardrailsTarget -> {
            lookups.incrementAndGet();

            return Optional.of(new HidingWorkspaceGuardrails("Jane"));
        });

        AiUsageContext aiUsageContext = createContext(1L);

        AiUsageContextHolder.callWith(aiUsageContext, () -> call(chatModel, "Jane"));
        AiUsageContextHolder.callWith(aiUsageContext.withProvider("openAi"), () -> stream(chatModel, "Jane"));

        assertThat(lookups).hasValue(1);

        AiUsageContextHolder.callWith(createContext(1L), () -> call(chatModel, "Jane"));

        assertThat(lookups).hasValue(2);
    }

    @Test
    void testRunStopsAfterAGuardrailFailure() {
        GuardrailsException guardrailsException = new GuardrailsException("blocked");
        ChatModel chatModel = guard(guardrailsTarget -> Optional.of(new HidingWorkspaceGuardrails("Jane")));

        AiUsageContext aiUsageContext = createContext(1L);

        echoingChatModel.failure = guardrailsException;

        assertThatThrownBy(() -> AiUsageContextHolder.callWith(aiUsageContext, () -> stream(chatModel, "Hello")))
            .isSameAs(guardrailsException);

        echoingChatModel.failure = null;

        assertThatThrownBy(() -> AiUsageContextHolder.callWith(aiUsageContext, () -> call(chatModel, "Hello")))
            .isSameAs(guardrailsException);
        assertThat(AiUsageContextHolder.callWith(createContext(1L), () -> call(chatModel, "Hello")))
            .isEqualTo("Hello");
    }

    private static String call(ChatModel chatModel, String text) {
        return getText(chatModel.call(new Prompt(text)));
    }

    private static AiUsageContext createContext(long workspaceId) {
        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.AI_HUB);

        return builder.workspaceId(workspaceId)
            .build();
    }

    private static String getText(ChatResponse chatResponse) {
        Generation generation = Objects.requireNonNull(chatResponse.getResult());

        AssistantMessage assistantMessage = generation.getOutput();

        return String.valueOf(assistantMessage.getText());
    }

    private ChatModel guard(
        Function<GuardrailsTarget, Optional<WorkspaceGuardrails>> function) {

        return CatalogGuardedChatModel.of(echoingChatModel, List.of(new TargetedGuardrailsProvider(function)));
    }

    private static String stream(ChatModel chatModel, String text) {
        return String.valueOf(
            chatModel.stream(new Prompt(text))
                .map(CatalogGuardedChatModelTest::getText)
                .collect(Collectors.joining())
                .block());
    }

    private static final class EchoingChatModel implements ChatModel {

        private @Nullable RuntimeException failure;
        private final List<String> prompts = new ArrayList<>();

        @Override
        public ChatResponse call(Prompt prompt) {
            if (failure != null) {
                throw failure;
            }

            prompts.add(prompt.getContents());

            return new ChatResponse(List.of(new Generation(new AssistantMessage(prompt.getContents()))));
        }

        @Override
        public Flux<ChatResponse> stream(Prompt prompt) {
            return Flux.defer(() -> Flux.just(call(prompt)));
        }
    }
}
