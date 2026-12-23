/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.ToolArgumentCheck;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.ai.llm.tool.DelegatingToolCallback;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.exception.AiHubToolApprovalErrorType;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubChatServiceImpl;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.exception.ConflictException;
import com.bytechef.platform.ai.llm.ReasoningEffort;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.core.type.TypeReference;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiHubApprovalGateToolCallbackTest {

    private static final long WORKSPACE_ID = 7L;
    private static final long USER_ID = 3L;
    private static final long CHAT_ID = 11L;
    private static final String THREAD_ID = "thread-1";

    private final AiHubToolApprovalService aiHubToolApprovalService = mock(AiHubToolApprovalService.class);
    private final AiHubChatService aiHubChatService = mock(AiHubChatService.class);
    private final ToolCallback delegate = callback("deleteProject", "{\"deleted\":true}");

    @Test
    void testUngatedToolPassesThrough() {
        ToolCallback wrapped = gate(Set.of(), Set.of("deleteProject"));

        assertThat(wrapped.call("{\"projectId\":1}", toolContext())).isEqualTo("{\"deleted\":true}");
    }

    @Test
    void testGatedToolPersistsAPendingCatalogRowAndReturnsTheEnvelope() {
        when(aiHubToolApprovalService.createPending(any())).thenAnswer(invocation -> {
            AiHubToolApproval aiHubToolApproval = invocation.getArgument(0);

            aiHubToolApproval.setId(1234L);

            return aiHubToolApproval;
        });

        String result = gate(Set.of(), Set.of()).call("{\"projectId\":1}", toolContext());

        Map<String, Object> envelope = JsonUtils.read(result, new TypeReference<>() {});

        assertThat(envelope.get("kind")).isEqualTo("tool-approval-request");
        assertThat(envelope.get("approvalId")).isEqualTo(1234);
        assertThat(envelope.get("toolName")).isEqualTo("deleteProject");
        assertThat(envelope.get("awaitingApproval")).isEqualTo(true);
        verify(delegate, never()).call(anyString(), any());

        ArgumentCaptor<AiHubToolApproval> captor = ArgumentCaptor.forClass(AiHubToolApproval.class);

        verify(aiHubToolApprovalService).createPending(captor.capture());

        AiHubToolApproval saved = captor.getValue();

        assertThat(saved.getChatId()).isEqualTo(CHAT_ID);
        assertThat(saved.getRequestedByUserId()).isEqualTo(USER_ID);
        assertThat(saved.getArguments()).isEqualTo("{\"projectId\":1}");
        assertThat(saved.getMode()).isEqualTo("BUILD");
        assertThat(saved.getLlmProvider()).isEqualTo("anthropic");
        assertThat(saved.getLlmModel()).isEqualTo("claude-fable-5-1");
        assertThat(saved.getLlmReasoningEffort()).isEqualTo(ReasoningEffort.EXTRA);
    }

    @Test
    void testTheAppliedSkillIdsOfTheTurnAreStoredOnTheApproval() {
        when(aiHubToolApprovalService.createPending(any())).thenAnswer(invocation -> {
            AiHubToolApproval aiHubToolApproval = invocation.getArgument(0);

            aiHubToolApproval.setId(1234L);

            return aiHubToolApproval;
        });

        Map<String, Object> context = new HashMap<>(toolContext().getContext());

        context.put(ReadAppliedSkillFileToolCallback.TOOL_CONTEXT_APPLIED_SKILL_IDS_KEY, List.of(3L));

        gate(Set.of(), Set.of()).call("{\"projectId\":1}", new ToolContext(context));

        ArgumentCaptor<AiHubToolApproval> captor = ArgumentCaptor.forClass(AiHubToolApproval.class);

        verify(aiHubToolApprovalService).createPending(captor.capture());

        assertThat(captor.getValue()
            .getAppliedSkillIds()).containsExactly(3L);
    }

    @Test
    void testAClusterElementToolThatWritesIsHeldForApprovalAsAComponentRow() {
        when(aiHubToolApprovalService.createPending(any())).thenAnswer(invocation -> {
            AiHubToolApproval aiHubToolApproval = invocation.getArgument(0);

            aiHubToolApproval.setId(77L);

            return aiHubToolApproval;
        });

        ClusterElementToolCallback clusterElementTool = clusterElementToolCallback("slack", "sendMessage");

        String result = gate(Set.of(), Set.of(), NonEmptyToolCallback.wrap(clusterElementTool)).call(
            "{\"text\":\"hi\"}", toolContext());

        assertThat(result).contains("\"awaitingApproval\":true");
        verify(clusterElementTool, never()).call(anyString(), any());

        ArgumentCaptor<AiHubToolApproval> captor = ArgumentCaptor.forClass(AiHubToolApproval.class);

        verify(aiHubToolApprovalService).createPending(captor.capture());

        AiHubToolApproval saved = captor.getValue();

        assertThat(saved.getToolName()).isEqualTo("slack_sendMessage");
        assertThat(saved.getComponentName()).isEqualTo("slack");
    }

    @Test
    void testNobodyIsAskedToApproveADisabledTool() {
        ClusterElementToolCallback sendMessage = clusterElementToolCallback("slack", "sendMessage");

        when(sendMessage.fetchRefusal()).thenReturn(Optional.of("{\"error\":\"disabled by an administrator\"}"));

        String result = gate(Set.of(), Set.of(), sendMessage).call("{}", toolContext());

        assertThat(result).isEqualTo("{\"error\":\"disabled by an administrator\"}");
        verify(aiHubToolApprovalService, never()).createPending(any());
        verify(sendMessage, never()).call(anyString(), any());
    }

    @Test
    void testAClusterElementToolThatReadsRunsWithoutApproval() {
        ClusterElementToolCallback clusterElementTool = clusterElementToolCallback("slack", "listChannels");

        String result = gate(Set.of(), Set.of(), NonEmptyToolCallback.wrap(clusterElementTool)).call(
            "{}", toolContext());

        assertThat(result).isEqualTo("[]");
        verify(aiHubToolApprovalService, never()).createPending(any());
    }

    @Test
    void testAWorkspaceRuleRequiresApprovalOfAClusterElementToolThatReads() {
        when(aiHubToolApprovalService.createPending(any())).thenAnswer(invocation -> invocation.getArgument(0));

        ClusterElementToolCallback clusterElementTool = clusterElementToolCallback("slack", "listChannels");

        String result = gate(Set.of("slack_listChannels"), Set.of(), NonEmptyToolCallback.wrap(clusterElementTool))
            .call("{}", toolContext());

        assertThat(result).contains("\"awaitingApproval\":true");
        verify(clusterElementTool, never()).call(anyString(), any());
    }

    @Test
    void testSecondGatedCallWhileOnePendingIsDeferred() {
        when(aiHubToolApprovalService.createPending(any())).thenThrow(
            new ConflictException("pending", AiHubToolApprovalErrorType.TOOL_APPROVAL_PENDING));

        String result = gate(Set.of(), Set.of()).call("{}", toolContext());

        assertThat(result).contains("\"deferred\":true");
        verify(delegate, never()).call(anyString(), any());
    }

    @Test
    void testPersistenceFailureFailsClosed() {
        when(aiHubToolApprovalService.createPending(any())).thenThrow(new IllegalStateException("db down"));

        String result = gate(Set.of(), Set.of()).call("{}", toolContext());

        assertThat(result).contains("approval could not be recorded");
        verify(delegate, never()).call(anyString(), any());
    }

    @Test
    void testGatedCallForADeletedChatIsRefused() {
        ToolCallback wrapped = gate(Set.of(), Set.of());

        when(aiHubChatService.findNotDeletedByThreadId(THREAD_ID)).thenReturn(Optional.empty());

        String result = wrapped.call("{}", toolContext());

        assertThat(result).contains("\"error\"")
            .contains("the tool was not executed");
        verify(delegate, never()).call(anyString(), any());
        verify(aiHubToolApprovalService, never()).createPending(any());
    }

    @Test
    void testGatedCallForAChatInDeletedStatusOrBeingDeletedIsRefusedWithoutAnApproval() {
        AiHubChatRepository aiHubChatRepository = mock(AiHubChatRepository.class);
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();

        AiHubChatService notDeletedChatService = new AiHubChatServiceImpl(
            aiHubChatRepository, aiHubToolApprovalService, mock(AiHubSessionMemory.class), inFlightAiHubRunRegistry,
            mock(PlatformTransactionManager.class), mock(WebhookResumeRegistry.class),
            mock(ApplicationEventPublisher.class));

        AiHubChat aiHubChat = new AiHubChat(USER_ID);

        aiHubChat.setId(CHAT_ID);
        aiHubChat.setThreadId(THREAD_ID);
        aiHubChat.setWorkspaceId(WORKSPACE_ID);

        when(aiHubChatRepository.findByThreadId(THREAD_ID)).thenReturn(Optional.of(aiHubChat));

        AiHubToolApprovalPolicy aiHubToolApprovalPolicy = mock(AiHubToolApprovalPolicy.class);

        when(aiHubToolApprovalPolicy.decide(WORKSPACE_ID))
            .thenReturn(new AiHubToolApprovalPolicy.Decision(Set.of(), Set.of()));

        ToolCallback wrapped =
            new AiHubApprovalGateToolCallback(delegate, aiHubToolApprovalPolicy, aiHubToolApprovalService,
                notDeletedChatService);

        inFlightAiHubRunRegistry.retireThread(THREAD_ID);

        assertThat(wrapped.call("{}", toolContext())).contains("the tool was not executed");

        inFlightAiHubRunRegistry.reinstateThread(THREAD_ID);

        aiHubChat.setStatus(AiHubChatStatus.DELETED);

        assertThat(wrapped.call("{}", toolContext())).contains("the tool was not executed");
        verify(delegate, never()).call(anyString(), any());
        verify(aiHubToolApprovalService, never()).createPending(any());
        verify(aiHubToolApprovalService, never()).createPending(any());
    }

    @Test
    void testUngatedCallForADeletedChatPassesThrough() {
        ToolCallback wrapped = gate(Set.of(), Set.of("deleteProject"));

        when(aiHubChatService.findNotDeletedByThreadId(THREAD_ID)).thenReturn(Optional.empty());

        assertThat(wrapped.call("{}", toolContext())).isEqualTo("{\"deleted\":true}");
    }

    @Test
    void testMissingInvocationContextIsRefused() {
        ToolCallback wrapped = gate(Set.of(), Set.of("deleteProject"));

        assertThat(wrapped.call("{}", new ToolContext(Map.of()))).contains("approval could not be recorded");
        verify(delegate, never()).call(anyString(), any());
    }

    @Test
    void testWorkspaceRequireGatesANonDefaultTool() {
        ToolCallback createProject = callback("createProject", "{\"id\":1}");

        when(aiHubToolApprovalService.createPending(any())).thenAnswer(invocation -> invocation.getArgument(0));

        String result = gate(Set.of("createProject"), Set.of(), createProject).call("{}", toolContext());

        assertThat(result).contains("\"awaitingApproval\":true");
        verify(createProject, never()).call(anyString(), any());
    }

    @Test
    void testGateIsADelegatingCallbackOverTheWrappedTool() {
        ToolCallback nonEmpty = NonEmptyToolCallback.wrap(delegate);

        ToolCallback wrapped = gate(Set.of(), Set.of(), nonEmpty);

        assertThat(wrapped).isInstanceOf(DelegatingToolCallback.class);
        assertThat(((DelegatingToolCallback) wrapped).getDelegate()).isSameAs(nonEmpty);
        assertThat(DelegatingToolCallback.unwrap(wrapped)).isSameAs(delegate);
    }

    @Test
    void testEnvelopeBuildFailureSupersedesTheJustCreatedRowAndRefusesTheTool() {
        when(aiHubToolApprovalService.createPending(any())).thenAnswer(invocation -> {
            AiHubToolApproval aiHubToolApproval = invocation.getArgument(0);

            aiHubToolApproval.setId(4321L);

            return aiHubToolApproval;
        });

        String result = gate(Set.of(), Set.of()).call("not-valid-json", toolContext());

        assertThat(result).contains("approval could not be recorded");
        verify(delegate, never()).call(anyString(), any());

        ArgumentCaptor<AiHubToolApproval> captor = ArgumentCaptor.forClass(AiHubToolApproval.class);

        verify(aiHubToolApprovalService).save(captor.capture());

        AiHubToolApproval superseded = captor.getValue();

        assertThat(superseded.getId()).isEqualTo(4321L);
        assertThat(superseded.getStatus()).isEqualTo(AiHubToolApproval.Status.SUPERSEDED);
    }

    @Test
    void testSupersedeSaveFailureAfterEnvelopeBuildFailureStillRefusesTheToolWithoutPropagating() {
        when(aiHubToolApprovalService.createPending(any())).thenAnswer(invocation -> {
            AiHubToolApproval aiHubToolApproval = invocation.getArgument(0);

            aiHubToolApproval.setId(4321L);

            return aiHubToolApproval;
        });
        when(aiHubToolApprovalService.save(any())).thenThrow(new IllegalStateException("connection pool exhausted"));

        String result = gate(Set.of(), Set.of()).call("not-valid-json", toolContext());

        assertThat(result).contains("approval could not be recorded");
        verify(delegate, never()).call(anyString(), any());
    }

    @Test
    void testListsAndObjectsSentAsTextAreHeldAsWhatTheSchemaDeclares() {
        String arguments = """
            {"projectId":"1051","description":"[1]","unreadKeys":"[\\"app:10510eac:unread:05e3\\"]","contentKeys":"[]",\
            "plan":"{\\"name\\":\\"Greetings\\"}"}""";

        assertHeldArguments(
            arguments,
            Map.of(
                "projectId", "1051", "description", "[1]", "unreadKeys", List.of("app:10510eac:unread:05e3"),
                "contentKeys", List.of(), "plan", Map.of("name", "Greetings")));
    }

    @Test
    void testListsSentAsTextInsideOtherValuesAreHeldAsLists() {
        assertHeldArguments(
            "{\"groups\":[{\"names\":\"[\\\"a\\\"]\",\"title\":\"[1]\"}]}",
            Map.of("groups", List.of(Map.of("names", List.of("a"), "title", "[1]"))));
        assertHeldArguments(
            "{\"groups\":\"[{\\\"names\\\":[\\\"a\\\"]}]\"}",
            Map.of("groups", List.of(Map.of("names", List.of("a")))));
    }

    @Test
    void testTextThatIsNotWhatTheSchemaDeclaresIsHeldAsSent() {
        for (String text : List.of("one, two", "{}", "[1] and more", "", "\\\"a\\\"", "null", "[1")) {
            String arguments = "{\"projectId\":1,  \"unreadKeys\":\"" + text + "\"}";

            assertThat(hold(arguments).getArguments()).isEqualTo(arguments);
        }

        String unknownArgument = "{\"projectId\": 1, \"unknown\": \"[1]\", \"unreadKeys\": [\"a\"]}";

        assertThat(hold(unknownArgument).getArguments()).isEqualTo(unknownArgument);
    }

    @Test
    void testArgumentsWithAProblemAreAnsweredWithoutAnApproval() {
        ToolArgumentCheck toolArgumentCheck = arguments -> arguments.get("unreadKeys") instanceof List<?>
            ? null : "unreadKeys must be a JSON array";

        ToolCallback wrapped = gate(Set.of("publish"), Set.of(), publishTool(), toolArgumentCheck);

        assertThat(readError(wrapped.call("{\"projectId\":1,\"unreadKeys\":\"a, b\"}", toolContext())))
            .isEqualTo("unreadKeys must be a JSON array");
        assertThat(readError(wrapped.call(null, toolContext()))).isEqualTo("unreadKeys must be a JSON array");

        for (String toolInput : List.of("not-valid-json", "[]", "null", "")) {
            assertThat(readError(wrapped.call(toolInput, toolContext())))
                .isEqualTo("The arguments must be a JSON object. Call the tool again.");
        }

        verify(aiHubToolApprovalService, never()).createPending(any());

        when(aiHubToolApprovalService.createPending(any())).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(wrapped.call("{\"projectId\":1,\"unreadKeys\":\"[\\\"a\\\"]\"}", toolContext()))
            .contains("\"awaitingApproval\":true");
    }

    @Test
    void testOnlyATypeThatIsAListOrAnObjectIsReadFromText() {
        String schema = """
            {"properties":{"orNull":{"type":["array","null"]},"orText":{"type":["array","string"]},\
            "ref":{"$ref":"#/$defs/Keys"}},"$defs":{"Keys":{"type":"array"}}}""";

        assertThat(
            JsonUtils.readMap(
                ToolArgumentNormalizer.normalize(
                    schema, "{\"orNull\":\"[1]\",\"orText\":\"[1]\",\"ref\":\"[1]\"}")))
                        .isEqualTo(Map.of("orNull", List.of(1), "orText", "[1]", "ref", "[1]"));
    }

    @Test
    void testTheLastOfTwoEqualKeysCounts() {
        assertHeldArguments(
            "{\"unreadKeys\":\"[1]\",\"unreadKeys\":\"[\\\"a\\\"]\",\"plan\":\"{\\\"n\\\":1,\\\"n\\\":2}\"}",
            Map.of("unreadKeys", List.of("a"), "plan", Map.of("n", 2)));
    }

    @Test
    void testLongDecimalsKeepTheirDigits() {
        AiHubToolApproval aiHubToolApproval = hold(
            "{\"price\":0.12345678901234567890123,\"unreadKeys\":\"[]\",\"plan\":\"{\\\"n\\\":1.10}\"}");

        assertThat(aiHubToolApproval.getArguments()).contains("0.12345678901234567890123", "1.10");
    }

    @Test
    void testTextThatIsNestedTooDeeplyIsHeldAsSent() {
        String arguments = "{\"unreadKeys\":\"" + "[".repeat(2000) + "]".repeat(2000) + "\"}";

        assertThat(hold(arguments).getArguments()).isEqualTo(arguments);
    }

    @Test
    void testAMethodToolReadsAListSentAsTextLikeAList() {
        ToolCallback publishTool = publishTool();

        String expectedResult = publishTool.call("{\"projectId\":1,\"unreadKeys\":[\"a\",\"b\"],\"plan\":{\"n\":1}}");

        assertThat(expectedResult).contains("[a, b]", "{n=1}");
        assertThat(
            publishTool.call(
                "{\"projectId\":\"1\",\"unreadKeys\":\"[\\\"a\\\",\\\"b\\\"]\",\"plan\":\"{\\\"n\\\":1}\"}"))
                    .isEqualTo(expectedResult);
        assertThatThrownBy(() -> publishTool.call("{\"projectId\":1,\"unreadKeys\":\"a, b\"}"))
            .isInstanceOf(RuntimeException.class);
    }

    private void assertHeldArguments(String arguments, Map<String, Object> expectedArguments) {
        AiHubToolApproval aiHubToolApproval = hold(arguments);

        assertThat(JsonUtils.read(aiHubToolApproval.getArguments(), new TypeReference<Map<String, Object>>() {}))
            .isEqualTo(expectedArguments);
    }

    private AiHubToolApproval hold(String arguments) {
        List<AiHubToolApproval> aiHubToolApprovals = new ArrayList<>();

        when(aiHubToolApprovalService.createPending(any())).thenAnswer(invocation -> {
            aiHubToolApprovals.add(invocation.getArgument(0));

            return invocation.getArgument(0);
        });

        ToolCallback wrapped = gate(Set.of("publish"), Set.of(), publishTool());

        Map<String, Object> envelope = JsonUtils.read(
            wrapped.call(arguments, toolContext()), new TypeReference<>() {});

        assertThat(aiHubToolApprovals).hasSize(1);

        AiHubToolApproval aiHubToolApproval = aiHubToolApprovals.getFirst();

        assertThat(envelope.get("arguments"))
            .isEqualTo(JsonUtils.read(aiHubToolApproval.getArguments(), new TypeReference<Map<String, Object>>() {}));

        return aiHubToolApproval;
    }

    private static Object readError(String result) {
        Map<String, Object> resultMap = JsonUtils.read(result, new TypeReference<>() {});

        return resultMap.get("error");
    }

    private static ToolCallback publishTool() {
        return ToolCallbacks.from(new PublishTools())[0];
    }

    private ToolCallback gate(Set<String> required, Set<String> exempt) {
        return gate(required, exempt, delegate);
    }

    private ToolCallback gate(Set<String> required, Set<String> exempt, ToolCallback delegateCallback) {
        return gate(required, exempt, delegateCallback, null);
    }

    private ToolCallback gate(
        Set<String> required, Set<String> exempt, ToolCallback delegateCallback,
        @Nullable ToolArgumentCheck toolArgumentCheck) {

        AiHubChat aiHubChat = new AiHubChat(USER_ID);

        aiHubChat.setId(CHAT_ID);
        aiHubChat.setWorkspaceId(WORKSPACE_ID);
        aiHubChat.setThreadId(THREAD_ID);

        when(aiHubChatService.findNotDeletedByThreadId(THREAD_ID)).thenReturn(Optional.of(aiHubChat));

        AiHubToolApprovalPolicy aiHubToolApprovalPolicy = mock(AiHubToolApprovalPolicy.class);

        when(aiHubToolApprovalPolicy.decide(WORKSPACE_ID))
            .thenReturn(new AiHubToolApprovalPolicy.Decision(required, exempt));
        when(aiHubToolApprovalPolicy.getArgumentCheck(anyString())).thenReturn(toolArgumentCheck);

        return new AiHubApprovalGateToolCallback(delegateCallback, aiHubToolApprovalPolicy, aiHubToolApprovalService,
            aiHubChatService);
    }

    private static ToolContext toolContext() {
        Map<String, Object> context = new HashMap<>(
            AgentToolInvocationContext.builder()
                .workspaceId(WORKSPACE_ID)
                .userId(USER_ID)
                .environmentId(0L)
                .conversationId(THREAD_ID)
                .llmProvider("anthropic")
                .llmModel("claude-fable-5-1")
                .llmReasoningEffort(ReasoningEffort.EXTRA)
                .build()
                .toToolContext());

        context.put(AiHubApprovalGateToolCallback.TOOL_CONTEXT_MODE_KEY, "BUILD");

        return new ToolContext(context);
    }

    private static ToolCallback callback(String name, String result) {
        ToolCallback callback = mock(ToolCallback.class);

        when(callback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name(name)
                .description(name)
                .inputSchema("{}")
                .build());
        when(callback.call(anyString(), any())).thenReturn(result);

        return callback;
    }

    private static ClusterElementToolCallback clusterElementToolCallback(
        String componentName, String clusterElementName) {

        ClusterElementToolCallback clusterElementToolCallback = mock(ClusterElementToolCallback.class);
        String toolName = componentName + "_" + clusterElementName;

        when(clusterElementToolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name(toolName)
                .description(toolName)
                .inputSchema("{}")
                .build());
        when(clusterElementToolCallback.getComponentName()).thenReturn(componentName);
        when(clusterElementToolCallback.getClusterElementName()).thenReturn(clusterElementName);
        when(clusterElementToolCallback.call(anyString(), any())).thenReturn("[]");

        return clusterElementToolCallback;
    }

    private record Group(List<String> names, String title) {
    }

    private static final class PublishTools {

        @Tool(name = "publish", description = "Publishes")
        String publish(
            long projectId, String description, List<String> unreadKeys, List<String> contentKeys,
            Map<String, Object> plan, List<Group> groups) {

            return projectId + " " + unreadKeys + " " + plan;
        }
    }
}
