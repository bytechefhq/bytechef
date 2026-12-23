/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.agent.ChatModelUnavailableException;
import com.bytechef.ai.agent.tool.AgentTypeProvider;
import com.bytechef.ai.agent.tool.CurrentAgentContext;
import com.bytechef.ai.agent.tool.CurrentAgentContext.AgentBinding;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDiffDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSummaryDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.app.tool.config.ByteChefAppUiAgentToolContributorConfiguration;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.core.io.ClassPathResource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ByteChefAppUiAgentToolCallbackTest {

    private static final long APP_ID = 5;
    private static final long OTHER_APP_ID = 6;
    private static final String SHA_256 = "a".repeat(64);
    private static final String SAVED_SHA_256 = "b".repeat(64);
    private static final String SOURCE = "export default function App() { return null; }";
    private static final long WORKSPACE_ID = 2;

    private final ByteChefAppBuilderFacade byteChefAppBuilderFacade = mock(ByteChefAppBuilderFacade.class);
    private final ByteChefAppSourceFacade byteChefAppSourceFacade = mock(ByteChefAppSourceFacade.class);
    private final ScriptedChatModel chatModel = new ScriptedChatModel();
    private final SubAgentChatModelResolver chatModelResolver = mock(SubAgentChatModelResolver.class);

    private @Nullable String acceptedSha256 = SHA_256;

    @BeforeEach
    void beforeEach() {
        when(byteChefAppBuilderFacade.getApps(WORKSPACE_ID)).thenReturn(
            List.of(new ByteChefAppSummaryDTO(APP_ID, 7, "Requests", List.of())));
        when(byteChefAppBuilderFacade.getState(APP_ID)).thenAnswer(invocation -> newState(acceptedSha256));
        when(byteChefAppSourceFacade.getDraftDiff(APP_ID)).thenAnswer(
            invocation -> acceptedSha256 == null ? null : newDiff(true));
        when(byteChefAppSourceFacade.saveSource(anyLong(), anyString(), any())).thenAnswer(invocation -> {
            if (!Objects.equals(acceptedSha256, invocation.getArgument(2))) {
                throw new ConfigurationException(
                    "The source of app 5 changed since it was read", AppErrorType.SOURCE_CHANGED);
            }

            acceptedSha256 = SAVED_SHA_256;

            return SAVED_SHA_256;
        });
    }

    @Test
    void testASavedSourceReturnsItsHash() {
        chatModel.callTool("getAppContext", Map.of());
        chatModel.callTool("saveAppSource", Map.of("source", SOURCE, "expectedSha256", SHA_256));
        chatModel.answer("Added a request form.");

        assertThat(call()).isEqualTo(
            Map.of("saved", true, "sourceSha256", SAVED_SHA_256, "summary", "Added a request form."));

        verify(byteChefAppSourceFacade).saveSource(APP_ID, SOURCE, SHA_256);
    }

    @Test
    void testTheFirstSourceOfANewAppIsSaved() {
        acceptedSha256 = null;

        chatModel.callTool("getAppContext", Map.of());
        chatModel.callTool("saveAppSource", Map.of("source", SOURCE));
        chatModel.answer("Wrote the first screen.");

        assertThat(call()).containsEntry("saved", true)
            .containsEntry("sourceSha256", SAVED_SHA_256);
    }

    @Test
    void testTheAppComesFromTheArgumentOfTheTool() {
        chatModel.callTool("saveAppSource", Map.of("appId", OTHER_APP_ID, "source", SOURCE, "expectedSha256", SHA_256));
        chatModel.answer("Done");

        Map<String, Object> context = new HashMap<>(newContext(Environment.DEVELOPMENT));

        context.put("bytechef.agentTool.byteChefAppId", OTHER_APP_ID);

        newToolCallback().call(newInput("Add a form"), new ToolContext(context));

        verify(byteChefAppSourceFacade).saveSource(APP_ID, SOURCE, SHA_256);

        assertThat(chatModel.toolContexts.getFirst()).containsEntry("bytechef.agentTool.byteChefAppId", APP_ID)
            .containsAllEntriesOf(newContext(Environment.DEVELOPMENT));
    }

    @Test
    void testAnUnchangedHashIsNotSavedWhateverTheModelClaims() {
        chatModel.answer("I saved the new source.");

        assertThat(call()).containsEntry("saved", false)
            .containsEntry("sourceSha256", SHA_256)
            .containsEntry("summary", "I saved the new source.");
    }

    @Test
    void testANewAppWithoutASaveHasNoHash() {
        acceptedSha256 = null;

        chatModel.answer("I could not do it.");

        assertThat(call()).containsEntry("saved", false)
            .containsEntry("sourceSha256", null);
    }

    @Test
    void testAnUnacceptedDraftIsRefusedBeforeAnyModelCall() {
        when(byteChefAppSourceFacade.getDraftDiff(APP_ID)).thenReturn(newDiff(false));

        assertRefusal(newContext(Environment.DEVELOPMENT), "Review", "app tab");
    }

    @Test
    void testAnAppOfAnotherWorkspaceIsRefusedBeforeAnyModelCall() {
        when(byteChefAppBuilderFacade.getApps(WORKSPACE_ID)).thenReturn(List.of());

        assertRefusal(newContext(Environment.DEVELOPMENT), "App 5 not found in the current workspace");
    }

    @ParameterizedTest
    @EnumSource(value = Environment.class, names = "DEVELOPMENT", mode = EnumSource.Mode.EXCLUDE)
    void testOtherEnvironmentsAreRefusedBeforeAnyModelCall(Environment environment) {
        assertRefusal(newContext(environment), "Apps are built in Development only");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "not-json", "{\"appId\":5}", "{\"appId\":5,\"request\":\" \"}", "{\"request\":\"Add a form\"}",
        "{\"appId\":\"five\",\"request\":\"Add a form\"}"
    })
    void testInvalidInputIsRefusedBeforeAnyModelCall(String toolInput) {
        String answer = newToolCallback().call(toolInput, new ToolContext(newContext(Environment.DEVELOPMENT)));

        assertThat(JsonUtils.readMap(answer)).containsOnlyKeys("error");
        assertThat(chatModel.prompts).isEmpty();
    }

    @Test
    void testAChangedSourceReachesTheSpecialistAndItCanRecover() {
        chatModel.callTool("getAppContext", Map.of());
        chatModel.callTool("saveAppSource", Map.of("source", SOURCE, "expectedSha256", "c".repeat(64)));
        chatModel.callTool("getAppContext", Map.of());
        chatModel.callTool("saveAppSource", Map.of("source", SOURCE, "expectedSha256", SHA_256));
        chatModel.answer("Added a form.");

        assertThat(call()).containsEntry("saved", true)
            .containsEntry("sourceSha256", SAVED_SHA_256);
        assertThat(getLastToolResponse(chatModel.prompts.get(2)))
            .contains("changed since it was read", "Call getAppContext again");
    }

    @Test
    void testARunOutOfToolCallsAfterASaveStillReportsTheSave() {
        chatModel.callTool("saveAppSource", Map.of("source", SOURCE, "expectedSha256", SHA_256));

        repeatGetAppContext();

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", true)
            .containsEntry("sourceSha256", SAVED_SHA_256);
        assertThat((String) answer.get("summary")).contains("tool call limit", "is kept");
    }

    @Test
    void testARunOutOfToolCallsWithoutASaveReportsNoSave() {
        repeatGetAppContext();

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", false)
            .containsEntry("sourceSha256", SHA_256);
        assertThat((String) answer.get("summary")).contains("tool call limit", "Nothing was saved");
    }

    @Test
    void testAFailureAfterASaveStillReportsTheSaveWithoutTheMessageOfTheFailure() {
        chatModel.callTool("saveAppSource", Map.of("source", SOURCE, "expectedSha256", SHA_256));
        chatModel.fail(new IllegalStateException("secret upstream detail"));

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", true)
            .containsEntry("sourceSha256", SAVED_SHA_256);
        assertThat((String) answer.get("summary")).contains("IllegalStateException", "is kept")
            .doesNotContain("secret upstream detail");
    }

    @Test
    void testAnUnreadableStateAfterTheRunIsNotReportedAsALostSource() {
        when(byteChefAppBuilderFacade.getState(APP_ID)).thenReturn(newState(SHA_256))
            .thenThrow(new IllegalStateException("database down"));

        chatModel.answer("Added a form.");

        Map<String, Object> answer = call();

        assertThat(answer).containsOnlyKeys("error");
        assertThat((String) answer.get("error")).contains("getByteChefApp", SHA_256);
    }

    @Test
    void testAnUnavailableModelReachesTheCaller() {
        when(chatModelResolver.resolve(any())).thenThrow(new ChatModelUnavailableException("No AI provider"));

        assertThatThrownBy(this::call).isInstanceOf(ChatModelUnavailableException.class);
    }

    @Test
    void testTheModelOfTheChatIsUsed() {
        ScriptedChatModel selectedChatModel = new ScriptedChatModel();

        when(chatModelResolver.resolve(any())).thenReturn(selectedChatModel);

        selectedChatModel.answer("Done");

        call();

        assertThat(selectedChatModel.prompts).hasSize(1);
        assertThat(chatModel.prompts).isEmpty();
        assertThat(getSystemText(selectedChatModel)).contains("# Writing a ByteChef app");
    }

    @Test
    void testALongSummaryIsCut() {
        chatModel.answer("x".repeat(5000));

        String summary = (String) call().get("summary");

        assertThat(summary).hasSize(1000)
            .endsWith("...");
    }

    @Test
    void testAnEmptyAnswerSaysSo() {
        chatModel.answer("");

        assertThat((String) call().get("summary")).isNotBlank();
    }

    @Test
    void testTheUsageOfTheSpecialistIsAttributedToIt() {
        chatModel.answer("Done");

        CurrentAgentContext.runWith(ByteChefAppAgentType.BUILD_BYTECHEF_APP_UI, null, this::call);

        AgentBinding agentBinding = chatModel.agentBindings.getFirst();

        assertThat(agentBinding.agentName()).isEqualTo(ByteChefAppAgentType.BUILD_BYTECHEF_APP_UI);
        assertThat(agentBinding.parentAgent()).isEqualTo(ByteChefAppAgentType.BUILD_BYTECHEF_APP_UI);
        assertThat(ServiceLoader.load(AgentTypeProvider.class))
            .flatExtracting(AgentTypeProvider::agentTypes)
            .contains(ByteChefAppAgentType.BUILD_BYTECHEF_APP_UI);
    }

    @Test
    void testTheSystemPromptIsTheRulesAndTheWholeGuide() throws IOException {
        chatModel.answer("Done");

        call();

        String guide = Files.readString(getAppRuntimePath("GUIDE.md"));

        assertThat(getSystemText(chatModel)).startsWith("You write the screen of one ByteChef app.")
            .contains("# Writing a ByteChef app")
            .endsWith(guide);
        assertThat(getUserText(chatModel)).isEqualTo("Add a {form} with <Input>");
    }

    @Test
    void testTheGuideListsExactlyTheComponentsAndHooksOfTheRuntime() throws IOException {
        String guide = Files.readString(getAppRuntimePath("GUIDE.md"));

        String components = guide.substring(guide.indexOf("## Components"));

        assertThat(findNames(components, "`([A-Z][A-Za-z]+)(?=[ `])")).isEqualTo(getRuntimeComponents());
        assertThat(findNames(guide, "`(use[A-Z][A-Za-z]+)\\([^`]*\\)` returns")).isEqualTo(getRuntimeHooks());
    }

    @Test
    void testTheRulesNameNoComponentOutsideTheRuntime() throws IOException {
        String rules = new ClassPathResource("prompt_bytechef_app_ui.txt").getContentAsString(StandardCharsets.UTF_8);

        String text = rules.replaceAll("\\s+", " ");

        Set<String> names = findNames(text, "(?<![.:-] )(?<!^)\\b([A-Z][A-Za-z]+)");

        names.remove("ByteChef");

        assertThat(getRuntimeComponents()).containsAll(names);
        assertThat(getRuntimeHooks()).containsAll(findNames(text, "\\b(use[A-Z][A-Za-z]+)"));
        assertThat(findNames(text, "<([A-Za-z]+)")).isEmpty();
    }

    @Test
    void testAskModeDoesNotOfferTheTool() {
        AgentToolDefinition agentToolDefinition = getAgentToolDefinition();

        assertThat(agentToolDefinition.name()).isEqualTo("buildByteChefAppUi");
        assertThat(agentToolDefinition.scopes()).containsExactly(AgentToolScope.AI_HUB);
        assertThat(agentToolDefinition.askCapable()).isFalse();
        assertThat(agentToolDefinition.chatClientFactory(AgentToolVariant.ASK)).isNull();
        assertThat(agentToolDefinition.chatClientFactory(AgentToolVariant.BUILD)).isNotNull();
    }

    @Test
    void testTheToolRequiresAnAppAndARequest() {
        ToolDefinition toolDefinition = newToolCallback().getToolDefinition();

        assertThat(toolDefinition.name()).isEqualTo("buildByteChefAppUi");

        Map<String, ?> inputSchema = JsonUtils.readMap(toolDefinition.inputSchema());

        assertThat(inputSchema.get("required")).isEqualTo(List.of("appId", "request"));
    }

    private void assertRefusal(Map<String, Object> context, String... messages) {
        Map<String, ?> answer = JsonUtils.readMap(
            newToolCallback().call(newInput("Add a form"), new ToolContext(context)));

        assertThat(answer).containsOnlyKeys("error");
        assertThat((String) answer.get("error")).contains(messages);
        assertThat(chatModel.prompts).isEmpty();

        verify(chatModelResolver, never()).resolve(any());
    }

    private Map<String, Object> call() {
        String answer = newToolCallback().call(
            newInput("Add a {form} with <Input>"), new ToolContext(newContext(Environment.DEVELOPMENT)));

        return new HashMap<>(JsonUtils.readMap(answer));
    }

    private static Set<String> findNames(String text, String regex) {
        Matcher matcher = Pattern.compile(regex)
            .matcher(text);

        Set<String> names = new TreeSet<>();

        while (matcher.find()) {
            names.add(matcher.group(1));
        }

        return names;
    }

    private AgentToolDefinition getAgentToolDefinition() {
        ByteChefAppUiAgentToolContributorConfiguration configuration =
            new ByteChefAppUiAgentToolContributorConfiguration(
                new ClassPathResource("bytechef_app_guide.md"), new ClassPathResource("prompt_bytechef_app_ui.txt"));

        AgentToolContributor agentToolContributor = configuration.byteChefAppUiAgentToolContributor(
            byteChefAppBuilderFacade, byteChefAppSourceFacade,
            new ByteChefAppUiSourceTools(byteChefAppBuilderFacade, byteChefAppSourceFacade), chatModel,
            chatModelResolver);

        List<AgentToolDefinition> agentToolDefinitions = agentToolContributor.getAgentToolDefinitions();

        assertThat(agentToolDefinitions).hasSize(1);

        return agentToolDefinitions.getFirst();
    }

    private static Path getAppRuntimePath(String path) {
        return Path.of(System.getProperty("bytechef.appRuntimeDirectory"), path);
    }

    private static String getLastToolResponse(Prompt prompt) {
        List<Message> instructions = prompt.getInstructions();

        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) instructions.getLast();

        return toolResponseMessage.getResponses()
            .getFirst()
            .responseData();
    }

    private static Set<String> getRuntimeComponents() throws IOException {
        String components = Files.readString(getAppRuntimePath("worker/components.tsx"));

        return findNames(components, "(?m)^export const ([A-Z][A-Za-z]+)");
    }

    private static Set<String> getRuntimeHooks() throws IOException {
        return findNames(Files.readString(getAppRuntimePath("worker/appModule.ts")), "\\b(use[A-Z][A-Za-z]+)");
    }

    private static String getSystemText(ScriptedChatModel chatModel) {
        return chatModel.prompts.getFirst()
            .getInstructions()
            .stream()
            .filter(SystemMessage.class::isInstance)
            .map(Message::getText)
            .collect(Collectors.joining());
    }

    private static String getUserText(ScriptedChatModel chatModel) {
        return chatModel.prompts.getFirst()
            .getInstructions()
            .stream()
            .filter(UserMessage.class::isInstance)
            .map(Message::getText)
            .collect(Collectors.joining());
    }

    private static Map<String, Object> newContext(Environment environment) {
        return AgentToolInvocationContext.builder()
            .conversationId("thread-1")
            .environmentId((long) environment.ordinal())
            .userId(3L)
            .workspaceId(WORKSPACE_ID)
            .build()
            .toToolContext();
    }

    private static ByteChefAppSourceDiffDTO newDiff(boolean accepted) {
        return new ByteChefAppSourceDiffDTO(8, SOURCE, SHA_256, accepted, SHA_256, SOURCE, true);
    }

    private static String newInput(String request) {
        return JsonUtils.write(Map.of("appId", APP_ID, "request", request));
    }

    private static ByteChefAppBuilderStateDTO newState(@Nullable String acceptedSourceSha256) {
        return new ByteChefAppBuilderStateDTO(
            APP_ID, 9, 7, "Requests", null, List.of(), List.of(), List.of(), List.of(), acceptedSourceSha256 != null,
            acceptedSourceSha256, false, false);
    }

    private ToolCallback newToolCallback() {
        AgentToolDefinition agentToolDefinition = getAgentToolDefinition();

        return agentToolDefinition.create(
            Objects.requireNonNull(agentToolDefinition.chatClientFactory(AgentToolVariant.BUILD)));
    }

    private void repeatGetAppContext() {
        for (int index = 0; index < 3; index++) {
            chatModel.callTool("getAppContext", Map.of());
        }
    }

    private static final class ScriptedChatModel implements ChatModel {

        private final List<AgentBinding> agentBindings = new ArrayList<>();
        private final List<Prompt> prompts = new ArrayList<>();
        private final Deque<Function<Prompt, ChatResponse>> replies = new ArrayDeque<>();
        private final List<Map<String, Object>> toolContexts = new ArrayList<>();

        @Override
        public ChatResponse call(Prompt prompt) {
            agentBindings.add(CurrentAgentContext.current());
            prompts.add(prompt);

            if (prompt.getOptions() instanceof ToolCallingChatOptions toolCallingChatOptions) {
                toolContexts.add(toolCallingChatOptions.getToolContext());
            }

            Function<Prompt, ChatResponse> reply = replies.removeFirst();

            return reply.apply(prompt);
        }

        @Override
        public ChatOptions getOptions() {
            return ToolCallingChatOptions.builder()
                .build();
        }

        private void answer(String text) {
            replies.add(prompt -> newChatResponse(new AssistantMessage(text)));
        }

        private void callTool(String name, Map<String, ?> arguments) {
            ToolCall toolCall = new ToolCall("call-" + replies.size(), "function", name, JsonUtils.write(arguments));

            AssistantMessage assistantMessage = AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(toolCall))
                .build();

            replies.add(prompt -> newChatResponse(assistantMessage));
        }

        private void fail(RuntimeException exception) {
            replies.add(prompt -> {
                throw exception;
            });
        }

        private static ChatResponse newChatResponse(AssistantMessage assistantMessage) {
            return new ChatResponse(List.of(new Generation(assistantMessage)));
        }
    }
}
