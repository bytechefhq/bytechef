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

package com.bytechef.component.ai.agent.action;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.ai.guardrails.AgentGuardrails;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrails;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.definition.ai.agent.ChatMemoryFunction;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import reactor.core.publisher.Flux;

/**
 * @author Ivica Cardic
 */
class GuardedChatMemoryTest {

    private static final String CONVERSATION_ID = "conversation-1";
    private static final String EMAIL = "jane@acme.com";
    private static final String LABEL = "[REDACTED_EMAIL_ADDRESS]";
    private static final String OTHER_EMAIL = "john@acme.com";
    private static final SystemMessage SYSTEM_MESSAGE = new SystemMessage("Owner: " + EMAIL);

    private final AdvisorChain advisorChain = mock(AdvisorChain.class);
    private final SessionService sessionService = DefaultSessionService.builder()
        .sessionRepository(InMemorySessionRepository.builder()
            .build())
        .build();

    @Test
    void testMemoryOutsideTheToolLoopStoresLabels() {
        ChatMemory chatMemory = MessageWindowChatMemory.builder()
            .build();

        BaseAdvisor firstAdvisor = guardMemory(createMessageAdvisor(chatMemory), true);

        assertThat(before(firstAdvisor, SYSTEM_MESSAGE, new UserMessage("Mail " + EMAIL))).containsExactly(
            SYSTEM_MESSAGE.getText(), "Mail " + EMAIL);

        ChatClientResponse chatClientResponse = after(firstAdvisor, new AssistantMessage("Sent to " + EMAIL));

        assertThat(getReply(chatClientResponse)).isEqualTo("Sent to " + EMAIL);

        BaseAdvisor secondAdvisor = guardMemory(createMessageAdvisor(chatMemory), true);

        assertThat(before(secondAdvisor, SYSTEM_MESSAGE, new UserMessage("Mail " + OTHER_EMAIL))).containsExactly(
            SYSTEM_MESSAGE.getText(), "Mail " + LABEL, "Sent to " + LABEL, "Mail " + OTHER_EMAIL);

        assertThat(chatMemory.get(CONVERSATION_ID)).extracting(Message::getText)
            .containsExactly("Mail " + LABEL, "Sent to " + LABEL, "Mail " + LABEL);
    }

    @Test
    void testMemoryInsideTheToolLoopStoresLabelsButTheRunKeepsItsValues() {
        BaseAdvisor firstAdvisor = guardMemory(createSessionAdvisor(), true);

        before(firstAdvisor, SYSTEM_MESSAGE, new UserMessage("Mail the owner"));
        after(firstAdvisor, toolCall("find", "{}"));
        before(firstAdvisor, SYSTEM_MESSAGE, toolResponse("find", OTHER_EMAIL));
        after(firstAdvisor, new AssistantMessage("Sent to " + OTHER_EMAIL));

        BaseAdvisor secondAdvisor = guardMemory(createSessionAdvisor(), true);

        before(secondAdvisor, SYSTEM_MESSAGE, new UserMessage("Mail the owner"));
        after(secondAdvisor, toolCall("find", "{}"));

        assertThat(before(secondAdvisor, SYSTEM_MESSAGE, toolResponse("find", EMAIL))).containsExactly(
            SYSTEM_MESSAGE.getText(), "Mail the owner", "{}", LABEL, "Sent to " + LABEL, "Mail the owner", "{}",
            EMAIL);

        after(secondAdvisor, toolCall("send", EMAIL));

        assertThat(before(secondAdvisor, SYSTEM_MESSAGE, toolResponse("send", "ok"))).containsExactly(
            SYSTEM_MESSAGE.getText(), "Mail the owner", "{}", LABEL, "Sent to " + LABEL, "Mail the owner", "{}",
            EMAIL, EMAIL, "ok");

        after(secondAdvisor, new AssistantMessage("Sent to " + EMAIL));

        assertThat(sessionService.getMessages(CONVERSATION_ID)).flatExtracting(GuardedChatMemoryTest::getTexts)
            .hasSize(10)
            .noneMatch(text -> text.contains(EMAIL) || text.contains(OTHER_EMAIL));
    }

    @Test
    void testStreamedReplyIsStoredWithLabels() {
        StreamAdvisorChain streamAdvisorChain = mock(StreamAdvisorChain.class);

        when(streamAdvisorChain.nextStream(any())).thenReturn(
            Flux.just("Sent to jane", "@acme.com")
                .map(text -> createResponse(new AssistantMessage(text))));

        BaseAdvisor advisor = guardMemory(createSessionAdvisor(), true);

        List<ChatClientResponse> chatClientResponses = advisor.adviseStream(
            createRequest(new UserMessage("Mail " + EMAIL)), streamAdvisorChain)
            .collectList()
            .block();

        assertThat(Objects.requireNonNull(chatClientResponses)).extracting(GuardedChatMemoryTest::getReply)
            .containsExactly("Sent to jane", "@acme.com");
        assertThat(sessionService.getMessages(CONVERSATION_ID)).extracting(Message::getText)
            .containsExactly("Mail " + LABEL, "Sent to " + LABEL);
    }

    @Test
    void testPolicyIsLookedUpWithTheWorkflowOfAnyJobContext() {
        WorkspaceGuardrailsProvider workspaceGuardrailsProvider = mock(WorkspaceGuardrailsProvider.class);

        ActionContext jobActionContext = mock(
            ActionContext.class, withSettings().extraInterfaces(JobContextAware.class));

        when(((JobContextAware) jobActionContext).getWorkflowId()).thenReturn("workflow1");

        AgentGuardrails.of(List.of(workspaceGuardrailsProvider), jobActionContext);
        AgentGuardrails.of(List.of(workspaceGuardrailsProvider), mock(ActionContext.class));

        verify(workspaceGuardrailsProvider).getWorkspaceGuardrails(null, null, "workflow1");
        verify(workspaceGuardrailsProvider).getWorkspaceGuardrails(null, null, null);
    }

    @Test
    void testResumedTurnWorksWithAMemoryStoredBeforeThePolicy() {
        UserMessage userMessage = new UserMessage("Mail " + EMAIL);
        AssistantMessage toolCallMessage = toolCall("send", EMAIL);

        sessionService.create(CreateSessionRequest.builder()
            .id(CONVERSATION_ID)
            .userId("user-1")
            .build());

        for (Message message : List.of(userMessage, toolCallMessage)) {
            sessionService.appendEvent(SessionEvent.builder()
                .sessionId(CONVERSATION_ID)
                .message(message)
                .build());
        }

        BaseAdvisor advisor = guardMemory(createSessionAdvisor(), true);

        List<String> texts = before(advisor, userMessage, toolCallMessage, toolResponse("send", "ok " + EMAIL));

        assertThat(texts).endsWith("Mail " + EMAIL, EMAIL, "ok " + EMAIL)
            .filteredOn(EMAIL::equals)
            .hasSize(1);

        List<Message> storedMessages = sessionService.getMessages(CONVERSATION_ID);

        assertThat(getTexts(storedMessages.getLast())).containsExactly("ok " + LABEL);
    }

    @Test
    void testMemoryIsNotWrappedWhenNothingIsRedacted() {
        BaseAdvisor memoryAdvisor = createSessionAdvisor();

        assertThat(guardMemory(memoryAdvisor, false)).isSameAs(memoryAdvisor);
    }

    private ChatClientResponse after(BaseAdvisor advisor, AssistantMessage assistantMessage) {
        return advisor.after(createResponse(assistantMessage), advisorChain);
    }

    private List<String> before(BaseAdvisor advisor, Message... messages) {
        ChatClientRequest chatClientRequest = advisor.before(createRequest(messages), advisorChain);

        Prompt prompt = chatClientRequest.prompt();

        return prompt.getInstructions()
            .stream()
            .flatMap(message -> getTexts(message).stream())
            .toList();
    }

    private static BaseAdvisor createMessageAdvisor(ChatMemory chatMemory) {
        return MessageChatMemoryAdvisor.builder(chatMemory)
            .build();
    }

    private static ChatClientRequest createRequest(Message... messages) {
        return ChatClientRequest.builder()
            .prompt(new Prompt(List.of(messages)))
            .context(Map.of(ChatMemory.CONVERSATION_ID, CONVERSATION_ID))
            .build();
    }

    private static ChatClientResponse createResponse(AssistantMessage assistantMessage) {
        return ChatClientResponse.builder()
            .chatResponse(new ChatResponse(List.of(new Generation(assistantMessage))))
            .context(Map.of(ChatMemory.CONVERSATION_ID, CONVERSATION_ID))
            .build();
    }

    private BaseAdvisor createSessionAdvisor() {
        return SessionMemoryAdvisor.builder(sessionService)
            .defaultUserId("user-1")
            .order(ChatMemoryFunction.TOOL_MESSAGE_PERSISTENCE_ADVISOR_ORDER)
            .build();
    }

    private static String getReply(ChatClientResponse chatClientResponse) {
        ChatResponse chatResponse = Objects.requireNonNull(chatClientResponse.chatResponse());

        Generation generation = Objects.requireNonNull(chatResponse.getResult());

        AssistantMessage assistantMessage = generation.getOutput();

        return Objects.requireNonNull(assistantMessage.getText());
    }

    private static List<String> getTexts(Message message) {
        return switch (message) {
            case AssistantMessage assistantMessage when assistantMessage.hasToolCalls() ->
                assistantMessage.getToolCalls()
                    .stream()
                    .map(AssistantMessage.ToolCall::arguments)
                    .toList();
            case ToolResponseMessage toolResponseMessage -> toolResponseMessage.getResponses()
                .stream()
                .map(ToolResponseMessage.ToolResponse::responseData)
                .toList();
            default -> List.of(Objects.requireNonNull(message.getText()));
        };
    }

    private static BaseAdvisor guardMemory(BaseAdvisor memoryAdvisor, boolean memoryRedacted) {
        AgentGuardrails agentGuardrails = AgentGuardrails.of(
            List.of(
                (platformType, jobPrincipalId, workflowId) -> Optional.of(new LabellingGuardrails(memoryRedacted))),
            mock(ActionContext.class));

        return agentGuardrails.guardMemory(memoryAdvisor);
    }

    private static AssistantMessage toolCall(String name, String arguments) {
        return AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new AssistantMessage.ToolCall("", "function", name, arguments)))
            .build();
    }

    private static ToolResponseMessage toolResponse(String name, String responseData) {
        return ToolResponseMessage.builder()
            .responses(List.of(new ToolResponseMessage.ToolResponse("", name, responseData)))
            .build();
    }

    private record LabellingGuardrails(boolean memoryRedacted) implements WorkspaceGuardrails {

        @Override
        public Optional<String> checkToolInput(String toolInput) {
            return Optional.empty();
        }

        @Override
        public List<Message> checkUserMessages(List<Message> messages) {
            return messages;
        }

        @Override
        public ChatModel guard(ChatModel chatModel, boolean jsonResponse) {
            return chatModel;
        }

        @Override
        public boolean isMemoryRedacted() {
            return memoryRedacted;
        }

        @Override
        public List<Message> redactForMemory(List<Message> messages) {
            return messages.stream()
                .map(LabellingGuardrails::redact)
                .toList();
        }

        private static String redact(String text) {
            return text.replace(OTHER_EMAIL, LABEL)
                .replace(EMAIL, LABEL);
        }

        private static Message redact(Message message) {
            return switch (message) {
                case AssistantMessage assistantMessage when assistantMessage.hasToolCalls() -> {
                    AssistantMessage.ToolCall toolCall = assistantMessage.getToolCalls()
                        .getFirst();

                    yield toolCall(toolCall.name(), redact(toolCall.arguments()));
                }
                case AssistantMessage assistantMessage -> new AssistantMessage(
                    redact(Objects.requireNonNull(assistantMessage.getText())));
                case ToolResponseMessage toolResponseMessage -> {
                    ToolResponseMessage.ToolResponse toolResponse = toolResponseMessage.getResponses()
                        .getFirst();

                    yield toolResponse(toolResponse.name(), redact(toolResponse.responseData()));
                }
                default -> new UserMessage(redact(Objects.requireNonNull(message.getText())));
            };
        }
    }
}
