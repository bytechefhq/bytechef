/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.AgentSubscriberParams;
import com.agui.core.agent.RunAgentInput;
import com.agui.core.event.BaseEvent;
import com.agui.core.event.RunErrorEvent;
import com.agui.core.event.TextMessageContentEvent;
import com.agui.core.event.ToolCallArgsEvent;
import com.agui.core.event.ToolCallResultEvent;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.BaseMessage;
import com.agui.core.message.UserMessage;
import com.agui.core.state.State;
import com.agui.spring.ai.SpringAIAgent;
import com.bytechef.ai.copilot.agent.CopilotSpringAIAgent;
import com.bytechef.ai.copilot.constant.CopilotConstants;
import com.bytechef.ai.tool.advisor.ToolCallBudget;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.ai.guardrails.domain.BlockingMode;
import com.bytechef.ee.platform.ai.guardrails.domain.WorkspaceGuardrailsSettings;
import com.bytechef.ee.platform.ai.guardrails.service.WorkspaceGuardrailsSettingsService;
import com.bytechef.ee.platform.job.workspace.JobPrincipalWorkspaceAccessor;
import com.bytechef.ee.platform.job.workspace.JobPrincipalWorkspaceResolver;
import com.bytechef.platform.ai.guardrails.CatalogGuardedChatModel;
import com.bytechef.platform.ai.usage.AiUsageContextThreadLocalAccessor;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.micrometer.context.ContextRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.beans.factory.ObjectProvider;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Hooks;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CopilotAgentGuardrailsTest {

    private static final Logger log = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);

    private static final String DEFINITION = "{\"definition\":\"%s\"}";
    private static final String HELPER_TOOL_NAME = "buildWorkflow";
    private static final String LISTED_TOOL_NAME = "updateWorkflow";
    private static final String SECRET = "AKIAIOSFODNN7EXAMPLE";
    private static final Pattern TOKEN_PATTERN = Pattern.compile("\\[REDACTED_SECRET_\\d+_[a-z0-9]{8}]");
    private static final String UNLISTED_TOOL_NAME = "sendMessage";
    private static final long WORKSPACE_ID = 7L;

    private final ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

    private WorkspaceGuardrailsProviderImpl workspaceGuardrailsProvider;

    @BeforeEach
    void beforeEach() {
        ContextRegistry contextRegistry = ContextRegistry.getInstance();

        contextRegistry.registerThreadLocalAccessor(new AiUsageContextThreadLocalAccessor());

        Hooks.enableAutomaticContextPropagation();

        listAppender.start();
        log.addAppender(listAppender);

        JobPrincipalWorkspaceAccessor jobPrincipalWorkspaceAccessor = mock(JobPrincipalWorkspaceAccessor.class);
        WorkspaceGuardrailsSettingsService workspaceGuardrailsSettingsService = mock(
            WorkspaceGuardrailsSettingsService.class);

        when(workspaceGuardrailsSettingsService.fetchWorkspaceGuardrailsSettings(WORKSPACE_ID)).thenReturn(
            Optional.of(new WorkspaceGuardrailsSettings(true, true, false, List.of(), BlockingMode.BLOCK)));

        workspaceGuardrailsProvider = new WorkspaceGuardrailsProviderImpl(
            new ApplicationProperties(), mock(ObjectProvider.class), new GuardrailsMetrics(mock(ObjectProvider.class)),
            jobPrincipalWorkspaceAccessor, new JobPrincipalWorkspaceResolver(jobPrincipalWorkspaceAccessor),
            JsonMapper.builder()
                .build(),
            workspaceGuardrailsSettingsService);
    }

    @AfterEach
    void afterEach() {
        log.detachAppender(listAppender);

        Hooks.disableAutomaticContextPropagation();
    }

    @Test
    void testUnlistedToolWithAHiddenSecretIsNotRun() throws Exception {
        RecordingToolCallback recordingToolCallback = new RecordingToolCallback(UNLISTED_TOOL_NAME, _ -> "sent");
        ScriptedChatModel scriptedChatModel = ScriptedChatModel.calling(UNLISTED_TOOL_NAME);

        List<BaseEvent> events = run(scriptedChatModel, recordingToolCallback);

        assertThat(recordingToolCallback.toolInputs).isEmpty();
        assertThat(scriptedChatModel.prompts).hasSize(2)
            .last()
            .asString()
            .contains("The tool was not run because its arguments contain a label that stands for a secret");
        assertSecretStaysHidden(events, scriptedChatModel);
    }

    @Test
    void testListedToolGetsTheSecretAndNothingElseDoes() throws Exception {
        RecordingToolCallback recordingToolCallback = new RecordingToolCallback(
            LISTED_TOOL_NAME, toolInput -> "{\"saved\":" + toolInput + "}");
        ScriptedChatModel scriptedChatModel = ScriptedChatModel.calling(LISTED_TOOL_NAME);

        List<BaseEvent> events = run(scriptedChatModel, recordingToolCallback);

        assertThat(recordingToolCallback.toolInputs).containsExactly(DEFINITION.formatted(SECRET));
        assertThat(events).filteredOn(ToolCallArgsEvent.class::isInstance)
            .singleElement()
            .extracting(event -> ((ToolCallArgsEvent) event).getDelta())
            .asString()
            .containsPattern(TOKEN_PATTERN);
        assertThat(events).filteredOn(ToolCallResultEvent.class::isInstance)
            .singleElement()
            .extracting(event -> ((ToolCallResultEvent) event).getContent())
            .asString()
            .containsPattern(TOKEN_PATTERN);
        assertSecretStaysHidden(events, scriptedChatModel);
    }

    @Test
    void testErrorOfAListedToolThatRepeatsTheSecretIsHidden() throws Exception {
        RecordingToolCallback recordingToolCallback = new RecordingToolCallback(
            LISTED_TOOL_NAME, toolInput -> {
                throw new ToolExecutionException(
                    ToolDefinition.builder()
                        .name(LISTED_TOOL_NAME)
                        .description(LISTED_TOOL_NAME)
                        .inputSchema("{}")
                        .build(),
                    new IllegalArgumentException("Cannot save " + toolInput, new IllegalStateException(toolInput)));
            });
        ScriptedChatModel scriptedChatModel = ScriptedChatModel.calling(LISTED_TOOL_NAME);

        List<BaseEvent> events = run(scriptedChatModel, recordingToolCallback);

        assertThat(recordingToolCallback.toolInputs).hasSize(1);
        assertThat(events).filteredOn(ToolCallResultEvent.class::isInstance)
            .singleElement()
            .extracting(event -> ((ToolCallResultEvent) event).getContent())
            .asString()
            .contains("Cannot save");
        assertThat(scriptedChatModel.prompts).hasSize(2)
            .last()
            .asString()
            .contains("Cannot save");
        assertSecretStaysHidden(events, scriptedChatModel);
    }

    @Test
    void testUnexpectedErrorOfAListedToolThatRepeatsTheSecretIsHidden() throws Exception {
        RecordingToolCallback recordingToolCallback = new RecordingToolCallback(
            LISTED_TOOL_NAME, toolInput -> {
                throw new IllegalArgumentException("Cannot save " + toolInput, new IllegalStateException(toolInput));
            });
        ScriptedChatModel scriptedChatModel = ScriptedChatModel.calling(LISTED_TOOL_NAME);

        List<BaseEvent> events = run(scriptedChatModel, recordingToolCallback);

        assertThat(recordingToolCallback.toolInputs).hasSize(1);
        assertThat(events).filteredOn(RunErrorEvent.class::isInstance)
            .hasSize(1);
        assertSecretIsNowhere(events, scriptedChatModel);
    }

    @Test
    void testHelperRunsOnlyAListedToolWithTheSecret() throws Exception {
        RecordingToolCallback listedToolCallback = new RecordingToolCallback(
            LISTED_TOOL_NAME, toolInput -> "Saved " + toolInput);
        RecordingToolCallback unlistedToolCallback = new RecordingToolCallback(UNLISTED_TOOL_NAME, _ -> "sent");
        ScriptedChatModel helperChatModel = new ScriptedChatModel(prompt -> switch (prompt.round()) {
            case 1 -> toolCall(UNLISTED_TOOL_NAME, prompt.token());
            case 2 -> toolCall(LISTED_TOOL_NAME, prompt.token());
            default -> text("The helper saved " + prompt.token());
        });

        ChatClient.Builder chatClientBuilder = ToolCallBudget.chatClientBuilder(guard(helperChatModel));

        ChatClient chatClient = chatClientBuilder.build();

        RecordingToolCallback helperToolCallback = new RecordingToolCallback(
            "listWorkflows", _ -> String.valueOf(
                chatClient.prompt("Save the key " + SECRET)
                    .toolCallbacks(listedToolCallback, unlistedToolCallback)
                    .call()
                    .content()));

        ScriptedChatModel scriptedChatModel = new ScriptedChatModel(
            prompt -> prompt.round() == 1 ? toolCall("listWorkflows", "none") : text("Done."));

        List<BaseEvent> events = run(scriptedChatModel, helperToolCallback);

        assertThat(unlistedToolCallback.toolInputs).isEmpty();
        assertThat(listedToolCallback.toolInputs).containsExactly(DEFINITION.formatted(SECRET));
        assertThat(helperChatModel.prompts).hasSize(3)
            .noneMatch(prompt -> prompt.contains(SECRET));
        assertSecretStaysHidden(events, scriptedChatModel);
    }

    @Test
    void testBuildingHelperGetsTheLabelAndItsSavingToolTheSecret() throws Exception {
        RecordingToolCallback listedToolCallback = new RecordingToolCallback(
            LISTED_TOOL_NAME, toolInput -> "Saved " + toolInput);
        RecordingToolCallback unlistedToolCallback = new RecordingToolCallback(UNLISTED_TOOL_NAME, _ -> "sent");
        ScriptedChatModel helperChatModel = new ScriptedChatModel(prompt -> switch (prompt.round()) {
            case 1 -> toolCall(UNLISTED_TOOL_NAME, prompt.token());
            case 2 -> toolCall(LISTED_TOOL_NAME, prompt.token());
            default -> text("The helper saved " + prompt.token());
        });

        ChatClient.Builder chatClientBuilder = ToolCallBudget.chatClientBuilder(guard(helperChatModel));

        ChatClient chatClient = chatClientBuilder.build();

        RecordingToolCallback helperToolCallback = new RecordingToolCallback(
            HELPER_TOOL_NAME,
            toolInput -> chatClient.prompt("Build with " + toolInput)
                .toolCallbacks(listedToolCallback, unlistedToolCallback)
                .call()
                .content() + " as " + listedToolCallback.toolInputs);

        ScriptedChatModel scriptedChatModel = ScriptedChatModel.calling(HELPER_TOOL_NAME);

        List<BaseEvent> events = run(scriptedChatModel, helperToolCallback);

        assertThat(helperToolCallback.toolInputs).singleElement()
            .asString()
            .doesNotContain(SECRET)
            .containsPattern(TOKEN_PATTERN);
        assertThat(unlistedToolCallback.toolInputs).isEmpty();
        assertThat(listedToolCallback.toolInputs).containsExactly(DEFINITION.formatted(SECRET));
        assertThat(helperChatModel.prompts).hasSize(3)
            .noneMatch(prompt -> prompt.contains(SECRET));
        assertThat(events).filteredOn(ToolCallResultEvent.class::isInstance)
            .singleElement()
            .extracting(event -> ((ToolCallResultEvent) event).getContent())
            .asString()
            .contains("The helper saved")
            .containsPattern(TOKEN_PATTERN);
        assertSecretStaysHidden(events, scriptedChatModel);
    }

    @Test
    void testBuildingHelperCannotSaveADefinitionWithAnInventedLabel() throws Exception {
        RecordingToolCallback listedToolCallback = new RecordingToolCallback(
            LISTED_TOOL_NAME, toolInput -> "Saved " + toolInput);
        ScriptedChatModel helperChatModel = new ScriptedChatModel(
            prompt -> prompt.round() == 1
                ? toolCall(LISTED_TOOL_NAME, "[REDACTED_SECRET_99_0a1b2c3d]") : text("Nothing was saved."));

        ChatClient.Builder chatClientBuilder = ToolCallBudget.chatClientBuilder(guard(helperChatModel));

        ChatClient chatClient = chatClientBuilder.build();

        RecordingToolCallback helperToolCallback = new RecordingToolCallback(
            HELPER_TOOL_NAME,
            toolInput -> String.valueOf(
                chatClient.prompt("Build with " + toolInput)
                    .toolCallbacks(listedToolCallback)
                    .call()
                    .content()));

        ScriptedChatModel scriptedChatModel = ScriptedChatModel.calling(HELPER_TOOL_NAME);

        List<BaseEvent> events = run(scriptedChatModel, helperToolCallback);

        assertThat(helperToolCallback.toolInputs).hasSize(1);
        assertThat(listedToolCallback.toolInputs).isEmpty();
        assertThat(helperChatModel.prompts).hasSize(2)
            .last()
            .asString()
            .contains("The tool was not run because its arguments contain a label that stands for a secret");
        assertSecretStaysHidden(events, scriptedChatModel);
    }

    private void assertSecretStaysHidden(List<BaseEvent> events, ScriptedChatModel scriptedChatModel) {
        assertThat(events).noneMatch(RunErrorEvent.class::isInstance);
        assertSecretIsNowhere(events, scriptedChatModel);
    }

    private void assertSecretIsNowhere(List<BaseEvent> events, ScriptedChatModel scriptedChatModel) {
        assertThat(events).extracting(CopilotAgentGuardrailsTest::getContent)
            .noneMatch(content -> content.contains(SECRET));
        assertThat(scriptedChatModel.prompts).noneMatch(prompt -> prompt.contains(SECRET));
        assertThat(List.copyOf(listAppender.list)).extracting(CopilotAgentGuardrailsTest::getLoggedText)
            .noneMatch(loggedText -> loggedText.contains(SECRET));
    }

    private static String getContent(BaseEvent event) {
        return switch (event) {
            case RunErrorEvent runErrorEvent -> runErrorEvent.getError();
            case TextMessageContentEvent textMessageContentEvent -> textMessageContentEvent.getDelta();
            case ToolCallArgsEvent toolCallArgsEvent -> toolCallArgsEvent.getDelta();
            case ToolCallResultEvent toolCallResultEvent -> toolCallResultEvent.getContent();
            default -> "";
        };
    }

    private static String getLoggedText(ILoggingEvent loggingEvent) {
        List<String> texts = new ArrayList<>();

        texts.add(loggingEvent.getFormattedMessage());

        for (var throwableProxy = loggingEvent.getThrowableProxy(); throwableProxy != null; throwableProxy =
            throwableProxy.getCause()) {

            texts.add(String.valueOf(throwableProxy.getMessage()));
        }

        return String.join(" ", texts);
    }

    private ChatModel guard(ChatModel chatModel) {
        return CatalogGuardedChatModel.of(chatModel, List.of(workspaceGuardrailsProvider));
    }

    private List<BaseEvent> run(ChatModel chatModel, ToolCallback toolCallback) throws Exception {
        SpringAIAgent.Builder builder = SpringAIAgent.builder()
            .agentId("test")
            .chatModel(guard(chatModel))
            .systemMessage("system")
            .state(new State())
            .toolCallback(toolCallback);

        TestCopilotAgent testCopilotAgent = new TestCopilotAgent(builder);

        testCopilotAgent.setWorkspaceGuardrailsProviders(List.of(workspaceGuardrailsProvider));

        State state = new State();

        state.set(CopilotConstants.STATE_TENANT_ID, "public");
        state.set(CopilotConstants.STATE_WORKSPACE_ID, WORKSPACE_ID);

        UserMessage userMessage = new UserMessage();

        userMessage.setId("message-1");
        userMessage.setContent("Use the key " + SECRET);

        List<BaseMessage> messages = new ArrayList<>(List.of(userMessage));
        List<BaseEvent> events = new CopyOnWriteArrayList<>();
        CountDownLatch finalized = new CountDownLatch(1);

        testCopilotAgent.start(
            new RunAgentInput("thread", "run", state, messages, List.of(), List.of(), null),
            new AgentSubscriber() {

                @Override
                public void onEvent(BaseEvent event) {
                    events.add(event);
                }

                @Override
                public void onRunFinalized(AgentSubscriberParams agentSubscriberParams) {
                    finalized.countDown();
                }
            });

        assertThat(finalized.await(30, TimeUnit.SECONDS)).isTrue();

        return events;
    }

    private static ChatResponse text(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    private static ChatResponse toolCall(String toolName, String token) {
        AssistantMessage assistantMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(
                List.of(
                    new AssistantMessage.ToolCall("call-1", "function", toolName, DEFINITION.formatted(token))))
            .build();

        return new ChatResponse(List.of(new Generation(assistantMessage)));
    }

    private static final class RecordingToolCallback implements ToolCallback {

        private final UnaryOperator<String> tool;
        private final List<String> toolInputs = new CopyOnWriteArrayList<>();
        private final String toolName;

        private RecordingToolCallback(String toolName, UnaryOperator<String> tool) {
            this.tool = tool;
            this.toolName = toolName;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder()
                .name(toolName)
                .description(toolName)
                .inputSchema("{\"type\":\"object\",\"properties\":{\"definition\":{\"type\":\"string\"}}}")
                .build();
        }

        @Override
        public String call(String toolInput) {
            toolInputs.add(toolInput);

            return tool.apply(toolInput);
        }
    }

    private static final class ScriptedChatModel implements ChatModel {

        private final List<String> prompts = new CopyOnWriteArrayList<>();
        private final Function<ScriptedPrompt, ChatResponse> script;

        private ScriptedChatModel(Function<ScriptedPrompt, ChatResponse> script) {
            this.script = script;
        }

        private static ScriptedChatModel calling(String toolName) {
            return new ScriptedChatModel(
                prompt -> prompt.round() == 1 ? toolCall(toolName, prompt.token()) : text("Used " + prompt.token()));
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            String text = prompt.getInstructions()
                .stream()
                .map(String::valueOf)
                .collect(Collectors.joining("\n"));

            prompts.add(text);

            Matcher matcher = TOKEN_PATTERN.matcher(text);

            return script.apply(new ScriptedPrompt(prompts.size(), matcher.find() ? matcher.group() : "none"));
        }

        @Override
        public Flux<ChatResponse> stream(Prompt prompt) {
            return Flux.defer(() -> Flux.just(call(prompt)));
        }

        @Override
        public ChatOptions getOptions() {
            return ToolCallingChatOptions.builder()
                .build();
        }
    }

    private record ScriptedPrompt(int round, String token) {
    }

    private static final class TestCopilotAgent extends CopilotSpringAIAgent {

        private TestCopilotAgent(SpringAIAgent.Builder builder) throws AGUIException {
            super(builder, null);
        }

        private void start(RunAgentInput runAgentInput, AgentSubscriber agentSubscriber) {
            run(runAgentInput, agentSubscriber);
        }
    }
}
